package icu.oyasai.citiesskymine.road

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bukkit.Location

class RoadGeometryTest {
  private val start = Location(null, -1.0, -10.0, -3.0)
  private val end = Location(null, 2.0, 0.0, 1.0)
  private val line = listOf(start, end)

  @Test
  fun missingWaypointsAndVerticalOnlySegmentsProduceNoRoad() {
    for (points in
        listOf(
            emptyList(),
            listOf(start),
            listOf(start, start),
            listOf(start, Location(null, -1.0, 100.0, -3.0)),
        )) {
      assertTrue(RoadGeometry.computePath(points, RoadSettings()).isEmpty())
    }
  }

  @Test
  fun radiusAndTransitionBoundsAreCheckedBeforeTheStraightLineShortcut() {
    val nonFinite = listOf(Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY)
    for (radius in nonFinite + listOf(-1.0, 0.0, 1000.01)) {
      assertTrue(RoadGeometry.computePath(line, RoadSettings(radius = radius)).isEmpty())
    }
    for (transition in nonFinite + listOf(-0.01, 500.01)) {
      assertTrue(
          RoadGeometry.computePath(line, RoadSettings(transitionLength = transition)).isEmpty()
      )
    }
    for (transition in listOf(0.0, 500.0)) {
      assertTrue(RoadGeometry.computePath(line, RoadSettings(1000.0, transition)).isNotEmpty())
    }
  }

  @Test
  fun threeFourFiveSlopeUsesHorizontalDistanceAndIncludesTheShortLastStep() {
    val path = RoadGeometry.computePath(line, RoadSettings())
    assertEquals(14, path.size)
    assertEquals(PathPoint(-1.0, -10.0, -3.0, atan2(4.0, 3.0)), path.first())
    assertEquals(PathPoint(2.0, 0.0, 1.0, atan2(4.0, 3.0)), path.last())
    for (p in path) {
      // The road rises two blocks per horizontal block on a 3:4 bearing.
      val distance = hypot(p.x + 1.0, p.z + 3.0)
      assertEquals(2 * distance - 10.0, p.y, 1e-10)
      assertEquals(4 * (p.x + 1.0), 3 * (p.z + 3.0), 1e-10)
      assertEquals(atan2(4.0, 3.0), p.heading, 1e-10)
    }
    val steps = path.zipWithNext { a, b -> hypot(b.x - a.x, b.z - a.z) }
    steps.dropLast(1).forEach { assertEquals(0.4, it, 1e-10) }
    assertEquals(0.2, steps.last(), 1e-10)
  }

  @Test
  fun subDegreeBendDoesNotIntroduceAnArc() {
    val a = Location(null, -50.0, 10.0, 1.0)
    val b = Location(null, 0.0, 10.0, 1.1)
    val c = Location(null, 50.0, 10.0, 1.0)
    assertEquals(
        RoadGeometry.computePath(listOf(a, c), RoadSettings()),
        RoadGeometry.computePath(listOf(a, b, c), RoadSettings()),
    )
  }

  @Test
  fun westboundHeadingsOnOppositeSidesOfPiTakeTheShortTurn() {
    val points =
        listOf(
            Location(null, 50.0, 4.0, 0.0),
            Location(null, 0.0, 4.0, 1.0),
            Location(null, -50.0, 4.0, 0.0),
        )
    val path = RoadGeometry.computePath(points, RoadSettings(10.0, 0.0))
    assertTrue(path.any { it.z > 0.9 })
    assertTrue(path.zipWithNext().all { (a, b) -> b.x <= a.x })
    assertTrue(path.all { abs(abs(it.heading) - PI) < 0.05 })
  }

  private fun turn(sign: Int, transition: Double): List<PathPoint> {
    val points =
        listOf(
            Location(null, -30.0, 0.0, 0.0),
            Location(null, 0.0, 30.0, 0.0),
            Location(null, 0.0, 30.0, 30.0 * sign),
        )
    return RoadGeometry.computePath(points, RoadSettings(10.0, transition))
  }

