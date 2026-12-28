package icu.oyasai.games.headhunt.command

import icu.oyasai.games.headhunt.manager.GameManager
import icu.oyasai.games.headhunt.manager.TeamManager
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

internal class HeadHuntTeamCommands(
    private val teamManager: TeamManager,
    private val gameManager: GameManager,
) {
  private fun requireUse(sender: CommandSender): Boolean {
    if (!sender.hasPermission("headhunt.use") && !sender.hasPermission("headhunt.admin")) {
      sender.sendMessage(PREFIX + "この操作を行う権限がありません。")
      return false
    }
    return true
  }

  private fun resolveTargetPlayer(
      sender: CommandSender,
      targetName: String?,
  ): Player? {
    if (targetName != null) {
      val target = Bukkit.getPlayer(targetName)
      if (target == null) {
        sender.sendMessage(PREFIX + "プレイヤー $targetName が見つかりません（オンラインである必要があります）。")
        return null
      }
      return target
    }
    return requirePlayer(sender)
  }

  // ---- team ----

  fun handleTeam(
      sender: CommandSender,
      args: Array<out String>,
  ) {
    when (args.getOrNull(1)?.lowercase()) {
      "create" -> handleTeamCreate(sender, args)
      "join" -> handleTeamJoin(sender, args)
      "leave" -> handleTeamLeave(sender, args)
      "delete" -> handleTeamDelete(sender, args)
      "list" -> handleTeamList(sender)
      "info" -> handleTeamInfo(sender, args)
      else ->
          sender.sendMessage(PREFIX + "使い方: /headhunt team <create|join|leave|delete|list|info>")
    }
  }

  private fun requireTeamNameArg(
      sender: CommandSender,
      args: Array<out String>,
  ): String? {
    val name = args.getOrNull(2)
    if (name.isNullOrBlank()) {
      sender.sendMessage(PREFIX + "チーム名を指定してください。")
      return null
    }
    return name
  }

  private fun requireTeamsUnlocked(sender: CommandSender): Boolean {
    if (gameManager.isRunning) {
      sender.sendMessage(PREFIX + "イベント進行中はチーム編成を変更できません。")
      return false
    }
    return true
  }

  private fun handleTeamCreate(
      sender: CommandSender,
      args: Array<out String>,
  ) {
    if (!requireAdmin(sender)) return
    if (!requireTeamsUnlocked(sender)) return
    val name = requireTeamNameArg(sender, args) ?: return
    if (!teamManager.create(name)) {
      sender.sendMessage(PREFIX + "チーム " + name + " は既に存在します。")
      return
    }
    sender.sendMessage(PREFIX + "チーム " + name + " を作成しました。")
  }

  private fun handleTeamJoin(
      sender: CommandSender,
      args: Array<out String>,
  ) {
    if (!requireAdmin(sender)) return
    if (!requireTeamsUnlocked(sender)) return
    val name = requireTeamNameArg(sender, args) ?: return
    val target = resolveTargetPlayer(sender, args.getOrNull(3)) ?: return

    if (teamManager.find(name) == null) {
      sender.sendMessage(PREFIX + "チーム " + name + " は存在しません。")
      return
    }
    val currentTeam = teamManager.teamOf(target.uniqueId)
    if (currentTeam != null) {
      sender.sendMessage(PREFIX + target.name + " は既にチーム " + currentTeam.name + " に所属しています。")
      return
    }
    teamManager.addMember(name, target.uniqueId)
    sender.sendMessage(PREFIX + target.name + " をチーム " + name + " に参加させました。")
  }

  private fun handleTeamLeave(
      sender: CommandSender,
      args: Array<out String>,
  ) {
    if (!requireAdmin(sender)) return
    if (!requireTeamsUnlocked(sender)) return
    val target = resolveTargetPlayer(sender, args.getOrNull(2)) ?: return
    if (!teamManager.removeMember(target.uniqueId)) {
      sender.sendMessage(PREFIX + target.name + " はどのチームにも所属していません。")
      return
    }
    sender.sendMessage(PREFIX + target.name + " をチームから離脱させました。")
  }

  private fun handleTeamDelete(
      sender: CommandSender,
      args: Array<out String>,
  ) {
    if (!requireAdmin(sender)) return
    if (!requireTeamsUnlocked(sender)) return
    val name = requireTeamNameArg(sender, args) ?: return
    if (!teamManager.delete(name)) {
      sender.sendMessage(PREFIX + "チーム " + name + " は存在しません。")
      return
    }
    sender.sendMessage(PREFIX + "チーム " + name + " を削除しました。")
  }

  private fun handleTeamList(sender: CommandSender) {
    if (!requireUse(sender)) return
    val teams = teamManager.all()
    if (teams.isEmpty()) {
      sender.sendMessage(PREFIX + "作成されているチームはありません。")
      return
    }
    sender.sendMessage(PREFIX + "チーム一覧 (" + teams.size + "件):")
    for (team in teams) {
      val memberNames =
          team.members.joinToString(", ") { Bukkit.getOfflinePlayer(it).name ?: it.toString() }
      sender.sendMessage("- " + team.name + " [" + team.members.size + "人]: " + memberNames)
    }
  }

  private fun handleTeamInfo(
      sender: CommandSender,
      args: Array<out String>,
  ) {
    if (!requireUse(sender)) return
    val name = args.getOrNull(2)
    val team =
        if (name != null) {
          teamManager.find(name)
        } else {
          val player = requirePlayer(sender) ?: return
          teamManager.teamOf(player.uniqueId)
        }

    if (team == null) {
      val message = if (name != null) "チーム " + name + " は存在しません。" else "どのチームにも所属していません。"
      sender.sendMessage(PREFIX + message)
      return
    }

    val memberNames =
        team.members.joinToString(", ") { Bukkit.getOfflinePlayer(it).name ?: it.toString() }
    sender.sendMessage(PREFIX + "チーム " + team.name + " [" + team.members.size + "人]")
    sender.sendMessage("メンバー: " + memberNames)
  }
}
