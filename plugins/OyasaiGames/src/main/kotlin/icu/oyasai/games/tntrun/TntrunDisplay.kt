package icu.oyasai.games.tntrun

import icu.oyasai.games.resolveSound
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import net.kyori.adventure.title.Title
import net.kyori.adventure.util.Ticks
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.block.Sign
import org.bukkit.block.sign.Side
import org.bukkit.boss.BarColor
import org.bukkit.boss.BarStyle
import org.bukkit.entity.Player
import org.bukkit.event.block.*
import org.bukkit.event.entity.*
import org.bukkit.event.inventory.*
import org.bukkit.event.player.*
import org.bukkit.scoreboard.Criteria

private val TNTRUN_AMPERSAND_REGEX = Regex("&([0-9A-FK-ORXa-fk-orx])")

internal fun TntrunModule.display(a: RunMatch) {
  val phase = a.rules.phase
  if (phase !in listOf(Phase.WAITING, Phase.COUNTDOWN, Phase.RUNNING)) return
  val seconds =
      if (phase == Phase.RUNNING) maxOf(0, a.config.limit - a.rules.elapsed) else a.rules.remaining
  val vars =
      mapOf(
          "COUNT" to a.rules.active.size.toString(),
          "SECONDS" to seconds.toString(),
          "ARENA" to a.config.name,
          "PS" to a.rules.active.size.toString(),
          "MPS" to a.config.maximum.toString(),
          "LOST" to a.members.values.count { it.spectator }.toString(),
          "LIMIT" to seconds.toString(),
      )
  if (global.getBoolean("special.UseBossBar", true)) {
    if (a.bar == null) {
      val color = global.getString("special.BossBarColor", "RANDOM")!!
      a.bar =
          Bukkit.createBossBar(
              "TNTRun",
              if (color == "RANDOM") BarColor.entries.random() else BarColor.valueOf(color),
              BarStyle.SOLID,
          )
    }
    val key =
        when (phase) {
          Phase.WAITING -> "waiting"
          Phase.COUNTDOWN -> "starting"
          else -> "playing"
        }
    a.bar!!.setTitle(expand(bars.getString(key, "TNTRun {COUNT} / {SECONDS}")!!, vars))
    a.bar!!.progress =
        when (phase) {
          Phase.WAITING -> a.rules.active.size.toDouble() / a.config.minimum
          Phase.COUNTDOWN -> seconds.toDouble() / maxOf(1, a.config.countdown)
          else -> if (a.config.limit == 0) 1.0 else seconds.toDouble() / a.config.limit
        }.coerceIn(0.0, 1.0)
    a.members.values.forEach { a.bar!!.addPlayer(it.player) }
  }
  a.members.values.forEach { p ->
    if (!p.spectator) {
      if (
          phase == Phase.COUNTDOWN && global.getBoolean("usexpbar.countdown", true) ||
              phase == Phase.RUNNING && global.getBoolean("usexpbar.timelimit", true)
      )
          p.player.level = seconds
      if (
          phase == Phase.COUNTDOWN &&
              (seconds <= a.config.yaml.getInt("startVisibleCountdown", 10) || seconds % 10 == 0)
      )
          title(p.player, "starting", vars + mapOf("COUNT" to seconds.toString()))
    }
    if (global.getBoolean("special.UseScoreboard", true) && !p.spectator) {
      val board = Bukkit.getScoreboardManager().newScoreboard
      val objective =
          board.registerNewObjective(
              "tntrun",
              Criteria.DUMMY,
              LegacyComponentSerializer.legacySection()
                  .deserialize(colour(global.getString("scoreboard.header", "TNTRUN")!!)),
          )
      objective.displaySlot = org.bukkit.scoreboard.DisplaySlot.SIDEBAR
      val lines =
          global.getStringList("scoreboard.${if(phase == Phase.RUNNING) "playing" else "waiting"}")
      lines.take(15).forEachIndexed { i, line ->
        objective
            .getScore(
                expand(line, vars + mapOf("COUNT" to seconds.toString())) + "§${i.toString(16)}"
            )
            .score = lines.size - i
      }
      p.player.scoreboard = board
    } else if (p.spectator && global.getBoolean("scoreboard.removefromspectators", true))
        p.player.scoreboard = p.board
  }
}

