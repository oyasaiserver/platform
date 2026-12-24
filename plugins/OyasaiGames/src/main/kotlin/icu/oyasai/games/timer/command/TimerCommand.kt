package icu.oyasai.games.timer.command

import icu.oyasai.games.timer.TimerManager
import icu.oyasai.games.timer.TimerPermissions
import icu.oyasai.games.timer.display.DisplayManager
import icu.oyasai.games.timer.group.TimerGroupManager
import icu.oyasai.games.timer.gui.TimerGui
import icu.oyasai.games.timer.model.BarDirection
import icu.oyasai.games.timer.model.DisplayMode
import icu.oyasai.games.timer.util.TimeText
import icu.oyasai.games.timer.util.sendMini
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player

/**
 * `/timer` コマンド。サブコマンドは、実行したプレイヤーが所属するグループのタイマーを操作する。
 * - 誰でも使える: gui / leave / hide / help
 * - 全体表示の切り替え（global）: 権限の確認は [TimerGui.toggleGlobal] が行う
 * - 管理者（oyasaigames.timer.admin）だけ: 上記以外
 */
class TimerCommand(private val groupManager: TimerGroupManager, private val timerGui: TimerGui) :
    CommandExecutor, TabCompleter {

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    // 引数なしでプレイヤー実行時はGUIを開く
    if (args.isEmpty()) {
      if (sender is Player) timerGui.open(sender) else sendHelp(sender, label)
      return true
    }

    val typed = args[0].lowercase()
    val sub = ALIASES[typed] ?: typed
    if (sub == "help") {
      sendHelp(sender, label)
      return true
    }

    // グループ機能はプレイヤー専用
    if (sender !is Player) {
      sender.sendMini("<red>このコマンドはプレイヤーのみ実行できます。</red>")
      return true
    }

    when (sub) {
      "gui" -> timerGui.open(sender)
      "leave" -> timerGui.leaveGroup(sender)
      "name" -> timerGui.nameCommand(sender, args.drop(1).joinToString(" "))
      "global" -> {
        timerGui.toggleGlobal(sender)
        timerGui.refreshOpenGuis()
      }
      "hide" -> {
        timerGui.toggleGlobalHidden(sender)
        timerGui.refreshOpenGuis()
      }
      in ADMIN_SUBCOMMANDS -> runAdminCommand(sender, label, typed, sub, args)
      else -> {
        sender.sendMini("<red>不明なサブコマンドです: ${args[0]}</red>")
        sendHelp(sender, label)
      }
    }
    return true
  }

  // ---- 管理者のサブコマンド ----

  private fun runAdminCommand(
      player: Player,
      label: String,
      typed: String,
      sub: String,
      args: Array<out String>,
  ) {
    if (!player.hasPermission(ADMIN_PERMISSION)) {
      player.sendMini("<red>権限がありません。</red>")
      return
    }
    val timer = groupManager.groupFor(player.uniqueId)
    when (sub) {
      "pomodoro" -> {
        timer.displayManager.ensureWorld(DisplayManager.frontOf(player))
        timer.startPomodoro()
      }
      "start" -> start(player, timer, "/$label $typed", args)
      "pause" ->
          reply(
              player,
              timer.pause(),
              "<yellow>タイマーを一時停止しました。</yellow>",
              "<red>一時停止できるタイマーが稼働していません。</red>",
          )
      "resume" ->
          reply(
              player,
              timer.resume(),
              "<green>タイマーを再開しました。</green>",
              "<red>再開できる一時停止中タイマーがありません。</red>",
          )
      "stop" -> {
        timer.stop()
        player.sendMini("<yellow>タイマーを終了しました。</yellow>")
      }
      "reset" -> {
        timer.reset()
        player.sendMini("<green>タイマーをリセットしました。</green>")
      }
      "direction" -> direction(player, timer, "/$label $typed", args)
      "blink" -> blink(player, timer, "/$label $typed", args)
      "spawn" -> spawn(player, timer, args)
      "remove" -> {
        timer.displayManager.switchMode(DisplayMode.ACTIONBAR, player.eyeLocation)
        timer.updateDisplay()
        player.sendMini("<yellow>ワールド設置型タイマーを非表示にしました。</yellow>")
      }
    }
  }

  private fun start(
      player: Player,
      timer: TimerManager,
      usedCommand: String,
      args: Array<out String>,
  ) {
    if (args.size < 2) {
      player.sendMini("<red>使用方法: $usedCommand <時間> (例: 5m, 1h30m, 90s, 300)</red>")
      return
    }
    val seconds = TimeText.parse(args[1])
    if (seconds == null) {
      player.sendMini("<red>時間の指定が正しくありません: ${args[1]} (例: 5m, 1h30m, 90s, 300)</red>")
      return
    }
    timer.displayManager.ensureWorld(DisplayManager.frontOf(player))
    timer.start(seconds)
    player.sendMini("<green>タイマーを開始しました: <yellow>${args[1]}</yellow> (${seconds}秒)</green>")
  }

  private fun direction(
      player: Player,
      timer: TimerManager,
      usedCommand: String,
      args: Array<out String>,
  ) {
    if (args.size < 2) {
      player.sendMini(
          "<gold>現在の目盛りの減る方向: <yellow>${timer.barDirection.displayName}</yellow></gold>"
      )
      player.sendMini("<gray>切り替え: $usedCommand <right|left|toggle></gray>")
      return
    }
    val target =
        when (args[1].lowercase()) {
          "toggle",
          "t" -> timer.barDirection.toggle()
          else -> BarDirection.parse(args[1])
        }
    if (target == null) {
      player.sendMini("<red>選択肢: right (右から減る), left (左から減る), toggle</red>")
      return
    }
    timer.barDirection = target
    timer.updateDisplay()
    timer.notifySettingsChanged()
    player.sendMini("<green>目盛りの減る方向を <yellow>${target.displayName}</yellow> に変更しました！</green>")
  }

  private fun blink(
      player: Player,
      timer: TimerManager,
      usedCommand: String,
      args: Array<out String>,
  ) {
    if (args.size < 2) {
      val current = if (timer.blinkEnabled) "<green>有効</green>" else "<red>無効</red>"
      player.sendMini("<gold>赤ゾーンの点滅演出: $current</gold>")
      player.sendMini("<gray>切り替え: $usedCommand <on|off|toggle></gray>")
      return
    }
    when (args[1].lowercase()) {
      "on",
      "enable",
      "true" -> {
        setBlink(timer, true)
        player.sendMini("<green>赤ゾーンの点滅演出を <bold>有効</bold> にしました。</green>")
      }
      "off",
      "disable",
      "false" -> {
        setBlink(timer, false)
        player.sendMini("<yellow>赤ゾーンの点滅演出を <bold>無効</bold> にしました。</yellow>")
      }
      "toggle",
      "t" -> {
        setBlink(timer, !timer.blinkEnabled)
        val state = if (timer.blinkEnabled) "<green>有効</green>" else "<yellow>無効</yellow>"
        player.sendMini("<gold>赤ゾーンの点滅演出を $state に切り替えました。</gold>")
      }
      else -> player.sendMini("<red>選択肢: on, off, toggle</red>")
    }
  }

  private fun setBlink(timer: TimerManager, enabled: Boolean) {
    timer.blinkEnabled = enabled
    timer.notifySettingsChanged()
  }

  private fun spawn(player: Player, timer: TimerManager, args: Array<out String>) {
    val scale = args.getOrNull(1)?.toFloatOrNull() ?: timer.config.worldScale
    val location = DisplayManager.frontOf(player)

    timer.displayManager.placeWorld(location, scale)
    timer.updateDisplay()
    player.sendMini(
        "<green>目の前にワールド設置型タイマー(TextDisplay)を設置しました！" +
            " (X: ${location.blockX}, Y: ${location.blockY}, Z: ${location.blockZ}, Scale: $scale)</green>"
    )
  }

  private fun reply(player: Player, succeeded: Boolean, success: String, failure: String) {
    player.sendMini(if (succeeded) success else failure)
  }

  // ---- ヘルプ・タブ補完 ----

  private fun sendHelp(sender: CommandSender, label: String) {
    sender.sendMini("<gold><bold>=== おやさいタイマー ===</bold></gold>")
    for ((usage, description) in HELP_LINES) {
      sender.sendMini(
          "<yellow>/$label$usage</yellow> <gray>$description</gray>".replace("{label}", label)
      )
    }
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): List<String> {
    val isAdmin = sender.hasPermission(ADMIN_PERMISSION)
    if (args.size == 1) {
      val candidates = if (isAdmin) ADMIN_TAB_COMPLETIONS else PUBLIC_TAB_COMPLETIONS
      return candidates.startingWith(args[0])
    }
    if (!isAdmin || args.size != 2) return emptyList()

    val values =
        when (args[0].lowercase()) {
          "start",
          "s" -> listOf("1m", "3m", "5m", "10m", "15m", "25m", "30m", "60s")
          "direction",
          "dir" -> listOf("right", "left", "toggle")
          "blink",
          "b" -> listOf("on", "off", "toggle")
          "spawn" -> listOf("1.0", "2.0", "2.5", "3.0", "5.0")
          else -> emptyList()
        }
    return values.startingWith(args[1])
  }

  private fun List<String>.startingWith(prefix: String) = filter {
    it.startsWith(prefix.lowercase())
  }

  private companion object {
    const val ADMIN_PERMISSION = TimerPermissions.ADMIN

    /** 短縮形 → 正式名 */
    val ALIASES =
        mapOf(
            "h" to "help",
            "menu" to "gui",
            "g" to "gui",
            "m" to "gui",
            "pomo" to "pomodoro",
            "s" to "start",
            "p" to "pause",
            "r" to "resume",
            "dir" to "direction",
            "b" to "blink",
            "rm" to "remove",
        )

    /** 管理者（oyasaigames.timer.admin）だけが使えるサブコマンド */
    val ADMIN_SUBCOMMANDS =
        setOf(
            "pomodoro",
            "start",
            "pause",
            "resume",
            "stop",
            "reset",
            "direction",
            "blink",
            "spawn",
            "remove",
        )

    val PUBLIC_TAB_COMPLETIONS = listOf("gui", "leave", "name", "hide", "help")

    val ADMIN_TAB_COMPLETIONS =
        listOf("gui", "leave", "name", "hide", "global") +
            listOf("pomodoro", "pomo", "start", "s", "pause", "p", "resume", "r", "stop", "reset") +
            listOf("direction", "dir", "blink", "b", "spawn", "remove", "rm", "help")

    /** ヘルプの1行ごとの (コマンドの書き方, 説明)。`{label}` は実行されたコマンド名に置き換わる */
    val HELP_LINES =
        listOf(
            "" to "- GUIコントロールパネルを開く",
            " leave" to "- タイマーのグループから抜ける",
            " name [名前]" to "- タイマーに名前を付ける (「なし」で消す)",
            " global" to "- 全体表示の切り替え (OPのみ)",
            " hide" to "- 全体表示を自分の画面で隠す/戻す",
            " pomodoro" to "(短縮: /{label} pomo) - ポモドーロタイマー開始",
            " start <時間>" to "(短縮: /{label} s) - タイマー開始 (例: 5m, 1h, 90s)",
            " pause" to "(短縮: /{label} p) - 一時停止",
            " resume" to "(短縮: /{label} r) - 再開",
            " stop" to "- タイマー終了",
            " reset" to "- タイマー初期化再開",
            " direction <right|left|toggle>" to "(短縮: /{label} dir) - 目盛りの減る方向 (右/左)",
            " blink <on|off|toggle>" to "(短縮: /{label} b) - 赤ゾーン点滅のON/OFF",
            " spawn [倍率]" to "- 目の前にワールド設置型タイマーを設置",
            " remove" to "(短縮: /{label} rm) - 設置型タイマーをすべて撤去",
        )
  }
}
