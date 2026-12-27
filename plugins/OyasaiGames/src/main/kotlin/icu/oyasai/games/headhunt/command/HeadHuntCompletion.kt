package icu.oyasai.games.headhunt.command

import icu.oyasai.games.headhunt.manager.TeamManager
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender

internal fun completeHeadHunt(
    sender: CommandSender,
    args: Array<out String>,
    teamManager: TeamManager,
): List<String> {
  if (!canUse(sender)) return emptyList()
  val isAdmin = sender.hasPermission("headhunt.admin")
  val canUse = sender.hasPermission("headhunt.use") || isAdmin
  return when (args.size) {
    1 -> {
      buildList {
            if (isAdmin)
                addAll(
                    listOf(
                        "setmode",
                        "start",
                        "reset",
                        "stop",
                        "list",
                        "deleteall",
                        "validate",
                        "repair",
                    )
                )
            if (canUse) add("team")
          }
          .filter { it.startsWith(args[0].lowercase()) }
    }

    2 -> {
      when (args[0].lowercase()) {
        "setmode" -> if (isAdmin) listOf("on", "off") else emptyList()
        "start" -> if (isAdmin) listOf("solo", "team") else emptyList()
        "deleteall" -> if (isAdmin) listOf("confirm") else emptyList()
        "team" ->
            buildList {
              if (isAdmin) addAll(listOf("create", "join", "leave", "delete"))
              if (canUse) addAll(listOf("list", "info"))
            }
        else -> emptyList()
      }.filter { it.startsWith(args[1].lowercase()) }
    }

    3 -> {
      when {
        isAdmin && args[0].equals("start", true) && args[1].equals("team", true) -> {
          listOf("shared", "individual")
        }

        isAdmin && args[0].equals("team", true) && args[1].equals("leave", true) -> {
          Bukkit.getOnlinePlayers().map { it.name }
        }

        isAdmin &&
            args[0].equals("team", true) &&
            args[1].lowercase() in listOf("join", "delete") -> {
          teamManager.all().map { it.name }
        }

        canUse && args[0].equals("team", true) && args[1].equals("info", true) -> {
          teamManager.all().map { it.name }
        }

        else -> {
          emptyList()
        }
      }.filter { it.startsWith(args[2].lowercase()) }
    }

    4 -> {
      if (isAdmin && args[0].equals("team", true) && args[1].equals("join", true)) {
        Bukkit.getOnlinePlayers().map { it.name }.filter { it.startsWith(args[3].lowercase()) }
      } else {
        emptyList()
      }
    }

    else -> {
      emptyList()
    }
  }
}
