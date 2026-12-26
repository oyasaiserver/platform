package icu.oyasai.games.bar.service

import icu.oyasai.games.bar.util.sendMini
import java.util.UUID
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent

/** お酒の影響を受けるかどうか（プレイヤーが選ぶ）。選んだ内容は保存せず、ログインするたびに最初の状態へ戻る */
class ParticipationService(
    private val drunkManager: DrunkManager,
    /** ログインしたときの状態（標準は「受けない」） */
    private val defaultParticipation: Boolean,
) : Listener {

  /** このログイン中に本人が選んだ内容 */
  private val choices = HashMap<UUID, Boolean>()

  fun isParticipating(player: Player): Boolean = choices[player.uniqueId] ?: defaultParticipation

  /** 参加する・しないを切り替える。酔いが残っている間は、やめられない（無料の酔いざましにしないため） */
  fun change(player: Player, participate: Boolean) {
    if (!participate && drunkManager.hasEffects(player)) {
      player.sendMini("<red>酔いがさめるまでは、影響を受けない設定にできません。（水や牛乳で冷ませます）")
      return
    }
    choices[player.uniqueId] = participate
    player.sendMini(
        if (participate) "<green>✔ お酒の影響を<bold>受ける</bold>設定にしました。<gray>（ログアウトすると元に戻ります）</gray>"
        else "<yellow>✔ お酒の影響を<bold>受けない</bold>設定にしました。飲むことと投げることもできなくなります。"
    )
  }

  /** 影響を受ける設定なら true。受けない設定なら、[action]（「飲め」「投げられ」など）ないことを伝えて false */
  fun requireParticipating(player: Player, action: String): Boolean {
    if (isParticipating(player)) return true
    player.sendMini("<gray>お酒の影響を受けない設定のため、${action}ません。（<yellow>/bar on</yellow> で切り替え）")
    return false
  }

  /** 今と逆の設定にする（メニューのボタン用） */
  fun toggle(player: Player) = change(player, !isParticipating(player))

  @EventHandler
  fun onQuit(event: PlayerQuitEvent) {
    choices.remove(event.player.uniqueId)
  }
}
