package icu.oyasai.citiesskymine.rooftop

import icu.oyasai.citiesskymine.util.CuboidBounds

internal data class RooftopRequest(val preset: Preset, val density: Density, val seed: Long) {
  companion object {
    fun parse(args: Array<out String>): RooftopRequest? {
      if (args.size !in 1..3) return null
      val preset = Preset.entries.find { it.name.equals(args[0], true) } ?: return null
      val density =
          Density.entries.find { it.name.equals(args.getOrNull(1) ?: "medium", true) }
              ?: return null
      val seed = if (args.size == 3) args[2].toLongOrNull() ?: return null else 0L
      return RooftopRequest(preset, density, seed)
    }
  }
}

/** Check spans in Long before multiplication, narrowing or allocation. maxHeight is exclusive. */
internal fun CuboidBounds.roofSnapshot(minHeight: Int, maxHeight: Int, limit: Long): Roof? {
  val width = maxX.toLong() - minX + 1
  val depth = maxZ.toLong() - minZ + 1
  val height = maxY.toLong() - minY + 1
  if (width !in 1L..96L || depth !in 1L..96L || height !in 2L..32L) return null
  if (minY < minHeight || maxY >= maxHeight) return null
  val volume = Math.multiplyExact(Math.multiplyExact(width, depth), height)
  if (volume > 200_000 || (limit > 0 && volume > limit)) return null
  return Roof(width.toInt(), height.toInt(), depth.toInt(), ByteArray(volume.toInt()))
}

/**
 * Recheck every destination and each foundation column, including gaps inside equipment footprints.
 */
internal inline fun Plan.stillClear(roof: Roof, read: (Int, Int, Int) -> Byte): Boolean {
  if (floor !in 0 until roof.height - 1 || blocks.size !in 1..RooftopPlanner.MAX_BLOCKS)
      return false
  val checked = BooleanArray(roof.width * roof.depth)
  for (block in blocks) {
    if (
        block.x !in 0 until roof.width ||
            block.z !in 0 until roof.depth ||
            block.y !in floor + 1 until roof.height ||
            read(block.x, block.y, block.z) != 0.toByte()
    )
        return false
  }
  for (unit in equipment) {
    for (x in unit.x - 1..unit.x + unit.part.width) {
      for (z in unit.z - 1..unit.z + unit.part.depth) {
        if (x !in 0 until roof.width || z !in 0 until roof.depth) return false
        val index = z * roof.width + x
        if (checked[index]) continue
        checked[index] = true
        if (read(x, floor, z) != 1.toByte()) return false
        for (y in floor + 1..minOf(floor + 2, roof.height - 1)) {
          if (read(x, y, z) != 0.toByte()) return false
        }
      }
    }
  }
  for (pipe in pipes) {
    if (read(pipe.x, floor, pipe.z) != 1.toByte()) return false
    if (
        read(pipe.x, floor + 1, pipe.z) != 0.toByte() ||
            read(pipe.x, floor + 2, pipe.z) != 0.toByte()
    )
        return false
  }
  return true
}
