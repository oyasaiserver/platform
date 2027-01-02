package icu.oyasai.games.tank

import icu.oyasai.games.tank.BattleTeam.BLUE
import icu.oyasai.games.tank.BattleTeam.RED
import java.util.UUID
import kotlin.test.*
import org.bukkit.configuration.file.YamlConfiguration

class TankBattleStatsTest {
  private val killer = UUID(0, 1)
  private val ally = UUID(0, 2)
  private val enemy = UUID(0, 3)
  private val stats =
      TankBattleStats().apply {
        register(killer, RED, "A")
        register(ally, RED, "B")
        register(enemy, BLUE, null)
      }

  private fun advance(ticks: Int) = repeat(ticks) { stats.advance(null, emptySet(), emptyMap()) }

  @Test
  fun `assists count recent damage once per teammate and per life`() {
    stats.damage(enemy, ally)
    advance(1)
    stats.damage(enemy, ally)
    stats.damage(enemy, killer)
    advance(200)
    assertEquals(listOf(ally), stats.destroyed(enemy, killer, ArmorFace.FRONT))
    assertTrue(stats.destroyed(enemy, killer, ArmorFace.FRONT).isEmpty())
    stats.damage(enemy, ally)
    advance(201)
    assertTrue(stats.destroyed(enemy, killer, ArmorFace.FRONT).isEmpty())
    stats.damage(enemy, ally)
    stats.leave(ally)
    assertTrue(stats.destroyed(enemy, killer, ArmorFace.FRONT).isEmpty())
    stats.damage(enemy, ally)
    stats.destroyed(enemy, null, null)
    assertTrue(stats.destroyed(enemy, killer, ArmorFace.FRONT).isEmpty())
    assertEquals(1, stats.row(ally).assists)
    assertContains(stats.awards().first(), "[赤] A 5")
  }

  @Test
  fun `feed and three award lines distinguish bots armor faces ties and defenders`() {
    val second = UUID(0, 4)
    stats.register(second, BLUE, null)
    val bot = stats.name(enemy, "ティーガーI")
    assertNotEquals(bot, stats.name(second, "ティーガーI"))
    assertEquals("[青・自動1] ティーガーI", bot)
    assertEquals("A が B を撃破（側面貫通）", killFeed("A", "B", ArmorFace.SIDE))
    assertEquals("A が B を撃破（背面貫通）", killFeed("A", "B", ArmorFace.REAR))
    assertEquals("A が B を撃破", killFeed("A", "B", ArmorFace.TOP))
    stats.ricochet(ally)
    stats.destroyed(killer, enemy, ArmorFace.SIDE)
    stats.destroyed(ally, enemy, ArmorFace.REAR)
    stats.destroyed(killer, second, ArmorFace.REAR)
    stats.leave(enemy)
    val lines = stats.awards()
    assertEquals(3, lines.size)
    assertEquals("最多撃破 [青・自動1] 2  最多跳弾 [赤] B 1", lines[0])
    assertEquals("最多占領 なし", lines[1])
    assertContains(lines[2], "側面撃破 [青・自動1] 1")
    assertContains(lines[2], "背面撃破 [青・自動1] ほか1名 1")
  }

  @Test
  fun `only live occupants accrue uncontested time including the final tick`() {
    val yaml =
        checkNotNull(javaClass.classLoader.getResourceAsStream("config.yml")).bufferedReader().use {
          YamlConfiguration.loadConfiguration(it)
        }
    yaml.set("tank.battle.seconds", 6)
    val config = TankBattleConfig.read(yaml)
    val match = TankBattleMatch(config)
    val light = config.vehicles.getValue("light")
    assertTrue(match.join(killer, assertNotNull(match.place(RED, light)), light, "A"))
    assertTrue(match.start())
    match.rules.members.keys.forEach { assertTrue(match.rules.deploy(it)) }
    val blue = match.bots.first { match.rules.members.getValue(it).team == BLUE }
    val base = BotPoint(0.0, 64.0, 0.0)
    repeat(20) { match.tick { if (it == killer || it == blue) base else null } }
    assertEquals("最多占領 なし", match.stats.awards()[1])
    match.rules.destroy(killer, blue)
    repeat(100) { match.tick { if (it == killer || it == blue) base else null } }
    assertTrue(match.rules.finished)
    assertEquals(0, match.rules.score(RED))
    assertEquals(2, match.rules.score(BLUE))
    assertContains(match.stats.awards()[1], "[青・自動")
    assertContains(match.stats.awards()[1], "0.05秒")
  }

  @Test
  fun `capture notices distinguish winner loser and contested state without repeats`() {
    assertNull(captureNotice(CaptureState.BLUE, CaptureState.BLUE, BLUE))
    val won = assertNotNull(captureNotice(CaptureState.RED, CaptureState.BLUE, BLUE))
    val lost = assertNotNull(captureNotice(CaptureState.RED, CaptureState.BLUE, RED))
    assertNotEquals(won.first, lost.first)
    assertTrue(won.second > lost.second)
    assertEquals("拠点を争奪中", captureNotice(CaptureState.RED, CaptureState.CONTESTED, RED)?.first)
    assertNotNull(captureNotice(CaptureState.BLUE, CaptureState.EMPTY, BLUE))
  }
}
