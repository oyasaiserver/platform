package io.oyasai.directstate.edit

import io.oyasai.directstate.Permissions
import io.oyasai.directstate.api.event.DirectStateAction
import io.oyasai.directstate.edit.hand.HandEditor
import io.oyasai.directstate.edit.hand.HandGeometry
import io.oyasai.directstate.edit.hand.HangingEditor
import io.oyasai.directstate.edit.hold.HoldEditor
import io.oyasai.directstate.edit.replace.BlockReplacement
import io.oyasai.directstate.edit.replace.TypeReplaceMode
import io.oyasai.directstate.edit.replace.TypeReplacement
import io.oyasai.directstate.edit.shape.ShapeEditor
import io.oyasai.directstate.fireDirectStateAction
import io.oyasai.directstate.integration.BlockEntityAccess
import io.oyasai.directstate.settings.PlayerSettingsStore
import io.papermc.paper.event.player.PlayerStopUsingItemEvent
import java.util.UUID
import kotlin.math.floor
import kotlin.math.roundToLong
import net.kyori.adventure.text.Component
import org.bukkit.DyeColor
import org.bukkit.FluidCollisionMode
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.TileState
import org.bukkit.block.data.type.Door
import org.bukkit.entity.Cushion
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.player.PlayerGameModeChangeEvent
import org.bukkit.event.player.PlayerInteractAtEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemConsumeEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.util.Vector

/**
 * Bukkitの操作イベントを、Hand編集・シンプル棒・ホールド棒・素材置換の各処理へ振り分ける。 この層を挟むことで、各EditorはBukkitイベントのキャンセル規則を知らずに済む。
 */
