package io.oyasai.directstate.whisk.selection

import io.oyasai.directstate.whisk.preview.BlockSnapshot
import java.util.ArrayDeque
import org.bukkit.World
import org.bukkit.util.BlockVector

// 26近傍をBFSして同じブロックを広げて選ぶ（Ctrl/Shift + 中クリック）
internal object MagicSelector {
  data class Result(val mask: Set<Long>, val min: BlockVector, val max: BlockVector)

  fun expand(
      world: World,
      start: BlockVector,
      radius: Int,
      maxBlocks: Int,
      existingMask: Set<Long>?,
      existingMin: BlockVector?,
      existingMax: BlockVector?,
  ): Result? {
    val startX = start.blockX
    val startY = start.blockY
    val startZ = start.blockZ
    val targetMaterial = world.getBlockAt(startX, startY, startZ).type
    if (targetMaterial.isAir) return null

    val radiusSquared = radius.toLong() * radius.toLong()
    val worldMinY = world.minHeight
    val worldMaxY = world.maxHeight - 1

    // すでに選択があればそこに足す
    val extending = !existingMask.isNullOrEmpty() && existingMin != null && existingMax != null
    val selectedBlocks = if (extending) HashSet(existingMask) else HashSet()
    var minX = if (extending) existingMin.blockX else startX
    var minY = if (extending) existingMin.blockY else startY
    var minZ = if (extending) existingMin.blockZ else startZ
    var maxX = if (extending) existingMax.blockX else startX
    var maxY = if (extending) existingMax.blockY else startY
    var maxZ = if (extending) existingMax.blockZ else startZ

    val startKey = BlockSnapshot.pack(startX, startY, startZ)
    selectedBlocks.add(startKey)
    val visitedBlocks = HashSet<Long>().apply { add(startKey) }
    val queue = ArrayDeque<BlockVector>().apply { add(start) }

    while (queue.isNotEmpty() && selectedBlocks.size < maxBlocks) {
      val current = queue.poll()
      val currentX = current.blockX
      val currentY = current.blockY
      val currentZ = current.blockZ

      minX = minOf(minX, currentX)
      minY = minOf(minY, currentY)
      minZ = minOf(minZ, currentZ)
      maxX = maxOf(maxX, currentX)
      maxY = maxOf(maxY, currentY)
      maxZ = maxOf(maxZ, currentZ)

      for (dy in -1..1) {
        val nextY = currentY + dy
        if (nextY !in worldMinY..worldMaxY) continue

        for (dz in -1..1) {
          val nextZ = currentZ + dz
          for (dx in -1..1) {
            if (dx == 0 && dy == 0 && dz == 0) continue
            if (selectedBlocks.size >= maxBlocks) break

            val nextX = currentX + dx
            if (!isWithinSphere(nextX, nextY, nextZ, startX, startY, startZ, radiusSquared))
                continue

            val key = BlockSnapshot.pack(nextX, nextY, nextZ)
            if (
                visitedBlocks.add(key) &&
                    world.getBlockAt(nextX, nextY, nextZ).type == targetMaterial
            ) {
              selectedBlocks.add(key)
              queue.add(BlockVector(nextX, nextY, nextZ))
            }
          }
        }
      }
    }

    return Result(
        mask = selectedBlocks,
        min = BlockVector(minX, minY, minZ),
        max = BlockVector(maxX, maxY, maxZ),
    )
  }

  private fun isWithinSphere(
      x: Int,
      y: Int,
      z: Int,
      centerX: Int,
      centerY: Int,
      centerZ: Int,
      radiusSquared: Long,
  ): Boolean {
    val dx = (x - centerX).toLong()
    val dy = (y - centerY).toLong()
    val dz = (z - centerZ).toLong()
    return dx * dx + dy * dy + dz * dz <= radiusSquared
  }
}
