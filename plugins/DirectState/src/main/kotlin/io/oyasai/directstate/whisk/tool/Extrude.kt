package io.oyasai.directstate.whisk.tool

import io.oyasai.directstate.whisk.preview.BlockSnapshot
import io.oyasai.directstate.whisk.selection.BlockOffset
import java.util.ArrayDeque
import org.bukkit.block.BlockFace
import org.bukkit.util.BlockVector

// 押し出し・削り取り（クリック面と同一平面上の露出連結ブロックを BFS で収集する）
internal object Extrude {
  fun collectSurface(
      startX: Int,
      startY: Int,
      startZ: Int,
      face: BlockFace,
      minY: Int,
      maxY: Int,
      maxBlocks: Int,
      maxRadius: Int,
      matchesInitial: (x: Int, y: Int, z: Int) -> Boolean,
      isFrontExposed: (frontX: Int, frontY: Int, frontZ: Int) -> Boolean,
  ): List<BlockVector> {
    val faceX = face.modX
    val faceY = face.modY
    val faceZ = face.modZ
    if (faceX == 0 && faceY == 0 && faceZ == 0) return emptyList()
    if (!matchesInitial(startX, startY, startZ)) return emptyList()
    if (!isFrontExposed(startX + faceX, startY + faceY, startZ + faceZ)) return emptyList()

    // クリック面に垂直な 4 方向へだけ広げる
    val planeNeighbors =
        when {
          faceX != 0 ->
              listOf(
                  BlockOffset(0, 1, 0),
                  BlockOffset(0, -1, 0),
                  BlockOffset(0, 0, 1),
                  BlockOffset(0, 0, -1),
              )
          faceY != 0 ->
              listOf(
                  BlockOffset(1, 0, 0),
                  BlockOffset(-1, 0, 0),
                  BlockOffset(0, 0, 1),
                  BlockOffset(0, 0, -1),
              )
          else ->
              listOf(
                  BlockOffset(1, 0, 0),
                  BlockOffset(-1, 0, 0),
                  BlockOffset(0, 1, 0),
                  BlockOffset(0, -1, 0),
              )
        }

    val radiusSq = maxRadius.toLong() * maxRadius.toLong()
    val visited = HashSet<Long>()
    val queue = ArrayDeque<BlockVector>()
    val collected = ArrayList<BlockVector>()

    visited.add(BlockSnapshot.pack(startX, startY, startZ))
    queue.add(BlockVector(startX, startY, startZ))

    while (queue.isNotEmpty() && collected.size < maxBlocks) {
      val current = queue.poll()
      val currentX = current.blockX
      val currentY = current.blockY
      val currentZ = current.blockZ
      collected.add(current)

      for (step in planeNeighbors) {
        val nextX = currentX + step.x
        val nextY = currentY + step.y
        val nextZ = currentZ + step.z
        if (nextY !in minY..maxY) continue

        val deltaX = (nextX - startX).toLong()
        val deltaY = (nextY - startY).toLong()
        val deltaZ = (nextZ - startZ).toLong()
        if (deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ > radiusSq) continue

        val key = BlockSnapshot.pack(nextX, nextY, nextZ)
        if (!visited.add(key)) continue
        if (!matchesInitial(nextX, nextY, nextZ)) continue
        if (!isFrontExposed(nextX + faceX, nextY + faceY, nextZ + faceZ)) continue

        queue.add(BlockVector(nextX, nextY, nextZ))
      }
    }
    return collected
  }
}
