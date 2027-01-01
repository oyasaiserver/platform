package icu.oyasai.games.tank

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class TankRouteTest {
  private val narrow = TankRules.spec("hago")!!
  private val light = TankRules.spec("light")!!
  private val medium = TankRules.spec("medium")!!
  private val origin = RouteCell(0, 0, 0)
  private val south = RouteCell(0, 0, 12)
  private val flat = TankTerrain { _, y, _ -> y < 0 }

  private fun complete(route: TankRoute): List<RouteCell> {
    repeat(128) {
      route.advance(16)?.let {
        return it
      }
    }
    fail("search did not stop within its total budget")
  }

  @Test
  fun `equal cost corner choices reflect with the route`() {
    fun path(sign: Int) =
        complete(TankRoute(light, origin, -135.0 * sign, RouteCell(6 * sign, 0, -6), flat))
    assertEquals(path(1).map { it.copy(x = -it.x) }, path(-1))
  }

  @Test
  fun `an obstacle on the shoulder outweighs one further away on either side`() {
    fun route(sign: Int): List<RouteCell> {
      val terrain = TankTerrain { x, y, z ->
        y < 0 || (y == 0 && z == 4 && (x == -3 * sign || x == 2 * sign))
      }
      return complete(TankRoute(light, origin, 0.0, RouteCell(4 * sign, 0, 6), terrain))
    }

    val path = route(1)
    assertEquals(11, path.size)
    assertEquals(path.map { it.copy(x = -it.x) }, route(-1))
  }

  @Test
  fun `search pauses between ticks and caches overlapping footprints`() {
    var reads = 0
    val route =
        TankRoute(medium, origin, 0.0, south) { _, y, _ ->
          reads++
          y < 0
        }
    assertNull(route.advance(0))
    assertEquals(0, reads)
    assertNull(route.advance(1))
    val first = reads
    assertTrue(first > 0)
    assertNull(route.advance(1))
    assertTrue(reads - first in 1 until first)
    val expected = (0..12).map { RouteCell(0, 0, it) }
    assertEquals(expected, complete(route))
    val done = reads
    assertEquals(expected, route.advance(1))
    assertEquals(done, reads)
  }

  @Test
  fun `per call and lifetime limits also apply on an unbounded plain`() {
    val long = TankRoute(medium, origin, 0.0, RouteCell(0, 0, 180), flat)
    assertNull(long.advance(Int.MAX_VALUE))
    assertEquals(181, complete(long).size)
    val unreachable = TankRoute(light, origin, 0.0, RouteCell(0, 0, 3000), flat)
    assertTrue(complete(unreachable).isEmpty())
  }

  @Test
  fun `raises the nose early and comes down only after the rear clears`() {
    fun obstacle(height: Int) =
        TankRoute(medium, origin, 0.0, south) { _, y, z -> y < 0 || (z == 6 && y < height) }
    val route = complete(obstacle(1))
    // 車長 6.88 なので中心の前後 3 マスに履帯がかかる。
    assertEquals((0..12).map { RouteCell(0, if (it in 3..9) 1 else 0, it) }, route)
    val wall =
        TankRoute(medium, origin, 0.0, south) { x, y, z ->
          y < 0 || (z == 6 && y < 2) || abs(x) > 2
        }
    assertTrue(complete(wall).isEmpty())
  }

  @Test
  fun `avoids head strike and unsupported drops in a narrow street`() {
    fun street(block: TankTerrain) =
        complete(
            TankRoute(medium, origin, 0.0, south) { x, y, z ->
              abs(x) > 2 || block.solid(x, y, z)
            }
        )
    assertTrue(street { _, y, z -> y < 0 || (z == 6 && y == 2) }.isEmpty())
    assertTrue(street { _, y, z -> y < 0 || (z == 6 && y == 0) || (z == -1 && y == 3) }.isEmpty())
    assertTrue(street { _, y, z -> if (z >= 5) y < -2 else y < 0 }.isEmpty())
    val down = street { _, y, z -> if (z >= 5) y < -1 else y < 0 }
    assertEquals(-1, down.last().y)
  }

  @Test
  fun `the same gap fits the narrow hull only`() {
    val gate = TankTerrain { x, y, z ->
      y < 0 || abs(x) > 5 || z !in -4..16 || (z == 6 && abs(x) > 1)
    }
    assertEquals(south, complete(TankRoute(narrow, origin, 0.0, south, gate)).last())
    // 車幅がちょうど 3 のときは、入口にわずかでも斜めに入ると接触する。
    assertTrue(complete(TankRoute(light, origin, 0.0, south, gate)).isEmpty())
    assertTrue(complete(TankRoute(medium, origin, 0.0, south, gate)).isEmpty())
  }

  @Test
  fun `blocked goal yields an approach ending before the obstacle`() {
    val route =
        TankRoute(light, origin, 0.0, south) { x, y, z ->
          y < 0 || z >= 12 || abs(x) > 2
        }
    assertTrue(complete(route).isEmpty())
    assertEquals((0..8).map { RouteCell(0, 0, it) }, route.approach())
  }

  @Test
  fun `rubble under the safety margin alone cannot lift the hull`() {
    val route =
        TankRoute(light, origin, 0.0, south) { x, y, z ->
          y < 0 || abs(x) > 2 || (x == 2 && z == 6 && y == 0)
        }
    assertEquals((0..12).map { RouteCell(0, 0, it) }, complete(route))
  }

  @Test
  fun `moving along either street is possible but turning needs extra corner room`() {
    val start = RouteCell(0, 0, -8)
    val end = RouteCell(8, 0, 0)
    fun cross(square: Int) = TankTerrain { x, y, z ->
      y < 0 ||
          abs(x) > 12 ||
          abs(z) > 12 ||
          (abs(x) > 1 && abs(z) > 1 && maxOf(abs(x), abs(z)) > square)
    }
    assertTrue(complete(TankRoute(narrow, start, 0.0, end, cross(0))).isEmpty())
    val via = complete(TankRoute(narrow, start, 0.0, end, cross(3)))
    assertEquals(start, via.first())
    assertEquals(end, via.last())
    assertTrue(origin in via)
    assertTrue(via.zipWithNext().all { (a, b) -> abs(a.x - b.x) + abs(a.z - b.z) == 1 })
  }

  @Test
  fun `rotation from the initial yaw also needs clear space`() {
    val lane = TankTerrain { x, y, _ -> y < 0 || abs(x) > 2 }
    assertTrue(complete(TankRoute(light, origin, 180.0, south, lane)).isEmpty())
    assertEquals(south, complete(TankRoute(light, origin, 360.0, south, lane)).last())
    assertEquals(
        listOf(origin),
        assertNotNull(TankRoute(light, origin, 0.0, origin, lane).advance(1)),
    )
  }
}
