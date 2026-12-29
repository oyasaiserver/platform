package icu.oyasai.games.tank

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TankCityTest {
  /** 53 × 53 の街区。中央北側の道路は閉塞、西・東・南には越えられる瓦礫がある。 */
  private fun height(x: Int, z: Int): Int =
      when {
        x !in 0..52 || z !in 0..52 -> 5
        (x in 11..20 || x in 32..41) && (z in 11..20 || z in 32..41) -> 4
        x in 20..32 && z in 14..16 -> 3
        x in 14..15 && z in 21..31 -> 1
        x in 0..10 && z == 15 -> 1
        x in 42..52 && z in 35..36 -> 1
        x in 13..16 && z in 44..49 -> 1
        else -> 0
      }

  private class Course(x: Int, z: Int, val yaw: Double, gx: Int, gz: Int) {
    val start = BotPoint(x + 0.5, 0.0, z + 0.5)
    val goal = BotPoint(gx + 0.5, 0.0, gz + 0.5)
  }

  private val courses =
      listOf(
          Course(5, 5, 0.0, 47, 47),
          Course(47, 5, 0.0, 5, 47),
          Course(5, 47, 180.0, 47, 5),
          Course(47, 47, 180.0, 5, 5),
          Course(26, 5, 0.0, 26, 47),
          Course(26, 47, 180.0, 26, 5),
          Course(5, 26, -90.0, 47, 26),
          Course(47, 26, 90.0, 5, 26),
          Course(26, 26, -90.0, 47, 5),
          Course(5, 5, 0.0, 26, 26),
      )

  private inner class Run(id: Int, val course: Course, val spec: TankSpec) {
    val bot = TankBot(BotDifficulty.NORMAL.defaults, BotStyle.CAUTIOUS, Random(id))
    var car = BotVehicle(id, course.start, course.yaw, spec, spec.height * 0.6)
    var speed = 0.0
    lateinit var controls: TankControls
    val arrived
      get() = car.position.distance(course.goal) <= 1.5

    fun decide(terrain: TankTerrain, allies: List<BotVehicle> = emptyList()) {
      val gun = car.position.copy(y = car.position.y + car.deck)
      controls =
          bot.tick(car, speed, gun, course.goal, allies, emptyList(), terrain) { _, _ -> true }
              .controls
    }

    // 天井のない全ブロックの街なので車体と履帯の底面を合わせた長方形で判定できる。
    private fun blocked(at: BotPoint, yaw: Double): Boolean {
      val angle = Math.toRadians(yaw)
      val w = spec.width / 2
      val l = spec.length / 2
      val rx = w * abs(cos(angle)) + l * abs(sin(angle))
      val rz = w * abs(sin(angle)) + l * abs(cos(angle))
      for (x in floor(at.x - rx).toInt()..floor(at.x + rx).toInt()) {
        for (z in floor(at.z - rz).toInt()..floor(at.z + rz).toInt()) {
          if (
              height(x, z) > at.y + 0.01 &&
                  TankRules.overlapsXZ(
                      at.x,
                      at.z,
                      w,
                      l,
                      angle,
                      x.toDouble(),
                      z.toDouble(),
                      x + 1.0,
                      z + 1.0,
                  )
          )
              return true
        }
      }
      return false
    }

    /** Tank.move 相当の前進・段越え・壁沿いの滑り・落下。描画や Bukkit は使わない。 */
    fun move() {
      speed = TankRules.nextSpeed(spec, speed, controls.forward, controls.backward)
      val p = car.position
      val turn = TankRules.nextYaw(spec, car.yaw, controls.left, controls.right)
      val yaw = if (blocked(p, turn)) car.yaw else turn
      val next =
          BotPoint(
              p.x + speed * TankRules.forwardX(yaw),
              p.y,
              p.z + speed * TankRules.forwardZ(yaw),
          )
      var at =
          when {
            speed == 0.0 -> p
            !blocked(next, yaw) -> next
            !blocked(next.copy(y = p.y + 1), yaw) -> next.copy(y = p.y + 1)
            !blocked(next.copy(z = p.z), yaw) -> next.copy(z = p.z)
            !blocked(next.copy(x = p.x), yaw) -> next.copy(x = p.x)
            else -> p.also { speed = 0.0 }
          }
      for (i in 1..5) {
        val down = at.copy(y = at.y - 0.1)
        if (at.y < 0.01 || blocked(down, yaw)) break
        at = down
      }
      car = car.copy(position = at, yaw = yaw)
    }
  }

  @Test
  fun `a parked ally at the goal does not pin a heavy tank at spawn`() {
    val run = Run(1, Course(5, 26, -90.0, 47, 26), TankRules.spec("heavy")!!)
    val ally = run.car.copy(id = 2, position = run.course.goal)
    val terrain = TankTerrain { x, y, z -> y < height(x, z) }
    repeat(800) {
      run.decide(terrain, listOf(ally))
      run.move()
      assertTrue(run.car.position.distance(ally.position) >= run.spec.length)
    }
    assertTrue(run.car.position.distance(ally.position) <= 12)
    repeat(500) {
      run.decide(terrain)
      run.move()
      if (run.arrived) return
    }
    assertTrue(run.arrived, "did not resume after ally left")
  }

  private class Sample(val nanos: Long, val reads: Int)

  private fun drive(key: String, times: MutableList<Sample>): List<String> {
    val spec = requireNotNull(TankRules.spec(key))
    val runs = courses.mapIndexed { id, course -> Run(id, course, spec) }
    var reads = 0
    val terrain = TankTerrain { x, y, z ->
      reads++
      y < height(x, z)
    }
    for (tick in 1..1800) {
      if (runs.all { it.arrived }) break
      // 1 両でも着いた後は到達判定だけを続け、10 両分の計時には含めない。
      if (runs.none { it.arrived }) {
        reads = 0
        val start = System.nanoTime()
        for (run in runs) run.decide(terrain)
        times += Sample(System.nanoTime() - start, reads)
      } else {
        for (run in runs) if (!run.arrived) run.decide(terrain)
      }
      for (run in runs) if (!run.arrived) run.move()
    }
    return runs
        .filterNot { it.arrived }
        .map { "$key #${it.car.id}: ${it.car.position} -> ${it.course.goal}" }
  }

  @Test
  fun `independent tanks drive through the ruined city within 1800 ticks`() {
    drive("sherman", mutableListOf()) // ウォームアップ
    val models = listOf("light", "medium", "heavy")
    val times = mutableListOf<Sample>()
    val stalled = models.flatMap { drive(it, times) }
    val total = models.size * courses.size
    val us = times.map { it.nanos / 1000.0 }.sorted()
    println(
        "City arrivals: ${total - stalled.size}/$total within 1.5 blocks in 1800 ticks. Stalled: $stalled"
    )
    println(
        "10 independent decisions/tick without combat (us), n=${us.size}, mean=${us.average()}, " +
            "p95=${us[(us.size * 95 - 1) / 100]}, max=${us.last()}, " +
            "ticks with terrain reads=${times.count { it.reads > 0 }}, peak reads=${times.maxOf { it.reads }}"
    )
    assertTrue(stalled.isEmpty(), stalled.toString())
  }

  @Test
  fun `ten crews evaluate friendlies and visible targets together`() {
    // 独立走行と分けた判断処理の計測。固定位置で互いに対面し、視界は常に開けている。
    val spec = requireNotNull(TankRules.spec("sherman"))
    val vehicles =
        List(10) { id ->
          val near = id < 5
          BotVehicle(
              id,
              BotPoint(0.5 + 12 * (id % 5), 0.0, if (near) 0.5 else 80.5),
              if (near) 0.0 else 180.0,
              spec,
              1.6,
          )
        }
    val terrain = TankTerrain { _, y, _ -> y < 0 }
    fun sample(): List<Long> {
      val bots =
          List(10) { TankBot(BotDifficulty.NORMAL.defaults, BotStyle.entries[it % 2], Random(it)) }
      var ready = 0
      val times =
          List(240) { tick ->
            val start = System.nanoTime()
            for (v in vehicles) {
              val friends = vehicles.filter { it !== v && it.id / 5 == v.id / 5 }
              val enemies = vehicles.filter { it.id / 5 != v.id / 5 }
              val bot = bots[v.id]
              val goal = v.position.copy(z = 40.5)
              val order =
                  bot.tick(v, 0.0, v.position.copy(y = v.deck), goal, friends, enemies, terrain) {
                      _,
                      _ ->
                    true
                  }
              val aim = order.aim
              if (aim != null && aim.ready && tick % 120 == 30) {
                ready++
                bot.fired(aim)
              }
            }
            System.nanoTime() - start
          }
      assertEquals(20, ready)
      return times
    }
    sample()
    val us = sample().map { it / 1000.0 }.sorted()
    println(
        "10 crews with contacts/tick (us), n=${us.size}, mean=${us.average()}, p95=${us[(us.size * 95 - 1) / 100]}, max=${us.last()}"
    )
  }
}
