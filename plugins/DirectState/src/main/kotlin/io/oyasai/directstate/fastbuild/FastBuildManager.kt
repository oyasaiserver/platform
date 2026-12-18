package io.oyasai.directstate.fastbuild

import io.oyasai.directstate.Permissions
import io.oyasai.directstate.integration.BlockEntityAccess
import io.oyasai.directstate.settings.PlayerSettingsStore
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientGamePacketListener
import net.minecraft.network.protocol.game.ClientboundBlockChangedAckPacket
import net.minecraft.network.protocol.game.ClientboundBundlePacket
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket
import net.minecraft.network.protocol.game.ClientboundGameEventPacket
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.network.protocol.game.ClientboundSetPlayerInventoryPacket
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket
import net.minecraft.network.protocol.game.ServerboundUseItemPacket
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializer
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.AttributeInstance
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.player.Abilities
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.attribute.Attribute
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.craftbukkit.inventory.CraftItemStack
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerGameModeChangeEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.util.RayTraceResult
import org.bukkit.util.Vector

/** FastPlace・FastBreakの状態管理、ティック処理、パケット連携、Bukkitイベント処理を一元管理する。 */
internal class FastBuildManager(
    private val plugin: JavaPlugin,
    private val config: FastBuildConfig,
    private val playerSettings: PlayerSettingsStore,
    isExcludedTool: (ItemStack?) -> Boolean,
    rayTraceBlock: (Player, Location, Vector, Double) -> RayTraceResult?,
    itemStateApplier: (BlockData, ItemStack, Player) -> BlockData,
    canIgnoreSelf: (Player, Block, BlockData) -> Boolean,
    private val isDirectReplacementActive: (Player, ItemStack?) -> Boolean,
    replaceBlock: (Player, Block, BlockFace, Vector, ItemStack, Boolean) -> Boolean =
        { _, _, _, _, _, _ ->
          false
        },
) : Listener {
  private val states = ConcurrentHashMap<UUID, PlayerFastBuildState>()
  private val reentrancyGuard: MutableSet<UUID> = ConcurrentHashMap.newKeySet()
  private val proxyItemManager = ProxyItemManager(plugin) { isExcludedTool(it) }
  private val fastPlaceEngine =
      FastPlaceEngine(
          proxyManager = proxyItemManager,
          reentrancyGuard = reentrancyGuard,
          rayTraceBlock = rayTraceBlock,
          itemStateApplier = itemStateApplier,
          canIgnoreSelf = canIgnoreSelf,
          isDirectReplacementActive = isDirectReplacementActive,
          replaceBlock = replaceBlock,
          applyItem = BlockEntityAccess::applyItem,
      )
  private val fastBreakEngine =
      FastBreakEngine(
          reentrancyGuard = reentrancyGuard,
          sendFakeGameMode = ::sendFakeGameMode,
          sendFakeBreakSpeed = ::sendFakeBreakSpeed,
          getRealBreakSpeed = ::getRealBreakSpeed,
          isExcludedTool = isExcludedTool,
          rayTraceBlock = rayTraceBlock,
      )

  @Volatile private var currentTick: Long = 1L

  sealed interface InboundResult {
    data object Pass : InboundResult

    data object Drop : InboundResult

    data class Forward(val packet: Any) : InboundResult
  }

  sealed interface OutboundResult {
    data object Drop : OutboundResult

    data class Forward(val packet: Any) : OutboundResult
  }

  fun syncPlayer(player: Player) {
    val configured = playerSettings.get(player.uniqueId)
    val wantPlace =
        config.fastPlaceEnabled &&
            configured.fastPlaceEnabled &&
            Permissions.has(player, Permissions.FAST_PLACE)
    val wantBreak =
        config.fastBreakEnabled &&
            configured.fastBreakEnabled &&
            Permissions.has(player, Permissions.FAST_BREAK)

    val existing = states[player.uniqueId]
    if (!wantPlace && !wantBreak) {
      if (existing != null) {
        val wasPlace = existing.fastPlaceEnabled
        existing.setFastPlace(false)
        existing.setFastBreak(false, configured.fastBreakRampUpTicks)
        fastBreakEngine.exitMiningSession(player, existing, config, configured.fastBreakRampUpTicks)
        if (wasPlace && player.isOnline) {
          refreshHotbarSlot(player, player.inventory.heldItemSlot)
        }
        states.remove(player.uniqueId)
      }
      return
    }

    val state =
        states.computeIfAbsent(player.uniqueId) {
          PlayerFastBuildState(configured.fastBreakRampUpTicks, player.inventory.heldItemSlot)
        }
    val prevPlace = state.fastPlaceEnabled
    val prevBreak = state.fastBreakEnabled
    state.setFastPlace(wantPlace)
    state.setFastBreak(wantBreak, configured.fastBreakRampUpTicks)
    state.updateTrackedHeldSlot(player.inventory.heldItemSlot)

    if (prevBreak && !wantBreak) {
      fastBreakEngine.exitMiningSession(player, state, config, configured.fastBreakRampUpTicks)
    }
    if (prevPlace != wantPlace && player.isOnline) {
      refreshHotbarSlot(player, player.inventory.heldItemSlot)
    }
  }

  fun cleanupPlayer(player: Player) {
    val state = states.remove(player.uniqueId) ?: return
    state.setFastPlace(false)
    fastBreakEngine.exitMiningSession(player, state, config)
    if (player.isOnline) {
      refreshHotbarSlot(player, player.inventory.heldItemSlot)
    }
  }

  fun clear() {
    plugin.server.onlinePlayers.forEach(::cleanupPlayer)
    states.clear()
    reentrancyGuard.clear()
  }

  fun tick() {
    val tick = currentTick
    for ((uuid, state) in states) {
      val player = Bukkit.getPlayer(uuid)
      if (player == null || !player.isOnline) continue
      if (!state.fastPlaceEnabled && !state.fastBreakEnabled && !state.bulldozerMiningSessionActive)
          continue

      if (
          state.fastPlaceEnabled &&
              !state.rightClickHolding &&
              !state.clientHeldSlotSpoofed &&
              canUseFastPlace(player)
      ) {
        val slot = player.inventory.heldItemSlot
        state.updateTrackedHeldSlot(slot)
        val held = player.inventory.getItem(slot)
        if (held != null && proxyItemManager.isPlaceableBlock(held)) {
          refreshHotbarSlot(player, slot)
        }
      }

      val eyeLoc = player.eyeLocation
      val curEye = eyeLoc.toVector()
      val curLook = eyeLoc.direction.normalize()
      val worldUid = player.world.uid

      val configured = playerSettings.get(uuid)
      if (state.lastWorldUid != null && state.lastWorldUid != worldUid) {
        state.resetFastPlace()
        fastBreakEngine.exitMiningSession(player, state, config, configured.fastBreakRampUpTicks)
        state.updateView(worldUid, curEye, curLook)
        continue
      }
      if (state.fastPlaceEnabled) {
        fastPlaceEngine.tickPlayer(
            player,
            state,
            config,
            tick,
            curEye,
            curLook,
            configured.fastPlaceCooldownTicks,
            configured.fastPlaceRampUpTicks,
        )
      }
      if (state.fastBreakEnabled || state.bulldozerMiningSessionActive) {
        fastBreakEngine.tickPlayer(
            player,
            state,
            config,
            tick,
            curEye,
            curLook,
            configured.fastBreakRampUpTicks,
            configured.fastBreakCooldownTicks,
        )
      }
      state.updateView(worldUid, curEye, curLook)
    }
    currentTick++
  }

  /** Netty IOスレッドから呼ばれる受信パケット処理。 */
  fun handleInboundPacket(player: Player, msg: Any): InboundResult {
    val state = states[player.uniqueId]
    var forwardMsg = msg

    if (msg is ServerboundSetCreativeModeSlotPacket) {
      val bukkit = CraftItemStack.asBukkitCopy(msg.itemStack())
      if (proxyItemManager.isProxyItem(bukkit)) {
        forwardMsg =
            ServerboundSetCreativeModeSlotPacket(
                msg.slotNum(),
                CraftItemStack.asNMSCopy(proxyItemManager.unwrap(bukkit)),
            )
      }
      if (
          state != null &&
              state.fastPlaceEnabled &&
              msg.slotNum().toInt() == 36 + state.trackedHeldSlot
      ) {
        state.clientHeldSlotSpoofed = false
        state.resetFastPlace()
        val slot = state.trackedHeldSlot
        Bukkit.getScheduler()
            .runTask(
                plugin,
                Runnable {
                  if (player.isOnline && state.fastPlaceEnabled) refreshHotbarSlot(player, slot)
                },
            )
      }
      return if (forwardMsg === msg) InboundResult.Pass else InboundResult.Forward(forwardMsg)
    }

    if (state == null) return InboundResult.Pass

    if (msg is ServerboundSetCarriedItemPacket) {
      val s = msg.slot
      if (s in 0..8) state.updateTrackedHeldSlot(s)
      return InboundResult.Pass
    }

    if (
        state.fastPlaceEnabled &&
            msg is ServerboundUseItemPacket &&
            msg.hand == InteractionHand.MAIN_HAND
    ) {
      if (canUseFastPlace(player)) {
        val heldSlot = state.trackedHeldSlot
        val held = player.inventory.getItem(heldSlot)
        if (held != null && proxyItemManager.isPlaceableBlock(held)) {
          val seq = msg.sequence
          if (!state.clientHeldSlotSpoofed) {
            Bukkit.getScheduler()
                .runTask(
                    plugin,
                    Runnable {
                      if (player.isOnline && state.fastPlaceEnabled) {
                        sendBlockChangedAck(player, seq)
                        refreshHotbarSlot(player, heldSlot)
                      }
                    },
                )
            return InboundResult.Drop
          }
          val mat = held.type
          state.holdingMaterial = mat
          state.rightClickHolding = true
          val gen = state.rightHoldGeneration
          Bukkit.getScheduler()
              .runTask(
                  plugin,
                  Runnable {
                    if (player.isOnline && state.rightHoldGeneration == gen) {
                      sendBlockChangedAck(player, seq)
                      val rampUp = playerSettings.get(player.uniqueId).fastPlaceRampUpTicks
                      fastPlaceEngine.onUseItemConfirmed(
                          player,
                          state,
                          config,
                          currentTick,
                          mat,
                          rampUp,
                      )
                    }
                  },
              )
          return InboundResult.Drop
        }
      }
    }

    if (msg is ServerboundPlayerActionPacket) {
      when (msg.action) {
        ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM -> {
          if (state.rightClickHolding || state.fastPlaceEnabled) {
            state.rightClickHolding = false
            state.rightHoldGeneration++
            state.rightReleaseAtMs = System.currentTimeMillis()
            state.holdingMaterial = null
            Bukkit.getScheduler()
                .runTask(
                    plugin,
                    Runnable {
                      if (player.isOnline) fastPlaceEngine.onRightClickRelease(state)
                    },
                )
            if (state.fastPlaceEnabled) return InboundResult.Drop
          }
        }
        ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK -> {
          if (state.bulldozerMiningSessionActive || state.leftClickHolding) {
            state.leftClickHolding = false
            state.leftHoldGeneration++
            state.leftReleaseAtMs = System.currentTimeMillis()
            Bukkit.getScheduler()
                .runTask(
                    plugin,
                    Runnable {
                      if (player.isOnline) fastBreakEngine.onBlockDamageAbort(state, currentTick)
                    },
                )
            return InboundResult.Drop
          }
        }
        ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK -> {
          if (state.fastBreakEnabled && state.bulldozerMiningSessionActive) {
            val pos = msg.pos
            val seq = msg.sequence
            val gen = state.leftHoldGeneration
            Bukkit.getScheduler()
                .runTask(
                    plugin,
                    Runnable {
                      if (player.isOnline && state.leftHoldGeneration == gen) {
                        sendBlockChangedAck(player, seq)
                        val rampUp = playerSettings.get(player.uniqueId).fastBreakRampUpTicks
                        fastBreakEngine.onFakeSurvivalStartDestroy(
                            player,
                            state,
                            config,
                            currentTick,
                            pos.x,
                            pos.y,
                            pos.z,
                            rampUp,
                        )
                      }
                    },
                )
            return InboundResult.Drop
          }
        }
        else -> {}
      }
    }

    return InboundResult.Pass
  }

  /** Netty IOスレッドから呼ばれる送信パケット処理。 */
  fun handleOutboundPacket(player: Player, msg: Any): OutboundResult {
    val state = states[player.uniqueId] ?: return OutboundResult.Forward(msg)

    if (state.bulldozerMiningSessionActive && msg is ClientboundPlayerAbilitiesPacket) {
      if (msg.canInstabuild()) {
        val spoof =
            Abilities().apply {
              invulnerable = msg.isInvulnerable
              flying = msg.isFlying
              mayfly = msg.canFly()
              mayBuild = true
              instabuild = false
              flyingSpeed = msg.flyingSpeed
              walkingSpeed = msg.walkingSpeed
            }
        return OutboundResult.Forward(ClientboundPlayerAbilitiesPacket(spoof))
      }
    }

    if (
        state.bulldozerMiningSessionActive &&
            msg is ClientboundUpdateAttributesPacket &&
            msg.entityId == player.entityId
    ) {
      if (msg.values.any { it.attribute() == Attributes.BLOCK_BREAK_SPEED && it.base() != 0.0 }) {
        if (msg.values.size == 1) {
          val zero = AttributeInstance(Attributes.BLOCK_BREAK_SPEED) {}.apply { baseValue = 0.0 }
          return OutboundResult.Forward(
              ClientboundUpdateAttributesPacket(msg.entityId, listOf(zero))
          )
        }
        Bukkit.getScheduler()
            .runTask(
                plugin,
                Runnable {
                  if (player.isOnline && state.bulldozerMiningSessionActive)
                      sendFakeBreakSpeed(player, 0.0)
                },
            )
      }
    }

    if (state.fastPlaceEnabled && canUseFastPlace(player)) {
      val res = processOutboundFastPlace(msg, player.entityId, state, currentTick)
      return if (res === DROP_PACKET) OutboundResult.Drop else OutboundResult.Forward(res)
    }
    return OutboundResult.Forward(msg)
  }

  private fun processOutboundFastPlace(
      msg: Any,
      entityId: Int,
      state: PlayerFastBuildState,
      tick: Long,
  ): Any {
    val holdOrGrace = state.rightClickHolding || state.isInRightPressGraceWindow(tick)
    val heldSlot = state.trackedHeldSlot
    val holdMat = state.holdingMaterial

    if (
        holdOrGrace &&
            LIVING_FLAGS_ID >= 0 &&
            msg is ClientboundSetEntityDataPacket &&
            msg.id == entityId
    ) {
      val items = msg.packedItems()
      var mod: MutableList<SynchedEntityData.DataValue<*>>? = null
      for (i in items.indices) {
        val dv = items[i]
        if (dv.id == LIVING_FLAGS_ID && dv.value() is Byte) {
          val b = dv.value() as Byte
          if ((b.toInt() and 0x01) == 0) {
            @Suppress("UNCHECKED_CAST") val ser = dv.serializer() as EntityDataSerializer<Byte>
            if (mod == null) mod = ArrayList(items)
            mod[i] =
                SynchedEntityData.DataValue(
                    LIVING_FLAGS_ID,
                    ser,
                    ((b.toInt() and 0x02.inv()) or 0x01).toByte(),
                )
          }
        }
      }
      return if (mod != null) ClientboundSetEntityDataPacket(entityId, mod) else msg
    }

    if (msg is ClientboundSetPlayerInventoryPacket && msg.slot() == heldSlot) {
      return spoofHeldSlotPacket(msg, msg.contents(), state, holdOrGrace, holdMat) { wrapped ->
        ClientboundSetPlayerInventoryPacket(heldSlot, wrapped)
      }
    }

    if (
        msg is ClientboundContainerSetSlotPacket &&
            msg.containerId == 0 &&
            msg.slot == 36 + heldSlot
    ) {
      return spoofHeldSlotPacket(msg, msg.item, state, holdOrGrace, holdMat) { wrapped ->
        ClientboundContainerSetSlotPacket(0, msg.stateId, msg.slot, wrapped)
      }
    }

    if (msg is ClientboundContainerSetContentPacket && msg.containerId() == 0) {
      if (holdOrGrace && holdMat != null) return DROP_PACKET
      val items = msg.items()
      val idx = 36 + heldSlot
      if (idx < items.size) {
        return spoofHeldSlotPacket(msg, items[idx], state, false, null) { wrapped ->
          val copy = ArrayList(items)
          copy[idx] = wrapped
          ClientboundContainerSetContentPacket(0, msg.stateId(), copy, msg.carriedItem())
        }
      }
      return msg
    }

    if (msg is ClientboundBundlePacket) {
      val rewritten = ArrayList<Packet<in ClientGamePacketListener>>()
      var changed = false
      for (sub in msg.subPackets()) {
        val res = processOutboundFastPlace(sub, entityId, state, tick)
        if (res === DROP_PACKET) {
          changed = true
        } else {
          if (res !== sub) changed = true
          @Suppress("UNCHECKED_CAST") rewritten.add(res as Packet<in ClientGamePacketListener>)
        }
      }
      if (changed) {
        return if (rewritten.isEmpty()) DROP_PACKET else ClientboundBundlePacket(rewritten)
      }
    }

    return msg
  }

  private inline fun spoofHeldSlotPacket(
      originalPacket: Any,
      nmsItem: net.minecraft.world.item.ItemStack,
      state: PlayerFastBuildState,
      holdOrGrace: Boolean,
      holdMat: org.bukkit.Material?,
      rebuild: (net.minecraft.world.item.ItemStack) -> Any,
  ): Any {
    val bukkit = CraftItemStack.asBukkitCopy(nmsItem)
    if (
        holdOrGrace && holdMat != null && proxyItemManager.getTargetBlockMaterial(bukkit) == holdMat
    )
        return DROP_PACKET
    if (proxyItemManager.isPlaceableBlock(bukkit)) {
      state.clientHeldSlotSpoofed = true
      return rebuild(CraftItemStack.asNMSCopy(proxyItemManager.wrap(bukkit)))
    }
    state.clientHeldSlotSpoofed = proxyItemManager.isProxyItem(bukkit)
    return originalPacket
  }

  @EventHandler
  fun onJoin(event: PlayerJoinEvent) {
    syncPlayer(event.player)
  }

  @EventHandler(priority = EventPriority.HIGH)
  fun onPlayerInteract(event: PlayerInteractEvent) {
    if (event.action != Action.RIGHT_CLICK_BLOCK || event.hand != EquipmentSlot.HAND) return
    val player = event.player
    val state = states[player.uniqueId] ?: return
    if (!state.fastPlaceEnabled) return
    if (!canUseFastPlace(player)) return

    val held = player.inventory.itemInMainHand
    if (!proxyItemManager.isPlaceableBlock(held)) return
    val clicked = event.clickedBlock
    if (
        !isDirectReplacementActive(player, held) &&
            clicked != null &&
            !player.isSneaking &&
            clicked.type.isInteractable
    )
        return

    event.isCancelled = true
    val configured = playerSettings.get(player.uniqueId)
    fastPlaceEngine.onRightClickBlockPress(
        player,
        state,
        config,
        currentTick,
        EquipmentSlot.HAND,
        held.type,
        configured.fastPlaceCooldownTicks,
        configured.fastPlaceRampUpTicks,
    )
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun onBlockBreak(event: BlockBreakEvent) {
    val player = event.player
    if (player.uniqueId in reentrancyGuard) return
    val state = states[player.uniqueId] ?: return
    if (state.fastBreakEnabled) {
      fastBreakEngine.onCreativeBlockBreak(player, state, config, currentTick)
    }
  }

  @EventHandler
  fun onItemHeld(event: PlayerItemHeldEvent) {
    val player = event.player
    val state = states[player.uniqueId] ?: return
    state.updateTrackedHeldSlot(event.newSlot)
    state.resetFastPlace()
    if (state.bulldozerMiningSessionActive) {
      fastBreakEngine.exitMiningSession(player, state, config)
    }
    if (state.fastPlaceEnabled) {
      refreshHotbarSlot(player, event.previousSlot)
      refreshHotbarSlot(player, event.newSlot)
    }
  }

  @EventHandler
  fun onSwapHands(event: PlayerSwapHandItemsEvent) {
    val player = event.player
    val state = states[player.uniqueId] ?: return
    state.resetFastPlace()
    scheduleRefreshIfFastPlace(player, state)
  }

  @EventHandler
  fun onInventoryOpen(event: InventoryOpenEvent) {
    val player = event.player as? Player ?: return
    resetSession(player, clearView = false)
  }

  @EventHandler
  fun onInventoryClose(event: InventoryCloseEvent) {
    val player = event.player as? Player ?: return
    val state = states[player.uniqueId] ?: return
    scheduleRefreshIfFastPlace(player, state)
  }

  @EventHandler(ignoreCancelled = true)
  fun onGameModeChange(event: PlayerGameModeChangeEvent) {
    val player = event.player
    val state =
        resetSession(
            player,
            clearView = false,
            restoreFakeGameMode = event.newGameMode == GameMode.CREATIVE,
        ) ?: return
    scheduleRefreshIfFastPlace(player, state)
  }

  @EventHandler
  fun onTeleport(event: PlayerTeleportEvent) {
    resetSession(event.player, clearView = true)
  }

  @EventHandler
  fun onWorldChange(event: PlayerChangedWorldEvent) {
    resetSession(event.player, clearView = true)
  }

  @EventHandler
  fun onQuit(event: PlayerQuitEvent) {
    cleanupPlayer(event.player)
  }

  private fun canUseFastPlace(player: Player): Boolean =
      if (config.fastPlaceCreativeOnly) player.gameMode == GameMode.CREATIVE
      else player.gameMode == GameMode.SURVIVAL || player.gameMode == GameMode.CREATIVE

  private fun resetSession(
      player: Player,
      clearView: Boolean,
      restoreFakeGameMode: Boolean = true,
  ): PlayerFastBuildState? {
    val state = states[player.uniqueId] ?: return null
    state.resetFastPlace()
    fastBreakEngine.exitMiningSession(
        player,
        state,
        config,
        restoreFakeGameMode = restoreFakeGameMode,
    )
    if (clearView) state.clearView()
    return state
  }

  private fun scheduleRefreshIfFastPlace(player: Player, state: PlayerFastBuildState) {
    if (!state.fastPlaceEnabled) return
    Bukkit.getScheduler()
        .runTask(
            plugin,
            Runnable {
              if (player.isOnline && state.fastPlaceEnabled) {
                refreshHotbarSlot(player, player.inventory.heldItemSlot)
              }
            },
        )
  }

  private fun refreshHotbarSlot(player: Player, slot: Int) {
    val sp = (player as? CraftPlayer)?.handle ?: return
    if (!player.isOnline || slot !in 0..8) return
    sp.connection.send(
        ClientboundSetPlayerInventoryPacket(
            slot,
            CraftItemStack.asNMSCopy(player.inventory.getItem(slot)),
        ),
    )
  }

  private fun sendFakeGameMode(player: Player, fakeSurvival: Boolean) {
    val sp = (player as? CraftPlayer)?.handle ?: return
    if (!player.isOnline) return
    val real = sp.abilities
    val spoof =
        Abilities().apply {
          invulnerable = real.invulnerable
          flying = real.flying
          mayfly = real.mayfly
          mayBuild = real.mayBuild
          instabuild = !fakeSurvival && real.instabuild
          flyingSpeed = real.flyingSpeed
          walkingSpeed = real.walkingSpeed
        }
    sp.connection.send(
        ClientboundGameEventPacket(
            ClientboundGameEventPacket.CHANGE_GAME_MODE,
            if (fakeSurvival) 0.0f else 1.0f,
        )
    )
    sp.connection.send(ClientboundPlayerAbilitiesPacket(spoof))
  }

  private fun sendFakeBreakSpeed(player: Player, speed: Double) {
    val sp = (player as? CraftPlayer)?.handle ?: return
    if (!player.isOnline) return
    val attr = AttributeInstance(Attributes.BLOCK_BREAK_SPEED) {}
    attr.baseValue = speed
    sp.connection.send(ClientboundUpdateAttributesPacket(player.entityId, listOf(attr)))
  }

  private fun getRealBreakSpeed(player: Player): Double =
      player.getAttribute(Attribute.BLOCK_BREAK_SPEED)?.value ?: 1.0

  private fun sendBlockChangedAck(player: Player, sequence: Int) {
    val sp: ServerPlayer = (player as? CraftPlayer)?.handle ?: return
    if (player.isOnline) sp.connection.send(ClientboundBlockChangedAckPacket(sequence))
  }

  companion object {
    private val DROP_PACKET = Any()
    private val LIVING_FLAGS_ID: Int = resolveLivingFlagsId()

    private fun resolveLivingFlagsId(): Int =
        runCatching {
              val f = LivingEntity::class.java.getDeclaredField("DATA_LIVING_ENTITY_FLAGS")
              f.isAccessible = true
              (f.get(null) as EntityDataAccessor<*>).id()
            }
            .getOrDefault(-1)
  }
}
