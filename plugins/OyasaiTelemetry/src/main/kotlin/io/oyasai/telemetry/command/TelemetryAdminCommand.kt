package io.oyasai.telemetry.command

import io.oyasai.telemetry.config.TelemetryConfig
import io.oyasai.telemetry.db.TelemetryDatabase
import io.oyasai.telemetry.db.TelemetryWriter
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter

class TelemetryAdminCommand(
    private val config: TelemetryConfig,
    private val database: TelemetryDatabase,
    private val writer: TelemetryWriter,
    private val onFlushRequested: () -> Unit,
) : CommandExecutor, TabCompleter {
  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (!sender.hasPermission("oyasaitelemetry.admin")) {
      sender.sendMessage("§c権限がありません。")
      return true
    }
    when (args.getOrNull(0)?.lowercase() ?: "status") {
      "status" -> {
        sender.sendMessage("§a=== OyasaiTelemetry Status ===")
        sender.sendMessage(
            "§7server_id: §f${config.serverId} §7db: §f${if (database.isAvailable) "connected" else "disabled/disconnected"}"
        )
        sender.sendMessage(
            "§7queue: §f${writer.queueSize()}/${config.queueCapacity} §7written: §f${writer.writtenCount.get()} §7dropped: §f${writer.droppedCount.get()} §7failedBatches: §f${writer.failedBatchCount.get()}"
        )
        sender.sendMessage(
            "§7caches: §fworlds=${writer.cache.worldCacheSize()} materials=${writer.cache.materialCacheSize()} players=${writer.cache.playerCacheSize()}"
        )
      }
      "flush" -> {
        onFlushRequested()
        sender.sendMessage("§a[OyasaiTelemetry] フラッシュを要求しました。")
      }
      else -> sender.sendMessage("§e使い方: /telemetry <status|flush>")
    }
    return true
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): List<String> =
      if (args.size == 1) listOf("status", "flush").filter { it.startsWith(args[0].lowercase()) }
      else emptyList()
}
