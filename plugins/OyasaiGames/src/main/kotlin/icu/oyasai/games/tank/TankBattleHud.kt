package icu.oyasai.games.tank

import io.papermc.paper.scoreboard.numbers.NumberFormat
import java.time.Duration
import java.util.UUID
import net.kyori.adventure.bossbar.BossBar
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import net.kyori.adventure.title.Title
import org.bukkit.Bukkit
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.metadata.FixedMetadataValue
import org.bukkit.plugin.Plugin
import org.bukkit.scoreboard.Criteria
import org.bukkit.scoreboard.DisplaySlot

internal fun battleText(value: String) =
    LegacyComponentSerializer.legacySection().deserialize(value)

internal val BattleTeam.tag
  get() = if (this == BattleTeam.RED) "§c[赤]§r" else "§b[青]§r"

internal fun clockText(seconds: Int) = "${seconds/60}:${(seconds%60).toString().padStart(2,'0')}"

internal fun squares(n: Int, length: Int = 5) =
    "■".repeat(n.coerceIn(0, length)).padEnd(length, '□')

internal fun TankSpec.shortName() =
    when (key) {
      "light" -> "M24 軽"
      "heavy" -> "ティーガーⅠ 重"
      "sherman" -> "シャーマン 中"
      else -> model.take(10)
    }

internal fun forecast(
    my: Int,
    enemy: Int,
    ours: Boolean?,
    contested: Boolean,
    rem: Int,
    target: Int,
    rate: Int,
    capturing: Boolean = false,
): String {
  val gap = my.toLong() - enemy
  if (ours == null || rate <= 0) {
    val margin =
        when {
          gap > 0 -> "${gap}点リード"
          gap < 0 -> "${-gap}点ビハインド"
          else -> "同点"
        }
    return when {
      capturing -> "制圧中（得点停止・$margin）"
      contested -> "争奪中（得点停止・$margin）"
      ours != null -> "拠点占領中（$margin）"
      gap > 0 -> "拠点 無人（$margin・守れ）"
      else -> "拠点 無人（$margin・中央を取れ！）"
    }
  }
  fun seconds(points: Long) = (points + rate - 1) / rate
  val need = seconds(target.toLong() - if (ours) my else enemy)
  if (need > rem) {
    val projected = gap + rem.toLong() * (if (ours) rate else -rate)
    return when {
      projected > 0 -> "このまま維持すれば時間切れで勝利"
      projected < 0 -> "このまま時間切れで敗北！拠点を奪え"
      else -> "このまま時間切れで引き分け"
    }
  }
  return when {
    ours -> "このまま自軍があと${need}秒で勝利！"
    gap > 0 -> "敵が占領中！${seconds(gap+1)}秒で逆転・${need}秒で敗北"
    else -> "敵が占領中！あと${need}秒で敗北！止めろ！"
  }
}

internal fun Player.flash(
    message: String,
    millis: Long = 1200,
    fade: Long = 300,
    title: String = "",
) {
  showTitle(
      Title.title(
          battleText(title),
          battleText(message),
          Title.Times.times(
              Duration.ZERO,
              Duration.ofMillis(millis),
              Duration.ofMillis(fade),
          ),
      )
  )
}

internal class BattleFeed {
  private data class Entry(val attacker: UUID, val victim: UUID, val line: String, val until: Long)

  private val rows = ArrayDeque<Entry>()
  private var tick = 0L

  fun advance() {
    tick++
    while (rows.lastOrNull()?.until == tick) rows.removeLast()
  }

  fun add(attacker: UUID, victim: UUID, line: String) {
    rows.addFirst(Entry(attacker, victim, line, tick + 200))
    if (rows.size > 3) rows.removeLast()
  }

  fun lines(id: UUID) = rows.map {
    if (it.attacker == id || it.victim == id) "§6★ ${it.line}" else "§f${it.line}"
  }
}

internal class BattleView(val config: TankBattleConfig, val match: TankBattleMatch) {
  val feed = BattleFeed()
  val rules
    get() = match.rules

  val scoring
    get() = config.scoring

  val red
    get() = rules.score(BattleTeam.RED)

  val blue
    get() = rules.score(BattleTeam.BLUE)

  val score
    get() = "§c[赤] $red §f━━${if(red > blue) "▲" else if(blue > red) "▼" else "◆"}━━ §b$blue [青]§r"

  val clock
    get() = clockText(rules.remainingSeconds)

