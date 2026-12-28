package icu.oyasai.games.headhunt.command

import icu.oyasai.games.headhunt.manager.GameManager
import icu.oyasai.games.headhunt.manager.TreasureManager
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

private const val CONFIRM_TIMEOUT_MILLIS = 30_000L

internal class HeadHuntTreasureCommands(
    private val treasureManager: TreasureManager,
    private val gameManager: GameManager,
) {
  private val pendingDeleteConfirmations: MutableMap<String, Long> = mutableMapOf()

  // ---- list ----

  fun handleList(sender: CommandSender) {
    if (!requireAdmin(sender)) return
    val treasures = treasureManager.all()
    if (treasures.isEmpty()) {
      sender.sendMessage(PREFIX + "宝HEADは登録されていません。")
      return
    }
    sender.sendMessage(PREFIX + "登録済み宝HEAD (" + treasures.size + "件):")
    for (treasure in treasures) {
      val line =
          "- " +
              treasure.id +
              " : " +
              treasure.worldName +
              " (" +
              treasure.x +
              ", " +
              treasure.y +
              ", " +
              treasure.z +
              ")"
      sender.sendMessage(line)
    }
  }

  // ---- deleteall ----

  fun handleDeleteAll(
      sender: CommandSender,
      args: Array<out String>,
  ) {
    if (!requireAdmin(sender)) return
    if (gameManager.isRunning) {
      sender.sendMessage(PREFIX + "イベント進行中はdeleteallを実行できません。先に /headhunt stop を実行してください。")
      return
    }

    val now = System.currentTimeMillis()
    pendingDeleteConfirmations.entries.removeIf { now - it.value > CONFIRM_TIMEOUT_MILLIS }
    val senderKey = if (sender is Player) sender.uniqueId.toString() else "console:${sender.name}"
    if (args.getOrNull(1)?.lowercase() == "confirm") {
      val requestedAt = pendingDeleteConfirmations[senderKey]
      if (requestedAt == null || now - requestedAt > CONFIRM_TIMEOUT_MILLIS) {
        pendingDeleteConfirmations.remove(senderKey)
        sender.sendMessage(PREFIX + "確認がタイムアウトしました。もう一度 /headhunt deleteall を実行してください。")
        return
      }
      pendingDeleteConfirmations.remove(senderKey)
      val result = treasureManager.clearAll()
      val saved = treasureManager.save()
      if (!saved) {
        sender.sendMessage(PREFIX + "§c宝HEAD情報の保存に失敗しました。コンソールを確認してください。")
        return
      }
      sender.sendMessage(PREFIX + "${result.removed}件の宝HEAD情報を削除しました。")
      if (result.retained.isNotEmpty()) {
        sender.sendMessage(PREFIX + "§e${result.retained.size}件はワールドまたはブロックを更新できず保持しました。")
        sendValidationIssues(sender, result.retained)
      }
      return
    }

    pendingDeleteConfirmations[senderKey] = now
    sender.sendMessage(
        PREFIX + "全ての宝HEAD情報を削除します。30秒以内に /headhunt deleteall confirm を実行して確定してください。"
    )
  }

  // ---- validate / repair ----

  fun handleValidate(sender: CommandSender) {
    if (!requireAdmin(sender)) return
    val issues = treasureManager.validateAll()
    if (issues.isEmpty()) {
      sender.sendMessage(PREFIX + "全ての宝HEAD登録が正常です。")
      return
    }
    sender.sendMessage(PREFIX + "§e宝HEADの登録情報に${issues.size}件の問題があります。")
    sendValidationIssues(sender, issues)
  }

  fun handleRepair(sender: CommandSender) {
    if (!requireAdmin(sender)) return
    if (gameManager.isRunning) {
      sender.sendMessage(PREFIX + "イベント進行中は修復できません。先に /headhunt stop を実行してください。")
      return
    }
    val result = treasureManager.repairAll()
    val saved = treasureManager.save()
    if (!saved) {
      sender.sendMessage(PREFIX + "§c修復結果の保存に失敗しました。コンソールを確認してください。")
      return
    }
    sender.sendMessage(
        PREFIX + "宝HEAD情報を修復しました。PDC修復: ${result.repaired}件、無効定義削除: ${result.removed}件",
    )
    if (result.unresolved.isNotEmpty()) {
      sender.sendMessage(PREFIX + "§e${result.unresolved.size}件は自動修復できませんでした。")
      sendValidationIssues(sender, result.unresolved)
    }
  }
}

internal fun sendValidationIssues(
    sender: CommandSender,
    issues: List<icu.oyasai.games.headhunt.manager.TreasureValidationIssue>,
) {
  for (issue in issues.take(10)) {
    val treasure = issue.treasure
    sender.sendMessage(
        "- ${treasure.id}: ${treasure.worldName} (${treasure.x}, ${treasure.y}, ${treasure.z}) - ${issue.reason}",
    )
  }
  if (issues.size > 10) {
    sender.sendMessage(PREFIX + "ほか${issues.size - 10}件の問題があります。")
  }
}