internal fun TntrunModule.itemText(value: String): Component =
    LegacyComponentSerializer.legacySection()
        .deserialize(value)
        .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)

internal fun TntrunModule.title(
    player: Player,
    key: String,
    vars: Map<String, String> = emptyMap(),
) {
  if (!global.getBoolean("special.UseTitle", true)) return
  val legacy = LegacyComponentSerializer.legacySection()
  player.showTitle(
      Title.title(
          legacy.deserialize(expand(titles.getString(key, "")!!, vars)),
          legacy.deserialize(expand(titles.getString("sub$key", "")!!, vars)),
          Title.Times.times(Ticks.duration(10), Ticks.duration(40), Ticks.duration(10)),
      )
  )
}

internal fun TntrunModule.colour(value: String): String =
    TNTRUN_AMPERSAND_REGEX.replace(value) { "§${it.groupValues[1]}" }

internal fun TntrunModule.expand(value: String, vars: Map<String, String>): String {
  var text = value
  vars.forEach { (key, v) -> text = text.replace("{$key}", v) }
  return colour(text)
}

internal fun TntrunModule.sound(location: Location, key: String) {
  if (!global.getBoolean("sounds.$key.enabled", true)) return
  val default =
      when (key) {
        "blockbreak" -> "BLOCK_SAND_BREAK"
        "itemselect" -> "UI_BUTTON_CLICK"
        else -> "ENTITY_PLAYER_LEVELUP"
      }
  val soundName = global.getString("sounds.$key.sound", default)!!
  val sound = resolveSound(soundName) ?: throw IllegalArgumentException("Unknown sound: $soundName")
  location.world.playSound(
      location,
      sound,
      global.getDouble("sounds.$key.volume", 1.0).toFloat(),
      global.getDouble("sounds.$key.pitch", 1.0).toFloat(),
  )
}

internal fun TntrunModule.signEntries(): List<Pair<String, Location>> =
    signs.getConfigurationSection("arenas")?.getKeys(false)?.flatMap { name ->
      signs.getConfigurationSection("arenas.$name")!!.getKeys(false).mapNotNull { key ->
        val path = "arenas.$name.$key"
        val world = signs.getString("$path.world")?.let(Bukkit::getWorld) ?: return@mapNotNull null
        name to
            Location(
                world,
                signs.getDouble("$path.x"),
                signs.getDouble("$path.y"),
                signs.getDouble("$path.z"),
            )
      }
    } ?: emptyList()

internal fun TntrunModule.updateSigns() {
  for ((name, loc) in signEntries()) {
    val a = arenas[arenaName(name, arenas.keys)]
    val sign = loc.block.state as? Sign ?: continue
    val status =
        when (a?.rules?.phase) {
          Phase.WAITING,
          Phase.COUNTDOWN -> "waiting"
          Phase.RUNNING -> "ingame"
          Phase.REGENERATING -> "regenerating"
          else -> "disabled"
        }
    val vars =
        mapOf(
            "PS" to (a?.rules?.active?.size ?: 0).toString(),
            "MPS" to (a?.config?.maximum ?: 0).toString(),
        )
    val legacy = LegacyComponentSerializer.legacySection()
    val front = sign.getSide(Side.FRONT)
    front.line(0, legacy.deserialize(colour(global.getString("signs.prefix", "&6TNTRun")!!)))
    front.line(1, legacy.deserialize(colour(global.getString("signs.arena", "&0")!!) + name))
    front.line(
        2,
        legacy.deserialize(expand(global.getString("signs.status.$status", status)!!, vars)),
    )
    front.line(3, legacy.deserialize(colour(global.getString("signs.join", "[Join]")!!)))
    sign.update(true, false)
  }
}
