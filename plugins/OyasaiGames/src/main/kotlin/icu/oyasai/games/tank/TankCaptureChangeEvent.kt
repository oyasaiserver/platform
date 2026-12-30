package icu.oyasai.games.tank

import org.bukkit.World
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/** 拠点の占領状態が変わったときに発火。試合終了時は空きに戻す。 */
class TankCaptureChangeEvent(
    val world: World,
    val previous: CaptureState,
    val current: CaptureState,
) : Event() {
  override fun getHandlers(): HandlerList = HANDLER_LIST

  companion object {
    private val HANDLER_LIST = HandlerList()

    @JvmStatic fun getHandlerList(): HandlerList = HANDLER_LIST
  }
}
