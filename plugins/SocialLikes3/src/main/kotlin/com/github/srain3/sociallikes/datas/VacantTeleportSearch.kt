package com.github.srain3.sociallikes.datas

internal const val MAX_BIOME_SEARCH_RADIUS = 2048
internal const val BIOME_SEARCH_HORIZONTAL_STEP = 32
internal const val BIOME_SEARCH_VERTICAL_STEP = 64

internal data class ChunkBounds(
    val minCX: Int,
    val maxCX: Int,
    val minCZ: Int,
    val maxCZ: Int,
) {
  fun containsChunk(cx: Int, cz: Int): Boolean = cx in minCX..maxCX && cz in minCZ..maxCZ

  fun containsBlock(x: Int, z: Int): Boolean =
      containsChunk(Math.floorDiv(x, 16), Math.floorDiv(z, 16))

  fun centerBlockX(): Int = ((minCX.toLong() + maxCX.toLong()) / 2L).toInt() * 16 + 8

  fun centerBlockZ(): Int = ((minCZ.toLong() + maxCZ.toLong()) / 2L).toInt() * 16 + 8

  fun recommendedBiomeSearchRadius(maxRadius: Int = MAX_BIOME_SEARCH_RADIUS): Int {
    val widthBlocks = (maxCX.toLong() - minCX.toLong() + 1L) * 16L
    val depthBlocks = (maxCZ.toLong() - minCZ.toLong() + 1L) * 16L
    val halfSpan = maxOf(widthBlocks, depthBlocks) / 2L
    return halfSpan.coerceIn(1L, maxRadius.toLong()).toInt()
  }
}

internal data class CandidateCoord(val x: Int, val z: Int)

internal sealed interface VacantTpOutcome {
  data class Found(val x: Int, val y: Int, val z: Int) : VacantTpOutcome

  data object BiomeNotFound : VacantTpOutcome

  data object VacantSpotNotFound : VacantTpOutcome

  data object NoFoothold : VacantTpOutcome
}

internal fun countNearbySigns(
    data: Map<Int, Map<Int, List<*>>>,
    cx: Int,
    cz: Int,
    radius: Int,
): Int {
  var count = 0
  for (x in cx - radius..cx + radius) {
    val column = data[x] ?: continue
    for (z in cz - radius..cz + radius) {
      val entries = column[z] ?: continue
      count += entries.size
    }
  }
  return count
}

private fun packBlockXZ(x: Int, z: Int): Long = (x.toLong() shl 32) or (z.toLong() and 0xFFFF_FFFFL)

internal fun searchVacantSpot(
    bounds: ChunkBounds,
    radius: Int,
    maxCount: Int,
    hasBiomeFilter: Boolean,
    signData: Map<Int, Map<Int, List<*>>>,
    randomChunk: () -> Pair<Int, Int>,
    locateBiomeNear: (originX: Int, originZ: Int, searchRadius: Int) -> CandidateCoord?,
    resolveLandingY: (x: Int, z: Int) -> Int?,
    matchesTargetBiomeAt: (x: Int, y: Int, z: Int) -> Boolean,
    maxNoBiomeAttempts: Int = 33,
    maxBiomeOriginAttempts: Int = 16,
): VacantTpOutcome {
  if (!hasBiomeFilter) {
    repeat(maxNoBiomeAttempts) {
      val (cx, cz) = randomChunk()
      if (countNearbySigns(signData, cx, cz, radius) <= maxCount) {
        val x = cx * 16 + 8
        val z = cz * 16 + 8
        val y = resolveLandingY(x, z) ?: return VacantTpOutcome.NoFoothold
        return VacantTpOutcome.Found(x, y, z)
      }
    }
    return VacantTpOutcome.VacantSpotNotFound
  }

  val searchRadius = bounds.recommendedBiomeSearchRadius()
  val origins = ArrayList<CandidateCoord>(maxBiomeOriginAttempts + 1)
  repeat(maxBiomeOriginAttempts) {
    val (cx, cz) = randomChunk()
    origins.add(CandidateCoord(cx * 16 + 8, cz * 16 + 8))
  }
  origins.add(CandidateCoord(bounds.centerBlockX(), bounds.centerBlockZ()))

  var foundAnyBiomeInBounds = false
  val visitedBlocks = HashSet<Long>()

  for (origin in origins) {
    val hit = locateBiomeNear(origin.x, origin.z, searchRadius) ?: continue
    if (!bounds.containsBlock(hit.x, hit.z)) continue
    if (!visitedBlocks.add(packBlockXZ(hit.x, hit.z))) continue
    foundAnyBiomeInBounds = true

    val cx = Math.floorDiv(hit.x, 16)
    val cz = Math.floorDiv(hit.z, 16)
    if (countNearbySigns(signData, cx, cz, radius) > maxCount) continue

    val landingY = resolveLandingY(hit.x, hit.z) ?: continue
    if (!matchesTargetBiomeAt(hit.x, landingY, hit.z)) continue
    return VacantTpOutcome.Found(hit.x, landingY, hit.z)
  }

  return if (!foundAnyBiomeInBounds) {
    VacantTpOutcome.BiomeNotFound
  } else {
    VacantTpOutcome.VacantSpotNotFound
  }
}
