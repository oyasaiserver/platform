package io.oyasai.directstate.whisk.selection

import io.oyasai.directstate.whisk.WhiskSelectionBounds
import org.bukkit.World
import org.bukkit.util.BlockVector

// 選択範囲の状態まとめ（Cuboid / 非 Cuboid / Magic Select）
internal class WhiskSelection {
  var world: World? = null
    private set

  var pos1: BlockVector? = null
    private set

  var pos2: BlockVector? = null
    private set

  var magicMask: Set<Long>? = null
    private set

  var nativeRegion: Any? = null
    private set

  var nonCuboidRegionName: String? = null
    private set

  val isComplete: Boolean
    get() = world != null && pos1 != null && pos2 != null

  val hasAnyPoint: Boolean
    get() = pos1 != null || pos2 != null

  val isMagicSelection: Boolean
    get() = !magicMask.isNullOrEmpty()

  val minX: Int
    get() = minOf(pos1!!.blockX, pos2!!.blockX)

  val minY: Int
    get() = minOf(pos1!!.blockY, pos2!!.blockY)

  val minZ: Int
    get() = minOf(pos1!!.blockZ, pos2!!.blockZ)

  val maxX: Int
    get() = maxOf(pos1!!.blockX, pos2!!.blockX)

  val maxY: Int
    get() = maxOf(pos1!!.blockY, pos2!!.blockY)

  val maxZ: Int
    get() = maxOf(pos1!!.blockZ, pos2!!.blockZ)

  val sizeX: Int
    get() = maxX - minX + 1

  val sizeY: Int
    get() = maxY - minY + 1

  val sizeZ: Int
    get() = maxZ - minZ + 1

  fun setPos1(targetWorld: World, position: BlockVector) {
    world = targetWorld
    pos1 = position.clone()
    clearSpecialRegion()
  }

  fun setPos2(targetWorld: World, position: BlockVector) {
    world = targetWorld
    pos2 = position.clone()
    clearSpecialRegion()
  }

  fun setCuboidBounds(targetWorld: World, minCorner: BlockVector, maxCorner: BlockVector) {
    world = targetWorld
    pos1 = minCorner.clone()
    pos2 = maxCorner.clone()
    clearSpecialRegion()
  }

  // 移動後にマジック選択の座標を更新
  fun updateMagicMask(movedMask: Set<Long>?) {
    magicMask = movedMask
    nativeRegion = null
    nonCuboidRegionName = null
  }

  // 移動後に非 Cuboid リージョンを更新
  fun updateNativeRegion(shiftedRegion: Any?) {
    nativeRegion = shiftedRegion
    if (shiftedRegion == null) {
      nonCuboidRegionName = null
    }
  }

  // クリックした所まで選択を広げる（pos1 だけなら false）
  fun extendTo(targetWorld: World, clicked: BlockVector): Boolean {
    world = targetWorld
    clearSpecialRegion()
    if (pos1 == null) {
      pos1 = clicked.clone()
      return false
    }
    if (pos2 == null) {
      pos2 = clicked.clone()
      return true
    }
    val expandedMin =
        BlockVector(
            minOf(minX, clicked.blockX),
            minOf(minY, clicked.blockY),
            minOf(minZ, clicked.blockZ),
        )
    val expandedMax =
        BlockVector(
            maxOf(maxX, clicked.blockX),
            maxOf(maxY, clicked.blockY),
            maxOf(maxZ, clicked.blockZ),
        )
    pos1 = expandedMin
    pos2 = expandedMax
    return true
  }

  fun applyMagicResult(targetWorld: World, result: MagicSelector.Result) {
    world = targetWorld
    magicMask = result.mask
    pos1 = result.min.clone()
    pos2 = result.max.clone()
    nativeRegion = null
    nonCuboidRegionName = null
  }

  // WE 側の選択を取り込む。範囲が変わってたらマジック選択は消す
  fun syncFromWorldEdit(bounds: WhiskSelectionBounds) {
    val isSameBounds =
        world == bounds.world &&
            isComplete &&
            minX == bounds.pos1.blockX &&
            minY == bounds.pos1.blockY &&
            minZ == bounds.pos1.blockZ &&
            maxX == bounds.pos2.blockX &&
            maxY == bounds.pos2.blockY &&
            maxZ == bounds.pos2.blockZ

    if (!isSameBounds || bounds.isNonCuboid) {
      magicMask = null
    }
    world = bounds.world
    pos1 = bounds.pos1
    pos2 = bounds.pos2
    nativeRegion = bounds.nativeRegion
    nonCuboidRegionName = bounds.nonCuboidRegionName
  }

  fun matchesWorld(targetWorld: World): Boolean = world == null || world == targetWorld

  fun clearSpecialRegion() {
    magicMask = null
    nativeRegion = null
    nonCuboidRegionName = null
  }

  fun clear() {
    world = null
    pos1 = null
    pos2 = null
    clearSpecialRegion()
  }
}
