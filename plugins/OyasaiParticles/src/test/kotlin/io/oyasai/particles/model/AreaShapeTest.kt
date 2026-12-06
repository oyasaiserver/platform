package io.oyasai.particles.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AreaShapeTest {

  @Test
  fun `box normalizes coordinates and checks containment`() {
    val box = AreaShape.Box.of(10, 70, -5, 5, 64, -10)
    assertEquals(5, box.minX)
    assertEquals(10, box.maxX)
    assertEquals(64, box.minY)
    assertEquals(70, box.maxY)
    assertEquals(-10, box.minZ)
    assertEquals(-5, box.maxZ)

    assertTrue(box.contains(5.0, 64.0, -10.0))
    assertTrue(box.contains(10.9, 70.9, -4.1))
    assertFalse(box.contains(4.9, 65.0, -8.0))
    assertFalse(box.contains(11.1, 65.0, -8.0))
    assertEquals(7, box.maxSide())
    assertEquals(6L * 7L * 6L, box.volume())
  }

  @Test
  fun `box volume throws on long overflow`() {
    val huge =
        AreaShape.Box(-10_000_000, -10_000_000, -10_000_000, 10_000_000, 10_000_000, 10_000_000)
    assertFailsWith<ArithmeticException> { huge.volume() }
  }

  @Test
  fun `box protection points cover corners and center`() {
    val box = AreaShape.Box.of(0, 60, 0, 20, 80, 20)
    val points = box.sampleProtectionPoints(step = 10)
    assertTrue(points.contains(Triple(0, 60, 0)))
    assertTrue(points.contains(Triple(20, 80, 20)))
    assertTrue(points.contains(Triple(10, 70, 10)))
  }

  @Test
  fun `cylinder checks horizontal radius and height`() {
    val cyl = AreaShape.Cylinder.of(centerX = 0.5, centerZ = 0.5, y1 = 64, y2 = 70, radius = 5.0)
    assertTrue(cyl.contains(0.5, 65.0, 0.5))
    assertTrue(cyl.contains(5.4, 65.0, 0.5))
    assertFalse(cyl.contains(6.0, 65.0, 0.5))
    assertFalse(cyl.contains(0.5, 63.9, 0.5))
    assertFalse(cyl.contains(0.5, 71.1, 0.5))
    assertEquals(7, cyl.height())

    val points = cyl.sampleProtectionPoints(step = 4)
    assertTrue(points.any { it.second == 64 })
    assertTrue(points.any { it.second == 70 })
  }

  @Test
  fun `box and cylinder intersection detects overlap and non-overlap accurately`() {
    val boxA = AreaShape.Box.of(0, 64, 0, 10, 70, 10)
    val boxOverlap = AreaShape.Box.of(10, 68, 10, 20, 75, 20)
    val boxAdjacent = AreaShape.Box.of(11, 64, 0, 20, 70, 10)
    val boxDiffY = AreaShape.Box.of(0, 71, 0, 10, 80, 10)

    assertTrue(boxA.intersects(boxOverlap))
    assertTrue(boxOverlap.intersects(boxA))
    assertFalse(boxA.intersects(boxAdjacent))
    assertFalse(boxA.intersects(boxDiffY))

    val cylA = AreaShape.Cylinder.of(centerX = 0.5, centerZ = 0.5, y1 = 64, y2 = 70, radius = 5.0)
    val cylOverlap =
        AreaShape.Cylinder.of(centerX = 9.5, centerZ = 0.5, y1 = 66, y2 = 72, radius = 5.0)
    val cylSeparate =
        AreaShape.Cylinder.of(centerX = 11.0, centerZ = 0.5, y1 = 64, y2 = 70, radius = 5.0)
    val cylDiffY =
        AreaShape.Cylinder.of(centerX = 0.5, centerZ = 0.5, y1 = 71, y2 = 75, radius = 5.0)

    assertTrue(cylA.intersects(cylOverlap))
    assertFalse(cylA.intersects(cylSeparate))
    assertFalse(cylA.intersects(cylDiffY))

    val boxNearCorner = AreaShape.Box.of(4, 64, 4, 8, 70, 8)
    val boxOutsideCorner = AreaShape.Box.of(5, 64, 5, 8, 70, 8)
    assertTrue(boxNearCorner.intersects(cylA))
    assertTrue(cylA.intersects(boxNearCorner))
    // 中心(0.5, 0.5)から最も近い点(5.0, 5.0)までの距離^2 = 4.5^2 + 4.5^2 = 40.5 > 25.0
    assertFalse(boxOutsideCorner.intersects(cylA))
    assertFalse(cylA.intersects(boxOutsideCorner))
  }
}
