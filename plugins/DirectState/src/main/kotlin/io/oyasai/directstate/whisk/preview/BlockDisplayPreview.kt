package io.oyasai.directstate.whisk.preview

import io.oyasai.directstate.whisk.WhiskConfig
import io.oyasai.directstate.whisk.WhiskPreviewMode
import kotlin.math.abs
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.level.block.state.BlockState
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.data.Directional
import org.bukkit.block.data.Rotatable
import org.bukkit.craftbukkit.block.data.CraftBlockData
import org.bukkit.entity.Player

// 選択枠と 3D プレビューの表示管理（パケット送信は DisplayPacketSender）
internal class BlockDisplayPreview(private val config: WhiskConfig) {
  // 表示中のエンティティ ID と元の座標
  private data class DisplayHandle(
      val entityId: Int,
      val baseX: Double,
      val baseY: Double,
      val baseZ: Double,
  )

  private val selectionEntityIds = ArrayList<Int>()
  private val previewDisplays = ArrayList<DisplayHandle>()

  var isDecimatedPreview: Boolean = false
    private set

  val previewEntityCount: Int
    get() = previewDisplays.size

  // --- 選択枠 ---

  fun showSelectionBox(
      player: Player,
      world: World,
      minX: Int,
      minY: Int,
      minZ: Int,
      maxX: Int,
      maxY: Int,
      maxZ: Int,
      edgeMaterial: Material = Material.LIGHT_BLUE_CONCRETE,
  ) {
    clearSelection(player)
    val edgeState = DisplayPacketSender.toNmsBlockState(edgeMaterial) ?: return
    val sizeX = (maxX - minX + 1).toFloat()
    val sizeY = (maxY - minY + 1).toFloat()
    val sizeZ = (maxZ - minZ + 1).toFloat()
    val t = EDGE_THICKNESS
    val half = t * 0.5f

    val x0 = minX - half.toDouble()
    val y0 = minY - half.toDouble()
    val z0 = minZ - half.toDouble()
    val x1 = maxX + 1 - half.toDouble()
    val y1 = maxY + 1 - half.toDouble()
    val z1 = maxZ + 1 - half.toDouble()

    // X 方向の 4 本
    spawnSelectionBar(player, world, edgeState, x0, y0, z0, sizeX + t, t, t)
    spawnSelectionBar(player, world, edgeState, x0, y1, z0, sizeX + t, t, t)
    spawnSelectionBar(player, world, edgeState, x0, y0, z1, sizeX + t, t, t)
    spawnSelectionBar(player, world, edgeState, x0, y1, z1, sizeX + t, t, t)

    // Y 方向の 4 本
    spawnSelectionBar(player, world, edgeState, x0, y0, z0, t, sizeY + t, t)
    spawnSelectionBar(player, world, edgeState, x1, y0, z0, t, sizeY + t, t)
    spawnSelectionBar(player, world, edgeState, x0, y0, z1, t, sizeY + t, t)
    spawnSelectionBar(player, world, edgeState, x1, y0, z1, t, sizeY + t, t)

    // Z 方向の 4 本
    spawnSelectionBar(player, world, edgeState, x0, y0, z0, t, t, sizeZ + t)
    spawnSelectionBar(player, world, edgeState, x1, y0, z0, t, t, sizeZ + t)
    spawnSelectionBar(player, world, edgeState, x0, y1, z0, t, t, sizeZ + t)
    spawnSelectionBar(player, world, edgeState, x1, y1, z0, t, t, sizeZ + t)
  }

