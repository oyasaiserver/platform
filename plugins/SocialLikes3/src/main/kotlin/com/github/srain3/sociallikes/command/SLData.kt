package com.github.srain3.sociallikes.command

import com.github.srain3.sociallikes.Tools
import com.github.srain3.sociallikes.Tools.color
import com.github.srain3.sociallikes.datas.SLDatabase
import com.github.srain3.sociallikes.stats.SLDataLogger
import com.github.srain3.sociallikes.stats.SLDataStatsService.RankingPeriod
import io.papermc.paper.event.player.PlayerCustomClickEvent
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent

@Suppress("UnstableApiUsage")
object SLData : CommandExecutor, TabCompleter, Listener {
  private val dialogStatsAliases = setOf("stats2", "stats", "detail", "details")

  internal fun reloadDialogRenderConfig(): DialogRenderConfig = loadDialogRenderConfig()

  internal fun reloadDialogStatsText(): DialogStatsText = loadDialogStatsText()

  @EventHandler(ignoreCancelled = false)
  fun onDialogClick(event: PlayerCustomClickEvent) = SLDataDialogs.onDialogClick(event)

  @EventHandler fun onQuit(event: PlayerQuitEvent) = SLDataDialogs.onQuit(event)

  internal fun openDialogStats(
      player: Player,
      targetUuid: UUID = player.uniqueId,
      targetName: String = player.name,
      category: DialogStatsCategory = SLDataDialogs.currentCategory(player),
      period: RankingPeriod = SLDataDialogs.currentPeriod(player),
  ) = SLDataDialogs.openDialogStats(player, targetUuid, targetName, category, period)

  /**
   * Loads the editable stats2 copy on enable so syntax errors are visible before a player opens it.
   */
  fun init() {
    reloadDialogStatsText()
  }

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (!command.name.equals("sldata", ignoreCase = true)) return false

    if (sender !is Player) {
      // コンソールからの実行はダンプまたはリロードのみ許可
      if (
          args.getOrNull(0)?.equals("dialog", ignoreCase = true) == true &&
              args.getOrNull(1)?.lowercase() in dialogStatsAliases &&
              args.getOrNull(2)?.equals("dump", ignoreCase = true) == true
      ) {
        dumpDialogStatsFromConsole(sender, args)
        SLDataLogger.log(sender, label, args.toList(), 0, true, "Console dump")
        return true
      }
      if (args.firstOrNull()?.lowercase() in setOf("reload", "dump")) {
        sender.sendMessage(Tools.socialLikesLOGO + " &c管理コマンドは /sldataop を使用してください。".color())
        SLDataLogger.log(sender, label, args.toList(), 0, false, "Redirected to /sldataop")
        return true
      }
      sender.sendMessage(
          Tools.socialLikesLOGO + " &c/sldata はプレイヤー専用です。管理用は /sldataop を使用してください。".color()
      )
      SLDataLogger.log(sender, label, args.toList(), 0, false, "Console execution blocked")
      return true
    }

    val t0 = System.currentTimeMillis()
    val sub = args.firstOrNull()?.lowercase()

