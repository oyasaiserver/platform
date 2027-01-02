package icu.oyasai.games.tank

import icu.oyasai.games.tank.BattleTeam.BLUE
import icu.oyasai.games.tank.BattleTeam.RED
import java.util.UUID
import kotlin.test.*
import org.bukkit.configuration.file.YamlConfiguration

class TankCaptureTest {
  @Test
  fun indicatorStaysForTwoSecondsOutside() {
    with(CaptureIndicator()) {
      tick(false, false, false)
      assertFalse(visible)
      tick(false, false, true)
      assertTrue(visible && warning)
      repeat(39) { tick(false, false, false) }
      assertTrue(visible && warning)
      tick(false, false, false)
      assertFalse(visible || warning)
      repeat(80) { tick(true, false, false) }
      assertTrue(visible)
      repeat(80) { tick(false, true, false) }
      assertTrue(visible)
      repeat(40) { tick(false, false, false) }
      assertFalse(visible)
    }
  }

  @Test
  fun forecastFollowsScoringAndNotJustPresence() {
    for (mode in CaptureMode.entries) {
      val settings =
          checkNotNull(javaClass.classLoader.getResourceAsStream("config.yml"))
              .bufferedReader()
              .use {
                YamlConfiguration.loadConfiguration(it)
              }
      settings.set("tank.battle.capture-mode", mode.name)
      val c = TankBattleConfig.read(settings)
      val m = TankBattleMatch(c)
      val v = BattleView(c, m)
      val red = UUID.randomUUID()
      val light = c.vehicles.getValue("light")
      assertTrue(m.join(red, m.place(RED, light)!!, light))
      assertTrue(m.start())
      with(m.rules) {
        members.keys.forEach { assertTrue(deploy(it)) }
        val blue = members.entries.first { it.value.team == BLUE }.key
        repeat(99) { tick(setOf(red)) }
        assertContains(v.base, "制圧中")
        assertContains(v.progress, "99%")
        assertFalse("秒" in v.prediction(RED))
        tick(setOf(red))
        assertContains(v.prediction(RED), "秒")
        tick(emptySet())
        assertEquals(mode == CaptureMode.A, "秒" in v.prediction(RED))
        assertContains(v.base, "無人")
        tick(setOf(red, blue))
        assertContains(v.prediction(BLUE), "争奪中")
        assertFalse("秒" in v.prediction(BLUE))
        tick(setOf(blue))
        assertContains(v.prediction(BLUE), "制圧中")
        assertFalse("秒" in v.prediction(RED))
        while (remainingSeconds > 61 && running) {
          tick(emptySet())
        }
        assertFalse(finale)
        repeat(20) { tick(emptySet()) }
        assertTrue(finale)
      }
    }
  }

  @Test
  fun captureFreezesInDisputesAndReversesThroughNeutral() {
    for (mode in CaptureMode.entries) with(CaptureGauge(mode)) {
      repeat(99) { advance(1, 0) }
      assertEquals(99, percent)
      assertNull(scoringSide)
      repeat(100) {
        advance(0, 0)
        advance(2, 1)
      }
      assertEquals(99, percent)
      advance(1, 0)
      assertEquals(RED, scoringSide)
      advance(0, 0)
      assertEquals(if (mode == CaptureMode.A) RED else null, scoringSide)
      assertEquals(RED, held)
      advance(1, 1)
      assertNull(scoringSide)
      advance(1, 0)
      assertEquals(RED, scoringSide)
      advance(0, 1)
      assertNull(scoringSide)
      assertNull(held)
      repeat(99) { advance(0, 1) }
      assertEquals(0, percent)
      repeat(99) { advance(0, 1) }
      assertNull(scoringSide)
      advance(0, 1)
      assertEquals(BLUE, scoringSide)
    }
    val gauge = CaptureGauge(CaptureMode.B)
    repeat(71) { gauge.advance(0, 3) }
    assertNull(gauge.held)
    gauge.advance(0, 2)
    assertEquals(BLUE, gauge.held)
  }

  private val config =
      checkNotNull(javaClass.classLoader.getResourceAsStream("config.yml")).bufferedReader().use {
        TankBattleConfig.read(YamlConfiguration.loadConfiguration(it))
      }

  @Test
  fun difficultyFollowsHumanSubstitutionsAndDoesNotCountBots() {
    with(TankBattleMatch(config)) {
      val light = config.vehicles.getValue("light")
      val a = UUID.randomUUID()
      val b = UUID.randomUUID()
      assertTrue(join(a, place(RED, light)!!, light))
      assertTrue(start())
      assertEquals(BotDifficulty.HARD, difficulty(BLUE))
      assertEquals(BotDifficulty.EASY, difficulty(RED))
      assertTrue(join(b, place(BLUE, light)!!, light))
      BattleTeam.entries.forEach { assertEquals(config.difficulty, difficulty(it)) }
      leave(a)
      assertEquals(BotDifficulty.HARD, difficulty(RED))
      assertEquals(BotDifficulty.EASY, difficulty(BLUE))
    }
  }

  @Test
  fun onlyBotsRushAtFiftyAndStopAtTwenty() {
    val match = TankBattleMatch(config)
    val human = UUID.randomUUID()
    val light = config.vehicles.getValue("light")
    assertTrue(match.join(human, match.place(RED, light)!!, light))
    assertTrue(match.start())
    with(match.rules) {
      members.keys.forEach { assertTrue(deploy(it)) }
      val blue = members.entries.first { it.value.team == BLUE }.key
      val red = match.bots.first { members.getValue(it).team == RED }
      repeat(28 * 20) { tick(setOf(blue)) }
      assertEquals(48, score(BLUE))
      assertNull(rushing)
      repeat(20) { tick(setOf(blue)) }
      assertEquals(RED, rushing)
      for (id in match.bots.filter { members.getValue(it).team == RED }) {
        val plan = match.destination(id, config.spawnPoints.getValue(RED).first())
        assertTrue(plan.direct && !plan.guard && plan.waypoints.isEmpty())
        assertTrue(config.inBase(plan.goal.x, plan.goal.z))
      }
      destroy(human, blue)
      destroy(red, blue)
      assertEquals(100, members.getValue(human).waitTicks)
      val normal = members.getValue(red).vehicle.respawnSeconds * 20
      assertEquals(normal * 7 / 10, members.getValue(red).waitTicks)
      val substitute = UUID.randomUUID()
      assertTrue(replace(red, substitute, light, false))
      assertEquals(normal, members.getValue(substitute).waitTicks)
      val other = members.entries.first { it.value.team == RED && it.value.alive }.key
      repeat(23 * 20) { tick(setOf(other)) }
      assertEquals(22, score(BLUE) - score(RED))
      assertEquals(RED, rushing)
      repeat(20) { tick(setOf(other)) }
      assertEquals(20, score(BLUE) - score(RED))
      assertNull(rushing)
      repeat(64 * 20) { tick(setOf(other)) }
      assertEquals(158, score(RED))
      assertFalse(finale)
      repeat(20) { tick(setOf(other)) }
      assertTrue(finale)
      assertEquals(160, score(RED))
    }
  }
}
