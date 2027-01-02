package icu.oyasai.games.kimodameshi

import icu.oyasai.games.kimodameshi.KimodameshiModule.Companion.number
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

private val ADMIN =
    setOf(
        "startgame",
        "givemission",
        "setteam",
        "clearteams",
        "eventstats",
        "editpoints",
        "stopgame",
        "recovergameplayer",
    )
private val PLAYER = setOf("joingame", "leavegame", "points")

internal fun KimodameshiSession.handleCommand(
    sender: CommandSender,
    command: Command,
    args: Array<out String>,
): Boolean {
  val cmd = command.name.lowercase()
  if (cmd in ADMIN && !sender.hasPermission("op")) {
    sender.sendMessage("§cYou don't have the required permission to use this command")
    return true
  }
  if (cmd in PLAYER && sender !is Player) {
    sender.sendMessage("§cThis command can only be used by players")
    return true
  }
  fun requiredPlayer(index: Int): Player? {
    val name = args.getOrNull(index) ?: return null
    Bukkit.getPlayerExact(name)?.let {
      return it
    }
    val matches = Bukkit.getOnlinePlayers().filter { it.name.startsWith(name, ignoreCase = true) }
    if (matches.size == 1) return matches.single()
    sender.sendMessage(
        if (matches.isEmpty()) "§cThere is no player online whose name starts with '$name'"
        else "§cThere are several players online whose names start with '$name'"
    )
    return null
  }
  when (cmd) {
    "joingame" -> {
      if (args.isEmpty()) return false
      val p = sender as Player
      if (state != "waiting") {
        p.sendMessage("§c現在は参加予約できません。")
        return true
      }
      if (p.uniqueId in recovery) {
        p.sendMessage("§c前回ゲームの復元処理が完了していません。再接続するか管理者に連絡してください。")
        return true
      }
      val before = joined.mapValues { it.value.toList() }
      joined.values.forEach { it.remove(p.uniqueId) }
      if (joined.getValue("normal").size + joined.getValue("hunter").size >= 10) {
        joined.getValue("spectator").add(p.uniqueId)
        p.sendMessage("§e定員(10名)に達しているため、観戦者として予約しました。")
      } else {
        val hunter = args.joinToString(" ").equals("hunter", ignoreCase = true)
        joined.getValue(if (hunter) "hunter" else "normal").add(p.uniqueId)
        p.sendMessage(if (hunter) "§b[予約] 鬼を希望して予約しました！" else "§b[予約] 通常参加として予約しました！")
      }
      if (joined != before) runtimeDirty = true
    }
    "leavegame" -> {
      if (state != "waiting") {
        sender.sendMessage("§c現在は予約を取り消せません。")
        return true
      }
      joined.values.forEach { if (it.remove((sender as Player).uniqueId)) runtimeDirty = true }
      sender.sendMessage("§a参加予約を取り消しました。")
    }
    "startgame" -> startGame(sender)
    "givemission" -> {
      if (args.size != 1) return false
      giveMission(requiredPlayer(0) ?: return true, "none")
    }
    "checkmission" -> {
      if (sender is Player) {
        sender.sendMessage("§cThis command can only be used by the console")
        return true
      }
      if (args.size < 4) return false
      val coordinates =
          args.take(3).map { it.toDoubleOrNull()?.takeIf { d -> d.isFinite() } ?: return false }
      mechanics.checkMission(
          coordinates[0],
          coordinates[1],
          coordinates[2],
          args.drop(3).joinToString(" "),
      )
    }
    "setteam" -> {
      if (args.size < 2) return false
      val p = requiredPlayer(0) ?: return true
      val role = args.drop(1).joinToString(" ")
      if (teams.put(p.uniqueId, role) != role) runtimeDirty = true
      sender.sendMessage("§a${p.name} をチーム [$role] に設定しました。")
    }
    "clearteams" -> {
      if (state != "waiting")
          sender.sendMessage("§cゲーム中は /clearteams を使用できません。/stopgame で安全に復元してください。")
      else {
        if (teams.isNotEmpty()) runtimeDirty = true
        teams.clear()
        sender.sendMessage("§c全プレイヤーのチーム情報をリセットしました。")
      }
    }
    "points" -> {
      val p = sender as Player
      if (args.isNotEmpty() && !p.isOp) {
        p.sendMessage("§c他人のポイントを確認する権限がありません。")
        return true
      }
      val t = if (args.isEmpty()) p else requiredPlayer(0) ?: return true
      p.sendMessage("§e=== ${t.name} のポイント情報 ===")
      p.sendMessage("§b発見ポイント (現在のゲーム): ${number(discovery[t.uniqueId] ?: 0.0)}")
      p.sendMessage("§cキルポイント (現在のゲーム): ${number(kills[t.uniqueId] ?: 0.0)}")
      p.sendMessage("§6イベント累計ポイント: ${number(store.points(t.uniqueId))}")
    }
    "eventstats" -> eventStats(sender)
    "editpoints" -> {
      if (args.size != 4) return false
      val t = requiredPlayer(1) ?: return true
      val amount = args[3].toDoubleOrNull()?.takeIf { it.isFinite() } ?: return false
      val id = t.uniqueId
      store.setName(id, t.name)
      val type = args[2]
      val old =
          when (type.lowercase()) {
            "discovery" -> discovery[id] ?: 0.0
            "kill" -> kills[id] ?: 0.0
            "event" -> store.points(id)
            else -> {
              sender.sendMessage("§cポイントの種類は discovery, kill, event のいずれかを指定してください。")
              return true
            }
          }
      val next =
          when (args[0].lowercase()) {
            "add" -> old + amount
            "remove" -> old - amount
            "set" -> amount
            else -> {
              sender.sendMessage("§c操作は add, remove, set のいずれかを指定してください。")
              return true
            }
          }
      if (!next.isFinite()) return false
      when (type.lowercase()) {
        "discovery" -> if (discovery.put(id, next) != next) runtimeDirty = true
        "kill" -> if (kills.put(id, next) != next) runtimeDirty = true
        "event" -> store.setPoints(id, next)
      }
      sender.sendMessage(
          when (args[0].lowercase()) {
            "add" -> "§a${t.name} の $type ポイントに ${number(amount)} を追加しました。"
            "remove" -> "§a${t.name} の $type ポイントから ${number(amount)} を引きました。"
            else -> "§a${t.name} の $type ポイントを ${number(amount)} に設定しました。"
          }
      )
    }
    "stopgame" ->
        when (state) {
          "preparing",
          "grace",
          "playing" -> endGame("forced", true)
          "ending" -> sender.sendMessage("§e現在、終了・復元処理中です。")
          else -> sender.sendMessage("§c現在ゲームは進行していません。")
        }
    "recovergameplayer" -> {
      if (args.size != 1) return false
      val p = requiredPlayer(0) ?: return true
      val data = recovery[p.uniqueId]
      if (data == null) {
        sender.sendMessage("§e${p.name} に未復元のスナップショットはありません。")
        return true
      }
      if (!data.getBoolean("pending")) {
        data.set("pending", true)
        data.set("earned", 0)
        data.set("reward", 0)
        data.set("award", false)
        persist(p.uniqueId)
      }
      finalize(p)
      sender.sendMessage("§a${p.name} の復元処理を実行しました。")
    }
  }
  return true
}

private fun KimodameshiSession.eventStats(sender: CommandSender) {
  val points = store.allPoints().filterValues { it > 0 }
  if (points.isEmpty()) {
    sender.sendMessage("§eイベントポイントを持っているプレイヤーはいません。")
    return
  }
  sender.sendMessage("§e========== イベントポイント全統計 ==========")
  points.forEach { (id, value) ->
    val name = store.name(id) ?: id.toString()
    sender.sendMessage(
        "§f$name §8| §6累計: ${number(value)} §8| §b発見: ${number(discovery[id] ?: 0.0)} §8| §cキル: ${number(kills[id] ?: 0.0)}"
    )
  }
  sender.sendMessage("§e------------------------------------------")
  sender.sendMessage(
      "§fポイント保持者: §a${points.size}人 §8| §f全員の累計合計: §6${number(points.values.sum())}pt"
  )
  sender.sendMessage("§7※ 発見・キルは現在進行中のゲーム分です。")
  sender.sendMessage("§e==========================================")
}