  fun showMagicSelection(
      player: Player,
      world: World,
      mask: Set<Long>?,
      minX: Int,
      minY: Int,
      minZ: Int,
      maxX: Int,
      maxY: Int,
      maxZ: Int,
      edgeMaterial: Material = Material.LIGHT_BLUE_CONCRETE,
  ) {
    clearSelection(player)
    if (mask.isNullOrEmpty()) return
    val edges =
        WireframeExtractor.extract(
            mask,
            minX,
            minY,
            minZ,
            maxX,
            maxY,
            maxZ,
            config.previewMaxEntities,
        )
    val edgeState = DisplayPacketSender.toNmsBlockState(edgeMaterial) ?: return
    val t = EDGE_THICKNESS
    val half = t * 0.5f

    for (edge in edges) {
      val scaleX = if (edge.axis == 0) edge.length + t else t
      val scaleY = if (edge.axis == 1) edge.length + t else t
      val scaleZ = if (edge.axis == 2) edge.length + t else t
      spawnSelectionBar(
          player,
          world,
          edgeState,
          edge.x - half.toDouble(),
          edge.y - half.toDouble(),
          edge.z - half.toDouble(),
          scaleX,
          scaleY,
          scaleZ,
      )
    }
  }

  private fun spawnSelectionBar(
      player: Player,
      world: World,
      edgeState: BlockState,
      x: Double,
      y: Double,
      z: Double,
      scaleX: Float,
      scaleY: Float,
      scaleZ: Float,
  ) {
    val entityId =
        DisplayPacketSender.spawnBlockDisplay(
            player,
            world,
            x,
            y,
            z,
            scaleX,
            scaleY,
            scaleZ,
            edgeState,
            config.previewViewRange,
            interpTicks = 0,
        )
    if (entityId >= 0) selectionEntityIds.add(entityId)
  }

  // --- プレビュー ---

  fun showSinglePreview(
      player: Player,
      world: World,
      snapshot: BlockSnapshot,
      mesh: GreedyMesher.MeshResult,
      mode: WhiskPreviewMode,
      outlineMaterial: Material,
      offsetX: Int,
      offsetY: Int,
      offsetZ: Int,
  ) {
    clearPreview(player)
    val isOutline = mode == WhiskPreviewMode.OUTLINE
    isDecimatedPreview = !isOutline && mesh.decimated

    if (isOutline) {
      val state = DisplayPacketSender.toNmsBlockState(outlineMaterial) ?: return
      val baseX = snapshot.originX - OUTLINE_INFLATE * 0.5
      val baseY = snapshot.originY - OUTLINE_INFLATE * 0.5
      val baseZ = snapshot.originZ - OUTLINE_INFLATE * 0.5
      val entityId =
          DisplayPacketSender.spawnBlockDisplay(
              player,
              world,
              baseX + offsetX,
              baseY + offsetY,
              baseZ + offsetZ,
              snapshot.sizeX + OUTLINE_INFLATE,
              snapshot.sizeY + OUTLINE_INFLATE,
              snapshot.sizeZ + OUTLINE_INFLATE,
              state,
              config.previewViewRange,
              interpTicks = 1,
          )
      if (entityId >= 0) previewDisplays.add(DisplayHandle(entityId, baseX, baseY, baseZ))
      return
    }

    for (box in mesh.boxes) {
      spawnPreviewBox(
          player,
          world,
          box,
          (snapshot.originX + box.x).toDouble(),
          (snapshot.originY + box.y).toDouble(),
          (snapshot.originZ + box.z).toDouble(),
          offsetX,
          offsetY,
          offsetZ,
      )
    }
  }

  fun showOutlineBox(
      player: Player,
      world: World,
      originX: Int,
      originY: Int,
      originZ: Int,
      sizeX: Int,
      sizeY: Int,
      sizeZ: Int,
      outlineMaterial: Material,
  ) {
    clearPreview(player)
    isDecimatedPreview = false
    val state = DisplayPacketSender.toNmsBlockState(outlineMaterial) ?: return
    val baseX = originX - OUTLINE_INFLATE * 0.5
    val baseY = originY - OUTLINE_INFLATE * 0.5
    val baseZ = originZ - OUTLINE_INFLATE * 0.5
    val entityId =
        DisplayPacketSender.spawnBlockDisplay(
            player,
            world,
            baseX,
            baseY,
            baseZ,
            sizeX + OUTLINE_INFLATE,
            sizeY + OUTLINE_INFLATE,
            sizeZ + OUTLINE_INFLATE,
            state,
            config.previewViewRange,
            interpTicks = 1,
        )
    if (entityId >= 0) previewDisplays.add(DisplayHandle(entityId, baseX, baseY, baseZ))
  }

