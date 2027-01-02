package icu.oyasai.games.kimodameshi

import icu.oyasai.games.OyasaiGamesPlugin
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

/** 元 KimodameshiSystem.sk の状態遷移。旧ゲーム中状態は移行しない。 */
class KimodameshiModule(val plugin: OyasaiGamesPlugin) : Listener, CommandExecutor {
  private val session = KimodameshiSession(plugin)
  val teams = session.teams
  val discovery = session.discovery
  val kills = session.kills
  val missions = session.missions

  fun enable() {
    session.open(this)
    for (name in COMMANDS) plugin.getCommand(name)!!.setExecutor(this)
    plugin.server.pluginManager.registerEvents(this, plugin)
    with(session) {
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
  }

  fun disable() = session.disable()

  fun later(ticks: Long, action: () -> Unit) = session.later(ticks, action)

  fun active() = session.active()

  fun participant(p: Player) = session.participant(p)

  fun team(p: Player) = session.team(p)

  fun location(x: Double, y: Double, z: Double) = session.location(x, y, z)

  fun clearItems(p: Player) = session.clearItems(p)

  internal fun markRuntimeDirty() {
    session.runtimeDirty = true
  }

  fun checkRunnerCount() = session.checkRunnerCount()

  fun giveMission(p: Player, last: String) = session.giveMission(p, last)

  @EventHandler
  fun onQuit(event: PlayerQuitEvent) {
    session.handleQuit(event)
  }

  @EventHandler
  fun onJoin(event: PlayerJoinEvent) {
    session.handleJoin(event)
  }

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    val result = session.handleCommand(sender, command, args)
    if (session.runtimeDirty) session.persistRuntime()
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
