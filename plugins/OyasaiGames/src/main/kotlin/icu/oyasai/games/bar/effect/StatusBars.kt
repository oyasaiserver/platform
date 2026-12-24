package icu.oyasai.games.bar.effect

import icu.oyasai.games.bar.util.mini
import java.util.UUID
import net.kyori.adventure.bossbar.BossBar
import org.bukkit.Bukkit
import org.bukkit.entity.Player

/** 画面上部のボスバーに表示する状態 */
class StatusBars {

  private val bars = HashMap<UUID, BossBar>()

  fun show(player: Player, message: String, progress: Double, color: BossBar.Color) {
    val name = mini(message)
    val bar =
        bars.getOrPut(player.uniqueId) {
          BossBar.bossBar(name, 1.0f, color, BossBar.Overlay.PROGRESS)
        }
    bar.name(name)
    bar.progress(progress.coerceIn(0.0, 1.0).toFloat())
    bar.color(color)
    player.showBossBar(bar)
  }

  fun hide(player: Player) {
    bars.remove(player.uniqueId)?.let { player.hideBossBar(it) }
  }

  /** ログアウトしたプレイヤーのボスバーは破棄する */
  fun forgetOffline() {
    bars.keys.removeIf { Bukkit.getPlayer(it) == null }
  }

  /** プラグイン停止時にボスバーが画面に残らないよう全て消す */
  fun hideAll() {
    Bukkit.getOnlinePlayers().forEach { hide(it) }
  }
}
