package icu.oyasai.games.kimodameshi

import icu.oyasai.games.inventory.InventoryProtection
import icu.oyasai.games.kimodameshi.KimodameshiModule.Companion.hunterLimit
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.command.CommandSender
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.event.player.PlayerQuitEvent

internal fun KimodameshiSession.handleQuit(event: PlayerQuitEvent) {
  val p = event.player
  if (participant(p) && active() && team(p) == "runner") {
    teams[p.uniqueId] = "spectator"
    broadcast("§c${p.name} は途中退出のため脱落しました。")
    try {
      persistRuntime()
    } finally {
      later(1) { checkRunnerCount() }
    }
  }
}

private fun KimodameshiSession.control(x: Int, on: Boolean) {
  if (Bukkit.getWorld("flat") == null) return
  val first = location(x.toDouble(), 4.0, -3028.0).block
  val second = location(x + 1.0, 4.0, -3028.0).block
  first.type = Material.AIR
  second.type = Material.AIR
  later(1) { (if (on) first else second).type = Material.REDSTONE_BLOCK }
}

private fun KimodameshiSession.validate(): String {
  if (Bukkit.getWorld("flat") == null) return "ゲームワールド 'flat' が見つかりません。"
  joined.values.forEach { ids -> ids.removeIf { Bukkit.getPlayer(it) == null } }
  val total = joined.getValue("normal").size + joined.getValue("hunter").size
  if (total < 3) return "開始にはオンラインの参加者が最低3人必要です。"
  if (total > 10) return "参加者が定員10人を超えています。"
  joined.values.flatten().forEach { id ->
    if (id in recovery) return "${Bukkit.getPlayer(id)?.name} に前回ゲームの未復元データが残っています。"
  }
  if (location(1247.0, 7.0, -3026.0).block.type != Material.CHEST) return "探索者用アイテムチェストが見つかりません。"
  if (location(1248.0, 7.0, -3026.0).block.type != Material.CHEST) return "鬼用アイテムチェストが見つかりません。"
  return "ok"
}

internal fun KimodameshiSession.startGame(sender: CommandSender) {
  if (state != "waiting") {
    sender.sendMessage("§c現在の状態は $state です。開始処理は実行できません。")
    return
  }
  (joined.values.flatten()).forEach { InventoryProtection.checkAvailable(it, "kimodameshi") }
  state = "preparing"
  inventoryCheckpointed = false
  val validation = validate()
  if (validation != "ok") {
    state = "waiting"
    sender.sendMessage("§c[開始失敗] $validation")
    return
  }
  val total = joined.getValue("normal").size + joined.getValue("hunter").size
  val limit = hunterLimit(total)
  val mode = if (limit == 2) "small" else "large"
  mechanics.loadMissions(mode)
  if (missions.isEmpty()) {
    state = "waiting"
    sender.sendMessage("§c[開始失敗] ミッション用の名付き地図が1枚も読み込めませんでした。")
    return
  }
  participants.clear()
  val candidates = joined.getValue("hunter").shuffled() + joined.getValue("normal").shuffled()
  candidates.forEachIndexed { i, id ->
    participants.add(id)
    teams[id] = if (i < limit) "hunter" else "runner"
  }
  joined.getValue("spectator").forEach {
    participants.add(it)
    teams[it] = "spectator"
  }
  control(1240, mode == "small")
  val onlineParticipants = players()
  failed = onlineParticipants.size != participants.size
  pending = onlineParticipants.size
  onlineParticipants.forEach { prepare(it, team(it)!!) }
}

internal fun KimodameshiSession.tick() {
  if (!enabled) return
  ticks++
  if (state == "preparing" && pending <= 0) {
    if (participants.any { Bukkit.getPlayer(it) == null }) failed = true
    if (failed) {
      broadcast("§c[開始中断] 参加者の初期化または接続確認に失敗したため、安全に中断します。")
      endGame("preparation_failed", false)
    } else {
      timer = 900
      state = "grace"
      try {
        players().forEach {
          if (team(it) == "runner") giveMission(it, "none")
          it.saveData()
        }
        inventoryCheckpointed = true
        persistRuntime()
      } catch (failure: Exception) {
        // 中断処理の保存にも失敗した場合、次の tick や停止時に試合を再開可能にしない。
        state = "preparing"
        inventoryCheckpointed = false
        failed = true
        plugin.logger.log(
            java.util.logging.Level.SEVERE,
            "Kimodameshi game inventory checkpoint failed",
            failure,
        )
        endGame("preparation_failed", false)
        return
      }
      updateScoreboard()
      control(1242, true)
      broadcast("§a[ゲームスタート]")
    }
  }
  if (ticks % 20L == 0L && active()) {
    if (timer > 0) {
      timer--
      runtimeDirty = true
      if (state == "grace" && timer <= 870) {
        state = "playing"
        broadcast("§c【警告】鬼が放出されました！")
        Bukkit.getOnlinePlayers().forEach {
          it.playSound(it.location, "entity.wither.spawn", 1f, 1f)
        }
        players().filter { team(it) == "hunter" }.forEach { it.teleport(start()) }
      }
    } else endGame("time", true)
  }
  if (runtimeDirty && (state == "preparing" || ticks % 20L == 0L)) persistRuntime()
}

internal fun KimodameshiSession.checkRunnerCount() {
  if (!active()) return
  updateScoreboard()
  if (players().none { team(it) == "runner" }) endGame("runners_eliminated", true)
}

internal fun KimodameshiSession.endGame(reason: String, award: Boolean) {
  if (state == "waiting" || state == "ending") return
  // 先に次の状態を別に作る。失敗時はメモリにも DB にも終了前の記録を残す。
  val earned = participants.associateWith { id ->
    if (award) (discovery[id] ?: 0.0) + (kills[id] ?: 0.0) else 0.0
  }
  val journals =
      recovery
          .filterKeys { it in participants }
          .mapValues { (id, original) ->
            val points = earned.getValue(id)
            YamlConfiguration().apply {
              original.getValues(false).forEach { (key, value) -> set(key, value) }
              set("pending", true)
              set("earned", points)
              set("reward", points * 2)
              set("award", award)
            }
          }
  val waiting = waitingRuntime()
  store.finishRound(earned, journals.mapValues { it.value.saveToString() }, waiting.saveToString())
  recovery.putAll(journals)
  applyRuntime(waiting)
  hideScoreboard()
  when (reason) {
    "time" -> broadcast("§b時間切れ！探索者の任務達成です！")
    "runners_eliminated" -> broadcast("§c探索者が全滅しました！鬼の勝利です！")
    "forced" -> broadcast("§c【管理者】ゲームを強制終了します。")
  }
  control(1242, false)
  control(1240, false)
  Bukkit.getOnlinePlayers().forEach { finalize(it) }
  broadcast("§eゲームが終了しました。再予約が可能です。")
}