  fun moveSinglePreview(player: Player, offsetX: Int, offsetY: Int, offsetZ: Int) {
    if (previewDisplays.isEmpty()) return
    for (handle in previewDisplays) {
      DisplayPacketSender.moveDisplay(
          player,
          handle.entityId,
          handle.baseX + offsetX,
          handle.baseY + offsetY,
          handle.baseZ + offsetZ,
      )
    }
  }

  fun showStackPreview(
      player: Player,
      world: World,
      snapshot: BlockSnapshot,
      mesh: GreedyMesher.MeshResult,
      mode: WhiskPreviewMode,
      outlineMaterial: Material,
      stackX: Int,
      stackY: Int,
      stackZ: Int,
      stackOffsets: List<IntArray>,
  ) {
    clearPreview(player)
    if (stackOffsets.isEmpty()) {
      isDecimatedPreview = false
      return
    }

    if (mode == WhiskPreviewMode.OUTLINE) {
      isDecimatedPreview = false
      val state = DisplayPacketSender.toNmsBlockState(outlineMaterial) ?: return
      val baseX =
          snapshot.originX + (if (stackX < 0) stackX * snapshot.sizeX else 0) -
              OUTLINE_INFLATE * 0.5
      val baseY =
          snapshot.originY + (if (stackY < 0) stackY * snapshot.sizeY else 0) -
              OUTLINE_INFLATE * 0.5
      val baseZ =
          snapshot.originZ + (if (stackZ < 0) stackZ * snapshot.sizeZ else 0) -
              OUTLINE_INFLATE * 0.5
      val entityId =
          DisplayPacketSender.spawnBlockDisplay(
              player,
              world,
              baseX,
              baseY,
              baseZ,
              (abs(stackX) + 1) * snapshot.sizeX + OUTLINE_INFLATE,
              (abs(stackY) + 1) * snapshot.sizeY + OUTLINE_INFLATE,
              (abs(stackZ) + 1) * snapshot.sizeZ + OUTLINE_INFLATE,
              state,
              config.previewViewRange,
              interpTicks = 1,
          )
      if (entityId >= 0) previewDisplays.add(DisplayHandle(entityId, baseX, baseY, baseZ))
      return
    }

    val baseBoxes = mesh.boxes
    if (baseBoxes.isEmpty()) {
      isDecimatedPreview = false
      return
    }

    val maxEntities = config.previewMaxEntities
    val copyCount = stackOffsets.size
    if (baseBoxes.size.toLong() * copyCount <= maxEntities) {
      isDecimatedPreview = mesh.decimated
      spawnBoxesAtOffsets(player, world, snapshot, baseBoxes, stackOffsets)
      return
    }

    // 合計が上限を超えたら 1 個あたりを間引く
    isDecimatedPreview = true
    val perCopyLimit = maxEntities / copyCount
    if (perCopyLimit >= 1) {
      spawnBoxesAtOffsets(
          player,
          world,
          snapshot,
          GreedyMesher.decimate(baseBoxes, perCopyLimit),
          stackOffsets,
      )
    } else {
      val representative = GreedyMesher.decimate(baseBoxes, 1)[0]
      for (i in 0 until maxEntities) {
        val offset = stackOffsets[(i.toLong() * copyCount / maxEntities).toInt()]
        spawnPreviewBox(
            player,
            world,
            representative,
            (snapshot.originX + offset[0] + representative.x).toDouble(),
            (snapshot.originY + offset[1] + representative.y).toDouble(),
            (snapshot.originZ + offset[2] + representative.z).toDouble(),
            0,
            0,
            0,
        )
      }
    }
  }