  val base
    get() =
        when {
          rules.gauge.scoringSide != null -> {
            val empty = if (rules.capture == CaptureState.EMPTY) "無人・" else ""
            "$empty${rules.gauge.scoringSide!!.tag} 占領中 (${if(scoring.capture>0) "+" else ""}${scoring.capture}/秒)"
          }
          rules.capture == CaptureState.EMPTY -> "§f無人 (0/秒)"
          rules.capture == CaptureState.CONTESTED -> "§e争奪中 (0/秒)"
          else -> "${rules.capture.owner!!.tag} 制圧中 (0/秒)"
        }

  val progress
    get(): String {
      val value = rules.gauge.percent
      val tag =
          when {
            value > 0 -> BattleTeam.RED.tag
            value < 0 -> BattleTeam.BLUE.tag
            else -> "中立"
          }
      val n = kotlin.math.abs(value)
      return "中央 $base §7| §f$tag ${squares(n / 10,10)} $n%"
    }

  val lineup
    get() =
        BattleTeam.entries.joinToString("  ") { team ->
          val people = rules.members.values.count { it.team == team && !it.bot }
          val total = if (config.fillBots) rules.teamSize else people
          "${team.tag} ${total}両 (人$people・自動${total-people})"
        }

  fun prediction(team: BattleTeam): String {
    val us = team == BattleTeam.RED
    return forecast(
        if (us) red else blue,
        if (us) blue else red,
        rules.gauge.scoringSide?.let { it == team },
        rules.capture == CaptureState.CONTESTED,
        rules.remainingSeconds,
        scoring.target,
        scoring.capture,
        rules.capture.owner != null && rules.gauge.scoringSide == null,
    )
  }

  fun side(id: UUID) = buildList {
    val me = rules.members.getValue(id)
    if (!rules.running) {
      add("§f${scoring.target}点先取・最大 ${clockText(scoring.seconds)}")
      add("§e中央を5秒で制圧  ${scoring.capture}点/秒")
      add("")
      lineup.split("  ").forEach { add(it) }
      add("")
      add("${me.team.tag} ${me.vehicle.spec.shortName()}")
      add("§a右クリックで出撃予約")
      add(
          if (match.countdownSeconds > 0) "§e開始まで ${match.countdownSeconds}秒"
          else "§f/tank start で開始"
      )
    } else {
      for (team in BattleTeam.entries) {
        val cars = rules.members.values.filter { it.team == team }
        val alive = cars.count { it.alive }
        add(
            "${team.tag} §f${rules.score(team)}/${scoring.target} §f生存${if(alive==0 || (alive==1 && cars.size>1))"§c" else "§a"}$alive/${cars.size}"
        )
      }
      add("§f拠点  $base")
      add("§f残り  §f$clock")
      add("")
      add("§6直近の撃破")
      val lines = feed.lines(id)
      repeat(3) { add(lines.getOrNull(it) ?: "") }
      val row = match.stats.row(id)
      add("${me.team.tag} 自分 §6撃破${row.kills} §b占領${row.seconds}秒")
      if (!me.alive) add(if (me.waitTicks > 0) "§e出直し待機 ${me.waitSeconds}秒" else "§e出撃地点の空き待ち")
    }
  }

  fun table(viewer: UUID, compact: Boolean = false): Component {
    val rows = rules.members.entries.sortedBy { it.value.team }
    return battleText(
        rows.joinToString("\n") { (id, m) ->
          val r = match.stats.row(id)
          val state = if (m.alive) "生存" else "復帰${m.waitSeconds}秒"
          val color = if (id == viewer) "§6" else if (m.team == BattleTeam.RED) "§c" else "§b"
          val label =
              if (compact) r.name.replace("・自動", "]自動").removeSuffix("]").replace(" ", "").take(12)
              else r.name
          val name = m.vehicle.spec.shortName()
          val car = if (compact) name.substringBefore(' ') else name
          "$color$label §f$car $state §e撃破${r.kills} §a支援${r.assists} §b占領${r.seconds}秒 §f跳弾${r.ricochets}"
        }
    )
  }
}

internal class CaptureIndicator {
  private var linger = 0
  private var alert = 0

  val warning
    get() = alert > 0

  val visible
    get() = linger > 0

  fun tick(inside: Boolean, changed: Boolean, breached: Boolean) {
    if (breached) alert = 40 else if (alert > 0) alert--
    if (inside || changed || breached) linger = 40 else if (linger > 0) linger--
  }
}

