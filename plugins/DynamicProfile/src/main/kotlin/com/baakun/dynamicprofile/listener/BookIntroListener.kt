package com.baakun.dynamicprofile.listener

import com.baakun.dynamicprofile.profile.MyProfile
import com.baakun.dynamicprofile.util.Tools.getStats
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerEditBookEvent
import org.bukkit.inventory.meta.ItemMeta

class BookIntroListener : Listener {
  private fun ItemMeta.isIntroBook(): Boolean =
      hasCustomModelDataComponent() && customModelDataComponent.floats.firstOrNull() == 114514f

  @EventHandler
  fun onBookSign(event: PlayerEditBookEvent) {
    val player = event.player
    val bookMeta = event.newBookMeta
    if (!bookMeta.isIntroBook()) return
    val stats = getStats(player.uniqueId)

    stats.introduction =
        if (bookMeta.pageCount > 0)
            PlainTextComponentSerializer.plainText().serialize(bookMeta.page(1))
        else ""
    player.sendMessage("§a自己紹介を更新しました。プロフィール画面で確認できます。")
    // customModelDataが114514の本をインベントリから探す
    player.inventory.forEach {
      if (it == null) return@forEach
      val im = it.itemMeta ?: return@forEach
      if (!im.isIntroBook()) return@forEach
      it.amount = 0
    }
    MyProfile.display(player)
  }
}
