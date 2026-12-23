package icu.oyasai.games.timer.display

import icu.oyasai.games.timer.config.TimerConfig
import icu.oyasai.games.timer.model.DisplayMode
import net.kyori.adventure.text.Component
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin

/**
 * 1グループ分のタイマー表示を担当する。表示は2種類で、どちらを使うかは [mode] で決まる。
 * - ActionBar（持ち物欄の上の文字）: この画面で扱う
 * - ワールド設置型タイマー: [world] に任せる
 *
 * @param audience 表示を見せる相手を返す関数（ふだんはメンバー、全体表示中はサーバー全体）
 * @param actionBarAudience ActionBar を送る相手を返す関数。1行しかないので、自分のタイマーが動いている人は除かれる
 */
class DisplayManager(
    plugin: JavaPlugin,
    private val config: TimerConfig,
    audience: () -> List<Player>,
    private val actionBarAudience: () -> List<Player>,
) {
  val world = WorldTimerDisplay(plugin, { config.worldScale }, audience)

  /** 表示する場所。サーバーを再起動すると、ホットバーの上に戻る（設置型タイマーは保存されないため） */
  var mode = DisplayMode.ACTIONBAR
    private set

  // このタイマーが ActionBar を表示中かどうか（使っていないときに他の表示を消さないため）
  private var isActionBarShown = false

  /**
   * 表示する場所を切り替える。
   *
   * @param location 設置型タイマーがまだないときに置く場所。すでにあれば、動かさない
   */
  fun switchMode(newMode: DisplayMode, location: Location) {
    mode = newMode
    if (!newMode.usesWorld) world.remove() else ensureWorld(location)
    if (!newMode.usesActionBar) clearActionBar()
  }

  /** 設置型タイマーを指定の場所に置く（置き直す）。表示する場所に、設置型も含めるようになる。 */
  fun placeWorld(location: Location, scale: Float = config.worldScale) {
    if (!mode.usesWorld) mode = DisplayMode.BOTH
    world.spawn(location, scale)
  }

  /**
   * 表示する場所に設置型が含まれていて、まだ置かれていなければ、指定の場所に新しく置く。 タイマーをセット・開始するたびに呼ぶので、終わって消えたあとは、操作した人の目の前に置き直される。
   */
  fun ensureWorld(location: Location) {
    if (mode.usesWorld && !world.isActive()) world.spawn(location, config.worldScale)
  }

  /**
   * 表示を更新する。
   *
   * @param isTimerActive false のときは ActionBar を消す（設置型タイマーの文章だけ更新する）
   */
  fun update(component: Component, isTimerActive: Boolean) {
    if (isTimerActive) {
      world.cancelFade()
    }
    if (isTimerActive && mode.usesActionBar) {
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

  companion object {
    /** 設置型タイマーを、目の前のどれだけ先（ブロック数）に置くか */
    private const val WORLD_TIMER_DISTANCE = 2.5

    /** プレイヤーの目の前の、設置型タイマーを置く場所 */
    fun frontOf(player: Player): Location {
      val eye = player.eyeLocation
      return eye.clone().add(eye.direction.multiply(WORLD_TIMER_DISTANCE))
    }
  }
}