internal class EditInteractionListener(
    private val playerSettings: PlayerSettingsStore,
    private val tools: ToolItems,
    private val holdEditor: HoldEditor,
    private val edits: BlockEditService,
    private val shapeEditor: ShapeEditor,
    private val handEditor: HandEditor,
    private val blockReplacement: BlockReplacement,
    private val ignoredBlockPdcKeys: Set<NamespacedKey> = emptySet(),
    private val canEditEntity: (Player, Location) -> Boolean = { _, _ -> true },
    private val history: EditHistory? = null,
    private val afterEntityEdit: (Player, org.bukkit.entity.Entity) -> Unit = { _, _ -> },
    private val applyReplacedItem: (Player, Block, org.bukkit.inventory.ItemStack) -> Unit =
        { _, _, _ ->
        },
    private val clock: () -> Long = System::currentTimeMillis,
) : Listener {
  private val lastHandEditAt = mutableMapOf<UUID, Long>()

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun hanging(event: PlayerInteractAtEntityEvent) {
    val entity = event.rightClicked
    val before = HangingEditor.snapshot(entity) ?: return
    val player = event.player
    if (!isAllowedGameMode(player)) return
    val handTool = tools.isHandTool(player.inventory.itemInMainHand)
    val configured = playerSettings.get(player.uniqueId)
    if (!handTool && !wantsHandEditing(player, configured.inverseRotateOnShift)) return
    val location = entity.location
    val point = event.clickedPosition.clone().add(location.toVector())
    if (!point.x.isFinite() || !point.y.isFinite() || !point.z.isFinite()) return
    val eye = player.eyeLocation.toVector()
    val direction = point.clone().subtract(eye)
    if (direction.lengthSquared() == 0.0) return
    val hit = entity.boundingBox.rayTrace(eye, direction, entityReach(player)) ?: return
    val face = hit.hitBlockFace ?: return
    if (
        entity is org.bukkit.entity.ItemFrame &&
            !entity.item.type.isAir &&
            !HangingEditor.isBorder(entity, hit.hitPosition, face)
    )
        return
    event.isCancelled = true
    if (event.hand != EquipmentSlot.HAND) return
    if (!Permissions.has(player, if (handTool) Permissions.STICK else Permissions.HAND)) {
      player.sendActionBar(Component.text("権限が必要です"))
      return
    }
    if (
        !player.isOp &&
            player.server.operators.isNotEmpty() &&
            entity.world == player.server.worlds.firstOrNull()
    ) {
      val spawn = entity.world.spawnLocation
      val radius = player.server.spawnRadius
      if (
          radius > 0 &&
              kotlin.math.max(
                  kotlin.math.abs(location.blockX - spawn.blockX),
                  kotlin.math.abs(location.blockZ - spawn.blockZ),
              ) <= radius
      )
          return
    }
    if (!canEditEntity(player, location)) return
    if (isHandDebounced(player)) return
    val edited =
        HangingEditor.edit(
            entity,
            hit.hitPosition,
            face,
            configured.inverseRotateOnShift && player.isSneaking,
        ) ?: return
    recordHandEdit(player)
    holdEditor.stop(player.uniqueId)
    afterEntityEdit(player, edited)
    history?.recordHanging(player, edited, before)
    fireDirectStateAction(
        player = player,
        action = DirectStateAction.HAND_EDIT,
        location = edited.location,
        blocksAffected = 1,
        detail =
            mapOf(
                "source" to if (handTool) "hand_stick" else "hand",
                "entity" to edited.type.name.lowercase(),
            ),
    )
    player.swingHand(EquipmentSlot.HAND)
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun cushion(event: PlayerInteractAtEntityEvent) {
    val cushion = event.rightClicked as? Cushion ?: return
    val player = event.player
    if (!isAllowedGameMode(player)) return
    val mainHand = player.inventory.itemInMainHand
    val handTool = tools.isHandTool(mainHand)
    val configured = playerSettings.get(player.uniqueId)
    val wantsReplace =
        configured.replacementEnabled &&
            !configured.itemlessModesDisabled &&
            !(configured.replacePlaceOnShift && player.isSneaking) &&
            !tools.isTool(mainHand) &&
            !mainHand.type.isAir
    if (wantsReplace) {
      val allowAnyColour = configured.typeReplacementMode != TypeReplaceMode.OFF
      val colorName = TypeReplacement.dyeColorName(mainHand.type.name, allowAnyColour) ?: return
      val targetColor = runCatching { DyeColor.valueOf(colorName) }.getOrNull() ?: return
      if (cushion.color == targetColor) return
      event.isCancelled = true
      if (event.hand != EquipmentSlot.HAND) return
      if (!Permissions.has(player, Permissions.REPLACE)) {
        player.sendActionBar(Component.text("権限が必要です"))
        return
      }
      val location = cushion.location
      val world = cushion.world
      if (
          !player.isOp &&
              player.server.operators.isNotEmpty() &&
              world == player.server.worlds.firstOrNull()
      ) {
        val spawn = world.spawnLocation
        val radius = player.server.spawnRadius
        if (
            radius > 0 &&
                kotlin.math.max(
                    kotlin.math.abs(location.blockX - spawn.blockX),
                    kotlin.math.abs(location.blockZ - spawn.blockZ),
                ) <= radius
        )
            return
      }
      if (!canEditEntity(player, location)) return
      holdEditor.stop(player.uniqueId)
      val beforeColor = cushion.color
      cushion.color = targetColor
      history?.recordCushionColor(player, cushion, beforeColor)
      fireDirectStateAction(
          player = player,
          action = DirectStateAction.REPLACE,
          location = location,
          blocksAffected = 1,
          detail =
              mapOf(
                  "entity" to "cushion",
                  "color" to colorName.lowercase(),
              ),
      )
      if (configured.editSound) {
        world.playSound(location, Sound.ENTITY_CUSHION_PLACE, 0.75f, 0.8f)
      }
      player.sendActionBar(Component.text("素材置換: ${colorName.lowercase()}_cushion"))
      player.swingHand(EquipmentSlot.HAND)
      return
    }
    if (!handTool && !wantsHandEditing(player, configured.inverseRotateOnShift)) return
    val from = cushion.location
    val point = event.clickedPosition.clone().add(from.toVector())
    if (!point.x.isFinite() || !point.y.isFinite() || !point.z.isFinite()) return
    val eye = player.eyeLocation.toVector()
    val direction = point.subtract(eye)
    if (direction.lengthSquared() == 0.0) return
    val box = cushion.boundingBox
    val face = box.rayTrace(eye, direction, entityReach(player))?.hitBlockFace ?: return
    if (face !in HandGeometry.sixFaces) return
    event.isCancelled = true
    if (event.hand != EquipmentSlot.HAND) return
    if (!Permissions.has(player, if (handTool) Permissions.STICK else Permissions.HAND)) {
      player.sendActionBar(Component.text("権限が必要です"))
      return
    }
    val to =
        from.clone().apply {
          val divisor = configured.adjustmentDivisor
          val direction = if (configured.inverseRotateOnShift && player.isSneaking) 1 else -1
          if (face.modX != 0)
              x = (x * divisor + face.modX * direction).roundToLong().toDouble() / divisor
          if (face.modY != 0)
              y = (y * divisor + face.modY * direction).roundToLong().toDouble() / divisor
          if (face.modZ != 0)
              z = (z * divisor + face.modZ * direction).roundToLong().toDouble() / divisor
        }
    val moved = box.clone().shift(to.x - from.x, to.y - from.y, to.z - from.z)
    val world = cushion.world
    if (moved.minY < world.minHeight || moved.maxY > world.maxHeight) return
    if (
        !world.worldBorder.isInside(Location(world, moved.minX, to.y, moved.minZ)) ||
            !world.worldBorder.isInside(
                Location(world, Math.nextDown(moved.maxX), to.y, Math.nextDown(moved.maxZ))
            )
    )
        return
    for (x in (floor(moved.minX).toInt() shr 4)..(floor(Math.nextDown(moved.maxX)).toInt() shr 4)) {
      for (z in
          (floor(moved.minZ).toInt() shr 4)..(floor(Math.nextDown(moved.maxZ)).toInt() shr 4)) {
        if (!world.isChunkLoaded(x, z)) return
      }
    }
    if (
        !player.isOp &&
            player.server.operators.isNotEmpty() &&
            world == player.server.worlds.firstOrNull()
    ) {
      val spawn = world.spawnLocation
      val radius = player.server.spawnRadius
      if (
          radius > 0 &&
              listOf(from, to).any {
                kotlin.math.max(
                    kotlin.math.abs(it.blockX - spawn.blockX),
                    kotlin.math.abs(it.blockZ - spawn.blockZ),
                ) <= radius
              }
      )
          return
    }
    if (!canEditEntity(player, from) || !canEditEntity(player, to)) return
    if (isHandDebounced(player)) return
    holdEditor.stop(player.uniqueId)
    if (cushion.teleport(to)) {
      recordHandEdit(player)
      history?.recordCushion(player, cushion, from)
      fireDirectStateAction(
          player = player,
          action = DirectStateAction.HAND_EDIT,
          location = to,
          blocksAffected = 1,
          detail =
              mapOf(
                  "source" to if (handTool) "hand_stick" else "hand",
                  "entity" to "cushion",
              ),
      )
      player.swingHand(EquipmentSlot.HAND)
    }
  }

  /** DirectStateが扱う操作だけを受理し、バニラ操作と他プラグインの拒否を尊重して振り分ける。 */
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun interact(event: PlayerInteractEvent) {
    if (event.hand != EquipmentSlot.HAND) return
    val player = event.player
    if (!isAllowedGameMode(player)) return
    val item = event.item
    if (tools.isWhiskTool(item)) return
    val handTool = tools.isHandTool(item)
    val emptyHandEditing = wantsHandEditing(event)
    if (emptyHandEditing && ignoredBlockPdcKeys.isNotEmpty()) {
      val state = event.clickedBlock?.state
      if (state is TileState && ignoredBlockPdcKeys.any { state.persistentDataContainer.has(it) })
          return
    }
    val handEditing = handTool || emptyHandEditing
    val directReplacement = wantsDirectReplacement(event)
    if (!tools.isTool(item) && !handEditing && !directReplacement) return

    val leftClick = event.action == Action.LEFT_CLICK_BLOCK
    val holdTool = tools.isHoldTool(item)
    if (
        !leftClick &&
            event.action != Action.RIGHT_CLICK_BLOCK &&
            event.action != Action.RIGHT_CLICK_AIR
    )
        return
    val permission =
        when {
          holdTool -> Permissions.HOLD_STICK
          handTool -> Permissions.STICK
          tools.isSimpleTool(item) -> Permissions.SIMPLE_STICK
          handEditing -> Permissions.HAND
          else -> Permissions.REPLACE
        }
    if (!Permissions.has(player, permission)) {
      event.isCancelled = true
      player.sendActionBar(Component.text("権限が必要です"))
      return
    }

    // 未対応ブロックではイベントを消費せず、チェスト等の通常操作を残す。
    val clickedBlock = event.clickedBlock
    if (handEditing && (clickedBlock == null || !handEditor.supports(clickedBlock.blockData)))
        return
    if (event.clickedBlock != null && event.useInteractedBlock() == Event.Result.DENY) return
    if (!leftClick && event.useItemInHand() == Event.Result.DENY) return

    event.setUseInteractedBlock(Event.Result.DENY)
    event.setUseItemInHand(if (holdTool && !leftClick) Event.Result.ALLOW else Event.Result.DENY)
    if ((holdTool || handTool) && leftClick) return
    if (holdTool && holdEditor.isEditing(player.uniqueId)) return
    if (handEditing && isHandDebounced(player)) return
    editTarget(event, handEditing, directReplacement, holdTool, leftClick)
  }

  /** 素手編集を選ぶ条件。両手が空で、スニークしていない（または反転設定有効時の）右クリックを受け付ける。 */
  private fun wantsHandEditing(event: PlayerInteractEvent): Boolean {
    val allowShift = playerSettings.get(event.player.uniqueId).inverseRotateOnShift
    return event.action == Action.RIGHT_CLICK_BLOCK && wantsHandEditing(event.player, allowShift)
  }

  private fun wantsHandEditing(player: Player, allowShift: Boolean = false): Boolean {
    val configured = playerSettings.get(player.uniqueId)
    // 素手編集は片方の手にでもアイテムがあれば、通常のMinecraft操作へ譲る。
    val bothHandsEmpty =
        player.inventory.itemInMainHand.type.isAir && player.inventory.itemInOffHand.type.isAir
    return configured.handEnabled &&
        !configured.itemlessModesDisabled &&
        (!player.isSneaking || allowShift) &&
        bothHandsEmpty
  }

  /** 手持ちブロック（またはタイプ置換ON時のクッション）による置換を選ぶ条件。編集棒は置換用ブロックとして扱わない。 */
  private fun wantsDirectReplacement(event: PlayerInteractEvent): Boolean {
    val item = event.item ?: return false
    val clickedBlock = event.clickedBlock ?: return false
    val configured = playerSettings.get(event.player.uniqueId)
    if (
        !configured.replacementEnabled ||
            configured.itemlessModesDisabled ||
            (configured.replacePlaceOnShift && event.player.isSneaking) ||
            event.action != Action.RIGHT_CLICK_BLOCK ||
            tools.isTool(item) ||
            item.type.isAir
    )
        return false
    if (item.type.isBlock) return true
    return TypeReplacement.isCushion(item.type.name) &&
        configured.typeReplacementMode != TypeReplaceMode.OFF &&
        blockReplacement.plan(clickedBlock, item.type, configured.typeReplacementMode) != null
  }

  /** イベントのクリック位置をブロック内座標へ直し、選ばれたEditorを一つだけ実行する。 振り分け後に共通のray traceとロック確認を行うため、各モードで判定がずれない。 */
  private fun editTarget(
      event: PlayerInteractEvent,
      handEditing: Boolean,
      directReplacement: Boolean,
      holdTool: Boolean,
      leftClick: Boolean,
  ) {
    val player = event.player
    val clickedBlock = event.clickedBlock
    val interactionPoint = event.interactionPoint
    val block: Block
    val hitPosition: Vector
    val hitFace: BlockFace?
    if (!leftClick && clickedBlock != null && interactionPoint != null) {
      block = clickedBlock
      hitPosition = interactionPoint.toVector()
      hitFace = event.blockFace
    } else {
      val ray = player.rayTraceBlocks(blockReach(player), FluidCollisionMode.NEVER) ?: return
      block = ray.hitBlock ?: return
      if (clickedBlock != block) return
      hitPosition = ray.hitPosition
      hitFace = ray.hitBlockFace
    }

    if (directReplacement) {
      val item = event.item ?: return
      replaceBlock(player, block, hitFace ?: BlockFace.UP, hitPosition, item)
      return
    }

    val data = block.blockData
    val supported =
        when {
          holdTool -> holdEditor.supports(data)
          handEditing -> handEditor.supports(data)
          else -> shapeEditor.supports(data)
        }
    if (!supported) return

    if (holdEditor.isLocked(block, player.uniqueId)) {
      player.sendActionBar(Component.text("他のプレイヤーが編集中です"))
      return
    }
    if (holdTool) {
      holdEditor.start(player, block, data, hitPosition, hitFace)
      return
    }

    holdEditor.stop(player.uniqueId)
    val hitInsideBlock = hitPosition.clone().subtract(block.location.toVector())
    if (handEditing) {
      val blockEntityPresent =
          when (data.material.name) {
            "BELL",
            "ENCHANTING_TABLE" -> BlockEntityAccess.hasBody(block)
            else -> true
          }
      val reverse = playerSettings.get(player.uniqueId).inverseRotateOnShift && player.isSneaking
      val result = handEditor.edit(data, hitInsideBlock, hitFace, blockEntityPresent, reverse)
      if (result != null) {
        recordHandEdit(player)
        val handTool = tools.isHandTool(event.item)
        applyHandEdit(player, block, result, handTool)
        player.swingHand(EquipmentSlot.HAND)
      }
    } else {
      val edited = shapeEditor.edit(data, hitInsideBlock, hitFace, !leftClick)
      edits.apply(
          player,
          listOf(BlockEdit(block, edited)),
          action = DirectStateAction.HAND_EDIT,
          detail = mapOf("source" to "simple_stick"),
      )
    }
  }

  /** 外部（FastPlace等）からDSRの単一ブロック置換を実行する。置換が行われた場合trueを返す。 */
  fun replaceBlock(
      player: Player,
      block: Block,
      hitFace: BlockFace,
      hitPosition: Vector,
      item: org.bukkit.inventory.ItemStack,
      playSound: Boolean = true,
  ): Boolean {
    if (!isAllowedGameMode(player)) return false
    val placement = BlockReplacement.PlacementContext(player, hitFace, hitPosition, item)
    return replace(
        player,
        block,
        item.type,
        playerSettings.get(player.uniqueId).typeReplacementMode,
        placement,
        playSound,
    )
  }

  /** ロック確認後に置換計画を適用し、設置音・破壊パーティクル・最終材質を表示する。 */
  private fun replace(
      player: Player,
      block: Block,
      sampled: Material,
      typeReplace: TypeReplaceMode,
      placement: BlockReplacement.PlacementContext,
      playSound: Boolean = true,
  ): Boolean {
    if (holdEditor.isLocked(block, player.uniqueId)) {
      player.sendActionBar(Component.text("他のプレイヤーが編集中です"))
      return false
    }

    val plan = blockReplacement.plan(block, sampled, typeReplace, placement)
    if (plan == null) {
      if (block.state is TileState && block.type == sampled && placement.item.hasItemMeta()) {
        val oldData = block.blockData.clone()
        holdEditor.stop(player.uniqueId)
        applyReplacedItem(player, block, placement.item)
        fireDirectStateAction(
            player = player,
            action = DirectStateAction.REPLACE,
            location = block.location,
            blocksAffected = 1,
            primaryMaterial = sampled,
            detail =
                mapOf(
                    "source" to "metadata",
                    "from" to oldData.material.name.lowercase(),
                ),
        )
        if (playSound && playerSettings.get(player.uniqueId).editSound) {
          val group = oldData.soundGroup
          player.playSound(
              block.location.toCenterLocation(),
              group.placeSound,
              group.volume,
              group.pitch,
          )
        }
        block.world.spawnParticle(
            Particle.BLOCK,
            block.location.toCenterLocation(),
            20,
            0.25,
            0.25,
            0.25,
            0.0,
            oldData,
        )
        player.sendActionBar(Component.text("素材置換: ${sampled.key.key}"))
        return true
      }
      return false
    }
    val oldData = block.blockData.clone()
    holdEditor.stop(player.uniqueId)
    val replaceDetail =
        mapOf(
            "from" to oldData.material.name.lowercase(),
            "mode" to typeReplace.name.lowercase(),
        )
    if (
        !edits.apply(
            player,
            plan.changes,
            playDefaultFeedback = false,
            action = DirectStateAction.REPLACE,
            detail = replaceDetail,
        )
    )
        return false
    if (plan.changes.first().blockEntityPresent != false) {
      applyReplacedItem(player, block, placement.item)
    }
    if (playSound && playerSettings.get(player.uniqueId).editSound) {
      val group = plan.changes.first().data.soundGroup
      player.playSound(
          block.location.toCenterLocation(),
          group.placeSound,
          group.volume,
          group.pitch,
      )
    }
    block.world.spawnParticle(
        Particle.BLOCK,
        block.location.toCenterLocation(),
        20,
        0.25,
        0.25,
        0.25,
        0.0,
        oldData,
    )
    player.sendActionBar(Component.text("素材置換: ${plan.target.key.key}"))
    return true
  }

  /** Handの材質変更と複数ブロック変更を整えてから、共通の編集サービスへ渡す。 */
  private fun applyHandEdit(
      player: Player,
      block: Block,
      result: HandEditor.Result,
      handTool: Boolean,
  ) {
    val data =
        if (result.material == null) {
          result.data
        } else {
          blockReplacement.convert(result.data, result.material, TypeReplaceMode.OFF)
        }
    val changedBlocks = mutableListOf(BlockEdit(block, data, result.blockEntityPresent))
    if (data is Door && (block.blockData as? Door)?.isOpen != data.isOpen) {
      val other = blockReplacement.counterpart(block)
      if (other != null) {
        val otherData = other.blockData
        if (otherData is Door)
            changedBlocks += BlockEdit(other, otherData.apply { isOpen = data.isOpen })
      }
    }
    edits.apply(
        player,
        changedBlocks,
        remember = true,
        action = DirectStateAction.HAND_EDIT,
        detail = mapOf("source" to if (handTool) "hand_stick" else "hand"),
    )
    if (result.sound != null) player.playSound(block.location, result.sound, 0.7f, 1.0f)
  }

  /** ホールド終了時にセッションと、そのプレイヤーの保留ログを確定する。 */
  private fun finishEditing(player: Player) {
    holdEditor.stop(player.uniqueId)
    edits.flush(player.uniqueId)
  }

  /** アイテム使用をやめたら、ドラッグ編集も終了する。 */
  @EventHandler fun stop(event: PlayerStopUsingItemEvent) = finishEditing(event.player)

  /** 切断したプレイヤーのドラッグ状態を残さない。 */
  @EventHandler
  fun quit(event: PlayerQuitEvent) {
    lastHandEditAt.remove(event.player.uniqueId)
    finishEditing(event.player)
  }

  /** 選択スロットを変えたら、別の道具で編集が続かないよう終了する。 */
  @EventHandler fun held(event: PlayerItemHeldEvent) = finishEditing(event.player)

  /** 手を入れ替えたら、編集開始時と道具が変わるため終了する。 */
  @EventHandler fun swap(event: PlayerSwapHandItemsEvent) = finishEditing(event.player)

  /** ゲームモード変更時に進行中のドラッグ編集を終了する。 */
  @EventHandler(ignoreCancelled = true)
  fun gameModeChange(event: PlayerGameModeChangeEvent) = finishEditing(event.player)

  private fun isAllowedGameMode(player: Player): Boolean =
      player.gameMode == GameMode.SURVIVAL || player.gameMode == GameMode.CREATIVE

  /** 編集道具を食べ物として消費できないようにする。 */
  @EventHandler
  fun consume(event: PlayerItemConsumeEvent) {
    if (tools.isTool(event.item)) event.isCancelled = true
  }

  /** 編集道具の左クリックで、対象ブロック自体が壊れるのを防ぐ。 */
  @EventHandler
  fun breakBlock(event: BlockBreakEvent) {
    if (tools.isTool(event.player.inventory.itemInMainHand)) event.isCancelled = true
  }

  private fun isHandDebounced(player: Player): Boolean {
    val debounceMs = playerSettings.get(player.uniqueId).handDebounceMs
    if (debounceMs <= 0) return false
    val last = lastHandEditAt[player.uniqueId] ?: return false
    return (clock() - last) in 0 until debounceMs
  }

  private fun recordHandEdit(player: Player) {
    if (playerSettings.get(player.uniqueId).handDebounceMs > 0) {
      lastHandEditAt[player.uniqueId] = clock()
    } else {
      lastHandEditAt.remove(player.uniqueId)
    }
  }

  private fun blockReach(player: Player): Double =
      (player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE)?.value ?: 4.5) +
          if (player.gameMode == GameMode.CREATIVE) 0.5 else 0.0

  private fun entityReach(player: Player): Double =
      (player.getAttribute(Attribute.ENTITY_INTERACTION_RANGE)?.value ?: 3.0) +
          if (player.gameMode == GameMode.CREATIVE) 2.0 else 0.0
}
