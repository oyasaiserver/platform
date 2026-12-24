package icu.oyasai.games.bar.service

import icu.oyasai.games.bar.util.sendMini
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin

/** お酒の影響を受けるかどうか（プレイヤーが選ぶ）。選んだ内容はプレイヤーに保存し、再起動しても残る */
class ParticipationService(
    plugin: Plugin,
    private val drunkManager: DrunkManager,
    /** まだ選んでいないプレイヤーの扱い */
    private val defaultParticipation: Boolean,
) {

  private val key = NamespacedKey(plugin, "bar_participation")

  fun isParticipating(player: Player): Boolean =
      player.persistentDataContainer.get(key, PersistentDataType.BOOLEAN) ?: defaultParticipation

  /** 参加する・しないを切り替える。酔いが残っている間は、やめられない（無料の酔いざましにしないため） */
  fun change(player: Player, participate: Boolean) {
    if (!participate && drunkManager.hasEffects(player)) {
      player.sendMini("<red>酔いがさめるまでは、影響を受けない設定にできません。（水や牛乳で冷ませます）")
      return
    }
    player.persistentDataContainer.set(key, PersistentDataType.BOOLEAN, participate)
    player.sendMini(
        if (participate) "<green>✔ お酒の影響を<bold>受ける</bold>設定にしました。"
        else "<yellow>✔ お酒の影響を<bold>受けない</bold>設定にしました。飲むことと投げることもできなくなります。"
    )
  }
}
