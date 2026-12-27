package icu.oyasai.games.headhunt.command

import icu.oyasai.games.headhunt.manager.GameManager
import icu.oyasai.games.headhunt.manager.TeamManager
import icu.oyasai.games.headhunt.manager.TreasureManager
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player

internal const val PREFIX = "§6[HeadHunt] §r"

class HeadHuntCommand(
    treasureManager: TreasureManager,
    private val teamManager: TeamManager,
    gameManager: GameManager,
) : CommandExecutor, TabCompleter {
  private val game = HeadHuntGameCommands(treasureManager, gameManager)
  private val teams = HeadHuntTeamCommands(teamManager, gameManager)
  private val treasures = HeadHuntTreasureCommands(treasureManager, gameManager)

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (!canUse(sender)) {
      sender.sendMessage(PREFIX + "この操作を行う権限がありません。")
      return true
    }
    if (args.isEmpty()) {
      sendUsage(sender)
      return true
    }

    when (args[0].lowercase()) {
      "setmode" -> game.handleSetMode(sender, args)
      "start" -> game.handleStart(sender, args)
      "reset" -> game.handleReset(sender)
      "stop" -> game.handleStop(sender)
      "list" -> treasures.handleList(sender)
      "deleteall" -> treasures.handleDeleteAll(sender, args)
      "validate" -> treasures.handleValidate(sender)
      "repair" -> treasures.handleRepair(sender)
      "team" -> teams.handleTeam(sender, args)
      else -> sendUsage(sender)
    }
    return true
  }

  private fun sendUsage(sender: CommandSender) {
    sender.sendMessage(
        PREFIX + "/headhunt <setmode|start|reset|stop|list|deleteall|validate|repair|team> ..."
    )
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): List<String> {
    return completeHeadHunt(sender, args, teamManager)
  }
}

internal fun canUse(sender: CommandSender): Boolean =
    sender.hasPermission("headhunt.use") || sender.hasPermission("headhunt.admin")

internal fun requireAdmin(sender: CommandSender): Boolean {
  if (!sender.hasPermission("headhunt.admin")) {
    sender.sendMessage(PREFIX + "この操作を行う権限がありません。")
    return false
  }
  return true
}

internal fun requirePlayer(sender: CommandSender): Player? {
  if (sender !is Player) {
    sender.sendMessage(PREFIX + "このコマンドはプレイヤーのみ実行できます。")
    return null
  }
  return sender
}
