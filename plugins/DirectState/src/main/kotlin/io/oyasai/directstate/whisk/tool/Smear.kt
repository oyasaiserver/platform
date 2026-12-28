package io.oyasai.directstate.whisk.tool

import io.oyasai.directstate.whisk.preview.BlockSnapshot
import io.oyasai.directstate.whisk.selection.BlockOffset
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import org.bukkit.util.BlockVector

// スメア（選択範囲を指定方向へ引き伸ばす）の計算
internal object Smear {
  data class Bounds(
      val originX: Int,
      val originY: Int,
      val originZ: Int,
      val sizeX: Int,
      val sizeY: Int,
      val sizeZ: Int,
  ) {
    val volume: Long
      get() = sizeX.toLong() * sizeY.toLong() * sizeZ.toLong()
  }

  // 0 から対称に丸める（正負の引き伸ばし方向でズレが出ないようにする）
  fun symmetricRound(value: Double): Int =
      if (value >= 0.0) floor(value + 0.5).toInt() else ceil(value - 0.5).toInt()

  fun computeBounds(
      originX: Int,
      originY: Int,
      originZ: Int,
      sizeX: Int,
      sizeY: Int,
      sizeZ: Int,
      offset: BlockOffset,
  ): Bounds {
    val minX = originX + minOf(0, offset.x)
    val minY = originY + minOf(0, offset.y)
    val minZ = originZ + minOf(0, offset.z)
    val maxX = originX + sizeX - 1 + maxOf(0, offset.x)
    val maxY = originY + sizeY - 1 + maxOf(0, offset.y)
    val maxZ = originZ + sizeZ - 1 + maxOf(0, offset.z)
    return Bounds(minX, minY, minZ, maxX - minX + 1, maxY - minY + 1, maxZ - minZ + 1)
  }

  // クリックした面の隣ブロックまで引き伸ばすオフセットを算出する
  fun computeSnapOffset(
      snapshot: BlockSnapshot,
      target: BlockVector,
      clickedFace: BlockFace?,
  ): BlockOffset {
    val adjacentX = target.blockX + (clickedFace?.modX ?: 0)
    val adjacentY = target.blockY + (clickedFace?.modY ?: 0)
    val adjacentZ = target.blockZ + (clickedFace?.modZ ?: 0)

    val minX = snapshot.originX
    val minY = snapshot.originY
    val minZ = snapshot.originZ
    val maxX = minX + snapshot.sizeX - 1
    val maxY = minY + snapshot.sizeY - 1
    val maxZ = minZ + snapshot.sizeZ - 1

    val offsetX =
        when {
          adjacentX < minX -> adjacentX - minX
          adjacentX > maxX -> adjacentX - maxX
          else -> 0
        }
    val offsetY =
        when {
          adjacentY < minY -> adjacentY - minY
          adjacentY > maxY -> adjacentY - maxY
          else -> 0
        }
    val offsetZ =
        when {
          adjacentZ < minZ -> adjacentZ - minZ
          adjacentZ > maxZ -> adjacentZ - maxZ
          else -> 0
        }
    return BlockOffset(offsetX, offsetY, offsetZ)
  }

  // プレビュー用の引き伸ばし後スナップショットを組み立てる（障害物に当たったレイはそこで止める）
  fun buildPreviewSnapshot(
      snapshot: BlockSnapshot,
      offset: BlockOffset,
      ignoreAir: Boolean,
      sourceMask: Set<Long>?,
      isObstacle: (worldX: Int, worldY: Int, worldZ: Int) -> Boolean,
      maxVolume: Long,
  ): BlockSnapshot? {
    if (snapshot.isHugeSampled) return null
    val steps = maxOf(abs(offset.x), abs(offset.y), abs(offset.z))
    if (steps == 0) return null

    val bounds =
        computeBounds(
            snapshot.originX,
            snapshot.originY,
            snapshot.originZ,
            snapshot.sizeX,
            snapshot.sizeY,
            snapshot.sizeZ,
            offset,
        )
    if (bounds.volume <= 0 || bounds.volume > maxVolume) return null

    val totalVoxels = bounds.volume.toInt()
    val airData = Bukkit.createBlockData(Material.AIR)
    val blocks = Array<BlockData>(totalVoxels) { airData }
    val blockEntities = arrayOfNulls<Any>(totalVoxels)
    val nearestDistanceSq = IntArray(totalVoxels) { Int.MAX_VALUE }

    val sourceEndX = snapshot.originX + snapshot.sizeX
    val sourceEndY = snapshot.originY + snapshot.sizeY
    val sourceEndZ = snapshot.originZ + snapshot.sizeZ

    for (localY in 0 until snapshot.sizeY) {
      val sourceY = snapshot.originY + localY
      for (localZ in 0 until snapshot.sizeZ) {
        val sourceZ = snapshot.originZ + localZ
        for (localX in 0 until snapshot.sizeX) {
          val sourceX = snapshot.originX + localX
          if (sourceMask != null && BlockSnapshot.pack(sourceX, sourceY, sourceZ) !in sourceMask)
              continue

          val blockData = snapshot.get(localX, localY, localZ)
          if (ignoreAir && blockData.material.isAir) continue
          val blockEntity = snapshot.getBlockEntity(localX, localY, localZ)

          for (step in 1..steps) {
            val targetX = sourceX + symmetricRound(step.toDouble() * offset.x / steps)
            val targetY = sourceY + symmetricRound(step.toDouble() * offset.y / steps)
            val targetZ = sourceZ + symmetricRound(step.toDouble() * offset.z / steps)

            val insideSource =
                if (sourceMask != null) {
                  BlockSnapshot.pack(targetX, targetY, targetZ) in sourceMask
                } else {
                  targetX in snapshot.originX until sourceEndX &&
                      targetY in snapshot.originY until sourceEndY &&
                      targetZ in snapshot.originZ until sourceEndZ
                }
            if (insideSource) continue

            // 空気を上書き塗りする設定でない限り、障害物ブロックに当たったらその先へ伸ばさない
            if ((!blockData.material.isAir || ignoreAir) && isObstacle(targetX, targetY, targetZ)) {
              break
            }

            val outX = targetX - bounds.originX
            val outY = targetY - bounds.originY
            val outZ = targetZ - bounds.originZ
            if (
                outX !in 0 until bounds.sizeX ||
                    outY !in 0 until bounds.sizeY ||
                    outZ !in 0 until bounds.sizeZ
            ) {
              continue
            }

            val deltaX = targetX - sourceX
            val deltaY = targetY - sourceY
            val deltaZ = targetZ - sourceZ
            val distanceSq = deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ
            val index = (outY * bounds.sizeZ + outZ) * bounds.sizeX + outX
            if (distanceSq < nearestDistanceSq[index]) {
              nearestDistanceSq[index] = distanceSq
              blocks[index] = blockData
              blockEntities[index] = blockEntity
            }
          }
        }
      }
    }

    return BlockSnapshot.fromRaw(
        bounds.originX,
        bounds.originY,
        bounds.originZ,
        bounds.sizeX,
        bounds.sizeY,
        bounds.sizeZ,
        blocks,
        blockEntities,
        0,
    )
  }
}
