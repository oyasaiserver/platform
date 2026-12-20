package com.github.sahyuya.oyasaiMusic.audio

import com.sk89q.worldedit.WorldEdit
import com.sk89q.worldedit.bukkit.BukkitAdapter
import com.sk89q.worldedit.extent.clipboard.Clipboard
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
