package com.github.sahyuya.oyasaiMusic.audio

import com.github.sahyuya.oyasaiMusic.OyasaiMusic
import com.github.sahyuya.oyasaiMusic.model.NoteEvent
import com.sk89q.worldedit.WorldEdit
import com.sk89q.worldedit.bukkit.BukkitAdapter
import com.sk89q.worldedit.extent.clipboard.Clipboard
import org.bukkit.Bukkit
import org.bukkit.entity.Player

/** コマンドと設定画面で同じ範囲を使う。複数あるときもランダムに選ばない。 */
internal fun getClipboardOrNotify(player: Player): Clipboard? {
  val copies =
      try {
        WorldEdit.getInstance().sessionManager.get(BukkitAdapter.adapt(player)).clipboard.clipboards
      } catch (_: com.sk89q.worldedit.EmptyClipboardException) {
        emptyList()
      } catch (error: Exception) {
        player.sendMessage("§cFAWEクリップボードを読み込めませんでした。")
        org.bukkit.Bukkit.getLogger().warning("OyasaiMusic: FAWE読み込み失敗: ${error.message}")
        return null
      }
  if (copies.isEmpty()) player.sendMessage("§c先に //copy で範囲をコピーしてください。")
  if (copies.size > 1) player.sendMessage("§eクリップボードが${copies.size}件あるため、先頭の範囲を使用します。")
  return copies.firstOrNull()
}

/** クリップボードとプレイヤーの参照はメインスレッドでのみ使う。 */
internal fun <T> OyasaiMusic.submitCircuit(
    player: Player,
    clipboard: Clipboard,
    target: RecordingReplacementTarget? = null,
    authorized: () -> Boolean = { true },
    targetCurrent: () -> Boolean = { true },
    onError: (Throwable) -> Unit,
    save: (CircuitJobs.Ticket, List<NoteEvent>) -> T,
    onCommitted: (T) -> Unit = {},
    onSaved: (Result<T>, Int) -> Unit,
) {
  val playerId = player.uniqueId
  val manager = recordingSessionManager
  val scheduler = Bukkit.getScheduler()
  manager.circuitJobs.submit(
      playerId = playerId,
      target = target,
      enabled = { isEnabled },
      worker = { scheduler.runTaskAsynchronously(this, it) },
      main = { scheduler.runTask(this, it) },
      capture = { CircuitRecorder.capture(clipboard, player.world) },
      eligible = {
        recordingSessionManager === manager &&
            Bukkit.getPlayer(playerId) === player &&
            player.isOnline &&
            player.hasPermission("oyasaimusic.record") &&
            authorized()
      },
      targetCurrent = targetCurrent,
      onError = onError,
      onEmpty = { player.sendMessage("§c録音対象のノートブロックが見つかりませんでした。") },
      save = save,
      onCommitted = onCommitted,
      onSaved = onSaved,
  )
}
