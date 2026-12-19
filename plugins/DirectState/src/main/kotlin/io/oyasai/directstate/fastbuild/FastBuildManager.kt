package io.oyasai.directstate.fastbuild

import io.oyasai.directstate.Permissions
import io.oyasai.directstate.integration.BlockEntityAccess
import io.oyasai.directstate.settings.PlayerSettingsStore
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
import net.minecraft.world.entity.player.Inventory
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
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerGameModeChangeEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.util.RayTraceResult
import org.bukkit.util.Vector
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * FastPlace・FastBreakの状態管理、ティック処理、パケット連携、Bukkitイベント処理を一元管理する。
 */
internal class FastBuildManager(
    private val plugin: JavaPlugin,
    private val config: FastBuildConfig,
    private val playerSettings: PlayerSettingsStore,
    isExcludedTool: (ItemStack?) -> Boolean,
    private val rayTraceBlock: (Player, Location, Vector, Double) -> RayTraceResult?,
    private val itemStateApplier: (BlockData, ItemStack, Player) -> BlockData,
    private val canIgnoreSelf: (Player, Block, BlockData) -> Boolean,
    private val isDirectReplacementActive: (Player, ItemStack?) -> Boolean,
    private val canReplaceBlock: (Player, Block) -> Boolean = { _, _ -> true },
    replaceBlock: (Player, Block, BlockFace, Vector, ItemStack, Boolean) -> Boolean = { _, _, _, _, _, _ -> false },
    private val shouldDeferToForcePlacement: (PlayerInteractEvent) -> Boolean = { false },
    private val fakeGameModeSender: ((Player, Boolean) -> Unit)? = null,
    private val fakeBreakSpeedSender: ((Player, Double) -> Unit)? = null,
    private val heldSlotsSyncer: ((Player) -> Unit)? = null,
) : Listener {
    private val states = ConcurrentHashMap<UUID, PlayerFastBuildState>()
    private val reentrancyGuard: MutableSet<UUID> = ConcurrentHashMap.newKeySet()
    private val proxyItemManager = ProxyItemManager(plugin) { isExcludedTool(it) }
    private val fastPlaceEngine = FastPlaceEngine(
        proxyManager = proxyItemManager,
        reentrancyGuard = reentrancyGuard,
        rayTraceBlock = rayTraceBlock,
        itemStateApplier = itemStateApplier,
        canIgnoreSelf = canIgnoreSelf,
        isDirectReplacementActive = isDirectReplacementActive,
        canReplaceBlock = canReplaceBlock,
        replaceBlock = replaceBlock,
        applyItem = BlockEntityAccess::applyItem,
    )
    private val fastBreakEngine = FastBreakEngine(
        reentrancyGuard = reentrancyGuard,
        sendFakeGameMode = ::sendFakeGameMode,
        sendFakeBreakSpeed = ::sendFakeBreakSpeed,
        getRealBreakSpeed = ::getRealBreakSpeed,
        isExcludedTool = isExcludedTool,
        rayTraceBlock = rayTraceBlock,
        restoreBreakSpeed = ::restoreRealBreakSpeed,
        onSessionExited = ::syncHeldSlots,
    )

    @Volatile
    private var currentTick: Long = 1L

    sealed interface InboundResult {
        data object Pass : InboundResult
        data object Drop : InboundResult
        data class Forward(val packet: Any) : InboundResult
    }

    sealed interface OutboundResult {
        data object Drop : OutboundResult
        data class Forward(val packet: Any) : OutboundResult
    }

    fun isGloballyEnabled(isBreak: Boolean): Boolean =
        if (isBreak) config.fastBreakEnabled else config.fastPlaceEnabled

    fun syncPlayer(player: Player) {
        val configured = playerSettings.get(player.uniqueId)
        val wantPlace = config.fastPlaceEnabled &&
            configured.fastPlaceEnabled &&
            Permissions.has(player, Permissions.FAST_PLACE)
        val wantBreak = config.fastBreakEnabled &&
            configured.fastBreakEnabled &&
            Permissions.has(player, Permissions.FAST_BREAK)

        val existing = states[player.uniqueId]
        if (!wantPlace && !wantBreak) {
            if (existing != null) {
                val wasPlace = existing.fastPlaceEnabled
                existing.setFastPlace(false)
                existing.setFastBreak(false, configured.fastBreakRampUpTicks)
                fastBreakEngine.exitMiningSession(
                    player, existing, config, configured.fastBreakRampUpTicks, syncHeld = true,
                )
                if (wasPlace && player.isOnline) {
                    refreshHotbarSlotRaw(player, player.inventory.heldItemSlot)
                }
                states.remove(player.uniqueId)
            }
            return
        }

        val state = states.computeIfAbsent(player.uniqueId) {
            PlayerFastBuildState(configured.fastBreakRampUpTicks, player.inventory.heldItemSlot)
        }
        val prevPlace = state.fastPlaceEnabled
        val prevBreak = state.fastBreakEnabled
        state.setFastPlace(wantPlace)
        state.setFastBreak(wantBreak, configured.fastBreakRampUpTicks)
        state.updateTrackedHeldSlot(player.inventory.heldItemSlot)
        refreshStateSnapshots(player, state)

        if (prevBreak && !wantBreak) {
            fastBreakEngine.exitMiningSession(
                player, state, config, configured.fastBreakRampUpTicks, syncHeld = true,
            )
        }
        if (prevPlace != wantPlace && player.isOnline) {
            if (wantPlace) refreshHotbarSlot(player, player.inventory.heldItemSlot)
            else refreshHotbarSlotRaw(player, player.inventory.heldItemSlot)
        }
    }

    fun cleanupPlayer(player: Player) {
        val state = states.remove(player.uniqueId)
        if (state != null) {
            val rampUp = playerSettings.get(player.uniqueId).fastBreakRampUpTicks
            state.setFastPlace(false)
            fastBreakEngine.exitMiningSession(player, state, config, rampUp, syncHeld = true)
            if (player.isOnline) {
                refreshHotbarSlotRaw(player, player.inventory.heldItemSlot)
            }
        }
        proxyItemManager.clearOwner(player.uniqueId)
    }

    fun clear() {
        plugin.server.onlinePlayers.forEach(::cleanupPlayer)
        states.clear()
        reentrancyGuard.clear()
        proxyItemManager.clearAll()
    }

    fun tick() {
        val tick = currentTick
        for ((uuid, state) in states) {
            val player = Bukkit.getPlayer(uuid)
            if (player == null || !player.isOnline) continue
            if (!state.fastPlaceEnabled && !state.fastBreakEnabled && !state.bulldozerMiningSessionActive) continue

            // 権限剥奪を毎tick反映する
            val wantPlace = config.fastPlaceEnabled &&
                playerSettings.get(uuid).fastPlaceEnabled &&
                Permissions.has(player, Permissions.FAST_PLACE)
            val wantBreak = config.fastBreakEnabled &&
                playerSettings.get(uuid).fastBreakEnabled &&
                Permissions.has(player, Permissions.FAST_BREAK)
            if (wantPlace != state.fastPlaceEnabled || wantBreak != state.fastBreakEnabled) {
                syncPlayer(player)
                if (!states.containsKey(uuid)) continue
            }

            refreshStateSnapshots(player, state)

            if (state.fastPlaceEnabled && !state.inventoryOpen && canUseFastPlace(player)) {
                val slot = player.inventory.heldItemSlot
                if (slot != state.trackedHeldSlot) {
                    // Pick Block等のサーバー側スロット変更に追従し、旧スロットの偽装も剥がす
                    val prev = state.trackedHeldSlot
                    state.updateTrackedHeldSlot(slot)
                    state.resetFastPlace()
                    refreshHotbarSlot(player, prev)
                    refreshHotbarSlot(player, slot)
                } else if (!state.rightClickHolding && !state.clientHeldSlotSpoofed &&
                    state.hotbarPlaceableMaterial.get(slot) != null
                ) {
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
                fastBreakEngine.exitMiningSession(
                    player, state, config, configured.fastBreakRampUpTicks, syncHeld = true,
                )
                state.updateView(worldUid, curEye, curLook)
                continue
            }
            if (state.fastPlaceEnabled) {
                fastPlaceEngine.tickPlayer(
                    player, state, config, tick, curEye, curLook,
                    configured.fastPlaceCooldownTicks, configured.fastPlaceRampUpTicks,
                )
            }
            if (state.fastBreakEnabled || state.bulldozerMiningSessionActive) {
                fastBreakEngine.tickPlayer(
                    player, state, config, tick, curEye, curLook,
                    configured.fastBreakRampUpTicks, configured.fastBreakCooldownTicks,
                )
            }
            state.updateView(worldUid, curEye, curLook)
        }
        currentTick++
    }

    /** Netty IOスレッドから呼ばれる受信パケット処理。非スレッドセーフなBukkit APIやMapには直接触らない。 */
    fun handleInboundPacket(player: Player, msg: Any): InboundResult {
        val state = states[player.uniqueId]
        var forwardMsg = msg

        if (msg is ServerboundSetCreativeModeSlotPacket) {
            val mayHaveProxy = state?.isCreative == true || proxyItemManager.hasTokens(player.uniqueId)
            if (!mayHaveProxy) return InboundResult.Pass

            val bukkit = CraftItemStack.asBukkitCopy(msg.itemStack())
            if (proxyItemManager.isProxyItem(bukkit)) {
                forwardMsg = ServerboundSetCreativeModeSlotPacket(
                    msg.slotNum(),
                    CraftItemStack.asNMSCopy(proxyItemManager.unwrap(bukkit, player.uniqueId)),
                )
            }
            if (state != null && state.fastPlaceEnabled && msg.slotNum().toInt() == 36 + state.trackedHeldSlot) {
                state.clientHeldSlotSpoofed = false
                state.cancelFastPlaceHoldAsync()
                val slot = state.trackedHeldSlot
                Bukkit.getScheduler().runTask(plugin, Runnable {
                    if (!player.isOnline) return@Runnable
                    state.resetFastPlace()
                    if (state.fastPlaceEnabled && !state.inventoryOpen) refreshHotbarSlot(player, slot)
                })
            }
            return if (forwardMsg === msg) InboundResult.Pass else InboundResult.Forward(forwardMsg)
        }

        if (state == null) return InboundResult.Pass

        if (msg is ServerboundSetCarriedItemPacket) {
            val s = msg.slot
            if (s in 0..8) state.updateTrackedHeldSlot(s)
            return InboundResult.Pass
        }

        if (state.fastPlaceEnabled && state.allowedFastPlace && !state.inventoryOpen &&
            msg is ServerboundUseItemPacket && msg.hand == InteractionHand.MAIN_HAND
        ) {
            val heldSlot = state.trackedHeldSlot
            val mat = if (heldSlot in 0..8) state.hotbarPlaceableMaterial.get(heldSlot) else null
            if (mat != null) {
                if (!state.clientHeldSlotSpoofed) {
                    Bukkit.getScheduler().runTask(plugin, Runnable {
                        if (player.isOnline && state.fastPlaceEnabled && !state.inventoryOpen) {
                            refreshHotbarSlot(player, heldSlot)
                        }
                    })
                    return InboundResult.Pass
                }
                if (state.lastInteractableClickTick >= 0L && currentTick - state.lastInteractableClickTick <= 1L) {
                    return InboundResult.Pass
                }
                val seq = msg.sequence
                state.holdingMaterial = mat
                state.rightClickHolding = true
                val gen = state.rightHoldGeneration
                Bukkit.getScheduler().runTask(plugin, Runnable {
                    if (!player.isOnline) return@Runnable
                    sendBlockChangedAck(player, seq)
                    if (!hasFastPlaceAccess(player)) {
                        syncPlayer(player)
                        return@Runnable
                    }
                    exitMiningSessionOnRightClick(player, state)
                    if (state.rightHoldGeneration == gen) {
                        val configured = playerSettings.get(player.uniqueId)
                        fastPlaceEngine.onUseItemConfirmed(
                            player, state, config, currentTick, mat,
                            configured.fastPlaceRampUpTicks, configured.fastPlaceCooldownTicks,
                            placeImmediately = true,
                        )
                    }
                })
                return InboundResult.Drop
            }
        }

        if (msg is ServerboundPlayerActionPacket) {
            when (msg.action) {
                ServerboundPlayerActionPacket.Action.RELEASE_USE_ITEM -> {
                    // 実際にFastPlaceが保持しているときだけDropする（弓・盾・食料・ホールド棒などを壊さない）
                    if (state.rightClickHolding) {
                        state.cancelFastPlaceHoldAsync()
                        state.rightReleaseAtMs = System.currentTimeMillis()
                        val slot = state.trackedHeldSlot
                        Bukkit.getScheduler().runTask(plugin, Runnable {
                            if (!player.isOnline) return@Runnable
                            fastPlaceEngine.onRightClickRelease(state)
                            if (state.fastPlaceEnabled && !state.inventoryOpen) {
                                refreshHotbarSlot(player, slot)
                            }
                        })
                        return InboundResult.Drop
                    }
                }
                ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK -> {
                    if (state.bulldozerMiningSessionActive || state.leftClickHolding) {
                        state.leftClickHolding = false
                        state.leftHoldGeneration++
                        state.leftReleaseAtMs = System.currentTimeMillis()
                        Bukkit.getScheduler().runTask(plugin, Runnable {
                            if (player.isOnline) fastBreakEngine.onBlockDamageAbort(state, currentTick)
                        })
                        return InboundResult.Drop
                    }
                }
                ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK -> {
                    if (state.fastBreakEnabled && state.bulldozerMiningSessionActive) {
                        val pos = msg.pos
                        val seq = msg.sequence
                        val gen = state.leftHoldGeneration
                        Bukkit.getScheduler().runTask(plugin, Runnable {
                            if (!player.isOnline) return@Runnable
                            sendBlockChangedAck(player, seq)
                            if (!hasFastBreakAccess(player)) {
                                syncPlayer(player)
                                return@Runnable
                            }
                            val configured = playerSettings.get(player.uniqueId)
                            // 同tickで右クリック解除が走っても、先に確定した単発の破壊自体は握りつぶさない
                            val holdAllowed = state.leftHoldGeneration == gen
                            fastBreakEngine.onFakeSurvivalStartDestroy(
                                player, state, config, currentTick, pos.x, pos.y, pos.z,
                                configured.fastBreakRampUpTicks, configured.fastBreakCooldownTicks,
                                holdAllowed = holdAllowed,
                            )
                        })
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
        val res = processOutboundPacket(player.uniqueId, msg, player.entityId, state, currentTick)
        return if (res === DROP_PACKET) OutboundResult.Drop else OutboundResult.Forward(res)
    }

    private fun processOutboundPacket(
        owner: UUID,
        msg: Any,
        entityId: Int,
        state: PlayerFastBuildState,
        tick: Long,
    ): Any {
        if (msg is ClientboundBundlePacket) {
            val rewritten = ArrayList<Packet<in ClientGamePacketListener>>()
            var changed = false
            for (sub in msg.subPackets()) {
                val res = processOutboundPacket(owner, sub, entityId, state, tick)
                if (res === DROP_PACKET) {
                    changed = true
                } else {
                    if (res !== sub) changed = true
                    @Suppress("UNCHECKED_CAST")
                    rewritten.add(res as Packet<in ClientGamePacketListener>)
                }
            }
            if (changed) {
                return if (rewritten.isEmpty()) DROP_PACKET else ClientboundBundlePacket(rewritten)
            }
            return msg
        }

        if (state.bulldozerMiningSessionActive) {
            if (msg is ClientboundGameEventPacket &&
                msg.event == ClientboundGameEventPacket.CHANGE_GAME_MODE &&
                msg.param != 0.0f
            ) {
                return ClientboundGameEventPacket(ClientboundGameEventPacket.CHANGE_GAME_MODE, 0.0f)
            }
            if (msg is ClientboundPlayerAbilitiesPacket && msg.canInstabuild()) {
                val spoof = Abilities().apply {
                    invulnerable = msg.isInvulnerable
                    flying = msg.isFlying
                    mayfly = msg.canFly()
                    mayBuild = true
                    instabuild = false
                    flyingSpeed = msg.flyingSpeed
                    walkingSpeed = msg.walkingSpeed
                }
                return ClientboundPlayerAbilitiesPacket(spoof)
            }
            if (msg is ClientboundUpdateAttributesPacket && msg.entityId == entityId) {
                val hasNonZeroBreakSpeed = msg.values.any {
                    it.attribute() == Attributes.BLOCK_BREAK_SPEED &&
                        (it.base() != 0.0 || it.modifiers().isNotEmpty())
                }
                if (hasNonZeroBreakSpeed) {
                    val rebuilt = msg.values.map { snapshot ->
                        AttributeInstance(snapshot.attribute()) {}.apply {
                            if (snapshot.attribute() == Attributes.BLOCK_BREAK_SPEED) {
                                baseValue = 0.0
                            } else {
                                baseValue = snapshot.base()
                                snapshot.modifiers().forEach(::addTransientModifier)
                            }
                        }
                    }
                    return ClientboundUpdateAttributesPacket(msg.entityId, rebuilt)
                }
            }
        }

        if (state.fastPlaceEnabled && state.allowedFastPlace && !state.inventoryOpen) {
            return processOutboundFastPlace(owner, msg, entityId, state, tick)
        }
        return msg
    }

    private fun processOutboundFastPlace(
        owner: UUID,
        msg: Any,
        entityId: Int,
        state: PlayerFastBuildState,
        tick: Long,
    ): Any {
        val holdOrGrace = state.rightClickHolding || state.isInRightPressGraceWindow(tick)
        val heldSlot = state.trackedHeldSlot
        val holdMat = state.holdingMaterial

        if (holdOrGrace && LIVING_FLAGS_ID >= 0 && msg is ClientboundSetEntityDataPacket && msg.id == entityId) {
            val items = msg.packedItems()
            var mod: MutableList<SynchedEntityData.DataValue<*>>? = null
            for (i in items.indices) {
                val dv = items[i]
                if (dv.id == LIVING_FLAGS_ID && dv.value() is Byte) {
                    val b = dv.value() as Byte
                    if ((b.toInt() and 0x01) == 0) {
                        @Suppress("UNCHECKED_CAST")
                        val ser = dv.serializer() as EntityDataSerializer<Byte>
                        if (mod == null) mod = ArrayList(items)
                        mod[i] = SynchedEntityData.DataValue(LIVING_FLAGS_ID, ser, ((b.toInt() and 0x02.inv()) or 0x01).toByte())
                    }
                }
            }
            return if (mod != null) ClientboundSetEntityDataPacket(entityId, mod) else msg
        }

        if (msg is ClientboundSetPlayerInventoryPacket && msg.slot() == heldSlot) {
            if (state.bypassNextSpoof.compareAndSet(true, false)) {
                state.clientHeldSlotSpoofed = false
                return msg
            }
            val allowDrop = !state.bypassNextHeldDrop.compareAndSet(true, false)
            return spoofHeldSlotPacket(owner, msg, msg.contents(), state, holdOrGrace && allowDrop, holdMat) { wrapped ->
                ClientboundSetPlayerInventoryPacket(heldSlot, wrapped)
            }
        }

        if (msg is ClientboundContainerSetSlotPacket && msg.containerId == 0 && msg.slot == 36 + heldSlot) {
            if (state.bypassNextSpoof.compareAndSet(true, false)) {
                state.clientHeldSlotSpoofed = false
                return msg
            }
            val allowDrop = !state.bypassNextHeldDrop.compareAndSet(true, false)
            return spoofHeldSlotPacket(owner, msg, msg.item, state, holdOrGrace && allowDrop, holdMat) { wrapped ->
                ClientboundContainerSetSlotPacket(0, msg.stateId, msg.slot, wrapped)
            }
        }

        if (msg is ClientboundContainerSetContentPacket && msg.containerId() == 0) {
            val items = msg.items()
            val idx = 36 + heldSlot
            if (idx < items.size) {
                // パケット全体を捨てるとstateIdや他スロット同期まで失うため、対象スロットだけ差し替える
                val res = spoofHeldSlotPacket(owner, msg, items[idx], state, false, null) { wrapped ->
                    val copy = ArrayList(items)
                    copy[idx] = wrapped
                    ClientboundContainerSetContentPacket(0, msg.stateId(), copy, msg.carriedItem())
                }
                return res
            }
            return msg
        }

        return msg
    }

    private inline fun spoofHeldSlotPacket(
        owner: UUID,
        originalPacket: Any,
        nmsItem: net.minecraft.world.item.ItemStack,
        state: PlayerFastBuildState,
        holdOrGrace: Boolean,
        holdMat: org.bukkit.Material?,
        rebuild: (net.minecraft.world.item.ItemStack) -> Any,
    ): Any {
        val bukkit = CraftItemStack.asBukkitCopy(nmsItem)
        if (holdOrGrace && holdMat != null && proxyItemManager.getTargetBlockMaterial(bukkit) == holdMat) return DROP_PACKET
        if (proxyItemManager.isPlaceableBlock(bukkit)) {
            state.clientHeldSlotSpoofed = true
            return rebuild(CraftItemStack.asNMSCopy(proxyItemManager.wrap(bukkit, owner)))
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
        if (event.action != Action.RIGHT_CLICK_BLOCK && event.action != Action.RIGHT_CLICK_AIR) return
        val player = event.player
        val state = states[player.uniqueId] ?: return
        exitMiningSessionOnRightClick(player, state)

        if (event.action != Action.RIGHT_CLICK_BLOCK || event.hand != EquipmentSlot.HAND) return
        if (event.isCancelled ||
            event.useInteractedBlock() == Event.Result.DENY ||
            event.useItemInHand() == Event.Result.DENY
        ) return

        val held = player.inventory.itemInMainHand
        val clicked = event.clickedBlock
        val simultaneousSwap = clicked != null &&
            clicked.type.isAir &&
            state.lastBrokenPos == BlockPos.of(clicked) &&
            currentTick - state.lastBrokenTick <= 2L

        if (!state.fastPlaceEnabled) {
            // FastBreak単体ONでも、偽サバイバル中の単発左右同時押しを壊した位置へ置き換えできるようにする
            if (simultaneousSwap && player.gameMode == GameMode.CREATIVE && proxyItemManager.isPlaceableBlock(held)) {
                val eyeLoc = player.eyeLocation
                val look = eyeLoc.direction.normalize()
                val hit = rayTraceBlock(player, eyeLoc, look, FastPlaceEngine.getBlockReach(player))
                val hitBlock = hit?.hitBlock
                val hitFace = hit?.hitBlockFace
                if (hitBlock != null && hitFace != null) {
                    event.isCancelled = true
                    val placed = BlockPlacementHelper.tryPlaceBlock(
                        player = player,
                        hand = EquipmentSlot.HAND,
                        material = held.type,
                        consumeItem = false,
                        against = hitBlock,
                        hitFace = hitFace,
                        hitPos = hit.hitPosition,
                        playSound = config.fastPlacePlaySound,
                        guard = reentrancyGuard,
                        itemStateApplier = itemStateApplier,
                        canIgnoreSelf = canIgnoreSelf,
                        applyItem = BlockEntityAccess::applyItem,
                    )
                    if (placed != null) player.swingMainHand()
                }
            }
            return
        }
        if (!hasFastPlaceAccess(player)) {
            syncPlayer(player)
            return
        }

        if (!proxyItemManager.isPlaceableBlock(held)) return
        if (shouldDeferToForcePlacement(event)) return

        if (!simultaneousSwap &&
            !isDirectReplacementActive(player, held) &&
            clicked != null && !player.isSneaking && clicked.type.isInteractable
        ) {
            state.lastInteractableClickTick = currentTick
            return
        }

        event.isCancelled = true
        val configured = playerSettings.get(player.uniqueId)
        fastPlaceEngine.onRightClickBlockPress(
            player, state, config, currentTick, EquipmentSlot.HAND, held.type,
            configured.fastPlaceCooldownTicks, configured.fastPlaceRampUpTicks,
            forcePlaceMode = simultaneousSwap,
        )
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onPlayerInteractEntity(event: PlayerInteractEntityEvent) {
        val player = event.player
        val state = states[player.uniqueId] ?: return
        exitMiningSessionOnRightClick(player, state)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onEntityDamageByEntity(event: EntityDamageByEntityEvent) {
        val player = event.damager as? Player ?: return
        val state = states[player.uniqueId] ?: return
        exitMiningSessionWithSync(player, state)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onBlockBreak(event: BlockBreakEvent) {
        val player = event.player
        if (player.uniqueId in reentrancyGuard) return
        val state = states[player.uniqueId] ?: return
        if (!state.fastBreakEnabled) return
        if (!hasFastBreakAccess(player)) {
            syncPlayer(player)
            return
        }
        fastBreakEngine.onCreativeBlockBreak(player, state, config, currentTick, event.block)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onItemHeld(event: PlayerItemHeldEvent) {
        val player = event.player
        val state = states[player.uniqueId] ?: return
        state.updateTrackedHeldSlot(event.newSlot)
        state.resetFastPlace()
        exitMiningSessionWithSync(player, state)
        refreshStateSnapshots(player, state)
        if (state.fastPlaceEnabled && !state.inventoryOpen) {
            refreshHotbarSlot(player, event.previousSlot)
            refreshHotbarSlot(player, event.newSlot)
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onSwapHands(event: PlayerSwapHandItemsEvent) {
        val player = event.player
        val state = states[player.uniqueId] ?: return
        state.resetFastPlace()
        exitMiningSessionWithSync(player, state)
        scheduleRefreshIfFastPlace(player, state)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onDropItem(event: PlayerDropItemEvent) {
        val player = event.player
        val state = states[player.uniqueId] ?: return
        state.resetFastPlace()
        exitMiningSessionWithSync(player, state)
        scheduleRefreshIfFastPlace(player, state)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onInventoryOpen(event: InventoryOpenEvent) {
        val player = event.player as? Player ?: return
        val state = states[player.uniqueId] ?: return
        state.inventoryOpen = true
        resetSession(player, clearView = false)
        if (player.isOnline) {
            refreshHotbarSlotRaw(player, player.inventory.heldItemSlot)
        }
    }

    @EventHandler
    fun onInventoryClose(event: InventoryCloseEvent) {
        val player = event.player as? Player ?: return
        val state = states[player.uniqueId] ?: return
        state.inventoryOpen = false
        state.bypassNextSpoof.set(false)
        scheduleRefreshIfFastPlace(player, state)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onGameModeChange(event: PlayerGameModeChangeEvent) {
        val player = event.player
        val isCreativeNext = event.newGameMode == GameMode.CREATIVE
        val state = resetSession(
            player,
            clearView = false,
            restoreFakeGameMode = isCreativeNext,
        ) ?: return
        state.isCreative = isCreativeNext
        state.allowedFastPlace = if (config.fastPlaceCreativeOnly) isCreativeNext
            else event.newGameMode == GameMode.SURVIVAL || isCreativeNext
        state.clientHeldSlotSpoofed = false
        scheduleRefreshIfFastPlace(player, state)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onTeleport(event: PlayerTeleportEvent) {
        resetSession(event.player, clearView = true)
    }

    @EventHandler
    fun onWorldChange(event: PlayerChangedWorldEvent) {
        resetSession(event.player, clearView = true)
    }

    @EventHandler
    fun onDeath(event: PlayerDeathEvent) {
        resetSession(event.entity, clearView = true)
    }

    @EventHandler
    fun onRespawn(event: PlayerRespawnEvent) {
        val player = event.player
        val state = resetSession(player, clearView = true) ?: return
        scheduleRefreshIfFastPlace(player, state)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        cleanupPlayer(event.player)
    }

    private fun canUseFastPlace(player: Player): Boolean =
        if (config.fastPlaceCreativeOnly) player.gameMode == GameMode.CREATIVE
        else player.gameMode == GameMode.SURVIVAL || player.gameMode == GameMode.CREATIVE

    private fun hasFastPlaceAccess(player: Player): Boolean =
        config.fastPlaceEnabled &&
            playerSettings.get(player.uniqueId).fastPlaceEnabled &&
            Permissions.has(player, Permissions.FAST_PLACE) &&
            canUseFastPlace(player)

    private fun hasFastBreakAccess(player: Player): Boolean =
        config.fastBreakEnabled &&
            playerSettings.get(player.uniqueId).fastBreakEnabled &&
            Permissions.has(player, Permissions.FAST_BREAK) &&
            (!config.fastBreakCreativeOnly || player.gameMode == GameMode.CREATIVE)

    private fun refreshStateSnapshots(player: Player, state: PlayerFastBuildState) {
        state.isCreative = player.gameMode == GameMode.CREATIVE
        state.allowedFastPlace = canUseFastPlace(player)
        for (slot in 0..8) {
            val item = player.inventory.getItem(slot)
            val mat = if (item != null && proxyItemManager.isPlaceableBlock(item)) item.type else null
            state.hotbarPlaceableMaterial.set(slot, mat)
        }
    }

    private fun resetSession(
        player: Player,
        clearView: Boolean,
        restoreFakeGameMode: Boolean = true,
    ): PlayerFastBuildState? {
        val state = states[player.uniqueId] ?: return null
        val rampUp = playerSettings.get(player.uniqueId).fastBreakRampUpTicks
        state.resetFastPlace()
        fastBreakEngine.exitMiningSession(
            player, state, config, rampUp,
            restoreFakeGameMode = restoreFakeGameMode,
            syncHeld = restoreFakeGameMode,
        )
        if (clearView) state.clearView()
        return state
    }

    private fun scheduleRefreshIfFastPlace(player: Player, state: PlayerFastBuildState) {
        if (!state.fastPlaceEnabled) return
        Bukkit.getScheduler().runTask(plugin, Runnable {
            if (!player.isOnline || !state.fastPlaceEnabled || state.inventoryOpen) return@Runnable
            refreshStateSnapshots(player, state)
            refreshHotbarSlot(player, player.inventory.heldItemSlot)
        })
    }

    private fun exitMiningSessionOnRightClick(player: Player, state: PlayerFastBuildState) {
        exitMiningSessionWithSync(player, state)
    }

    private fun exitMiningSessionWithSync(player: Player, state: PlayerFastBuildState) {
        if (!state.bulldozerMiningSessionActive) return
        val rampUp = playerSettings.get(player.uniqueId).fastBreakRampUpTicks
        fastBreakEngine.exitMiningSession(player, state, config, rampUp, syncHeld = true)
    }

    private fun syncHeldSlots(player: Player) {
        heldSlotsSyncer?.let {
            it(player)
            return
        }
        if (!player.isOnline || !player.javaClass.name.contains("CraftPlayer")) return
        val state = states[player.uniqueId]
        val heldSlot = player.inventory.heldItemSlot
        if (heldSlot in 0..8) state?.bypassNextHeldDrop?.set(true)
        CraftPacketBridge.syncHeldSlots(player, heldSlot)
    }

    private fun refreshHotbarSlot(player: Player, slot: Int) {
        if (!player.isOnline || slot !in 0..8 || !player.javaClass.name.contains("CraftPlayer")) return
        CraftPacketBridge.refreshHotbarSlot(player, slot)
    }

    private fun refreshHotbarSlotRaw(player: Player, slot: Int) {
        if (!player.isOnline || slot !in 0..8 || !player.javaClass.name.contains("CraftPlayer")) return
        val state = states[player.uniqueId]
        if (state != null && !state.inventoryOpen) state.bypassNextSpoof.set(true)
        CraftPacketBridge.refreshHotbarSlot(player, slot)
    }

    private fun sendFakeGameMode(player: Player, fakeSurvival: Boolean) {
        fakeGameModeSender?.let {
            it(player, fakeSurvival)
            return
        }
        if (!player.isOnline || !player.javaClass.name.contains("CraftPlayer")) return
        CraftPacketBridge.sendFakeGameMode(player, fakeSurvival)
    }

    private fun sendFakeBreakSpeed(player: Player, speed: Double) {
        fakeBreakSpeedSender?.let {
            it(player, speed)
            return
        }
        if (!player.isOnline || !player.javaClass.name.contains("CraftPlayer")) return
        CraftPacketBridge.sendFakeBreakSpeed(player, speed)
    }

    private fun restoreRealBreakSpeed(player: Player) {
        fakeBreakSpeedSender?.let {
            it(player, getRealBreakSpeed(player))
            return
        }
        if (!player.isOnline || !player.javaClass.name.contains("CraftPlayer")) return
        CraftPacketBridge.restoreRealBreakSpeed(player)
    }

    private fun getRealBreakSpeed(player: Player): Double =
        player.getAttribute(Attribute.BLOCK_BREAK_SPEED)?.value ?: 1.0

    private fun sendBlockChangedAck(player: Player, sequence: Int) {
        if (!player.isOnline || !player.javaClass.name.contains("CraftPlayer")) return
        CraftPacketBridge.sendBlockChangedAck(player, sequence)
    }

    private object CraftPacketBridge {
        fun syncHeldSlots(player: Player, heldSlot: Int) {
            val sp = (player as CraftPlayer).handle
            if (heldSlot in 0..8) {
                sp.connection.send(
                    ClientboundSetPlayerInventoryPacket(heldSlot, CraftItemStack.asNMSCopy(player.inventory.getItem(heldSlot))),
                )
            }
            sp.connection.send(
                ClientboundSetPlayerInventoryPacket(Inventory.SLOT_OFFHAND, CraftItemStack.asNMSCopy(player.inventory.itemInOffHand)),
            )
        }

        fun refreshHotbarSlot(player: Player, slot: Int) {
            val sp = (player as CraftPlayer).handle
            sp.connection.send(
                ClientboundSetPlayerInventoryPacket(slot, CraftItemStack.asNMSCopy(player.inventory.getItem(slot))),
            )
        }

        fun sendFakeGameMode(player: Player, fakeSurvival: Boolean) {
            val sp = (player as CraftPlayer).handle
            val real = sp.abilities
            val spoof = Abilities().apply {
                invulnerable = real.invulnerable
                flying = real.flying
                mayfly = real.mayfly
                mayBuild = real.mayBuild
                instabuild = !fakeSurvival && real.instabuild
                flyingSpeed = real.flyingSpeed
                walkingSpeed = real.walkingSpeed
            }
            sp.connection.send(ClientboundGameEventPacket(ClientboundGameEventPacket.CHANGE_GAME_MODE, if (fakeSurvival) 0.0f else 1.0f))
            sp.connection.send(ClientboundPlayerAbilitiesPacket(spoof))
        }

        fun sendFakeBreakSpeed(player: Player, speed: Double) {
            val sp = (player as CraftPlayer).handle
            val attr = AttributeInstance(Attributes.BLOCK_BREAK_SPEED) {}
            attr.baseValue = speed
            sp.connection.send(ClientboundUpdateAttributesPacket(player.entityId, listOf(attr)))
        }

        fun restoreRealBreakSpeed(player: Player) {
            val sp = (player as CraftPlayer).handle
            val real = sp.getAttribute(Attributes.BLOCK_BREAK_SPEED)
            if (real != null) {
                sp.connection.send(ClientboundUpdateAttributesPacket(player.entityId, listOf(real)))
            } else {
                sendFakeBreakSpeed(player, 1.0)
            }
        }

        fun sendBlockChangedAck(player: Player, sequence: Int) {
            val sp: ServerPlayer = (player as CraftPlayer).handle
            sp.connection.send(ClientboundBlockChangedAckPacket(sequence))
        }
    }

    companion object {
        private val DROP_PACKET = Any()
        private val LIVING_FLAGS_ID: Int = resolveLivingFlagsId()

        private fun resolveLivingFlagsId(): Int = runCatching {
            val f = LivingEntity::class.java.getDeclaredField("DATA_LIVING_ENTITY_FLAGS")
            f.isAccessible = true
            (f.get(null) as EntityDataAccessor<*>).id()
        }.getOrDefault(-1)
    }
}
