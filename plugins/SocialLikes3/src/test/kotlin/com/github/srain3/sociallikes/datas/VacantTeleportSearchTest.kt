package com.github.srain3.sociallikes.datas

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VacantTeleportSearchTest {
  @Test
  fun `ChunkBounds handles negative block coordinates and clamps search radius`() {
    val bounds = ChunkBounds(minCX = -1, maxCX = 1, minCZ = -1, maxCZ = 1)
    assertTrue(bounds.containsBlock(-1, -1))
    assertTrue(bounds.containsBlock(-16, -16))
    assertFalse(bounds.containsBlock(-17, 0))
    assertFalse(bounds.containsBlock(0, -17))
    assertTrue(bounds.containsBlock(31, 31))
    assertFalse(bounds.containsBlock(32, 0))
    assertEquals(24, bounds.recommendedBiomeSearchRadius())

    val hugeBounds = ChunkBounds(minCX = -500, maxCX = 500, minCZ = -500, maxCZ = 500)
    assertEquals(MAX_BIOME_SEARCH_RADIUS, hugeBounds.recommendedBiomeSearchRadius())
  }

  @Test
  fun `biome search ignores out-of-bounds hits and returns in-bounds match`() {
    val bounds = ChunkBounds(minCX = -10, maxCX = 10, minCZ = -10, maxCZ = 10)
    val hits =
        ArrayDeque(
            listOf(
                CandidateCoord(500, 0),
                CandidateCoord(64, 80),
            )
        )
    val outcome =
        searchVacantSpot(
            bounds = bounds,
            radius = 2,
            maxCount = 0,
            hasBiomeFilter = true,
            signData = emptyMap(),
            randomChunk = { 0 to 0 },
            locateBiomeNear = { _, _, _ -> hits.removeFirstOrNull() },
            resolveLandingY = { _, _ -> 70 },
            matchesTargetBiomeAt = { _, _, _ -> true },
            maxBiomeOriginAttempts = 3,
        )
    assertEquals(VacantTpOutcome.Found(64, 70, 80), outcome)
  }

  @Test
  fun `biome search skips duplicate coordinates and crowded candidates`() {
    val bounds = ChunkBounds(minCX = -10, maxCX = 10, minCZ = -10, maxCZ = 10)
    val signData = mapOf(0 to mapOf(0 to listOf("sign1", "sign2")))
    val hits =
        ArrayDeque(
            listOf(
                CandidateCoord(8, 8),
                CandidateCoord(8, 8),
                CandidateCoord(80, 80),
            )
        )
    var landingCalls = 0
    val outcome =
        searchVacantSpot(
            bounds = bounds,
            radius = 1,
            maxCount = 0,
            hasBiomeFilter = true,
            signData = signData,
            randomChunk = { 0 to 0 },
            locateBiomeNear = { _, _, _ -> hits.removeFirstOrNull() },
            resolveLandingY = { _, _ ->
              landingCalls++
              68
            },
            matchesTargetBiomeAt = { _, _, _ -> true },
            maxBiomeOriginAttempts = 4,
        )
    assertEquals(VacantTpOutcome.Found(80, 68, 80), outcome)
    assertEquals(1, landingCalls)
  }

  @Test
  fun `biome search rejects candidate whose landing Y biome does not match`() {
    val bounds = ChunkBounds(minCX = -10, maxCX = 10, minCZ = -10, maxCZ = 10)
    val hits =
        ArrayDeque(
            listOf(
                CandidateCoord(16, 16),
                CandidateCoord(48, 48),
            )
        )
    val outcome =
        searchVacantSpot(
            bounds = bounds,
            radius = 1,
            maxCount = 0,
            hasBiomeFilter = true,
            signData = emptyMap(),
            randomChunk = { 0 to 0 },
            locateBiomeNear = { _, _, _ -> hits.removeFirstOrNull() },
            resolveLandingY = { x, _ -> if (x == 16) 65 else 72 },
            matchesTargetBiomeAt = { x, y, _ -> x == 48 && y == 72 },
            maxBiomeOriginAttempts = 3,
        )
    assertEquals(VacantTpOutcome.Found(48, 72, 48), outcome)
  }

  @Test
  fun `biome search falls back to border center origin`() {
    val bounds = ChunkBounds(minCX = -4, maxCX = 4, minCZ = -4, maxCZ = 4)
    val observedOrigins = mutableListOf<Pair<Int, Int>>()
    val outcome =
        searchVacantSpot(
            bounds = bounds,
            radius = 1,
            maxCount = 0,
            hasBiomeFilter = true,
            signData = emptyMap(),
            randomChunk = { -4 to -4 },
            locateBiomeNear = { ox, oz, _ ->
              observedOrigins.add(ox to oz)
              if (ox == bounds.centerBlockX() && oz == bounds.centerBlockZ()) {
                CandidateCoord(10, 10)
              } else {
                null
              }
            },
            resolveLandingY = { _, _ -> 64 },
            matchesTargetBiomeAt = { _, _, _ -> true },
            maxBiomeOriginAttempts = 2,
        )
    assertEquals(VacantTpOutcome.Found(10, 64, 10), outcome)
    assertEquals(
        listOf(-56 to -56, -56 to -56, 8 to 8),
        observedOrigins,
    )
  }

  @Test
  fun `no-biome search returns Found cleanly on final attempt`() {
    val bounds = ChunkBounds(minCX = 0, maxCX = 10, minCZ = 0, maxCZ = 10)
    val signData = mapOf(0 to mapOf(0 to listOf("s1", "s2", "s3")))
    var call = 0
    val outcome =
        searchVacantSpot(
            bounds = bounds,
            radius = 0,
            maxCount = 0,
            hasBiomeFilter = false,
            signData = signData,
            randomChunk = {
              call++
              if (call == 33) 5 to 5 else 0 to 0
            },
            locateBiomeNear = { _, _, _ -> null },
            resolveLandingY = { _, _ -> 70 },
            matchesTargetBiomeAt = { _, _, _ -> true },
            maxNoBiomeAttempts = 33,
        )
    assertEquals(VacantTpOutcome.Found(88, 70, 88), outcome)
    assertEquals(33, call)
  }

  @Test
  fun `search returns specific failure outcomes`() {
    val bounds = ChunkBounds(minCX = -5, maxCX = 5, minCZ = -5, maxCZ = 5)
    assertEquals(
        VacantTpOutcome.BiomeNotFound,
        searchVacantSpot(
            bounds = bounds,
            radius = 1,
            maxCount = 0,
            hasBiomeFilter = true,
            signData = emptyMap(),
            randomChunk = { 0 to 0 },
            locateBiomeNear = { _, _, _ -> null },
            resolveLandingY = { _, _ -> 64 },
            matchesTargetBiomeAt = { _, _, _ -> true },
            maxBiomeOriginAttempts = 2,
        ),
    )

    val crowdedData = mapOf(0 to mapOf(0 to listOf("s1", "s2")))
    assertEquals(
        VacantTpOutcome.VacantSpotNotFound,
        searchVacantSpot(
            bounds = bounds,
            radius = 1,
            maxCount = 0,
            hasBiomeFilter = true,
            signData = crowdedData,
            randomChunk = { 0 to 0 },
            locateBiomeNear = { _, _, _ -> CandidateCoord(8, 8) },
            resolveLandingY = { _, _ -> 64 },
            matchesTargetBiomeAt = { _, _, _ -> true },
            maxBiomeOriginAttempts = 2,
        ),
    )

    assertEquals(
        VacantTpOutcome.NoFoothold,
        searchVacantSpot(
            bounds = bounds,
            radius = 1,
            maxCount = 0,
            hasBiomeFilter = false,
            signData = emptyMap(),
            randomChunk = { 0 to 0 },
            locateBiomeNear = { _, _, _ -> null },
            resolveLandingY = { _, _ -> null },
            matchesTargetBiomeAt = { _, _, _ -> true },
        ),
    )
  }
}
