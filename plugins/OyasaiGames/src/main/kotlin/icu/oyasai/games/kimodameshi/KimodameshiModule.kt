package icu.oyasai.games.kimodameshi

import icu.oyasai.games.OyasaiGamesPlugin
import icu.oyasai.games.inventory.InventoryProtection
import java.util.UUID
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.ItemStack

/** 元 KimodameshiSystem.sk の状態遷移。旧ゲーム中状態は移行しない。 */
class KimodameshiModule(val plugin: OyasaiGamesPlugin) : Listener, CommandExecutor {
  internal lateinit var store: KimodameshiStore
  internal lateinit var mechanics: KimodameshiMechanics
  val teams = linkedMapOf<UUID, String>()
  val discovery = linkedMapOf<UUID, Double>()
  val kills = linkedMapOf<UUID, Double>()
  val missions = mutableListOf<ItemStack>()
  internal val joined = linkedMapOf<String, MutableList<UUID>>()
  internal val participants = linkedSetOf<UUID>()
  internal val recovery = linkedMapOf<UUID, YamlConfiguration>()
  internal val restoring = mutableSetOf<UUID>()
  internal var state = "waiting"
  internal var inventoryCheckpointed = false
  internal var timer = 0
  internal var pending = 0
  internal var failed = false
  internal var ticks = 0L
  internal var enabled = false

  fun enable() {
    store = KimodameshiStore(java.io.File(plugin.dataFolder, "kimodameshi.db"))
    store.importLegacy(
        java.io.File(plugin.dataFolder.parentFile, "Skript/variables.csv"),
        plugin.logger,
    )
    store.recoveries().forEach { (id, text) ->
      InventoryProtection.acquire(id, "kimodameshi")
      recovery[id] = YamlConfiguration().apply { loadFromString(text) }
    }
    mechanics = KimodameshiMechanics(this)
    enabled = true
    joined["normal"] = mutableListOf()
    joined["hunter"] = mutableListOf()
    joined["spectator"] = mutableListOf()
    loadRuntime()
    // Legacy runs have no proof that game items reached player data before a crash.
    state = recoveredKimodameshiState(state, inventoryCheckpointed)
    if (!active())
        recovery.forEach { (id, data) ->
          if (!data.getBoolean("pending")) {
            data.set("pending", true)
            data.set("earned", 0)
            data.set("reward", 0)
            persist(id)
          }
        }
    for (name in COMMANDS) plugin.getCommand(name)!!.setExecutor(this)
    plugin.server.pluginManager.registerEvents(this, plugin)
    mechanics.enable()
    console("minecraft:team add mg_name_hidden")
    console("minecraft:team modify mg_name_hidden nametagVisibility never")
    console("minecraft:team modify mg_name_hidden seeFriendlyInvisibles false")
    console("scoreboard objectives remove minigame_left")
    console("scoreboard objectives add minigame_left dummy \"§6残り探索者\"")
    later(2) {
      if (active()) {
        updateScoreboard()
        players().filter { team(it) == "runner" }.forEach { nameHidden(it) }
      } else {
        hideScoreboard()
        Bukkit.getOnlinePlayers().forEach { finalize(it) }
      }
    }
    Bukkit.getScheduler().runTaskTimer(plugin, Runnable { tick() }, 1, 1)
    plugin.logger.info("肝試しを有効化しました。")
  }

  fun disable() {
    // 待機中・退出中のプレイヤーもSQLite退避を残す。次回有効化後に復元。
    enabled = false
    if (::store.isInitialized) {
      if (::mechanics.isInitialized) persistRuntime()
      store.close()
    }
  }

  fun later(ticks: Long, action: () -> Unit) {
    Bukkit.getScheduler().runTaskLater(plugin, Runnable { if (enabled) action() }, ticks)
  }

  fun active() = state == "grace" || state == "playing"

  fun participant(p: Player) = p.uniqueId in participants

  fun team(p: Player) = teams[p.uniqueId]?.lowercase()

  fun location(x: Double, y: Double, z: Double) = Location(Bukkit.getWorld("flat"), x, y, z)

  internal fun start() = location(1325.0, 26.0, -3059.0)

  internal fun console(command: String) {
    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)
  }

  internal fun broadcast(message: String) {
    Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(message))
  }

  internal fun players() = participants.mapNotNull { Bukkit.getPlayer(it) }

  internal fun nameHidden(p: Player) {
    console("minecraft:team join mg_name_hidden ${p.name}")
  }

  internal fun updateScoreboard() {
    console(
        "scoreboard players set \"§f生存中\" minigame_left ${players().count { team(it) == "runner" }}"
    )
    console("scoreboard objectives setdisplay sidebar minigame_left")
  }

  internal fun hideScoreboard() {
    console("scoreboard objectives setdisplay sidebar")
    console("scoreboard players reset \"§f生存中\" minigame_left")
  }

  fun clearItems(p: Player) {
    p.inventory.clear()
  }

  @EventHandler
  fun onQuit(event: PlayerQuitEvent) {
    val p = event.player
    if (participant(p) && active() && team(p) == "runner") {
      teams[p.uniqueId] = "spectator"
      broadcast("§c${p.name} は途中退出のため脱落しました。")
      persistRuntime()
      later(1) { checkRunnerCount() }
    }
  }

  @EventHandler
  fun onJoin(event: PlayerJoinEvent) {
    handleJoin(event)
  }

  fun checkRunnerCount() {
    if (!active()) return
    updateScoreboard()
    if (players().none { team(it) == "runner" }) endGame("runners_eliminated", true)
  }

  fun giveMission(p: Player, last: String) {
    mechanics.giveMission(p, last)
  }

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    val result = handleCommand(sender, command, args)
    persistRuntime()
    return result
  }

  companion object {
    val COMMANDS =
        listOf(
            "joingame",
            "leavegame",
            "startgame",
            "givemission",
            "checkmission",
            "setteam",
            "clearteams",
            "points",
            "eventstats",
            "editpoints",
            "stopgame",
            "recovergameplayer",
        )

    fun hunterLimit(total: Int) = if (total <= 6) 2 else 4

    fun number(value: Double) =
        if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()

    // Skript PlayerUtils の total experience と同じ。giveExp は修繕を発火するため使わない。
    fun levelExperience(level: Int) =
        when {
          level <= 15 -> 2 * level + 7
          level <= 30 -> 5 * level - 38
          else -> 9 * level - 158
        }

    fun totalExperience(level: Int, progress: Float): Int {
      val base =
          when {
            level <= 15 -> level * level + 6 * level
            level <= 30 -> (2.5 * level * level - 40.5 * level + 360).toInt()
            else -> (4.5 * level * level - 162.5 * level + 2220).toInt()
          }
      return (base + levelExperience(level) * progress.toDouble()).toInt()
    }

    fun experienceState(total: Int): Pair<Int, Float> {
      var remaining = total.coerceAtLeast(0)
      var level = 0
      while (remaining >= levelExperience(level)) {
        remaining -= levelExperience(level)
        level++
      }
      return level to remaining.toFloat() / levelExperience(level)
    }

    fun setTotalExperience(p: Player, total: Int) {
      val (level, progress) = experienceState(total)
      p.level = level
      p.exp = progress
    }
  }
}
