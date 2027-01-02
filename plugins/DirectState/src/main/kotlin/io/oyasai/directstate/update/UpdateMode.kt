package io.oyasai.directstate.update

import com.destroystokyo.paper.event.block.BlockDestroyEvent
import io.oyasai.directstate.Permissions
import io.oyasai.directstate.integration.BlockEntityAccess
import io.oyasai.directstate.integration.ConnectorUpdateAccess
import io.oyasai.directstate.phase.PhaseManager
import io.papermc.paper.event.player.PlayerOpenSignEvent
import java.util.UUID
import net.minecraft.world.ticks.SavedTick
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Tag
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.DaylightDetector
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Openable
import org.bukkit.block.data.type.Bed
import org.bukkit.block.data.type.Door
import org.bukkit.block.data.type.Switch
import org.bukkit.entity.FallingBlock
import org.bukkit.entity.Player
import org.bukkit.event.*
import org.bukkit.event.block.*
import org.bukkit.event.entity.EntityChangeBlockEvent
import org.bukkit.event.hanging.HangingBreakEvent
import org.bukkit.event.player.*
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.java.JavaPlugin

// AI生成
/** 編集直後の周辺更新を短時間だけ止め、Update Mode中の操作を安全な直接編集へ変える。 */
internal class UpdateMode(
    private val plugin: JavaPlugin,
    private val isTool: (ItemStack?) -> Boolean,
    private val regionRule: PlayerUpdateRule,
    private val personalSetting: (Player) -> Boolean,
    private val writePersonalSetting: (Player, Boolean) -> Unit,
    private val write: (Player, Block, BlockData) -> Unit,
    private val naturalLocks: NaturalUpdateLock = NaturalUpdateLock(plugin),
    private val forcePlacementSetting: (Player) -> Boolean = { true },
    private val keepStateSetting: (Player) -> Boolean = { true },
    private val adjustmentDivisor: (Player) -> Int = { 8 },
    private val embedCushionInNonFullBlock: (Player) -> Boolean = { false },
    private val placeThroughSelfSetting: (Player) -> Boolean = { false },
    private val connectAdjacentOnPlaceSetting: (Player) -> Boolean = { false },
    private val resolveCopiedData: (ItemStack, Player) -> BlockData? = { _, _ -> null },
    private val resolveCopiedBodyPresent: (ItemStack) -> Boolean? = { null },
    private val hasBody: (Block) -> Boolean = BlockEntityAccess::hasBody,
    private val setBody: (Block, BlockData, Boolean) -> Unit = BlockEntityAccess::setBody,
    private val isConnector: (BlockData) -> Boolean = ConnectorUpdateAccess::isConnector,
    private val updateAdjacentConnector: (Block, BlockData, BlockFace, Block) -> BlockData? =
        ConnectorUpdateAccess::updateNeighbor,
    private val writeBatch: (Player, List<Pair<Block, BlockData>>) -> Unit = { player, parts ->
      parts.forEach { (block, data) -> write(player, block, data) }
    },
) : Listener {
  /** UpdateGuardのキーに使う、ワールドとブロック座標。 */
  private data class Position(val world: UUID, val x: Int, val y: Int, val z: Int)

  /** 周辺更新で変わった場合に復元するブロックと状態。 */
  private data class Saved(val block: Block, val data: BlockData, val bodyPresent: Boolean? = null)

  /** ボタンを戻すプレイヤー・元状態・押下後状態・実行tick。　押されたちょっと後にボタンを戻す。 */
  private data class ButtonReset(
      val player: Player,
      val saved: Saved,
      val expected: String,
      val at: Long,
  )

  private val daylightLock = NamespacedKey(plugin, "daylight-locked")
  private val guard = UpdateGuard<Position, Saved>()
  private val buttons = mutableMapOf<Position, ButtonReset>()
  private var tick = 0L
  private val hangings = HangingSupport(::enabled, ::keepingEnabled, isTool)
  private val cushions =
      CushionSupport(plugin, ::keepingEnabled, adjustmentDivisor = adjustmentDivisor)
  private val forcePlacement =
      ForcePlacement(
          plugin,
          placeCushion = cushions::place,
          enabled = ::forcePlacementEnabled,
          protectPlacement = ::protectPlacement,
          embedCushionInNonFullBlock = embedCushionInNonFullBlock,
          placeThroughSelf = ::placeThroughSelfEnabled,
          resolveCopiedData = resolveCopiedData,
          resolveCopiedBodyPresent = resolveCopiedBodyPresent,
          setBody = setBody,
          onHiddenBodyPlaced = { _, block, data ->
            guard.retain(position(block), Saved(block, data.clone(), bodyPresent = false), tick)
          },
      )

  init {
    plugin.server.scheduler.runTaskTimer(plugin, Runnable { tick() }, 1L, 1L)
  }

  /** 同じ優先度の通常編集リスナーより後に走るよう、全リスナーをまとめて登録する。 */
  fun registerListeners() {
    val manager = plugin.server.pluginManager
    manager.registerEvents(this, plugin)
    manager.registerEvents(forcePlacement, plugin)
    manager.registerEvents(cushions, plugin)
    manager.registerEvents(hangings, plugin)
  }

  /** 個人のUpdate Modeを現在値の反対へ切り替える。 */
  fun toggle(player: Player) {
    setPersonal(player, !personalEnabled(player))
  }

  /** 個人設定を保存し、個人設定とリージョン設定の両方を表示する。 */
  fun setPersonal(player: Player, value: Boolean) {
    writePersonalSetting(player, value)
    player.sendMessage("DS 更新抑制: ${if (value) "ON" else "OFF"}")
  }

  /** 権限があり、保存済みの個人設定が有効か調べる。 */
  fun personalEnabled(player: Player) =
      Permissions.has(player, Permissions.UPDATE) && personalSetting(player)

  /** 個人設定またはWorldGuard領域設定のどちらかが有効か調べる。 */
  private fun enabled(player: Player) = personalEnabled(player) || regionRule.suppress(player)

  private fun forcePlacementEnabled(player: Player) =
      enabled(player) && (regionRule.forcePlacement(player) ?: forcePlacementSetting(player))

  private fun keepingEnabled(player: Player) =
      enabled(player) && (regionRule.keepState(player) ?: keepStateSetting(player))

  private fun placeThroughSelfEnabled(player: Player) =
      forcePlacementEnabled(player) && placeThroughSelfSetting(player)

  private fun connectAdjacentOnPlaceEnabled(player: Player) =
      enabled(player) && connectAdjacentOnPlaceSetting(player)

  fun isPlaceThroughSelfEnabled(player: Player): Boolean = placeThroughSelfEnabled(player)

  fun isUpdateSuppressed(player: Player): Boolean = enabled(player)

  fun isForcePlacementEnabled(player: Player): Boolean = forcePlacementEnabled(player)

  fun protectExternalPlacement(player: Player, parts: Map<Block, BlockData>) =
      protectPlacement(player, parts)

  fun retainHiddenBodyAfterPlace(player: Player, block: Block, data: BlockData) {
    if (!enabled(player)) return
    guard.retain(position(block), Saved(block, data.clone(), bodyPresent = false), tick)
  }

  fun shouldDeferFastPlace(event: PlayerInteractEvent): Boolean =
      forcePlacementEnabled(event.player) && forcePlacement.wouldHandle(event)

  @EventHandler(priority = EventPriority.HIGH)
  fun canBuildThroughSelf(event: BlockCanBuildEvent) {
    if (event.isBuildable) return
    val player = event.player ?: return
    if (!placeThroughSelfEnabled(player)) return
    if (PhaseManager.canPlaceIgnoringSelf(player, event.block, event.blockData)) {
      event.isBuildable = true
    }
  }

  /** Bukkit BlockをUpdateGuard用の不変な座標へ変換する。 */
  private fun position(block: Block) = Position(block.world.uid, block.x, block.y, block.z)

  /** ブロックのチャンクが現在読み込まれているか調べる。 */
  private fun loaded(block: Block) = block.world.isChunkLoaded(block.x shr 4, block.z shr 4)

  fun afterEntityEdit(player: Player, entity: org.bukkit.entity.Entity) =
      hangings.touch(player, entity)

  /** 永続固定する */
  fun afterEdit(player: Player, blocks: List<Block>) {
    naturalLocks.forget(blocks)
    if (!keepingEnabled(player)) return
    blocks.forEach { setDaylightLocked(it, true) }
    val targets = (blocks + adjacentCreakingHearts(blocks)).distinct()
    naturalLocks.freeze(targets)
  }

  private fun adjacentCreakingHearts(blocks: List<Block>): List<Block> {
    val faces =
        arrayOf(
            BlockFace.NORTH,
            BlockFace.EAST,
            BlockFace.SOUTH,
            BlockFace.WEST,
            BlockFace.UP,
            BlockFace.DOWN,
        )
    return blocks.flatMap { root ->
      faces.mapNotNull { face ->
        if (root.y + face.modY !in root.world.minHeight until root.world.maxHeight)
            return@mapNotNull null
        if (!root.world.isChunkLoaded((root.x + face.modX) shr 4, (root.z + face.modZ) shr 4))
            return@mapNotNull null
        root.getRelative(face).takeIf { it.type == Material.CREAKING_HEART }
      }
    }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun unload(event: org.bukkit.event.world.ChunkUnloadEvent) {
    naturalLocks.flush()
  }

  private fun setDaylightLocked(block: Block, locked: Boolean) {
    if (block.type != Material.DAYLIGHT_DETECTOR) return
    val state = block.state as? DaylightDetector ?: return
    val pdc = state.persistentDataContainer
    if (pdc.has(daylightLock) == locked) return
    if (locked) pdc.set(daylightLock, PersistentDataType.BYTE, 1.toByte())
    else pdc.remove(daylightLock)
    check(state.update(false, false)) { "Could not save daylight lock at ${block.location}" }
  }

  private fun daylightLocked(block: Block) =
      block.type == Material.DAYLIGHT_DETECTOR &&
          (block.state as? DaylightDetector)?.persistentDataContainer?.has(daylightLock) == true

  data class EditState(
      val daylightLocked: Boolean,
      val ticks: List<SavedTick<net.minecraft.world.level.block.Block>>?,
      val hangings: Map<UUID, Boolean> = emptyMap(),
  )

  fun captureState(block: Block) =
      EditState(
          daylightLocked(block),
          if (block.type == Material.SNIFFER_EGG || block.type == Material.CREAKING_HEART)
              BlockEntityAccess.scheduledTicks(block)
          else null,
          HangingSupport.affected(block).associate { it.uniqueId to HangingSupport.isLocked(it) },
      )

  /** 履歴復元において実行者の現在設定は参照しない */
  fun restoreState(block: Block, state: EditState) {
    buttons.remove(position(block))
    setDaylightLocked(block, state.daylightLocked)
    state.ticks?.let { BlockEntityAccess.restoreScheduledTicks(block, it) }
    state.hangings.forEach { (id, locked) ->
      plugin.server.getEntity(id)?.let { HangingSupport.setLocked(it, locked) }
    }
  }

  /** ベッドの相を返す。 */
  private fun bedCounterpart(block: Block): Block? {
    val data = block.blockData as? Bed ?: return null
    val other =
        block.getRelative(if (data.part == Bed.Part.FOOT) data.facing else data.facing.oppositeFace)
    return other.takeIf {
      (it.blockData as? Bed)?.let { otherData -> otherData.part != data.part } == true
    }
  }

  /** 強制配置する全パーツをガードへ登録し、配置後の状態を復元候補として残す。 */
  private fun protectPlacement(player: Player, parts: Map<Block, BlockData>) {
    beforeEdit(player, parts.keys.toList())
    parts.forEach { (block, data) ->
      guard.retain(position(block), Saved(block, data.clone()), tick)
    }
  }

  private val bodyManagedMaterials =
      setOf(
          Material.BELL,
          Material.ENCHANTING_TABLE,
          Material.BREWING_STAND,
          Material.CREAKING_HEART,
      )

  /** 編集元の周囲2ブロックを保存し、短時間の更新抑制対象として登録する。 */
  fun beforeEdit(player: Player, roots: List<Block>) {
    naturalLocks.forget(roots)
    roots.forEach { guard.forget(position(it)) }
    if (!enabled(player)) return
    hangings.beforeEdit(player, roots)
    val nearby = mutableMapOf<Position, Saved>()
    for (root in roots) for (x in -2..2) for (y in -2..2) for (z in -2..2) {
      if (root.y + y !in root.world.minHeight until root.world.maxHeight) continue
      if (!root.world.isChunkLoaded((root.x + x) shr 4, (root.z + z) shr 4)) continue
      val block = root.getRelative(x, y, z)
      if (!block.type.isAir) {
        val body =
            if (block.type in bodyManagedMaterials)
                (guard.snapshots(tick)[position(block)]?.bodyPresent != false && hasBody(block))
            else null
        nearby[position(block)] = Saved(block, block.blockData.clone(), body)
      }
    }
    guard.mark(roots.map(::position).toSet(), nearby, tick)
  }

  /** 他プラグインがNORMAL等でgetState()を呼ぶ前に、破壊前スナップショット(bodyPresent等)を確保する。 */
  @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
  fun preBreak(event: BlockBreakEvent) {
    beforeEdit(event.player, listOf(event.block))
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  /** 破壊前に周囲を保護し、Update Mode中は消えたベッドの相方を次tickに戻す。 */
  fun breakBlock(event: BlockBreakEvent) {
    beforeEdit(event.player, listOf(event.block))
    if (keepingEnabled(event.player)) {
      val adjacentHearts = adjacentCreakingHearts(listOf(event.block)).filter { it != event.block }
      if (adjacentHearts.isNotEmpty()) naturalLocks.freeze(adjacentHearts)
    }
    if (!enabled(event.player)) return
    val counterpart = bedCounterpart(event.block) ?: return
    val saved = counterpart.blockData.clone()
    plugin.server.scheduler.runTask(
        plugin,
        Runnable {
          if (loaded(counterpart) && counterpart.type.isAir) write(event.player, counterpart, saved)
        },
    )
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  /** 通常配置・複数ブロック配置の全変更位置を保護する。 */
  fun place(event: BlockPlaceEvent) {
    if (!event.canBuild()) return
    val blocks =
        if (event is BlockMultiPlaceEvent) event.replacedBlockStates.map { it.block }
        else listOf(event.blockPlaced)
    beforeEdit(event.player, blocks)
    afterEdit(event.player, blocks)
    if (connectAdjacentOnPlaceEnabled(event.player)) {
      updateAdjacentConnectors(blocks)
    }
    if (enabled(event.player) && resolveCopiedBodyPresent(event.itemInHand) == false) {
      val placed = event.blockPlaced
      guard.retain(
          position(placed),
          Saved(placed, placed.blockData.clone(), bodyPresent = false),
          tick,
      )
    }
  }

  /** 壁・フェンス・板ガラス設置時、直接隣接する接続対象だけを1段階だけ更新し、その隣へは波及させない。 */
  private fun updateAdjacentConnectors(placedBlocks: List<Block>) {
    val placedPositions = placedBlocks.map(::position).toSet()
    val snapshots = guard.snapshots(tick)
    val faces =
        arrayOf(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.DOWN)
    for (placed in placedBlocks) {
      if (!isConnector(placed.blockData)) continue
      for (face in faces) {
        val y = placed.y + face.modY
        if (y !in placed.world.minHeight until placed.world.maxHeight) continue
        if (!placed.world.isChunkLoaded((placed.x + face.modX) shr 4, (placed.z + face.modZ) shr 4))
            continue
        val neighbor = placed.getRelative(face)
        val neighborPos = position(neighbor)
        if (neighborPos in placedPositions) continue
        val base =
            snapshots[neighborPos]?.data?.takeIf { it.material == neighbor.type }
                ?: neighbor.blockData
        if (!isConnector(base)) continue
        val updated = updateAdjacentConnector(neighbor, base, face.oppositeFace, placed) ?: continue
        if (neighbor.blockData.asString != updated.asString) {
          neighbor.setBlockData(updated, false)
        }
        guard.retain(neighborPos, Saved(neighbor, updated.clone()), tick)
      }
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  /** Update Mode中の看板配置で、直後の編集画面が開かないようにする。 */
  fun signOpen(event: PlayerOpenSignEvent) {
    if (event.cause == PlayerOpenSignEvent.Cause.PLACE && enabled(event.player))
        event.isCancelled = true
  }

  fun retainHiddenBody(player: Player, block: Block) {
    if (!enabled(player) || block.type !in bodyManagedMaterials || hasBody(block)) return
    guard.retain(position(block), Saved(block, block.blockData.clone(), bodyPresent = false), tick)
  }

  fun beforeEditSingle(player: Player, block: Block) {
    beforeEdit(player, listOf(block))
  }

  /** 他プラグインがPlayerInteractEventでgetState()を呼ぶ前に、非表示BlockEntityの保護を登録する。 */
  @EventHandler(priority = EventPriority.LOWEST)
  fun preInteract(event: PlayerInteractEvent) {
    if (event.action != Action.RIGHT_CLICK_BLOCK) return
    val clicked = event.clickedBlock ?: return
    retainHiddenBody(event.player, clicked)
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  /** 感圧操作を止め、右クリックのボタン・ドア等を更新なしの直接編集へ変える。 */
  fun interact(event: PlayerInteractEvent) {
    val player = event.player
    val suppress = enabled(player)
    val block = event.clickedBlock ?: return
    if (event.useInteractedBlock() == Event.Result.DENY) return
    if (
        event.action == Action.RIGHT_CLICK_BLOCK &&
            block.type == Material.DAYLIGHT_DETECTOR &&
            !isTool(event.item) &&
            (player.gameMode == GameMode.SURVIVAL || player.gameMode == GameMode.CREATIVE) &&
            !(player.isSneaking &&
                (!player.inventory.itemInMainHand.type.isAir ||
                    !player.inventory.itemInOffHand.type.isAir))
    ) {
      if (suppress) {
        event.setUseInteractedBlock(Event.Result.DENY)
        event.setUseItemInHand(Event.Result.DENY)
        if (event.hand != EquipmentSlot.HAND) return
        val data = block.blockData as org.bukkit.block.data.type.DaylightDetector
        data.isInverted = !data.isInverted
        writeBatch(player, listOf(block to data))
        afterEdit(player, listOf(block))
      } else if (event.hand == EquipmentSlot.HAND && Permissions.has(player, Permissions.UPDATE)) {
        setDaylightLocked(block, false)
      }
      return
    }
    if (!suppress) return
    if (event.action == Action.PHYSICAL) {
      // 信号が発生する前に、プレイヤー位置を起点とするプレート作動・トリップワイヤー・踏み荒らしを防ぐ。
      event.setUseInteractedBlock(Event.Result.DENY)
      return
    }
    if (isTool(event.item)) return
    if (event.action != Action.RIGHT_CLICK_BLOCK) return
    if (forcePlacement.tryPlace(event)) return
    val data = block.blockData
    val holdingItemWhileSneaking =
        player.isSneaking &&
            (!player.inventory.itemInMainHand.type.isAir ||
                !player.inventory.itemInOffHand.type.isAir)
    val directlyToggleable =
        (data is Switch || VanillaInteraction.opensByHand(data)) && !holdingItemWhileSneaking
    if (directlyToggleable) {
      event.setUseInteractedBlock(Event.Result.DENY)
      if (event.hand != EquipmentSlot.HAND) return
      event.setUseItemInHand(Event.Result.DENY)
      if (data is Switch) {
        val button = Tag.BUTTONS.isTagged(block.type)
        if (button && data.isPowered) return
        val previous = data.clone()
        data.isPowered = !data.isPowered
        writeBatch(player, listOf(block to data))
        if (button)
            buttons[position(block)] =
                ButtonReset(
                    player,
                    Saved(block, previous),
                    data.asString,
                    tick + if (Tag.WOODEN_BUTTONS.isTagged(block.type)) 30 else 20,
                )
      } else if (data is Openable) {
        data.isOpen = !data.isOpen
        val parts = mutableListOf(block to data)
        if (data is Door) {
          val other =
              block.getRelative(
                  if (data.half == Bisected.Half.BOTTOM) BlockFace.UP else BlockFace.DOWN
              )
          val otherData = other.blockData
          if (
              other.type == block.type &&
                  otherData is Door &&
                  otherData.half != data.half &&
                  otherData.facing == data.facing &&
                  otherData.hinge == data.hinge
          ) {
            otherData.isOpen = data.isOpen
            parts += other to otherData
          }
        }
        writeBatch(player, parts)
      }
    } else {
      // 例: クワ/斧の操作や通常ブロック設置。非表示BlockEntityの保護は維持する。
      val hidden = guard.snapshots(tick)[position(block)]?.takeIf { it.bodyPresent == false }
      beforeEdit(player, listOf(block))
      if (hidden != null) guard.retain(position(block), hidden, tick)
    }
  }

  /** 周囲を保護し、通常のバケツ設置後に液体の初回更新を止める。 */
  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun bucketEmpty(event: PlayerBucketEmptyEvent) {
    beforeEdit(event.player, listOf(event.block))
    if (keepingEnabled(event.player) && event.bucket != Material.POWDER_SNOW_BUCKET) {
      naturalLocks.freezeFluidAfterPlacement(
          event.block,
          if (event.bucket == Material.LAVA_BUCKET) Material.LAVA else Material.WATER,
      )
    }
  }

  /** バケツで液体を取る前に周囲を保護する。 */
  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun bucketFill(event: PlayerBucketFillEvent) {
    beforeEdit(event.player, listOf(event.block))
  }

  /** 編集元または周辺から発生した物理更新を止める。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun physics(event: BlockPhysicsEvent) {
    if (
        guard.active(position(event.block), tick) || guard.active(position(event.sourceBlock), tick)
    )
        event.isCancelled = true
  }

  /** ガード中ブロックの破壊イベントを止める。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun destroy(event: BlockDestroyEvent) {
    if (guard.active(position(event.block), tick)) event.isCancelled = true
  }

  /** ガード中座標で砂・砂利等が落下ブロックへ変わるのを止める。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun falling(event: EntityChangeBlockEvent) {
    if (event.entity is FallingBlock && guard.active(position(event.block), tick))
        event.isCancelled = true
  }

  /** 周辺ブロックのレッドストーン出力を現在値に固定する。 */
  @EventHandler(priority = EventPriority.HIGHEST)
  fun redstone(event: BlockRedstoneEvent) {
    // 同じBlockStateならサーバーが周囲への更新通知前に終了する。
    if (guard.neighbor(position(event.block), tick) || daylightLocked(event.block))
        event.newCurrent = event.oldCurrent
  }

  /** ガード中ブロックから、またはガード中周辺への液体移動を止める。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun flow(event: BlockFromToEvent) {
    if (guard.active(position(event.block), tick) || guard.neighbor(position(event.toBlock), tick))
        event.isCancelled = true
  }

  /** ガード範囲を動かすピストン伸長を止める。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun piston(event: BlockPistonExtendEvent) {
    if (
        guard.active(position(event.block), tick) ||
            event.blocks.any { guard.neighbor(position(it), tick) }
    )
        event.isCancelled = true
  }

  /** ガード範囲を動かすピストン収縮を止める。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun retract(event: BlockPistonRetractEvent) {
    if (
        guard.active(position(event.block), tick) ||
            event.blocks.any { guard.neighbor(position(it), tick) }
    )
        event.isCancelled = true
  }

  /** ガード中周辺のディスペンサー作動を止める。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun dispense(event: BlockDispenseEvent) {
    if (guard.neighbor(position(event.block), tick)) event.isCancelled = true
  }

  /** Update Modeのプレイヤーまたはガード範囲が起こす振動を止める。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun vibration(event: BlockReceiveGameEvent) {
    val player = event.entity as? Player
    if ((player != null && enabled(player)) || guard.active(position(event.block), tick))
        event.isCancelled = true
  }

  /** ガード範囲でブロックが燃え尽きるのを止める。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun burn(event: BlockBurnEvent) {
    if (
        guard.active(position(event.block), tick) ||
            event.ignitingBlock?.let { guard.active(position(it), tick) } == true
    )
        event.isCancelled = true
  }

  /** プレイヤー着火は保護し、自然着火はガード範囲なら止める。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun ignite(event: BlockIgniteEvent) {
    val player = event.player
    if (player != null) {
      beforeEdit(player, listOf(event.block))
    } else if (
        guard.neighbor(position(event.block), tick) ||
            event.ignitingBlock?.let { guard.active(position(it), tick) } == true
    ) {
      event.isCancelled = true
    }
  }

  /** ガード元から周辺への延焼・成長を止める。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun spread(event: BlockSpreadEvent) {
    if (guard.active(position(event.source), tick) || guard.neighbor(position(event.block), tick))
        event.isCancelled = true
  }

  /** 周辺座標でのブロック生成を止める。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun form(event: BlockFormEvent) {
    if (guard.neighbor(position(event.block), tick)) event.isCancelled = true
  }

  /** 周辺座標での融解・消滅を止める。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun fade(event: BlockFadeEvent) {
    if (guard.neighbor(position(event.block), tick)) event.isCancelled = true
  }

  /** 周辺座標での植物成長を止める。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun grow(event: BlockGrowEvent) {
    if (guard.neighbor(position(event.block), tick)) event.isCancelled = true
  }

  /** 周辺座標での葉の自然消滅を止める。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun decay(event: LeavesDecayEvent) {
    if (guard.neighbor(position(event.block), tick)) event.isCancelled = true
  }

  /** プレイヤーの骨粉操作前に対象周辺を保護する。 */
  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun fertilize(event: BlockFertilizeEvent) {
    event.player?.let { beforeEdit(it, listOf(event.block)) }
  }

  /** Update Modeのプレイヤーまたはガード範囲によるTNT着火を止める。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun tnt(event: TNTPrimeEvent) {
    val player = event.primingEntity as? Player
    if (
        (player != null && enabled(player)) ||
            guard.active(position(event.block), tick) ||
            event.primingBlock?.let { guard.active(position(it), tick) } == true
    )
        event.isCancelled = true
  }

  /** 物理・閉塞による額縁等の破壊を、ガード範囲では止める。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun hanging(event: HangingBreakEvent) {
    if (
        event.cause != HangingBreakEvent.RemoveCause.PHYSICS &&
            event.cause != HangingBreakEvent.RemoveCause.OBSTRUCTION
    )
        return
    val block = event.entity.location.block
    if (
        guard.active(position(block), tick) ||
            guard.active(position(block.getRelative(event.entity.attachedFace)), tick)
    )
        event.isCancelled = true
  }

  /** 保存状態を復元し、ボタンの戻し時刻とガード期限を一tick進める。 */
  private fun tick() {
    // バニラが物理イベントなしで行える、同材質の隣接ブロックの形状変更を修復する。
    // 空気を復活させたり別の材質に置き換えたりしない。ドロップの重複や編集の上書きにつながるため。
    for ((_, saved) in guard.snapshots(tick)) {
      if (!loaded(saved.block) || saved.block.type != saved.data.material) continue
      val dataChanged = saved.block.blockData.asString != saved.data.asString
      val bodyRevived = saved.bodyPresent == false && hasBody(saved.block)
      if (dataChanged || bodyRevived) {
        if (saved.bodyPresent == false) setBody(saved.block, saved.data, false)
        else saved.block.setBlockData(saved.data, false)
      }
    }
    val due = buttons.filterValues { it.at <= tick }.keys.toList()
    for (key in due) buttons.remove(key)?.let(::resetButton)
    tick++
    guard.expire(tick)
  }

  /** 押下後の状態が保たれているボタンだけを、保存した状態へ戻す。 */
  private fun resetButton(reset: ButtonReset) {
    val saved = reset.saved
    if (loaded(saved.block) && saved.block.blockData.asString == reset.expected)
        write(reset.player, saved.block, saved.data)
  }

  /** 停止時にボタンを戻し、すべての保留状態を破棄する。 */
  fun close() {
    naturalLocks.flush()
    buttons.values.toList().forEach(::resetButton)
    buttons.clear()
    guard.clear()
  }
}
