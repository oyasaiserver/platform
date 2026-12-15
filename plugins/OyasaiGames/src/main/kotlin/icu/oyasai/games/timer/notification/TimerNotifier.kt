package icu.oyasai.games.timer.notification

import icu.oyasai.games.timer.config.TimerConfig
import icu.oyasai.games.timer.config.ZoneSoundConfig
import icu.oyasai.games.timer.model.TimerZone
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player

/**
 * タイマーのお知らせ（チャットの通知と効果音）を、見えている人たちに届ける。
 *
 * @param viewers お知らせを届ける相手（オンラインの人）を返す関数
 */
class TimerNotifier(private val config: TimerConfig, private val viewers: () -> List<Player>) {
  /** チャットにお知らせを出す。 */
  fun announce(message: Component) {
    for (player in viewers()) {
      player.sendMessage(message)
    }
  }

  /** ゾーンが変わったときの効果音を鳴らす。 */
  fun playZoneSound(zone: TimerZone) {
    val sound = config.getZoneConfig(zone)?.soundConfig ?: return
    play(sound)
  }

  /** タイムアップの効果音を鳴らす。 */
  fun playFinishSound() = play(config.finishSoundConfig)

  private fun play(sound: ZoneSoundConfig) {
    if (!sound.enabled) return
    for (player in viewers()) {
      player.playSound(player.location, sound.sound, sound.volume, sound.pitch)
    }
  }
}
