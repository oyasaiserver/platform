package io.oyasai.telemetry.command

import io.oyasai.telemetry.db.DictionaryCache
import io.oyasai.telemetry.db.TelemetryDatabase
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

class AnalyticsCommand(
    private val plugin: Plugin,
    private val database: TelemetryDatabase,
    private val cache: DictionaryCache,
) : CommandExecutor, TabCompleter {
  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    val player = sender as? Player
    if (player == null) {
      sender.sendMessage("このコマンドはプレイヤー専用です。")
      return true
    }
    if (!database.isAvailable) {
      player.sendMessage("§e現在テレメトリDBに接続できないため設定を変更できません。")
      return true
    }
    val sub = args.getOrNull(0)?.lowercase() ?: "status"
    when (sub) {
      "status" -> showStatus(player)
      "optout" -> handleOptOut(player, args.getOrNull(1)?.lowercase())
      "alt" -> handleAlt(player, args.getOrNull(1))
      "nickname",
      "nick" ->
          handleNickname(
              player,
              args.getOrNull(1)?.lowercase(),
              args.drop(2).joinToString(" ").trim(),
          )
      else ->
          player.sendMessage(
              "§e使い方: /analytics <status|optout [on|off]|alt <mainMcid|clear>|nickname <add|remove|list> [name]>"
          )
    }
    return true
  }

  private fun showStatus(player: Player) {
    runAsync(player) {
      val profile = database.useConnection { conn ->
        cache.resolveOrCreatePlayer(conn, player.uniqueId, player.name, updateSeen = true)
        cache.loadProfile(conn, player.uniqueId)
      }
      if (profile == null) {
        sendSync(player, "§eプロファイルが見つかりませんでした。")
        return@runAsync
      }
      val nicks = if (profile.nicknames.isEmpty()) "なし" else profile.nicknames.joinToString(", ")
      val altState = if (profile.mainPlayerId == null) "未設定" else "メインID #${profile.mainPlayerId}"
      sendSync(
          player,
          "§a[analytics] §fopt-out: §e${if (profile.optOut) "ON (非公開)" else "OFF (参加中)"}§f / サブ垢紐づけ: §e$altState§f / あだ名: §e$nicks",
      )
    }
  }

  private fun handleOptOut(player: Player, mode: String?) {
    if (mode != "on" && mode != "off") {
      player.sendMessage("§e使い方: /analytics optout <on|off>")
      return
    }
    val optOut = mode == "on"
    runAsync(player) {
      database.useConnection { conn ->
        cache.resolveOrCreatePlayer(conn, player.uniqueId, player.name, updateSeen = true)
        cache.setOptOut(conn, player.uniqueId, optOut)
      }
      sendSync(
          player,
          if (optOut) "§a[analytics] まとめ企画の対象外 (opt-out) に設定しました。"
          else "§a[analytics] まとめ企画の参加状態 (opt-in) に戻しました。",
      )
    }
  }

  private fun handleAlt(player: Player, targetMcid: String?) {
    if (targetMcid.isNullOrBlank()) {
      player.sendMessage("§e使い方: /analytics alt <メインMCID|clear>")
      return
    }
    runAsync(player) {
      val msg = database.useConnection { conn ->
        val selfId =
            cache.resolveOrCreatePlayer(conn, player.uniqueId, player.name, updateSeen = true)
        if (targetMcid.equals("clear", ignoreCase = true)) {
          cache.setMainPlayerId(conn, player.uniqueId, null)
          "§a[analytics] サブ垢申告を解除しました。"
        } else {
          val mainId = cache.findPlayerIdByMcid(conn, targetMcid)
          if (mainId == null) {
            "§c[analytics] プレイヤー '$targetMcid' が見つかりませんでした。"
          } else if (mainId == selfId) {
            "§c[analytics] 自分自身はメイン垢に指定できません。"
          } else {
            cache.setMainPlayerId(conn, player.uniqueId, mainId)
            "§a[analytics] メイン垢を '$targetMcid' (#$mainId) として登録しました。"
          }
        }
      }
      sendSync(player, msg)
    }
  }

  private fun handleNickname(player: Player, action: String?, name: String) {
    when (action) {
      "list",
      null -> {
        runAsync(player) {
          val nicks = database.useConnection { conn ->
            cache.resolveOrCreatePlayer(conn, player.uniqueId, player.name)
            cache.loadProfile(conn, player.uniqueId)?.nicknames.orEmpty()
          }
          sendSync(
              player,
              "§a[analytics] 登録済みあだ名: §e${if (nicks.isEmpty()) "なし" else nicks.joinToString(", ")}",
          )
        }
      }
      "add" -> {
        if (name.isBlank() || name.length > 24) {
          player.sendMessage("§eあだ名は1〜24文字で指定してください。")
          return
        }
        runAsync(player) {
          val msg = database.useConnection { conn ->
            cache.resolveOrCreatePlayer(conn, player.uniqueId, player.name)
            val current = cache.loadProfile(conn, player.uniqueId)?.nicknames.orEmpty()
            if (current.size >= 10) {
              "§c[analytics] あだ名は最大10個まで登録できます。"
            } else if (current.any { it.equals(name, ignoreCase = true) }) {
              "§e[analytics] '$name' は既に登録されています。"
            } else {
              cache.setNicknames(conn, player.uniqueId, current + name)
              "§a[analytics] あだ名 '$name' を登録しました。"
            }
          }
          sendSync(player, msg)
        }
      }
      "remove",
      "del" -> {
        if (name.isBlank()) {
          player.sendMessage("§e使い方: /analytics nickname remove <name>")
          return
        }
        runAsync(player) {
          val msg = database.useConnection { conn ->
            cache.resolveOrCreatePlayer(conn, player.uniqueId, player.name)
            val current = cache.loadProfile(conn, player.uniqueId)?.nicknames.orEmpty()
            val next = current.filterNot { it.equals(name, ignoreCase = true) }
            if (next.size == current.size) {
              "§e[analytics] '$name' は登録されていません。"
            } else {
              cache.setNicknames(conn, player.uniqueId, next)
              "§a[analytics] あだ名 '$name' を削除しました。"
            }
          }
          sendSync(player, msg)
        }
      }
      else -> player.sendMessage("§e使い方: /analytics nickname <add|remove|list> [name]")
    }
  }

  private fun runAsync(player: Player, task: () -> Unit) {
    plugin.server.scheduler.runTaskAsynchronously(
        plugin,
        Runnable {
          try {
            task()
          } catch (ex: Throwable) {
            plugin.logger.warning("analytics command error: ${ex.message}")
            sendSync(player, "§c[analytics] DB処理に失敗しました。")
          }
        },
    )
  }

  private fun sendSync(player: Player, message: String) {
    plugin.server.scheduler.runTask(
        plugin,
        Runnable { if (player.isOnline) player.sendMessage(message) },
    )
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): List<String> =
      when (args.size) {
        1 ->
            listOf("status", "optout", "alt", "nickname").filter {
              it.startsWith(args[0].lowercase())
            }
        2 ->
            when (args[0].lowercase()) {
              "optout" -> listOf("on", "off").filter { it.startsWith(args[1].lowercase()) }
              "nickname",
              "nick" ->
                  listOf("add", "remove", "list").filter { it.startsWith(args[1].lowercase()) }
              else -> emptyList()
            }
        else -> emptyList()
      }
}