    when (sub) {
      null,
      "",
      "stats",
      "stats2",
      "fast",
      "speed",
      "overview" -> {
        // デフォルト: 自身の総合統計ダイアログ（タブ切り替え対応）を即座に開く
        SLDataDialogs.open(sender, SLDataView(SLDataTab.YOU, RankingPeriod.ALL))
        SLDataLogger.log(
            sender,
            label,
            args.toList(),
            System.currentTimeMillis() - t0,
            true,
            "You screen opened",
        )
      }
      "ranking",
      "rank",
      "top",
      "top5",
      "leaders" -> {
        SLDataDialogs.open(sender, SLDataView(SLDataTab.RANKING, RankingPeriod.WEEK))
        SLDataLogger.log(
            sender,
            label,
            args.toList(),
            System.currentTimeMillis() - t0,
            true,
            "Ranking dialog opened",
        )
      }
      "server" -> {
        SLDataDialogs.openServerPublicityStats(sender)
        SLDataLogger.log(
            sender,
            label,
            args.toList(),
            System.currentTimeMillis() - t0,
            true,
            "Server stats dialog opened",
        )
      }
      "week",
      "month",
      "year" -> {
        SLDataDialogs.open(sender, SLDataView(SLDataTab.TREND, parseTrendPeriod(args.toList())))
        SLDataLogger.log(
            sender,
            label,
            args.toList(),
            System.currentTimeMillis() - t0,
            true,
            "Period dialog: $sub",
        )
      }
      "dialog" -> {
        handleDialog(sender, args.drop(1))
        SLDataLogger.log(
            sender,
            label,
            args.toList(),
            System.currentTimeMillis() - t0,
            true,
            "Legacy dialog command",
        )
      }
      "help" -> {
        sendModeList(sender)
        SLDataLogger.log(
            sender,
            label,
            args.toList(),
            System.currentTimeMillis() - t0,
            true,
            "help",
        )
      }
      else -> {
        if (sender.isOp) {
          sender.sendMessage(Tools.socialLikesLOGO + " &e管理・デバッグ機能は &f/sldataop &eに移行しました。".color())
        }
        sender.sendMessage(
            Tools.socialLikesLOGO + " &c不明な引数です。&f/sldata &cで総合統計ダイアログを開きます。".color()
        )
        SLDataLogger.log(
            sender,
            label,
            args.toList(),
            System.currentTimeMillis() - t0,
            false,
            "Unknown arg: ${args[0]}",
        )
      }
    }
    return true
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): MutableList<String> {
    if (!command.name.equals("sldata", ignoreCase = true)) return mutableListOf()
    return when (args.size) {
      1 ->
          listOf("ranking", "server", "week", "month", "year")
              .filter { it.startsWith(args[0], ignoreCase = true) }
              .toMutableList()
      else -> mutableListOf()
    }
  }

  private fun sendModeList(player: Player) {
    player.sendMessage(Tools.socialLikesLOGO + " &f/sldata コマンド一覧".color())
    player.sendMessage("&7/sldata &f- あなたのいいねの画面を開く".color())
    player.sendMessage("&7/sldata ranking &f- 制作者のいいねランキングを表示".color())
    player.sendMessage("&7/sldata week・month・year &f- 全体のいいねの推移を表示".color())
    player.sendMessage("&7/sldata server &f- 全員に公開する宣伝効果・掲載回数のサーバー集計を表示".color())
    if (player.isOp) {
      player.sendMessage("&e/sldataop &7- 管理者用コマンド（他プレイヤー統計等）".color())
    }
  }

  private fun handleDialog(player: Player, args: List<String>) {
    if (args.firstOrNull()?.equals("reload", ignoreCase = true) == true) {
      val config = reloadDialogRenderConfig()
      val statsText = reloadDialogStatsText()
      player.sendMessage(
          Tools.socialLikesLOGO +
              " &fdialog設定を再読込しました。style=${config.widthStyle.name.lowercase()} line='${config.lineChar}' empty='${config.emptyChar}' labels=${config.labelStyle.name.lowercase()} stats2-text=${statsText.loadedEntryCount}項目"
                  .color()
      )
      return
    }
    if (args.firstOrNull()?.lowercase() in setOf("ranking", "rank", "top", "top5", "leaders")) {
      SLDataDialogs.open(player, SLDataView(SLDataTab.RANKING, RankingPeriod.WEEK))
      return
    }
    if (args.firstOrNull()?.lowercase() in dialogStatsAliases) {
      handleDialogStats(player, args)
      return
    }
    SLDataDialogs.open(player, SLDataView(SLDataTab.TREND, parseTrendPeriod(args)))
  }

  private fun handleDialogStats(player: Player, args: List<String>) {
    if (args.getOrNull(1)?.equals("dump", ignoreCase = true) == true) {
      dumpDialogStats(player, args)
      return
    }
    if (args.getOrNull(1)?.equals("tab", ignoreCase = true) == true) {
      val category = args.getOrNull(2)?.let { DialogStatsCategory.parse(it) }
      if (category == null || args.size != 3) {
        player.sendMessage(
            Tools.socialLikesLOGO +
                " &c使い方: /sldata dialog stats2 tab <overview|personal|social|server>".color()
        )
        return
      }
      openDialogStats(player, category = category)
      return
    }
    val targetName = args.getOrNull(1)
    if (targetName == null) {
      openDialogStats(player)
      return
    }
    if (!player.isOp) {
      player.sendMessage(Tools.socialLikesLOGO + " &c他プレイヤーの詳細統計を表示できるのはOPのみです。".color())
      return
    }
    if (args.size > 2) {
      player.sendMessage(Tools.socialLikesLOGO + " &c使い方: /sldata dialog stats2 [プレイヤー名]".color())
      return
    }

    val target = Bukkit.getOfflinePlayer(targetName)
    if (!target.isOnline && !target.hasPlayedBefore()) {
      player.sendMessage(
          Tools.socialLikesLOGO + " &cプレイヤー「$targetName」が見つかりません。参加済みのプレイヤー名を指定してください。".color()
      )
      return
    }
    openDialogStats(player, target.uniqueId, target.name ?: targetName)
  }

  private fun dumpDialogStats(player: Player, args: List<String>) {
    dumpDialogStatsFromPlayer(player, args.drop(2).toTypedArray())
  }

  internal fun dumpDialogStatsFromPlayer(player: Player, args: Array<out String>) {
    if (!player.isOp) {
      player.sendMessage(Tools.socialLikesLOGO + " &c詳細統計dumpを実行できるのはOPのみです。".color())
      return
    }
    val targetName = args.firstOrNull()
    val target =
        if (targetName == null) SLDataDialogs.DialogStatsTarget(player.uniqueId, player.name)
        else {
          val dbUuid = SLDatabase.findUuidByNameBlocking(targetName)
          val offlinePlayer = Bukkit.getOfflinePlayer(targetName)
          val uuid =
              dbUuid
                  ?: if (
                      offlinePlayer.isOnline ||
                          offlinePlayer.hasPlayedBefore() ||
                          targetName.contains("dummy")
                  )
                      offlinePlayer.uniqueId
                  else null
          if (uuid == null) {
            player.sendMessage(
                Tools.socialLikesLOGO +
                    " &cプレイヤー「$targetName」が見つかりません。参加済みのプレイヤー名を指定してください。".color()
            )
            return
          }
          SLDataDialogs.DialogStatsTarget(uuid, offlinePlayer.name ?: targetName)
        }
    val outputFile = SLDataDialogs.writeDialogStatsDump(player, target.uuid, target.name)
    player.sendMessage(
        Tools.socialLikesLOGO +
            " &fdialog stats2 dump: ${target.name} の詳細統計を書き出しました: ${outputFile.path}".color()
    )
  }

  internal fun dumpDialogStatsFromConsole(sender: CommandSender, args: Array<out String>) {
    val targetName = args.lastOrNull()
    if (targetName == null || targetName.equals("dump", ignoreCase = true)) {
      sender.sendMessage(Tools.socialLikesLOGO + " &c使い方: /sldataop dump <プレイヤー名>".color())
      return
    }
    val dbUuid = SLDatabase.findUuidByNameBlocking(targetName)
    val offlinePlayer = Bukkit.getOfflinePlayer(targetName)
    val uuid =
        dbUuid
            ?: if (offlinePlayer.isOnline || offlinePlayer.hasPlayedBefore()) offlinePlayer.uniqueId
            else null
    if (uuid == null) {
      sender.sendMessage(
          Tools.socialLikesLOGO + " &cプレイヤー「$targetName」が見つかりません。参加済みのプレイヤー名を指定してください。".color()
      )
      return
    }
    val outputFile =
        SLDataDialogs.writeDialogStatsDump(null, uuid, offlinePlayer.name ?: targetName)
    sender.sendMessage(
        Tools.socialLikesLOGO +
            " &fdialog stats2 dump: ${offlinePlayer.name ?: targetName} の詳細統計を書き出しました: ${outputFile.path}"
                .color()
    )
  }
}
