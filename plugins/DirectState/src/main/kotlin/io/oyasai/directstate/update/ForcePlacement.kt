package io.oyasai.directstate.update

import io.oyasai.directstate.api.event.DirectStateAction
import io.oyasai.directstate.fireDirectStateAction
import io.oyasai.directstate.integration.BlockEntityAccess
import io.oyasai.directstate.integration.PlacementStateAccess
import io.papermc.paper.datacomponent.DataComponentTypes
import java.util.UUID
import org.bukkit.*
import org.bukkit.attribute.Attribute
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockState
import org.bukkit.block.data.*
import org.bukkit.block.data.type.*
import org.bukkit.entity.Cushion
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Vehicle
import org.bukkit.event.*
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockCanBuildEvent
import org.bukkit.event.block.BlockMultiPlaceEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.player.PlayerInteractAtEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.util.Vector

/** 強制配置。通常の有効な配置はバニラのパイプラインに残す。 */
internal class ForcePlacement(
    private val plugin: JavaPlugin,
    private val createBlockData: (Material) -> BlockData = { it.createBlockData() },
    private val applyItem: (Player, Block, ItemStack) -> Unit = BlockEntityAccess::applyItem,
    private val placeCushion: ((PlayerInteractEvent, Block, Boolean) -> Unit)? = null,
    private val enabled: (Player) -> Boolean = { false },
    private val embedCushionInNonFullBlock: (Player) -> Boolean = { false },
    private val placeThroughSelf: (Player) -> Boolean = { false },
    private val resolveCopiedData: (ItemStack, Player) -> BlockData? = { _, _ -> null },
    private val resolveCopiedBodyPresent: (ItemStack) -> Boolean? = { null },
    private val setBody: (Block, BlockData, Boolean) -> Unit = BlockEntityAccess::setBody,
    private val onHiddenBodyPlaced: (Player, Block, BlockData) -> Unit = { _, _, _ -> },
    private val isSupported: (BlockData, Block) -> Boolean = ::defaultIsSupported,
    private val protectPlacement: (Player, Map<Block, BlockData>) -> Unit,
) : Listener {
  /** 複数ブロック配置を構成する、一つの座標と配置後状態。 */
  private data class Part(val block: Block, val data: BlockData)

  /** 同じクリックから届く逆の手のイベントを重複処理しないための記録。 */
  private data class HandledClick(val tick: Int, val hand: EquipmentSlot)

  private val horizontal = setOf(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)
  private val handled = mutableMapOf<UUID, HandledClick>()

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun cushion(event: PlayerInteractAtEntityEvent) {
    val cushion = event.rightClicked as? Cushion ?: return
    val player = event.player
    if (!enabled(player) || !allowed(player)) return
    val item = player.inventory.getItem(event.hand)
    if (placementMaterial(item) == null && !Tag.ITEMS_CUSHIONS.isTagged(item.type)) return
    val point = event.clickedPosition.clone().add(cushion.location.toVector())
    if (!point.x.isFinite() || !point.y.isFinite() || !point.z.isFinite()) return
    val eye = player.eyeLocation.toVector()
    val direction = point.subtract(eye)
    if (direction.lengthSquared() == 0.0) return
    val entityReach =
        (player.getAttribute(Attribute.ENTITY_INTERACTION_RANGE)?.value ?: 3.0) +
            if (player.gameMode == GameMode.CREATIVE) 2.0 else 0.0
    val hit = cushion.boundingBox.rayTrace(eye, direction, entityReach) ?: return
    val face = hit.hitBlockFace ?: return
    if (face != BlockFace.UP && face != BlockFace.DOWN && face !in horizontal) return
    // 面のわずか内側のセルをクリック元にし、境界上でも隣のセルを取り違えない。
    val inside = hit.hitPosition.clone().subtract(face.direction.multiply(1.0e-7))
    val clicked = cushion.world.getBlockAt(inside.blockX, inside.blockY, inside.blockZ)
    val interaction =
        PlayerInteractEvent(
            player,
            Action.RIGHT_CLICK_BLOCK,
            item,
            clicked,
            face,
            event.hand,
            hit.hitPosition.clone().subtract(clicked.location.toVector()),
        )
    if (tryPlace(interaction, onCushion = true)) event.isCancelled = true
  }

  /** バニラが支持不足で拒否する配置だけを再現する。 trueはこの層がイベントを処理済み、falseはバニラ配置へ譲ることを表す。 */
  fun tryPlace(event: PlayerInteractEvent): Boolean = tryPlace(event, onCushion = false)

  /** FastPlace側でイベントを先取りせず、ForcePlacementへ譲るべき右クリックか判定する。 */
  fun wouldHandle(event: PlayerInteractEvent): Boolean {
    val player = event.player
    val clicked = event.clickedBlock ?: return false
    val item = event.item ?: return false
    if (!allowed(player) || item.amount <= 0) return false
    if (Tag.ITEMS_CUSHIONS.isTagged(item.type)) {
      return placeCushion != null && !VanillaInteraction.consumesClick(event)
    }
    val material = placementMaterial(item) ?: return false
    if (VanillaInteraction.consumesClick(event)) return false
    val copied = resolveCopiedData(item, player)
    if (copied != null) return true
    val face = event.blockFace
    val protectClicked = clicked.isReplaceable && !clicked.isLiquid && !clicked.type.isAir
    val forcedHangingSign =
        material.name.endsWith("_HANGING_SIGN") &&
            !material.name.endsWith("_WALL_HANGING_SIGN") &&
            faceIsFloorOrCeiling(face)
    if (
        material == Material.KELP ||
            material == Material.SEAGRASS ||
            forcedHangingSign ||
            protectClicked
    ) {
      return true
    }
    val selfCandleIncrement = !player.isSneaking && canIncrementCandle(clicked, material)
    val target = if (selfCandleIncrement) clicked else placementTarget(clicked, material, face)
    val incrementingCandle = selfCandleIncrement || canIncrementCandle(target, material)
    if (!withinBounds(player, target) || (!incrementingCandle && !target.isReplaceable))
        return false
    val state =
        if (incrementingCandle) {
          incrementedCandle(target.blockData as Candle)
        } else {
          val point =
              event.interactionPoint?.toVector()?.subtract(target.location.toVector())
                  ?: return false
          placementState(
              material,
              item,
              face,
              player.facing,
              player.eyeLocation.direction,
              point,
              target,
          ) ?: return false
        }
    return (incrementingCandle && player.isSneaking) || !isSupported(state, target)
  }

  private fun tryPlace(event: PlayerInteractEvent, onCushion: Boolean): Boolean {
    val player = event.player
    val hand = event.hand ?: return false
    val clicked = event.clickedBlock ?: return false
    val previousClick = handled[player.uniqueId]
    if (
        previousClick != null &&
            previousClick.tick == Bukkit.getCurrentTick() &&
            previousClick.hand != hand
    ) {
      event.isCancelled = true
      return true
    }
    val item = event.item ?: return false
    if (!allowed(player) || item.amount <= 0 || event.useItemInHand() == Event.Result.DENY)
        return false
    if (Tag.ITEMS_CUSHIONS.isTagged(item.type)) {
      val place = placeCushion ?: return false
      if (!onCushion && VanillaInteraction.consumesClick(event)) return false
      val point = event.interactionPoint ?: return false
      if (point.blockY !in clicked.world.minHeight until clicked.world.maxHeight) return false
      val embed =
          !onCushion &&
              embedCushionInNonFullBlock(player) &&
              !clicked.collisionShape.boundingBoxes.any { it.volume == 1.0 }
      val offset =
          if (!onCushion && (clicked.isReplaceable || embed)) BlockFace.SELF else event.blockFace
      val target =
          clicked.world.getBlockAt(clicked.x + offset.modX, point.blockY, clicked.z + offset.modZ)
      if (!withinBounds(player, clicked) || !withinBounds(player, target)) return false
      event.isCancelled = true
      handled[player.uniqueId] = HandledClick(Bukkit.getCurrentTick(), hand)
      place(event, target, onCushion)
      return true
    }
    // ボタンやチェストなどの通常の使用と配置の挙動を維持する。それらに向けてしゃがむと配置する。
    val material = placementMaterial(item) ?: return false
    if (!onCushion && VanillaInteraction.consumesClick(event)) return false
    val signMaterial = material.name.endsWith("_SIGN")
    // 上下クリックの吊り看板だけは、バニラでは支持判定前に拒否されるため強制配置する。
    val forcedHangingSign =
        material.name.endsWith("_HANGING_SIGN") &&
            !material.name.endsWith("_WALL_HANGING_SIGN") &&
            faceIsFloorOrCeiling(event.blockFace)
    val face = event.blockFace
    val protectClicked =
        !onCushion && clicked.isReplaceable && !clicked.isLiquid && !clicked.type.isAir
    val copied = resolveCopiedData(item, player)
    val selfCandleIncrement =
        !onCushion && copied == null && !player.isSneaking && canIncrementCandle(clicked, material)
    val target =
        when {
          selfCandleIncrement -> clicked
          onCushion -> clicked.getRelative(face)
          else -> placementTarget(clicked, material, face)
        }
    val incrementingCandle =
        selfCandleIncrement || (copied == null && canIncrementCandle(target, material))
    fun abort(): Boolean {
      if (protectClicked) {
        event.isCancelled = true
        return true
      }
      return false
    }
    if (!withinBounds(player, target) || (!incrementingCandle && !target.isReplaceable))
        return abort()
    if (protectClicked && target.type == clicked.type && target.blockData is Bisected)
        return abort()
    val state =
        when {
          copied != null -> copied
          incrementingCandle -> incrementedCandle(target.blockData as Candle)
          else -> {
            val point =
                event.interactionPoint?.toVector()?.subtract(target.location.toVector())
                    ?: return abort()
            placementState(
                material,
                item,
                face,
                player.facing,
                player.eyeLocation.direction,
                point,
                target,
            ) ?: return abort()
          }
        }
    val parts =
        if (copied != null || incrementingCandle) listOf(Part(target, state))
        else parts(target, state)
    val ignoreSelf = placeThroughSelf(player)
    if (
        parts.any {
          !withinBounds(player, it.block) ||
              (!incrementingCandle && !it.block.isReplaceable) ||
              collides(it, player, ignoreSelf)
        }
    )
        return abort()
    // BlockCanBuildEventの前に失敗する例 (ボタン/フック) はここに到達する。
    // 上半分はまだ配置されていない下半分に依存するため、根元の支持だけを調べる。
    // Kelpは特殊例で、アイテム配置は水ブロックを置き換えるが、配置前の支持確認では
    // 置換可能な液体を見て支持済みと報告する。update modeではネイティブ経路が優先され、
    // 抑制ガードが編集を管理する前に配置を拒否されることがある。両方のkelp状態では
    // 明示的な強制配置経路を維持する。　らしい。
    val needsForcedPlacement =
        copied != null ||
            material == Material.KELP ||
            material == Material.SEAGRASS ||
            onCushion ||
            forcedHangingSign ||
            protectClicked ||
            (incrementingCandle && player.isSneaking)
    if (!needsForcedPlacement && isSupported(state, target)) return false

    event.isCancelled = true
    handled[player.uniqueId] = HandledClick(Bukkit.getCurrentTick(), hand)
    val originalItem = player.inventory.getItem(hand).clone()
    if (!originalItem.isSimilar(item) || originalItem.amount < 1) return true
    // previousStatesは合成イベントが拒否された場合に戻す、仮配置前の全状態。
    val previousStates = parts.map { it.block.state }
    val canBuild = BlockCanBuildEvent(target, player, state, true, hand)
    plugin.server.pluginManager.callEvent(canBuild)
    if (!canBuild.isBuildable) return true

    // 別でいじってないか確認
    if (previousStates.any { it.block.blockData.asString != it.blockData.asString }) return true
    val checkedItem = player.inventory.getItem(hand)
    if (!checkedItem.isSimilar(originalItem) || checkedItem.amount != originalItem.amount)
        return true
    val copiedBodyPresent = if (copied != null) resolveCopiedBodyPresent(originalItem) else null
    protectPlacement(player, parts.associate { it.block to it.data })
    try {
      if (copiedBodyPresent == false && parts.size == 1) {
        setBody(target, state, false)
      } else {
        parts.forEach { it.block.setBlockData(it.data, false) }
        applyItem(player, target, originalItem)
      }
    } catch (error: Exception) {
      restore(player, previousStates)
      plugin.logger.log(
          java.util.logging.Level.WARNING,
          "Force placement reverted because item data could not be applied.",
          error,
      )
      return true
    }
    val placeEvent =
        if (parts.size == 1) {
          BlockPlaceEvent(
              target,
              previousStates.single(),
              clicked,
              originalItem.clone(),
              player,
              true,
              hand,
          )
        } else {
          BlockMultiPlaceEvent(previousStates, clicked, originalItem.clone(), player, true, hand)
        }
    plugin.server.pluginManager.callEvent(placeEvent)
    if (placeEvent.isCancelled || !placeEvent.canBuild()) {
      restore(player, previousStates)
      return true
    }
    protectPlacement(player, parts.associate { it.block to it.block.blockData })
    if (copiedBodyPresent == false && parts.size == 1) {
      onHiddenBodyPlaced(player, target, target.blockData)
    }
    if (player.gameMode != GameMode.CREATIVE) {
      val current = player.inventory.getItem(hand)
      if (!current.isSimilar(originalItem) || current.amount != originalItem.amount) {
        restore(player, previousStates)
        plugin.logger.warning(
            "Force placement reverted because a placement listener changed ${player.name}'s held item."
        )
        return true
      }
      player.inventory.setItem(
          hand,
          if (current.amount == 1) ItemStack(Material.AIR) else current.clone().apply { amount-- },
      )
    }
    player.swingHand(hand)
    target.world.playSound(target.location, state.soundGroup.placeSound, 1f, 0.8f)
    val detail =
        buildMap<String, Any> {
          if (copied != null) put("copied", true)
          if (copiedBodyPresent == false) put("hidden_body", true)
          if (incrementingCandle) put("candle_increment", true)
          if (onCushion) put("on_cushion", true)
        }
    fireDirectStateAction(
        player = player,
        action = DirectStateAction.FORCE_PLACE,
        location = target.location,
        blocksAffected = parts.size,
        primaryMaterial = state.material,
        detail = detail,
    )
    // CoreProtectは受理されたBlockPlaceEventを監視するため、明示的なAPI記録も送らない。
    return true
  }

  /** 強制配置をサバイバルとクリエイティブのプレイヤーだけに限定する。 */
  private fun allowed(player: Player) =
      player.gameMode == GameMode.SURVIVAL || player.gameMode == GameMode.CREATIVE

  /** 同じ色のロウソクが最大本数未満で設置済みのセルへ本数を足せるか調べる。 */
  private fun canIncrementCandle(block: Block, material: Material): Boolean =
      Tag.CANDLES.isTagged(material) &&
          block.type == material &&
          (block.blockData as? Candle)?.let { it.candles < it.maximumCandles } == true

  /** 既存ロウソクの点灯・水没状態を引き継ぎ、本数だけを1本増やした状態を作る。 */
  private fun incrementedCandle(existing: Candle): Candle {
    val updated = createBlockData(existing.material) as Candle
    updated.candles = existing.candles + 1
    updated.isLit = existing.isLit
    updated.isWaterlogged = existing.isWaterlogged
    return updated
  }

  /** 強制配置時は草・ツタ・花などの置換可能ブロックを置き換えず、クリック面の隣へ配置する。 */
  private fun placementTarget(clicked: Block, material: Material, face: BlockFace): Block =
      if (
          (clicked.isReplaceable && !clicked.isLiquid && !clicked.type.isAir) ||
              material.name.endsWith("_SIGN") ||
              !PlacementGeometry.replaceClicked(clicked.isReplaceable, clicked.type == material)
      )
          clicked.getRelative(face)
      else clicked

  /** 高さ・読込チャンク・ワールド境界・スポーン保護の内側か確認する。 */
  private fun withinBounds(player: Player, block: Block): Boolean {
    val world = block.world
    if (
        block.y !in world.minHeight until world.maxHeight ||
            !world.isChunkLoaded(block.x shr 4, block.z shr 4) ||
            !world.worldBorder.isInside(block.location.add(0.5, 0.5, 0.5))
    )
        return false
    // 合成イベントでサーバー自身のスポーン保護確認を迂回してはならない。
    if (
        !player.isOp &&
            plugin.server.operators.isNotEmpty() &&
            world == plugin.server.worlds.firstOrNull()
    ) {
      val spawn = world.spawnLocation
      val radius = plugin.server.spawnRadius
      if (
          radius > 0 &&
              kotlin.math.max(
                  kotlin.math.abs(block.x - spawn.blockX),
                  kotlin.math.abs(block.z - spawn.blockZ),
              ) <= radius
      )
          return false
    }
    return true
  }

  /** 配置後の当たり判定が、観戦者以外の生物・乗り物と重なるか調べる。 */
  private fun collides(part: Part, placer: Player, ignoreSelf: Boolean): Boolean {
    val boxes =
        part.data.getCollisionShape(part.block.location).boundingBoxes.map {
          it.clone()
              .shift(part.block.x.toDouble(), part.block.y.toDouble(), part.block.z.toDouble())
        }
    return boxes.any { box ->
      part.block.world.getNearbyEntities(box).any {
        (!ignoreSelf || it.uniqueId != placer.uniqueId) &&
            (it is LivingEntity || it is Vehicle) &&
            (it !is Player || it.gameMode != GameMode.SPECTATOR) &&
            it.boundingBox.overlaps(box)
      }
    }
  }

  /** アイテムから配置ブロック材質を取得し、RedstoneとStringの特殊名も補う。 */
  private fun placementMaterial(item: ItemStack): Material? =
      when (item.type) {
        Material.POWDER_SNOW_BUCKET -> null // バケツの返却は通常の液体配置に任せる。
        Material.REDSTONE -> Material.REDSTONE_WIRE
        Material.STRING -> Material.TRIPWIRE
        else ->
            item.type
                .asItemType()
                ?.takeIf { it.hasBlockType() }
                ?.blockType
                ?.key
                ?.asString()
                ?.let(Material::matchMaterial)
      }

  /** アイテム・クリック面・視線から、強制配置後のBlockDataを組み立てる。 */
  private fun placementState(
      material: Material,
      item: ItemStack,
      face: BlockFace,
      playerFacing: BlockFace,
      lookDirection: Vector,
      hit: Vector,
      target: Block,
  ): BlockData? {
    val wallOrTorch = if (face in horizontal) wallVariant(material) else material
    val actual = hangingSignVariant(wallOrTorch, face)
    val data = createBlockData(actual)
    if (data is FaceAttachable) {
      data.attachedFace =
          FaceAttachable.AttachedFace.valueOf(
              PlacementGeometry.attachment(
                      PlacementGeometry.Face.valueOf(face.name),
                      PlacementGeometry.Face.valueOf(playerFacing.name),
                  )
                  .mount
                  .name
          )
    }
    if (data is Bell) {
      data.attachment =
          when (face) {
            BlockFace.UP -> Bell.Attachment.FLOOR
            BlockFace.DOWN -> Bell.Attachment.CEILING
            else -> Bell.Attachment.SINGLE_WALL
          }
    }
    if (data is Directional) {
      var unknownDirection = false
      val direction =
          when (data) {
            is FaceAttachable -> if (face in horizontal) face else playerFacing
            is Bell -> if (face in horizontal) face.oppositeFace else playerFacing
            is Cocoa -> if (face in horizontal) face.oppositeFace else playerFacing
            is TripwireHook,
            is Ladder,
            is ShelfMushroom,
            is CoralWallFan,
            is TrapDoor -> if (face in horizontal) face else playerFacing.oppositeFace
            is AmethystCluster,
            is LightningRod -> face
            is WallHangingSign -> wallHangingSignFacing(face, playerFacing, lookDirection)
            is WallSign,
            is WallSkull -> if (face in horizontal) face else playerFacing.oppositeFace
            is Door,
            is Bed,
            is Stairs -> playerFacing
            is Dispenser,
            is Observer,
            is Piston,
            is CommandBlock,
            is Barrel -> playerFacing.oppositeFace
            is Hopper -> if (face.oppositeFace in data.faces) face.oppositeFace else BlockFace.DOWN
            else ->
                when {
                  actual.name.endsWith("WALL_TORCH") || actual.name.endsWith("_WALL_BANNER") -> face
                  BlockFace.UP in data.faces || BlockFace.DOWN in data.faces ->
                      if (face in data.faces) face else playerFacing.oppositeFace
                  else -> {
                    unknownDirection = true
                    playerFacing.oppositeFace
                  }
                }
          }
      if (direction in data.faces) {
        data.facing = direction
      } else if (BlockFace.UP in data.faces) {
        data.facing = BlockFace.UP
      }
      // 未知の壁張り付きブロックでは、クリック面で支持されるならそちらを優先する。
      if (
          unknownDirection &&
              face in data.faces &&
              data.facing != face &&
              !isSupported(data, target)
      ) {
        val previous = data.facing
        data.facing = face
        if (!isSupported(data, target)) data.facing = previous
      }
    }
    if (data is Speleothem) {
      data.verticalDirection =
          when (face) {
            BlockFace.UP -> BlockFace.UP
            BlockFace.DOWN -> BlockFace.DOWN
            else -> {
              val preferred = if (hit.y > 0.5) BlockFace.DOWN else BlockFace.UP
              data.verticalDirection = preferred
              if (!isSupported(data, target)) {
                val alternate = preferred.oppositeFace
                data.verticalDirection = alternate
                if (isSupported(data, target)) alternate else preferred
              } else preferred
            }
          }
    }
    if (data is Lantern) {
      data.isHanging =
          when (face) {
            BlockFace.DOWN -> true
            BlockFace.UP -> false
            else -> {
              val preferred = hit.y > 0.5
              data.isHanging = preferred
              if (!isSupported(data, target)) {
                data.isHanging = !preferred
                if (isSupported(data, target)) !preferred else preferred
              } else preferred
            }
          }
    }
    // 下面、または側面の上半分へのクリックでは、階段・トラップドア・スラブを上付きにする。
    val placeInUpperHalf = face == BlockFace.DOWN || (face != BlockFace.UP && hit.y > 0.5)
    if (data is Bisected) {
      data.half =
          if ((data is Stairs || data is TrapDoor) && placeInUpperHalf) Bisected.Half.TOP
          else Bisected.Half.BOTTOM
    }
    if (data is Slab) data.type = if (placeInUpperHalf) Slab.Type.TOP else Slab.Type.BOTTOM
    if (data is Orientable && face != BlockFace.SELF) {
      data.axis =
          when (face) {
            BlockFace.UP,
            BlockFace.DOWN -> Axis.Y
            BlockFace.EAST,
            BlockFace.WEST -> Axis.X
            else -> Axis.Z
          }
    }
    if (data is Rotatable) {
      data.rotation =
          if (data is HangingSign && face == BlockFace.DOWN) {
            PlacementGeometry.hangingSignRotation(lookDirection, playerFacing)
          } else playerFacing.oppositeFace
    }
    if (data is Waterlogged) {
      val existing = target.blockData
      data.isWaterlogged =
          target.type == Material.WATER && (existing !is Levelled || existing.level == 0)
    }
    if (
        data is MultipleFacing &&
            actual.name in setOf("VINE", "GLOW_LICHEN", "SCULK_VEIN", "RESIN_CLUMP")
    ) {
      // これらのフラグは、ボタンの外向き方向とは異なり、支持ブロックの方を指す。
      // フラグのないツタは十字/全側面として描画されるため、既定の空状態を残さない。
      val allowed = data.allowedFaces.map { PlacementGeometry.Face.valueOf(it.name) }.toSet()
      val support =
          PlacementGeometry.surface(
              PlacementGeometry.Face.valueOf(face.name),
              allowed,
              PlacementGeometry.Face.valueOf(playerFacing.name),
          ) ?: return null
      val existing =
          (target.blockData as? MultipleFacing)?.takeIf { it.material == actual }?.faces.orEmpty()
      data.allowedFaces.forEach { data.setFace(it, it.name == support.name || it in existing) }
    }
    return item.getData(DataComponentTypes.BLOCK_DATA)?.applyTo(data) ?: data
  }

  /** 壁吊り看板をクリック面と直交させ、視線側へ正面を向ける。 */
  private fun wallHangingSignFacing(
      face: BlockFace,
      playerFacing: BlockFace,
      look: Vector,
  ): BlockFace =
      when (face) {
        BlockFace.EAST,
        BlockFace.WEST -> if (look.z > 0.0) BlockFace.NORTH else BlockFace.SOUTH
        BlockFace.NORTH,
        BlockFace.SOUTH -> if (look.x > 0.0) BlockFace.WEST else BlockFace.EAST
        else -> playerFacing.oppositeFace
      }

  /** 吊り看板をクリック面に応じて天井型または壁型の材質へ変える。 */
  private fun hangingSignVariant(material: Material, face: BlockFace): Material {
    if (!material.name.endsWith("_HANGING_SIGN") || material.name.endsWith("_WALL_HANGING_SIGN"))
        return material
    if (face == BlockFace.DOWN) return material
    return Material.matchMaterial(
        material.name.removeSuffix("_HANGING_SIGN") + "_WALL_HANGING_SIGN"
    ) ?: material
  }

  /** 松明・サンゴうちわ・看板・旗・頭は、同じアイテムでも横面では壁用のブロックを置く。 */
  private fun wallVariant(material: Material): Material {
    if (material == Material.TORCH) return Material.WALL_TORCH
    if (
        material.name.startsWith("WALL_") ||
            material.name.contains("_WALL_") ||
            material.name.endsWith("_HANGING_SIGN")
    )
        return material
    val suffix =
        listOf("_TORCH", "_CORAL_FAN", "_SIGN", "_BANNER", "_SKULL", "_HEAD").firstOrNull {
          material.name.endsWith(it)
        } ?: return material
    val wallSuffix = if (suffix == "_CORAL_FAN") "_CORAL_WALL_FAN" else "_WALL$suffix"
    return Material.matchMaterial(material.name.removeSuffix(suffix) + wallSuffix) ?: material
  }

  /** 上面または下面へのクリックか調べる。 */
  private fun faceIsFloorOrCeiling(face: BlockFace) = face == BlockFace.UP || face == BlockFace.DOWN

  /** ベッド・二段ブロックを全パーツへ展開し、単体ブロックは一件だけ返す。 */
  private fun parts(target: Block, data: BlockData): List<Part> {
    if (data is Bed) {
      data.part = Bed.Part.FOOT
      val head = data.clone() as Bed
      head.part = Bed.Part.HEAD
      return listOf(Part(target, data), Part(target.getRelative(data.facing), head))
    }
    if (data is Bisected && data !is Stairs && data !is TrapDoor && data !is Ageable) {
      data.half = Bisected.Half.BOTTOM
      val top = data.clone() as Bisected
      top.half = Bisected.Half.TOP
      return listOf(Part(target, data), Part(target.getRelative(BlockFace.UP), top))
    }
    return listOf(Part(target, data))
  }

  /** 合成配置が拒否されたとき、全パーツと更新ガードを配置前へ戻す。 */
  private fun restore(player: Player, previous: List<BlockState>) {
    // 拒否された配置は、リスナーが変更した部分も含めて仮配置全体をロールバックする。
    // ガードのスナップショットも置き換えないと、同材質のロールバックが次のtickで取り消される。
    protectPlacement(player, previous.associate { it.block to it.blockData })
    previous.forEach { it.update(true, false) }
  }

  /** 切断したプレイヤーの重複クリック・バニラ配置待ちを破棄する。 */
  @EventHandler
  fun quit(event: PlayerQuitEvent) {
    handled.remove(event.player.uniqueId)
  }

  private companion object {
    fun defaultIsSupported(state: BlockData, target: Block): Boolean {
      if (
          state is WallHangingSign &&
              state.javaClass.name.contains("CraftBlockData") &&
              target.world.javaClass.name.contains("CraftWorld")
      ) {
        return PlacementStateAccess.canPlaceWallHangingSign(state, target)
            ?: state.isSupported(target)
      }
      return state.isSupported(target)
    }
  }
}
