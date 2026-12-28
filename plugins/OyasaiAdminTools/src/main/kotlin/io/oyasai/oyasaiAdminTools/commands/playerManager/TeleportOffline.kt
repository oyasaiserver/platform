package io.oyasai.oyasaiAdminTools.commands.playerManager

import io.oyasai.oyasaiAdminTools.OyasaiAdminTools
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/** Moves an offline player's next login location to the sender's current location. */
object TeleportOffline : CommandExecutor {
  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (!sender.hasPermission("oyasai.playermanager")) {
      sender.sendMessage("§c権限がありません。")
      return true
    }
    if (sender !is Player) {
      sender.sendMessage("§cプレイヤー専用です。")
      return true
    }
    if (args.isEmpty()) {
      sender.sendMessage("§c使い方: /playermanager tpoffline <player>")
      return true
    }
    val targetName = args[0]
    if (Bukkit.getPlayerExact(targetName) != null) {
      sender.sendMessage("§cオフラインのプレイヤー専用です。")
      return true
    }
    val targetPlayer = Bukkit.getOfflinePlayerIfCached(targetName)
    if (targetPlayer == null || !targetPlayer.hasPlayedBefore()) {
      sender.sendMessage("§cプレイヤーが見つかりません。")
      return true
    }
    if (targetPlayer.isOnline) {
      sender.sendMessage("§cオフラインのプレイヤー専用です。")
      return true
    }
    val displayName = targetPlayer.name ?: targetName
    val plugin = OyasaiAdminTools.plugin
    targetPlayer.teleportOfflineAsync(sender.location.clone()).whenComplete { success, error ->
      plugin.server.scheduler.runTask(
          plugin,
          Runnable {
            if (!sender.isOnline) return@Runnable
            if (error == null && success == true) {
              sender.sendMessage("§e${displayName} §aの次回ログイン位置を現在地に設定しました。")
            } else {
              sender.sendMessage("§cオフラインプレイヤーのテレポートに失敗しました。")
            }
          },
      )
    }
    return true
  }
}
