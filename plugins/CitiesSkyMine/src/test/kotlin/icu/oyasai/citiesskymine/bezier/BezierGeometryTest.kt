package icu.oyasai.citiesskymine.bezier

import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import org.bukkit.Location

class BezierGeometryTest {
  private val start = Location(null, -4.0, 12.0, 8.0)
  private val end = Location(null, 8.0, -4.0, -8.0)

  private fun assertPoint(expected: Location, actual: Location) {
    assertEquals(expected.x, actual.x, 1e-9)
    assertEquals(expected.y, actual.y, 1e-9)
    assertEquals(expected.z, actual.z, 1e-9)
  }

  @Test
  fun endpointsReturnIndependentLocationsWithoutMovingTheControls() {
    val points = listOf(start, Location(null, 3.0, 2.0, -1.0), end)
    val first = BezierGeometry.evaluate(points, 0.0)
    val last = BezierGeometry.evaluate(points, 1.0)
    assertPoint(start, first)
    assertPoint(end, last)
    assertNotSame(start, first)
    assertNotSame(end, last)
    first.x = 123.0
    last.y = 123.0
    assertEquals(-4.0, start.x)
    assertEquals(-4.0, end.y)
  }

  @Test
  fun aSinglePointAndRepeatedControlsYieldTheSameConstantCurve() {
    for (n in listOf(1, 2, 7)) {
      val controls = List(n) { start }
      for (t in listOf(0.0, 0.37, 1.0)) assertPoint(start, BezierGeometry.evaluate(controls, t))
    }
  }

  @Test
  fun linearSegmentInterpolatesElevationAcrossZero() {
    val points = listOf(start, end)
    assertPoint(Location(null, -1.0, 8.0, 4.0), BezierGeometry.evaluate(points, 0.25))
    assertPoint(Location(null, 5.0, 0.0, -4.0), BezierGeometry.evaluate(points, 0.75))
  }

  @Test
  fun quadraticApexIsHalfwayToTheRaisedControl() {
    val points =
        listOf(
            Location(null, -4.0, 2.0, 0.0),
            Location(null, 0.0, 18.0, -10.0),
            Location(null, 4.0, 2.0, 0.0),
        )
    assertPoint(Location(null, 0.0, 10.0, -5.0), BezierGeometry.evaluate(points, 0.5))
  }

  @Test
  fun reversingACubicAndItsParameterPreservesThePoint() {
    val points = listOf(start, Location(null, 9.0, 0.0, -19.0), Location(null, 9.0, 7.0, 3.5), end)
    for (i in 0..40) {
      val t = i / 40.0
      assertPoint(
          BezierGeometry.evaluate(points, t),
          BezierGeometry.evaluate(points.asReversed(), 1 - t),
      )
    }
  }

  @Test
  fun quarticEndControlHasFourthPowerWeight() {
    // Only the last X and the first Z are nonzero. Their Bernstein weights are t⁴ and (1-t)⁴.
    val points =
        List(5) { i -> Location(null, if (i == 4) 16.0 else 0.0, 4.0, if (i == 0) -8.0 else 0.0) }
    for (t in listOf(0.01, 0.25, 0.5, 0.88, 0.99)) {
      assertPoint(
          Location(null, 16.0 * t.pow(4), 4.0, -8.0 * (1 - t).pow(4)),
          BezierGeometry.evaluate(points, t),
      )
    }
  }
}