  @Test
  fun withoutTransitionsTheCornerApproximatesAQuarterCircle() {
    val path = turn(1, 0.0)
    // Center (-10, 10), radius 10. Allow one sampling interval for numerical integration.
    val arc = path.filter { it.heading > 0 && it.heading < 1.5 }
    assertTrue(arc.size > 30)
    for (p in arc) assertEquals(10.0, hypot(p.x + 10, p.z - 10), 0.4)
    val mid = arc.minBy { abs(it.heading - PI / 4) }
    assertEquals(-10.0 + sqrt(50.0), mid.x, 0.4)
    assertEquals(10.0 - sqrt(50.0), mid.z, 0.4)
  }

  @Test
  fun heightAlongTheBendUsesTheNearestLegOfTheGrade() {
    val path = turn(1, 3.0)
    val uphill = path.filter { it.x < -5 && it.z > 0.1 }
    val level = path.filter { it.z > 5 && it.z < 8 }
    assertTrue(uphill.isNotEmpty() && level.isNotEmpty())
    for (p in uphill) assertEquals(30 + p.x, p.y, 1e-8)
    for (p in level) assertEquals(30.0, p.y, 1e-8)
  }

  @Test
  fun mirroredClothoidsHaveOppositeHeadingsAndTheSameElevation() {
    val left = turn(-1, 4.0)
    val right = turn(1, 4.0)
    assertEquals(left.size, right.size)
    assertTrue(right.any { it.heading in 0.001..0.02 })
    assertTrue(right.any { it.heading in 1.53..1.6 })
    left.zip(right).forEach { (l, r) ->
      assertEquals(l.x, r.x, 1e-9)
      assertEquals(l.y, r.y, 1e-9)
      assertEquals(-l.z, r.z, 1e-9)
      assertEquals(-l.heading, r.heading, 1e-9)
    }
  }

  @Test
  fun excessivelyLongTransitionsAreFittedToTheBend() {
    assertEquals(turn(1, 12.0), turn(1, 500.0))
    assertTrue(turn(1, 12.0) != turn(1, 0.0))
  }

  @Test
  fun repeatedWaypointBeforeATurnNeverProducesNonFiniteCoordinates() {
    val points =
        listOf(
            Location(null, -8.0, 4.0, 0.0),
            Location(null, 0.0, 4.0, 0.0),
            Location(null, 0.0, 4.0, 0.0),
            Location(null, 0.0, 4.0, 8.0),
        )
    val path = RoadGeometry.computePath(points, RoadSettings(2.0, 0.0))
    for (point in path) {
      assertTrue(
          point.x.isFinite() &&
              point.y.isFinite() &&
              point.z.isFinite() &&
              point.heading.isFinite(),
          "Non-finite sample after repeated waypoint: $point",
      )
    }
  }

  @Test
  fun consecutiveDuplicatesLeaveTheEntireTurnUnchanged() {
    val a = Location(null, 0.0, 2.0, -8.0)
    val b = Location(null, 0.0, 4.0, 0.0)
    val c = Location(null, 8.0, 6.0, 0.0)
    val settings = RoadSettings(2.0, 1.0)
    val expected = RoadGeometry.computePath(listOf(a, b, c), settings)
    for (points in listOf(listOf(a, a, b, c), listOf(a, b, b, b, c), listOf(a, b, c, c))) {
      assertEquals(expected, RoadGeometry.computePath(points, settings))
    }
    assertTrue(RoadGeometry.computePath(listOf(a, a, a), settings).isEmpty())
  }

  @Test
  fun verticalStepRetainsBothGradesOnEitherSideOfTheBend() {
    val points =
        listOf(
            Location(null, 0.0, 2.0, -8.0),
            Location(null, 0.0, 2.0, 0.0),
            Location(null, 0.0, 6.0, 0.0),
            Location(null, 8.0, 6.0, 0.0),
        )
    val path = RoadGeometry.computePath(points, RoadSettings(2.0, 0.0))
    assertTrue(path.any { it.x > 0.0 && it.z < -1.0 && it.y == 2.0 })
    assertTrue(path.any { it.x > 1.0 && it.z < 0.0 && it.y == 6.0 })

    val reverse = RoadGeometry.computePath(points.reversed(), RoadSettings(2.0, 0.0))
    assertTrue(reverse.isNotEmpty())
    assertTrue(
        reverse.all {
          it.x.isFinite() && it.y.isFinite() && it.z.isFinite() && it.heading.isFinite()
        }
    )
    assertEquals(6.0, reverse.first().y)
    assertEquals(2.0, reverse.last().y)
  }
}
