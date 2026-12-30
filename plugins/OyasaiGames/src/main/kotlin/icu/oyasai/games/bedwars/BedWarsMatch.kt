package icu.oyasai.games.bedwars

import icu.oyasai.games.pvp.*
import java.io.File
import java.util.UUID
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.*
import org.bukkit.inventory.*

internal enum class BwPhase {
  WAITING,
  COUNTDOWN,
  RUNNING,
  ENDING,
  FAILED,
}

internal class BwMember(
    val player: Player,
    val match: BwMatch,
    var team: String,
    var spectator: Boolean,
) {
  var selectedTeam: String? = null
  var respawnAt = 0.0
  var lastRespawnSecond = -1
  var protectedUntil = 0L
  var trapImmuneUntil = 0.0
  var attacker: UUID? = null
  var attackedAt = 0L
  var deaths = 0
  var recovering = false
  var armorHidden = false
  var invisSyncTick = 0
  var lastInvisX = Double.NaN
  var lastInvisZ = Double.NaN
}

internal class BwMatch(val config: BwArena, folder: File) {
  var id = UUID.randomUUID().toString()
  var dirty = true
  var phase = BwPhase.WAITING
  var elapsed = 0.0
  var countdown = config.countdown.toDouble()
  var lastCountdownSecond = -1
  var waitingForTeams = false
  var ending = 0.0
  var rules = BwRules()
  var chatSession: BedWarsChatBridge.MatchChatSession? = null
  val members = linkedMapOf<UUID, BwMember>()
  val roster = linkedMapOf<UUID, String>()
  val placed = hashSetOf<String>()
  val upgrades = linkedMapOf<String, MutableMap<String, Int>>()
  val traps = linkedMapOf<String, MutableList<BedWarsShopEntry>>()
  val trapCooldownUntil = linkedMapOf<String, Double>()
  val enderChests = linkedMapOf<UUID, Inventory>()
  val gear = linkedMapOf<UUID, BwPlayerGear>()
  val entities = hashSetOf<UUID>()
  val generatorNext = DoubleArray(config.generators.size)
  val generatorLevel = DoubleArray(config.generators.size) { config.generators[it].startLevel }
  val generatorTier = IntArray(config.generators.size) { 1 }
  val generatorFull = BooleanArray(config.generators.size)
  val announcedTiers = hashSetOf<Pair<String, Int>>()
  val baseEmeraldNext = linkedMapOf<String, Double>()
  val displays = linkedMapOf<Int, TextDisplay>()
  val floatingDisplays = linkedMapOf<Int, ItemDisplay>()
  val tickets = mutableListOf<Pair<Int, Int>>()
  var specials: BedWarsSpecials? = null
  var shop: BedWarsShop? = null
  val terrain =
      PvpTerrain(
          folder,
          ArenaConfig(
              config.name,
              YamlConfiguration().also {
                it.set("mods", listOf("BlockRestore"))
                it.set("modules.blockrestore.restoreblocks", true)
                it.set("modules.blockrestore.restorecontainers", true)
              },
              Goal.TeamLives,
              emptyMap(),
              listOf(
                  Region(
                      "arena",
                      config.world,
                      listOf(
                          kotlin.math.floor(config.pos1.x).toInt(),
                          kotlin.math.floor(config.pos1.y).toInt(),
                          kotlin.math.floor(config.pos1.z).toInt(),
                          kotlin.math.floor(config.pos2.x).toInt(),
                          kotlin.math.floor(config.pos2.y).toInt(),
                          kotlin.math.floor(config.pos2.z).toInt(),
                      ),
                      "BATTLE",
                      emptySet(),
                      emptySet(),
                  )
              ),
          ),
      )
}

internal fun team(match: BwMatch, name: String) = match.config.teams.single { it.name == name }

internal fun combatReady(p: BwMember) =
    p.match.phase == BwPhase.RUNNING &&
        !p.spectator &&
        p.respawnAt == 0.0 &&
        !p.recovering &&
        !p.player.isDead

internal fun BedWarsFiles.setting(match: BwMatch, key: String, default: Boolean = false): Boolean {
  val override = match.config.yaml.getString("constant.$key", "inherit")
  return if (override == "inherit") config.getBoolean(key, default)
  else override.equals("true", true)
}
