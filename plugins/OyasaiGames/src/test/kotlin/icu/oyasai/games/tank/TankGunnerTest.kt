package icu.oyasai.games.tank

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.*

class TankGunnerTest {
  private val medium = TankRules.spec("medium")!!
  private val self = BotVehicle(0, BotPoint(0.0, 0.0, 0.0), 0.0, medium, 2.0)
  private val root = BotPoint(0.0, 1.1, 0.0)
  private val enemy = BotVehicle(1, BotPoint(0.0, 0.0, 80.0), 180.0, medium, 2.0)
  private val visible: (BotPoint, BotPoint) -> Boolean = { _, _ -> true }

  private fun gunner(delay: Int = 0, error: Double = 0.0, weak: Double = 0.0) =
      TankGunner(BotSkill(delay, error, weak), Random(74))

  @Test
  fun `sight and firing limits include their boundaries and use three dimensional hull distance`() {
    val gunner = gunner()
    fun at(z: Double, y: Double = 0.0) =
        gunner.aim(self, root, listOf(enemy.copy(position = BotPoint(0.0, y, z))), visible)
    assertTrue(assertNotNull(at(150.0)).ready)
    assertFalse(assertNotNull(at(150.001)).ready)
    assertFalse(assertNotNull(at(150.0, 1.0)).ready)
    assertFalse(assertNotNull(at(256.0)).ready)
    assertNull(at(256.001))
  }

  @Test
  fun `losing sight for one tick or changing targets restarts the reaction delay`() {
    val gunner = gunner(delay = 2)
    fun step(target: BotVehicle = enemy) =
        assertNotNull(gunner.aim(self, root, listOf(target), visible)).ready
    assertFalse(step())
    assertFalse(step())
    assertTrue(step())
    assertNull(gunner.aim(self, root, listOf(enemy)) { _, _ -> false })
    assertFalse(step())
    assertFalse(step())
    assertTrue(step())
    assertFalse(step(enemy.copy(id = 2)))
  }

  @Test
  fun `bounded search eventually finds the only visible enemy and prefers one in range`() {
    val gunner = gunner()
    val crowd = (1..8).map { enemy.copy(id = it, position = BotPoint(0.0, 0.0, it * 25.0)) }
    var calls = 0
    fun step() =
        gunner.aim(self, root, crowd) { _, point ->
          calls++
          point.z == 200.0
        }
    repeat(3) {
      calls = 0
      assertNull(step())
      assertEquals(2, calls)
    }
    assertEquals(8, assertNotNull(step()).target.id)
    assertEquals(1, assertNotNull(gunner.aim(self, root, crowd, visible)).target.id)
  }

  @Test
  fun `error is bounded and stable while traversing then changes on firing`() {
    val gunner = gunner(error = 1.5)
    fun step() = assertNotNull(gunner.aim(self, root, listOf(enemy), visible))
    val first = step()
    assertTrue(abs(first.yaw) in 0.0..1.5)
    assertNotEquals(0.0, first.yaw)
    assertEquals(first, step())
    gunner.fired()
    assertNotEquals(first.yaw, step().yaw)
  }

  @Test
  fun `weak spot selection picks the exposed track and falls back when it is behind cover`() {
    val basic = assertNotNull(gunner().aim(self, root, listOf(enemy), visible))
    val expert = gunner(weak = 1.0)
    val shot = assertNotNull(expert.aim(self, root, listOf(enemy), visible))
    assertEquals(0.0, basic.point.x)
    assertEquals((medium.width - medium.trackWidth) / 2, abs(shot.point.x), 1e-8)
    assertEquals(enemy.position.z - medium.length / 2, shot.point.z, 1e-8)
    assertTrue(shot.point.y < enemy.deck * 0.7)
    val covered = expert.aim(self, root, listOf(enemy)) { _, point -> point.y > 1.0 }
    assertEquals(basic.point, assertNotNull(covered).point)
  }

  @Test
  fun `rotated hull exposes the near side not the far side`() {
    val broadside = enemy.copy(yaw = 90.0)
    val shot = assertNotNull(gunner(weak = 1.0).aim(self, root, listOf(broadside), visible))
    assertEquals(enemy.position.z - medium.width / 2, shot.point.z, 1e-8)
  }

  @Test
  fun `elevation accounts for gravity after the first tick and respects gun limits`() {
    val gunner = gunner()
    fun at(z: Double, y: Double = 0.0) =
        assertNotNull(
            gunner.aim(self, root, listOf(enemy.copy(position = BotPoint(0.0, y, z))), visible)
        )
    assertEquals(0.0, at(40.0).pitch, 1e-8)
    assertTrue(at(130.0).pitch < 0.0)
    assertFalse(at(40.0, 40.0).ready)
  }

  @Test
  fun `post move check rejects over range misalignment and a barrel sticking through cover`() {
    val aim = assertNotNull(gunner().aim(self, root, listOf(enemy), visible))
    val muzzle = root.copy(z = medium.gunLength)
    fun canShoot(
        tank: BotVehicle = self,
        yaw: Double = aim.yaw,
        clear: (BotPoint, BotPoint) -> Boolean = visible,
    ) = canFireAt(aim, tank, root, muzzle, yaw, aim.pitch, clear)
    assertTrue(canShoot())
    assertFalse(canShoot(yaw = aim.yaw + 1.0))
    assertFalse(canShoot(self.copy(position = self.position.copy(z = -71.0))))
    assertFalse(canShoot { a, b -> a != root || b != muzzle })
    assertFalse(canShoot { a, b -> a != root || b != aim.point })
    assertFalse(canShoot { a, _ -> a != muzzle })
  }

  @Test
  fun `a later shell segment can be obstructed even with direct sight`() {
    val aim = assertNotNull(gunner().aim(self, root, listOf(enemy), visible))
    val muzzle = root.copy(z = medium.gunLength)
    assertFalse(canFireAt(aim, self, root, muzzle, aim.yaw, aim.pitch) { a, _ -> a.z < 45 })
  }

  @Test
  fun `a shot obstructed indefinitely gets a fresh aim without faking a shot`() {
    val gunner = gunner(delay = 20, error = 2.0)
    fun step() = assertNotNull(gunner.aim(self, root, listOf(enemy), visible))
    val initial = step()
    repeat(79) { assertEquals(initial.yaw, step().yaw) }
    val corrected = step()
    assertNotEquals(initial.yaw, corrected.yaw)
    assertTrue(corrected.ready)
  }
}
