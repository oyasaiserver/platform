package icu.oyasai.games.timer.display

import icu.oyasai.games.timer.config.TimerConfig
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin

/**
 * 1グループ分のタイマー表示を担当する。表示は2種類。
 * - ActionBar（持ち物欄の上の文字）: この画面で扱う
 * - ワールド設置型タイマー: [world] に任せる
 *
 * @param audience 表示を見せる相手を返す関数（ふだんはメンバー、全体表示中はサーバー全体）
 * @param actionBarAudience ActionBar を送る相手を返す関数。1行しかないので、自分のタイマーが動いている人は除かれる
 */
class DisplayManager(
    plugin: JavaPlugin,
    config: TimerConfig,
    audience: () -> List<Player>,
    private val actionBarAudience: () -> List<Player>,
) {
  val world = WorldTimerDisplay(plugin, { config.worldScale }, audience)

  // このタイマーが ActionBar を表示中かどうか（使っていないときに他の表示を消さないため）
  private var isActionBarShown = false

  /**
   * 表示を更新する。
   *
   * @param isTimerActive false のときは ActionBar を消す（設置型タイマーの文章だけ更新する）
   */
  fun update(component: Component, isTimerActive: Boolean) {
    if (isTimerActive) {
      world.cancelFade()
      for (player in actionBarAudience()) {
        player.sendActionBar(component)
      }
      isActionBarShown = true
    } else {
      clearActionBar()
    }
    world.updateText(component)
  }

  /** 表示を静かに消す。ActionBar は送るのをやめれば自然に消えるので、設置型タイマーだけをフェードアウトさせる。 */
  fun fadeOutAndClear(durationTicks: Long) {
    isActionBarShown = false
    world.fadeOutAndRemove(durationTicks)
  }

  /** ActionBar を消し、設置型タイマーのフェードアウトを止める（設置型タイマー自体は残す）。 */
  fun clear() {
    world.cancelFade()
    clearActionBar()
  }

  /** プレイヤーがグループに加わったとき、そのプレイヤーにもタイマー表示を見せる。 */
  fun attachPlayer(player: Player) = world.showTo(player)

  /** プレイヤーがグループから抜けたとき、そのプレイヤーの画面からタイマー表示を消す。 */
  fun detachPlayer(player: Player) {
    player.sendActionBar(Component.empty())
    world.hideFrom(player)
  }

  /** サーバーに入ってきたプレイヤーの表示を整える。見せる相手なら表示、そうでなければ設置型タイマーを隠す。 */
  fun onPlayerJoin(player: Player, isViewer: Boolean) {
    if (isViewer) attachPlayer(player) else world.hideFrom(player)
  }

  private fun clearActionBar() {
    if (!isActionBarShown) return
    for (player in actionBarAudience()) {
      player.sendActionBar(Component.empty())
    }
    isActionBarShown = false
  }
}
