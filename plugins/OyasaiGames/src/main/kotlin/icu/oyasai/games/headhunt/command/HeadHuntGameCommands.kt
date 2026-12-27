package icu.oyasai.games.headhunt.command

import icu.oyasai.games.headhunt.manager.GameManager
import icu.oyasai.games.headhunt.manager.StartError
import icu.oyasai.games.headhunt.manager.TreasureManager
import icu.oyasai.games.headhunt.model.GameMode
import icu.oyasai.games.headhunt.model.TeamMode
import icu.oyasai.games.headhunt.util.broadcastLegacy
import org.bukkit.command.CommandSender

internal class HeadHuntGameCommands(
    private val treasureManager: TreasureManager,
    private val gameManager: GameManager,
) {
  // ---- setmode ----

  fun handleSetMode(
      sender: CommandSender,
      args: Array<out String>,
  ) {
    if (!requireAdmin(sender)) return
    val player = requirePlayer(sender) ?: return
    when (args.getOrNull(1)?.lowercase()) {
      "on" -> {
        if (gameManager.isRunning) {
          sender.sendMessage(PREFIX + "ゲーム進行中は設定モードをONにできません。")
          return
        }
        gameManager.setSetMode(player.uniqueId, true)
        sender.sendMessage(PREFIX + "宝HEAD設定モードをONにしました。")
      }

      "off" -> {
        gameManager.setSetMode(player.uniqueId, false)
        sender.sendMessage(PREFIX + "宝HEAD設定モードをOFFにしました。")
      }

      else -> {
        sender.sendMessage(PREFIX + "使い方: /headhunt setmode <on|off>")
      }
    }
  }

  // ---- start ----

  fun handleStart(
      sender: CommandSender,
      args: Array<out String>,
  ) {
    if (!requireAdmin(sender)) return
    val mode =
        when (args.getOrNull(1)?.lowercase()) {
          "solo" -> {
            GameMode.SOLO
          }

          "team" -> {
            GameMode.TEAM
          }

          else -> {
            sender.sendMessage(PREFIX + "使い方: /headhunt start <solo|team> [shared|individual]")
            return
          }
        }

    val teamMode =
        if (mode == GameMode.TEAM) {
          when (args.getOrNull(2)?.lowercase()) {
            null -> {
              TeamMode.SHARED
            }

            "shared" -> {
              TeamMode.SHARED
            }

            "individual" -> {
              TeamMode.INDIVIDUAL
            }

            else -> {
              sender.sendMessage(PREFIX + "使い方: /headhunt start team <shared|individual>")
              return
            }
          }
        } else {
          TeamMode.SHARED
        }

    val validationIssues = treasureManager.validateAll()
    if (validationIssues.isNotEmpty()) {
      sender.sendMessage(PREFIX + "宝HEADの登録情報に${validationIssues.size}件の問題があるため開始できません。")
      sendValidationIssues(sender, validationIssues)
      sender.sendMessage(PREFIX + "/headhunt repair で修復してから再確認してください。")
      return
    }

    val error = gameManager.start(mode, teamMode)
    if (error != null) {
      val message =
          when (error) {
            StartError.AlreadyRunning -> "既にイベントが進行中です。"
            StartError.NoTreasures -> "宝HEADが1件も登録されていません。"
            StartError.NotEnoughTeams -> "メンバーがいる参加チームが2つ以上必要です。"
          }
      sender.sendMessage(PREFIX + message)
      return
    }

    val modeLabel =
        if (mode == GameMode.SOLO) {
          "個人戦"
        } else {
          "チーム戦 (" + (if (teamMode == TeamMode.SHARED) "共有" else "個人発見") + ")"
        }
    val participationLabel =
        if (mode == GameMode.TEAM) {
          " / ${gameManager.activeTeamCount}チーム・${gameManager.activeParticipantCount}人"
        } else {
          ""
        }
    val message =
        PREFIX +
            "HeadHuntイベントを開始しました！ [" +
            modeLabel +
            "] 対象: " +
            treasureManager.size +
            "件" +
            participationLabel
    broadcastLegacy(message)
  }

  // ---- reset / stop ----

  fun handleReset(sender: CommandSender) {
    if (!requireAdmin(sender)) return
    gameManager.resetProgress()
    sender.sendMessage(PREFIX + "発見状況をリセットしました。宝の座標定義はそのまま残っています。")
  }

  fun handleStop(sender: CommandSender) {
    if (!requireAdmin(sender)) return
    gameManager.stop()
    sender.sendMessage(PREFIX + "HeadHuntイベントを終了しました。")
  }
}
