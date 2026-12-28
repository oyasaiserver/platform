package io.oyasai.anybuilder

import io.oyasai.anybuilder.carbuilder2.presentation.*
import io.oyasai.anybuilder.network.filterBundle
import io.oyasai.anybuilder.network.shouldDropMetadata
import io.oyasai.anybuilder.runtime.EntityRuntime
import kotlin.test.*
import org.bukkit.util.Vector
import org.joml.Vector3f

class CarRenderTest {
  @Test
  fun rotationsPreservePrecisionAndOrder() {
    val v = Vector3f(-1.25f, 0.45f, 3.87f)
    for (x in listOf(-1.1, -0.0, 0.0, 0.025, 5.0)) for (y in listOf(-3.2, -0.0, 0.0, 0.125, 4.25)) {
      val rotation = PartRotation(x.toFloat(), y.toFloat())
      assertEquals(
          Vector3f(v).rotateX(x.toFloat()).rotateY(y.toFloat()),
          rotation.rotate(Vector3f(v)),
      )
      assertEquals(Vector3f(v).rotateY(y.toFloat()), rotation.rotateY(Vector3f(v)))
      val wheel = WheelRotation(x, y)
      val expected = Vector(v.x.toDouble(), v.y.toDouble(), v.z.toDouble()).rotateAroundX(x)
      for (front in listOf(false, true)) {
        if (front) expected.rotateAroundY(y)
        val actual = wheel.rotate(v, front)
        assertEquals(expected.x, actual.x)
        assertEquals(expected.y, actual.y)
        assertEquals(expected.z, actual.z)
      }
    }
  }

  @Test
  fun poseChanges() {
    val s = CarRenderState()
    val offset = Vector()
    assertTrue(s.updateBody(0f, 0f))
    assertFalse(s.updateBody(0f, 0f))
    assertTrue(s.updateBody(0f, 1f))
    assertTrue(s.updateBody(1f, 1f))
    assertEquals(WheelUpdate.ALL, s.updateWheels(0f, 0.0, 0.0, offset))
    assertEquals(WheelUpdate.NONE, s.updateWheels(0f, 0.0, 0.0, offset))
    assertEquals(WheelUpdate.FRONT, s.updateWheels(0f, 0.0, 0.1, offset))
    assertEquals(WheelUpdate.ALL, s.updateWheels(0f, 0.1, 0.1, offset))
    assertTrue(s.updateLamps(0f, 0f, 0f, offset, offset))
    assertFalse(s.updateLamps(0f, 0f, 0f, offset, offset))
    offset.x = 1e-9
    assertTrue(s.updateLamps(0f, 0f, 0f, offset, offset))
    assertEquals(WheelUpdate.ALL, s.updateWheels(0f, 0.1, 0.1, offset))
    s.invalidate()
    assertTrue(s.updateBody(1f, 1f))
    try {
      EntityRuntime.rotation = EntityRuntime.Rotation.LEGACY
      assertTrue(s.updateBody(1f, 1f))
    } finally {
      EntityRuntime.rotation = EntityRuntime.Rotation.OPTIMIZED
    }
  }

  @Test
  fun fallbackRotationCadenceThrottlesContinuousTurnAndFlushesOnStop() {
    val s = CarRenderState()
    // First angle flushes immediately
    assertTrue(s.shouldFlushFallbackBody(0f, 0f, bodyChanged = true, cadence = 4))
    // Tiny angle within same quantized byte (360/256 = 1.40625 deg) is skipped completely
    assertFalse(s.shouldFlushFallbackBody(0.2f, 0f, bodyChanged = true, cadence = 4))
    // Continuous turning flushes once every 4 ticks
    assertFalse(s.shouldFlushFallbackBody(5f, 0f, bodyChanged = true, cadence = 4))
    assertFalse(s.shouldFlushFallbackBody(10f, 0f, bodyChanged = true, cadence = 4))
    assertFalse(s.shouldFlushFallbackBody(15f, 0f, bodyChanged = true, cadence = 4))
    assertTrue(s.shouldFlushFallbackBody(20f, 0f, bodyChanged = true, cadence = 4))
    // Deferred angle flushes immediately when turning stops
    assertFalse(s.shouldFlushFallbackBody(25f, 0f, bodyChanged = true, cadence = 4))
    assertTrue(s.shouldFlushFallbackBody(25f, 0f, bodyChanged = false, cadence = 4))
    assertFalse(s.shouldFlushFallbackBody(25f, 0f, bodyChanged = false, cadence = 4))

    // Wheel cadence merges FRONT + ALL and flushes on stop
  }

  @Test
  fun networkModes() {
    val dropped = listOf(emptyList(), listOf(3), listOf(0, 2), listOf(1, 2, 3))
    for ((mode, ticks) in dropped.withIndex()) {
      for (tick in 0..3) {
        assertFalse(shouldDropMetadata(mode, tick) { null })
        assertFalse(shouldDropMetadata(mode, tick) { 2 })
        for (id in listOf(0, 11, 13, 20, 22)) assertEquals(
            tick in ticks,
            shouldDropMetadata(mode, tick) { id },
        )
      }
    }
  }

  @Test
  fun bundleOrderAndCounts() {
    val packets = listOf(1, 2, 3, 4)
    assertNull(filterBundle(packets) { false })
    assertEquals(emptyList(), filterBundle(packets) { true })
    val seen = mutableListOf<Int>()
    assertEquals(
        listOf(1, 3),
        filterBundle(packets) {
          seen.add(it)
          it % 2 == 0
        },
    )
    assertEquals(packets, seen)
  }
}