/** 参加者ごとに元の表示を保持し、自分が設定したものだけを片付ける。 */
internal class TankBattleHud(private val plugin: Plugin, private val player: Player) {
  private val previous = player.scoreboard
  private val board = Bukkit.getScoreboardManager().newScoreboard
  private val sidebar =
      board.registerNewObjective("battle", Criteria.DUMMY, battleText("§6§l戦車バトル")).apply {
        displaySlot = DisplaySlot.SIDEBAR
        numberFormat(NumberFormat.blank())
      }
  private val bar =
      BossBar.bossBar(Component.empty(), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS)
  private val second =
      BossBar.bossBar(Component.empty(), 0f, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS)
  private val indicator = CaptureIndicator()
  private var finale = false
  private var visible = false
  private var tab = false
  private var header: Component? = null
  private var footer: Component? = null
  private var oldLines = emptyList<String>()

  fun update(view: BattleView) {
    val id = player.uniqueId
    val rules = view.rules
    val team = rules.members.getValue(id).team
    val left = view.match.countdownSeconds
    val lines = view.side(id)
    for (i in 0 until maxOf(lines.size, oldLines.size)) {
      if (lines.getOrNull(i) == oldLines.getOrNull(i)) continue
      val key = "battle$i"
      if (i >= lines.size) board.resetScores(key)
      else
          sidebar.getScore(key).apply {
            score = 15 - i
            customName(battleText(lines[i]))
          }
    }
    if (oldLines.isEmpty()) player.scoreboard = board
    oldLines = lines
    if (rules.running) {
      if (!tab) {
        header = player.playerListHeader()
        footer = player.playerListFooter()
        player.setMetadata("oyasaigames.tab_override", FixedMetadataValue(plugin, true))
        tab = true
      }
      updateTable(view)
      bar.progress((maxOf(view.red, view.blue).toFloat() / view.scoring.target).coerceIn(0f, 1f))
      bar.color(
          when {
            view.red == view.blue -> BossBar.Color.WHITE
            view.red > view.blue -> BossBar.Color.RED
            else -> BossBar.Color.BLUE
          }
      )
      if (!finale && rules.finale) {
        finale = true
        player.playSound(player.location, Sound.BLOCK_BELL_RESONATE, 0.7f, 1f)
      }
      val hint =
          when {
            rules.finale -> "§c§l"
            rules.gauge.scoringSide == team -> "§a"
            rules.gauge.scoringSide == null -> "§e"
            else -> "§c"
          }
      bar.name(battleText("${view.score} §7| §f残り ${view.clock} §7| $hint${view.prediction(team)}"))
    } else if (left > 0) {
      bar.progress(left / 15f).name(battleText("§f試合開始まで §e${left}秒 §7| ${view.lineup}"))
    }
    if (visible != (rules.running || left > 0)) {
      visible = !visible
      if (visible) player.showBossBar(bar) else player.hideBossBar(bar)
    }
  }

  private fun updateTable(view: BattleView) {
    // 2本目のボスバーと戦績の最初の2行が重ならないようにする。
    val space = if (indicator.visible) Component.text("\n\n") else Component.empty()
    player.sendPlayerListHeaderAndFooter(
        Component.empty(),
        space.append(view.table(player.uniqueId, compact = true)),
    )
  }

  fun progress(view: BattleView, inside: Boolean, changed: Boolean, breached: Boolean) {
    val wasVisible = indicator.visible
    indicator.tick(inside, changed, breached)
    if (tab && indicator.visible != wasVisible) updateTable(view)
    if (breached) player.playSound(player.location, Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 0.6f)
    if (!indicator.visible) {
      if (wasVisible) player.hideBossBar(second)
      return
    }
    val value = view.rules.gauge.percent
    val alert = if (indicator.warning) "§c奪われそう！ §r" else ""
    second.color(
        when {
          value > 0 -> BossBar.Color.RED
          value < 0 -> BossBar.Color.BLUE
          else -> BossBar.Color.WHITE
        }
    )
    second.progress(kotlin.math.abs(value) / 100f)
    second.name(battleText("$alert${view.progress}"))
    if (!wasVisible) player.showBossBar(second)
  }

  fun close() {
    if (indicator.visible) player.hideBossBar(second)
    if (tab) player.removeMetadata("oyasaigames.tab_override", plugin)
    if (player.scoreboard === board) player.scoreboard = previous
    if (tab)
        player.sendPlayerListHeaderAndFooter(
            header ?: Component.empty(),
            footer ?: Component.empty(),
        )
    if (visible) player.hideBossBar(bar)
    player.sendActionBar(Component.empty())
    player.clearTitle()
  }
}