  private fun spawnBoxesAtOffsets(
      player: Player,
      world: World,
      snapshot: BlockSnapshot,
      boxes: List<GreedyMesher.MergedBox>,
      offsets: List<IntArray>,
  ) {
    for (offset in offsets) {
      for (box in boxes) {
        spawnPreviewBox(
            player,
            world,
            box,
            (snapshot.originX + offset[0] + box.x).toDouble(),
            (snapshot.originY + offset[1] + box.y).toDouble(),
            (snapshot.originZ + offset[2] + box.z).toDouble(),
            0,
            0,
            0,
        )
      }
    }
  }

  private fun spawnPreviewBox(
      player: Player,
      world: World,
      box: GreedyMesher.MergedBox,
      baseX: Double,
      baseY: Double,
      baseZ: Double,
      offsetX: Int,
      offsetY: Int,
      offsetZ: Int,
  ) {
    val blockData = box.data
    val material = blockData.material

    // 頭ブロックはスキン付きの ItemDisplay で出す
    if (
        (material == Material.PLAYER_HEAD || material == Material.PLAYER_WALL_HEAD) &&
            box.blockEntityTag is CompoundTag
    ) {
      val headItem = DisplayPacketSender.createPlayerHeadItem(box.blockEntityTag)
      if (headItem != null) {
        var headX = baseX + 0.5
        var headY = baseY + 0.25
        var headZ = baseZ + 0.5
        var yaw = 0f
        if (material == Material.PLAYER_WALL_HEAD && blockData is Directional) {
          val face = blockData.facing
          headY = baseY + 0.5
          headX = baseX + 0.5 - face.modX * 0.25
          headZ = baseZ + 0.5 - face.modZ * 0.25
          yaw = DisplayPacketSender.faceToYawDegrees(face)
        } else if (blockData is Rotatable) {
          yaw = DisplayPacketSender.faceToYawDegrees(blockData.rotation)
        }
        val entityId =
            DisplayPacketSender.spawnHeadItemDisplay(
                player,
                world,
                headX + offsetX,
                headY + offsetY,
                headZ + offsetZ,
                yaw,
                headItem,
                config.previewViewRange,
            )
        if (entityId >= 0) previewDisplays.add(DisplayHandle(entityId, headX, headY, headZ))
        return
      }
    }

    val state =
        try {
          (blockData as? CraftBlockData)?.state
        } catch (_: LinkageError) {
          null
        } ?: return
    val entityId =
        DisplayPacketSender.spawnBlockDisplay(
            player,
            world,
            baseX + offsetX,
            baseY + offsetY,
            baseZ + offsetZ,
            box.sx.toFloat(),
            box.sy.toFloat(),
            box.sz.toFloat(),
            state,
            config.previewViewRange,
            interpTicks = 1,
        )
    if (entityId >= 0) previewDisplays.add(DisplayHandle(entityId, baseX, baseY, baseZ))
  }

  // --- クリア ---

  fun clearSelection(player: Player) {
    if (selectionEntityIds.isEmpty()) return
    DisplayPacketSender.removeEntities(player, selectionEntityIds)
    selectionEntityIds.clear()
  }

  fun clearPreview(player: Player) {
    if (previewDisplays.isEmpty()) return
    val entityIds = previewDisplays.map { it.entityId }
    DisplayPacketSender.removeEntities(player, entityIds)
    previewDisplays.clear()
    isDecimatedPreview = false
  }

  fun clearAll(player: Player) {
    clearPreview(player)
    clearSelection(player)
  }

  companion object {
    private const val EDGE_THICKNESS = 0.035f
    private const val OUTLINE_INFLATE = 0.008f
  }
}
