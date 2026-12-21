package io.oyasai.directstate.whisk.selection

import io.oyasai.directstate.whisk.preview.BlockSnapshot
import kotlin.math.abs
import org.bukkit.block.BlockFace
import org.bukkit.util.BlockVector
import org.bukkit.util.Vector

// X/Y/Z のズレやスタック数
internal data class BlockOffset(
    val x: Int,
    val y: Int,
    val z: Int,
) {
  operator fun plus(other: BlockOffset): BlockOffset =
      BlockOffset(x + other.x, y + other.y, z + other.z)

  operator fun times(scale: Int): BlockOffset = BlockOffset(x * scale, y * scale, z * scale)

  fun toIntArray(): IntArray = intArrayOf(x, y, z)

  companion object {
    val ZERO = BlockOffset(0, 0, 0)
  }
}

// 向き・スタック・スナップの計算まとめ
internal object WhiskGeometry {
  // 向いてる方向に一番近い軸の単位ベクトルを返す
  fun dominantLookDirection(lookVector: Vector): BlockOffset {
    val absX = abs(lookVector.x)
    val absY = abs(lookVector.y)
    val absZ = abs(lookVector.z)
    return when {
      absY >= absX && absY >= absZ -> BlockOffset(0, if (lookVector.y >= 0) 1 else -1, 0)
      absX >= absZ -> BlockOffset(if (lookVector.x >= 0) 1 else -1, 0, 0)
      else -> BlockOffset(0, 0, if (lookVector.z >= 0) 1 else -1)
    }
  }

  // スタックの貼り付け先一覧（元位置の 0,0,0 は抜く）
  fun computeStackOffsets(
      stackCount: BlockOffset,
      sizeX: Int,
      sizeY: Int,
      sizeZ: Int,
  ): List<BlockOffset> {
    val offsets = ArrayList<BlockOffset>()
    val signX = Integer.signum(stackCount.x)
    val signY = Integer.signum(stackCount.y)
    val signZ = Integer.signum(stackCount.z)
    for (ix in 0..abs(stackCount.x)) {
      for (iy in 0..abs(stackCount.y)) {
        for (iz in 0..abs(stackCount.z)) {
          if (ix == 0 && iy == 0 && iz == 0) continue
          offsets.add(
              BlockOffset(
                  ix * signX * sizeX,
                  iy * signY * sizeY,
                  iz * signZ * sizeZ,
              ),
          )
        }
      }
    }
    return offsets
  }

  // クリックした面にぴったり付けるオフセットを計算
  fun computeSingleSnapOffset(
      snapshot: BlockSnapshot,
      target: BlockVector,
      clickedFace: BlockFace?,
  ): BlockOffset {
    var placeX = target.blockX
    var placeY = target.blockY
    var placeZ = target.blockZ
    if (clickedFace != null) {
      // +面なら隣、-面ならサイズ分だけ手前に引く
      if (clickedFace.modX > 0) placeX++ else if (clickedFace.modX < 0) placeX -= snapshot.sizeX
      if (clickedFace.modY > 0) placeY++ else if (clickedFace.modY < 0) placeY -= snapshot.sizeY
      if (clickedFace.modZ > 0) placeZ++ else if (clickedFace.modZ < 0) placeZ -= snapshot.sizeZ
    }
    return BlockOffset(
        placeX - snapshot.originX,
        placeY - snapshot.originY,
        placeZ - snapshot.originZ,
    )
  }

  // スタック時にクリックしたブロックまでの回数を出す
  fun computeStackSnapCount(
      snapshot: BlockSnapshot,
      target: BlockVector,
  ): BlockOffset {
    val deltaX = target.blockX - (snapshot.originX + snapshot.sizeX / 2)
    val deltaY = target.blockY - (snapshot.originY + snapshot.sizeY / 2)
    val deltaZ = target.blockZ - (snapshot.originZ + snapshot.sizeZ / 2)
    return when {
      abs(deltaX) >= abs(deltaY) && abs(deltaX) >= abs(deltaZ) ->
          BlockOffset(deltaX / maxOf(1, snapshot.sizeX), 0, 0)
      abs(deltaY) >= abs(deltaX) && abs(deltaY) >= abs(deltaZ) ->
          BlockOffset(0, deltaY / maxOf(1, snapshot.sizeY), 0)
      else -> BlockOffset(0, 0, deltaZ / maxOf(1, snapshot.sizeZ))
    }
  }
}
