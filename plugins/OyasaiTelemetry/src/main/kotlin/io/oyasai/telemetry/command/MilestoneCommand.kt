package io.oyasai.telemetry.command

import io.oyasai.telemetry.db.TelemetryDatabase
import io.oyasai.telemetry.db.TelemetryWriter
import io.oyasai.telemetry.model.TelemetryRecord
import java.time.LocalDate
import java.time.ZoneId
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

class MilestoneCommand(
    private val plugin: Plugin,
    private val database: TelemetryDatabase,
    private val writer: TelemetryWriter,
) : CommandExecutor, TabCompleter {
  private val jstZone = ZoneId.of("Asia/Tokyo")
  private val categories = listOf("event", "contest", "wipe", "update", "incident", "meme")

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
    if (!database.isAvailable) {
      sender.sendMessage("§e現在テレメトリDBに接続されていません。")
      return true
    }
    val sub = args.getOrNull(0)?.lowercase() ?: "list"
    when (sub) {
      "add" -> {
        val category = args.getOrNull(1)?.lowercase()
        val title = args.getOrNull(2)
        if (category.isNullOrBlank() || title.isNullOrBlank()) {
          sender.sendMessage(
              "§e使い方: /milestone add <event|contest|wipe|update|incident|meme> <title> [summary...]"
          )
          return true
        }
        val summary = args.drop(3).joinToString(" ").trim().ifEmpty { null }
        val actorUuid = (sender as? Player)?.uniqueId
        val ok =
            writer.offer(
                TelemetryRecord.MilestoneRecord(
                    dayJst = LocalDate.now(jstZone),
                    category = category.take(24),
                    title = title.take(128),
                    summary = summary,
                    actorUuid = actorUuid,
                )
            )
        sender.sendMessage(
            if (ok) "§a[milestone] 記録をキューに追加しました: [$category] $title"
            else "§c[milestone] キューが満杯のため追加できませんでした。"
        )
      }
      "list" -> {
        val limit = args.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 30) ?: 10
        plugin.server.scheduler.runTaskAsynchronously(
            plugin,
            Runnable {
              val lines =
                  try {
                    database.useConnection { conn ->
                      conn
                          .prepareStatement(
                              "SELECT day_jst, category, title FROM t_server_milestones ORDER BY day_jst DESC, id DESC LIMIT ?"
                          )
                          .use { stmt ->
                            stmt.setInt(1, limit)
                            stmt.executeQuery().use { rs ->
                              val out = ArrayList<String>()
                              while (rs.next()) {
                                out.add(
                                    "§7${rs.getDate(1)} §b[${rs.getString(2)}] §f${rs.getString(3)}"
                                )
                              }
                              out
                            }
                          }
                    }
                  } catch (ex: Throwable) {
                    listOf("§c取得に失敗しました: ${ex.message}")
                  }
              plugin.server.scheduler.runTask(
                  plugin,
                  Runnable {
                    sender.sendMessage("§a=== 直近マイルストーン ===")
                    if (lines.isEmpty()) sender.sendMessage("§7(記録なし)")
                    else lines.forEach(sender::sendMessage)
                  },
              )
            },
        )
      }
      else ->
          sender.sendMessage("§e使い方: /milestone <add <category> <title> [summary]|list [limit]>")
    }
    return true
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): List<String> =
      when (args.size) {
        1 -> listOf("add", "list").filter { it.startsWith(args[0].lowercase()) }
        2 ->
            if (args[0].equals("add", ignoreCase = true)) {
              categories.filter { it.startsWith(args[1].lowercase()) }
            } else emptyList()
        else -> emptyList()
      }
}
