package io.oyasai.worldgen.command

import io.oyasai.worldgen.config.editableHeightProperties
import io.oyasai.worldgen.config.worldGameModeValues
import io.oyasai.worldgen.world.WorldLifecycle
import java.io.IOException
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player

internal class OwgCommand(private val lifecycle: WorldLifecycle) : CommandExecutor, TabCompleter {
  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    when (args.firstOrNull()?.lowercase() ?: "status") {
      "status" -> lifecycle.statusLines().forEach(sender::sendMessage)
      "tp" -> {
        if (sender !is Player) {
          sender.sendMessage("[OWG] tp はプレイヤーから実行してください")
          return true
        }
        lifecycle.teleport(sender, args.getOrNull(1))
      }
      "load" -> {
        if (!requireAdmin(sender) || args.size != 2) {
          if (args.size != 2) sender.sendMessage("使い方: /owg load <ワールド>")
          return true
        }
        lifecycle.loadWorld(args[1], sender)
      }
      "create" -> {
        if (!requireAdmin(sender) || args.size != 3) {
          if (args.size != 3) sender.sendMessage("使い方: /owg create <名前> <void-end|flat>")
          return true
        }
        sender.sendMessage("[OWG] 高さ2032の展示用ワールドを作ります。普通のワールドは /mv create を使ってください")
        lifecycle.createWorld(args[1], args[2], sender)
      }
      "unload" -> {
        if (!requireAdmin(sender) || args.size != 2) {
          if (args.size != 2) sender.sendMessage("使い方: /owg unload <ワールド>")
          return true
        }
        lifecycle.unloadWorld(args[1], sender)
      }
      "config" -> {
        if (!requireAdmin(sender)) return true
        if (args.size != 5 || !args[2].equals("set", true)) {
          sender.sendMessage(
              "[OWG] 使い方: /owg config <ワールド> set <gamemode|allow-flight|spawn-y> <値>"
          )
          return true
        }
        try {
          lifecycle.setWorldConfig(args[1], args[3].lowercase(), args[4])
          sender.sendMessage("[OWG] ${args[1]} の ${args[3]} を保存しました。次の入場から反映されます")
        } catch (e: IllegalArgumentException) {
          sender.sendMessage("[OWG] ${e.message}")
        } catch (e: IOException) {
          sender.sendMessage("[OWG] config.yml を読み書きできません: ${e.message}")
        } catch (e: org.bukkit.configuration.InvalidConfigurationException) {
          sender.sendMessage("[OWG] config.yml の形式が不正です: ${e.message}")
        }
      }
      "check" -> {
        if (!requireAdmin(sender)) return true
        lifecycle.runCheck(sender)
      }
      else -> sender.sendMessage("使い方: /owg <status|tp|load|create|unload|check|config>")
    }
    return true
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): List<String> {
    val sub = args.firstOrNull()?.lowercase().orEmpty()
    val admin = sender.hasPermission("oyasai.owg.admin")
    val candidates =
        when (args.size) {
          1 ->
              listOf("status", "tp") +
                  if (admin) listOf("load", "create", "unload", "check", "config") else emptyList()
          2 ->
              if (sub == "tp" || admin && sub in listOf("load", "unload", "config"))
                  lifecycle.configSnapshot().worlds.keys.toList()
              else emptyList()
          3 ->
              when {
                !admin -> emptyList()
                sub == "create" -> listOf("void-end", "flat")
                sub == "config" -> listOf("set")
                else -> emptyList()
              }
          4 ->
              if (admin && sub == "config" && args[2].equals("set", true)) editableHeightProperties
              else emptyList()
          5 ->
              if (admin && sub == "config")
                  when (args[3].lowercase()) {
                    "gamemode" -> worldGameModeValues
                    "allow-flight" -> listOf("true", "false")
                    "spawn-y" ->
                        listOfNotNull(
                            lifecycle.configSnapshot().worlds[args[1]]?.spawnY?.toString()
                        )
                    else -> emptyList()
                  }
              else emptyList()
          else -> emptyList()
        }
    val prefix = args.lastOrNull()?.lowercase().orEmpty()
    return candidates.filter { it.lowercase().startsWith(prefix) }
  }

  private fun requireAdmin(sender: CommandSender): Boolean {
    if (sender.hasPermission("oyasai.owg.admin")) return true
    sender.sendMessage("[OWG] 権限がありません")
    return false
  }
}
