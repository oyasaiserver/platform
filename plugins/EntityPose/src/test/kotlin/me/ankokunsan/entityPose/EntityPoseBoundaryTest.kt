package me.ankokunsan.entityPose

import java.lang.reflect.Proxy
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

/** Only supply Bukkit inputs. In particular, never replace Location's distance calculation. */
private inline fun <reified T> fixture(crossinline read: (String) -> Any?): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { self, method, args
      ->
      when (method.name) {
        "equals" -> self === args?.firstOrNull()
        "hashCode" -> System.identityHashCode(self)
        "toString" -> T::class.java.simpleName
        else -> read(method.name)
      }
    } as T

private fun world(): World = fixture { method ->
  check(method == "getSpawnLocation") { method }
  Location(null, -16.25, 64.0, 13.75)
}

class ScaffoldBoundaryTest {
  private fun player(id: Long = 1, op: Boolean = false): Player = fixture { method ->
    when (method) {
      "isOp" -> op
      "getUniqueId" -> UUID(0, id)
      else -> error(method)
    }
  }

  private fun protectedAt(
      x: Int,
      z: Int,
      radius: Int = 4,
      otherWorld: Boolean = false,
      op: Boolean = false,
      operators: Boolean = true,
  ): Boolean {
    val primary = world()
    val secondary = world()
    val server =
        fixture<Server> { method ->
          when (method) {
            "getOperators" -> if (operators) setOf(player(2, op = true)) else emptySet<Player>()
            "getWorlds" -> listOf(primary, secondary)
            "getSpawnRadius" -> radius
            else -> error(method)
          }
        }
    val block =
        fixture<Block> { method ->
          when (method) {
            "getX" -> x
            "getZ" -> z
            "getWorld" -> if (otherWorld) secondary else primary
            else -> error(method)
          }
        }
    return AirBlock.isSpawnProtected(player(op = op), block, server)
  }

  @Test
  fun squareProtectionIncludesAllFourCornersAroundFlooredSpawnCoordinates() {
    for (x in listOf(-21, -13)) for (z in listOf(9, 17)) assertTrue(protectedAt(x, z))
  }

  @Test
  fun oneBlockPastAnyEdgeIsOutsideTheProtectedSquare() {
    for (x in listOf(-22, -12)) assertFalse(protectedAt(x, 13))
    for (z in listOf(8, 18)) assertFalse(protectedAt(-17, z))
  }

  @Test
  fun nonPositiveRadiusDoesNotProtectEvenTheSpawnBlock() {
    assertTrue(protectedAt(-17, 13, 1))
    assertFalse(protectedAt(-17, 13, 0))
    assertFalse(protectedAt(-17, 13, -1))
  }

  @Test
  fun primaryWorldRuleDoesNotExtendToTheSameCoordinatesInAnotherWorld() {
    assertTrue(protectedAt(-17, 13))
    assertFalse(protectedAt(-17, 13, otherWorld = true))
  }

  @Test
  fun spawnProtectionRequiresAnOperatorListAndANonOperatorPlayer() {
    assertTrue(protectedAt(-17, 13))
    assertFalse(protectedAt(-17, 13, op = true))
    assertFalse(protectedAt(-17, 13, operators = false))
  }

  @Test
  fun exactHorizontalThresholdReleasesTheScaffoldRegardlessOfHeight() {
    val center = Location(null, 0.0, -32.0, 0.0)
    assertFalse(AirBlock.hasLeftScaffold(Location(null, Math.nextDown(1.1), 310.0, 0.0), center))
    assertTrue(AirBlock.hasLeftScaffold(Location(null, 0.0, -32.0, -1.1), center))
  }

  @Test
  fun diagonalMovementUsesDistanceFromTheActualCenter() {
    val center = Location(null, -15.5, 123.0, 7.5)
    assertFalse(AirBlock.hasLeftScaffold(center.clone().add(0.75, 0.0, -0.75), center))
    assertTrue(AirBlock.hasLeftScaffold(center.clone().add(0.8, 0.0, -0.8), center))
  }

  @Test
  fun cleanupOnLeaveIsIdempotentAndIsolatesOtherPlayers() {
    val one = player(10)
    val two = player(20)
    try {
      AirBlock.setStatus(one, true)
      AirBlock.setStatus(two, true)
      assertTrue(AirBlock.isEnabled(player(10)))
      repeat(2) { AirBlock.cleanup(one.uniqueId) }
      assertFalse(AirBlock.isEnabled(player(10)))
      assertTrue(AirBlock.isEnabled(two))
      AirBlock.cleanupAll()
      assertFalse(AirBlock.isEnabled(two))
    } finally {
      AirBlock.cleanup(one.uniqueId)
      AirBlock.cleanup(two.uniqueId)
    }
  }
}

class SettingBoundaryTest {
  private val gui = GUIClick()

  private fun outsideRange(dx: Double, dy: Double, dz: Double): Boolean {
    val current = world()
    val player =
        fixture<Player> { method ->
          when (method) {
            "getWorld" -> current
            "getLocation" -> Location(current, 0.0, 0.0, 0.0)
            else -> error(method)
          }
        }
    val target =
        fixture<Entity> { method ->
          when (method) {
            "getWorld" -> current
            "getLocation" -> Location(current, dx, dy, dz)
            else -> error(method)
          }
        }
    return gui.outsideSettingRange(target, player)
  }

  @Test
  fun anotherWorldIsRejectedBeforeFetchingLocations() {
    val other = world()
    val current = world()
    val target =
        fixture<Entity> {
          check(it == "getWorld")
          other
        }
    val player =
        fixture<Player> {
          check(it == "getWorld")
          current
        }
    assertTrue(gui.outsideSettingRange(target, player))
  }

  @Test
  fun sixBlocksIsTheLastAllowedDistanceIncludingVerticalMovement() {
    assertFalse(outsideRange(0.0, -6.0, 0.0))
    assertTrue(outsideRange(0.0, Math.nextUp(6.0), 0.0))
  }

  @Test
  fun threeAxisDistanceUsesASphereRatherThanABox() {
    assertFalse(outsideRange(2.0, 4.0, -4.0))
    assertTrue(outsideRange(2.0, 4.0, -4.01))
  }

  @Test
  fun repeatedIncreasesAndDecreasesPreserveDecimalTenths() {
    var scale = 0.3
    for (step in 4..30) {
      scale = gui.increaseScale(scale)
      assertEquals(step / 10.0, scale)
    }
    for (step in 29 downTo 3) {
      scale = gui.decreaseScale(scale)
      assertEquals(step / 10.0, scale)
    }
  }

  @Test
  fun controlsStopAtTheMinimumAndMaximumEvenFromFractionalValues() {
    assertEquals(3.0, gui.increaseScale(2.97))
    assertEquals(3.0, gui.increaseScale(3.0))
    assertEquals(0.3, gui.decreaseScale(0.34))
    assertEquals(0.3, gui.decreaseScale(0.3))
  }

  @Test
  fun halfwayResultsRoundToAnEvenTenth() {
    assertEquals(1.4, gui.increaseScale(1.25))
    assertEquals(1.6, gui.decreaseScale(1.75))
  }
}
