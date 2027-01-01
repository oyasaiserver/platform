package icu.oyasai.games.tank

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TankControlsTest {
  @Test
  fun `skill presets keep a delay and spread even at the highest level`() {
    val levels = BotDifficulty.entries.map { it.read { null } }
    assertEquals(3, levels.size)
    for ((a, b) in levels.zipWithNext()) {
      assertTrue(a.reactionTicks > b.reactionTicks && b.reactionTicks > 0)
      assertTrue(a.errorDegrees > b.errorDegrees && b.errorDegrees > 0.0)
      assertTrue(a.weakSpotChance < b.weakSpotChance)
    }
  }

  @Test
  fun `only valid settings from the selected level are applied`() {
    val values =
        mapOf(
            "tank.bot.easy.reaction-ticks" to 50.0,
            "tank.bot.easy.error-degrees" to 4.5,
            "tank.bot.easy.weak-spot-chance" to 0.15,
            "tank.bot.hard.reaction-ticks" to 0.0,
            "tank.bot.hard.error-degrees" to Double.NaN,
            "tank.bot.hard.weak-spot-chance" to 2.0,
        )
    assertEquals(BotSkill(50, 4.5, 0.15), BotDifficulty.EASY.read(values::get))
    assertEquals(BotDifficulty.HARD.defaults, BotDifficulty.HARD.read(values::get))
    assertEquals(BotDifficulty.NORMAL.defaults, BotDifficulty.NORMAL.read(values::get))
  }
}
