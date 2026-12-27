package icu.oyasai.citiesskymine.crowd

import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class NaturalCrowdBoundaryTest {
  private val scene = NaturalCrowdOptions(32, 24, seed = 39L)

  @Test
  fun invalidExtentsAreRejectedBeforeCreatingCandidates() {
    for ((width, depth) in
        listOf(0 to 1, 1 to 0, -1 to -1, Int.MAX_VALUE to 2, 1 to Int.MAX_VALUE)) {
      assertFailsWith<IllegalArgumentException> {
        generateNaturalCrowd(scene.copy(width = width, depth = depth))
      }
    }
  }

  @Test
  fun fractionalTargetRoundsHalfUpEvenOnASingleCell() {
    val single = scene.copy(width = 1, depth = 1, group = 3.0, gap = 4)
    val empty = generateNaturalCrowd(single.copy(density = 0.49))
    assertEquals(NaturalCrowd(emptyList(), 0, 0, 0), empty)
    val one = generateNaturalCrowd(single.copy(density = 0.5))
    assertEquals(1, one.target)
    val person = one.people.single()
    assertEquals(0 to 0, person.x to person.z)
    assertEquals(1, one.solos)
  }

  @Test
  fun aPackedAreaKeepsItsRequestedCountSeparateFromTheNumberPlaced() {
    val result =
        generateNaturalCrowd(scene.copy(width = 5, depth = 5, density = 1.0, gap = 4, group = 0.0))
    assertEquals(25, result.target)
    assertEquals(1, result.people.size)
    assertEquals(1, result.groups)
    assertEquals(1, result.solos)
  }

  @Test
  fun disablingGroupsKeepsEveryWalkerIndependentEvenWithStandingEnabled() {
    val result =
        generateNaturalCrowd(
            scene.copy(density = 0.25, group = 0.0, stand = 100.0, gap = 0, noise = 0.0)
        )
    assertEquals(192, result.people.size)
    assertEquals(result.people.size, result.solos)
    assertEquals((0 until result.solos).toSet(), result.people.map { it.group }.toSet())
  }

  @Test
  fun groupCountsReflectActualMembershipWhenSpaceRunsOut() {
    val result = generateNaturalCrowd(scene.copy(density = 1.0, group = 3.0, gap = 2))
    val members = result.people.groupingBy { it.group }.eachCount()
    assertTrue(members.values.any { it > 1 })
    assertTrue(members.values.all { it in 1..8 })
    assertTrue(result.people.size < result.target)
    assertEquals((0 until result.groups).toSet(), members.keys)
    assertEquals(members.values.count { it == 1 }, result.solos)
  }

  @Test
  fun directionLimitsSelectTheFourLocalAxesWithoutJitter() {
    val walkers = scene.copy(jitter = 0.0, stand = 0.0)
    for ((options, heading) in
        listOf(
            walkers.copy(fb = 0.0, right = 100.0) to 0.0,
            walkers.copy(fb = 0.0, right = 0.0) to PI,
            walkers.copy(fb = 100.0, forward = 100.0) to PI / 2,
            walkers.copy(fb = 100.0, forward = 0.0) to 3 * PI / 2,
        )) {
      val crowd = generateNaturalCrowd(options)
      assertTrue(crowd.people.isNotEmpty())
      for (person in crowd.people) assertEquals(heading, person.yaw, 1e-12)
    }
  }

  @Test
  fun walkingGroupsShareAHeadingWithinTheConfiguredSpread() {
    val result =
        generateNaturalCrowd(scene.copy(stand = 0.0, right = 100.0, jitter = 30.0, group = 3.0))
    val headings = result.people.map { it.yaw }
    assertTrue(headings.any { it < 0 } && headings.any { it > 0 })
    assertTrue(headings.all { abs(it) <= PI / 6 })
    val groups = result.people.groupBy { it.group }
    assertTrue(groups.values.any { it.size > 1 })
    for (group in groups.values) assertEquals(1, group.map { it.yaw }.distinct().size)
  }

  @Test
  fun standingPairsLeaveTheirSharedMiddleCellEmpty() {
    val result =
        generateNaturalCrowd(scene.copy(group = 1.5, density = 0.65, gap = 0, stand = 100.0))
    val occupied = result.people.map { it.x to it.z }.toSet()
    val pairs = result.people.groupBy { it.group }.values.filter { it.size == 2 }
    assertTrue(pairs.isNotEmpty())
    for ((a, b) in pairs) {
      val dx = abs(a.x - b.x)
      val dz = abs(a.z - b.z)
      assertTrue(dx == 2 && dz == 0 || dx == 0 && dz == 2)
      val middle = (a.x + b.x) / 2 to (a.z + b.z) / 2
      assertTrue(middle !in occupied)
    }
  }

  @Test
  fun standingGroupsFaceTheirCommonCenter() {
    val result = generateNaturalCrowd(scene.copy(group = 3.0, stand = 100.0, gap = 0))
    val groups = result.people.groupBy { it.group }.values.filter { it.size >= 3 }
    assertTrue(groups.isNotEmpty())
    for (group in groups) {
      val centerX = group.map { it.x }.average()
      val centerZ = group.map { it.z }.average()
      for (person in group) {
        val dx = centerX - person.x
        val dz = centerZ - person.z
        if (dx == 0.0 && dz == 0.0) continue
        // The vector toward the center must be parallel to the heading and point the same way.
        assertEquals(0.0, dx * sin(person.yaw) - dz * cos(person.yaw), 1e-10)
        assertTrue(dx * cos(person.yaw) + dz * sin(person.yaw) > 0)
      }
    }
  }

  @Test
  fun scaleChangesPlacementOnlyWhenNoiseIsEnabled() {
    val flat = scene.copy(noise = 0.0, scale = 3.0)
    assertEquals(generateNaturalCrowd(flat), generateNaturalCrowd(flat.copy(scale = 48.0)))
    val textured = flat.copy(noise = 1.0)
    fun positions(options: NaturalCrowdOptions) =
        generateNaturalCrowd(options).people.map { it.x to it.z }
    assertNotEquals(positions(textured), positions(textured.copy(scale = 48.0)))
  }

  @Test
  fun concurrentGenerationsDoNotShareRandomOrOccupancyState() {
    val inputs = listOf(Long.MIN_VALUE, -1L, 0L, Long.MAX_VALUE).map { scene.copy(seed = it) }
    val expected = inputs.map(::generateNaturalCrowd)
    assertEquals(inputs.size, expected.distinct().size)
    val executor = Executors.newFixedThreadPool(4)
    try {
      val calls =
          List(3) { inputs }.flatten().map { options -> Callable { generateNaturalCrowd(options) } }
      val results = executor.invokeAll(calls, 30, TimeUnit.SECONDS)
      assertEquals(expected + expected + expected, results.map { it.get() })
    } finally {
      executor.shutdownNow()
    }
  }
}
