package icu.oyasai.games.pvp

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PvpModuleConfigKeysTest {
  @Test
  fun `supported setting keys retain exact and structured boundaries`() {
    val exactKeys =
        listOf(
            "general.goal",
            "goal.teamdm.suicideScore",
            "ready.neededRatio",
            "join.allowRejoin",
            "modules.economy.bet.winFactor",
            "modules.announcements.winner",
        )
    val structuredKeys =
        listOf(
            "spawns.red_fight1",
            "teams.red",
            "classitems.Archer.items",
            "classchests.Archer",
            "arenaregion.field.coords",
            "modules.bettergears.colors.red",
            "modules.betterclasses.Archer.maxGlobalPlayers",
            "modules.betterclasses.Archer.maxTeamPlayers",
            "modules.betterclasses.Archer.neededEXPLevel",
            "modules.betterclasses.Archer.permEffects.speed",
        )

    (exactKeys + structuredKeys).forEach { assertTrue(supportedKey(it), it) }
    listOf(
            "general.goals",
            "general.goal.extra",
            "modules.economy.bet.unknown",
            "spawnsx.red_fight",
            "teams",
            "classitems",
            "modules.bettergears.colors",
            "modules.betterclasses.Archer.maxGlobalPlayers.extra",
            "modules.betterclasses.Archer.unknown",
            "modules.betterclasses.Archer.permEffects",
        )
        .forEach { assertFalse(supportedKey(it), it) }
    assertTrue(supportedKey("arenaregion.field.extra"))
  }
}
