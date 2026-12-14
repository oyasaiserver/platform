package icu.oyasai.games.timer.render

import icu.oyasai.games.timer.config.TimerConfig
import icu.oyasai.games.timer.model.BarDirection
import icu.oyasai.games.timer.model.TimerZone
import icu.oyasai.games.timer.util.Messages
import icu.oyasai.games.timer.util.TimeText
import net.kyori.adventure.text.Component

/** 4色の目盛り（■■■□□）と残り時間の文章を作る。 */
class VisualBarRenderer(private val config: TimerConfig) {
  /**
   * @param titlePrefix 目盛りの前に付ける文字（ポモドーロの「[🍅 作業 1/4]」など）。なければ null
   * @param isBlinkDark 点滅演出で、今が暗い側かどうか
   */
  fun render(
      remainingSeconds: Long,
      totalSeconds: Long,
      currentZone: TimerZone,
      isBlinkDark: Boolean,
      titlePrefix: String?,
      barDirection: BarDirection,
      blinkEnabled: Boolean,
  ): Component {
    val ratio =
        if (totalSeconds <= 0L) 0.0
        else (remainingSeconds.toDouble() / totalSeconds.toDouble()).coerceIn(0.0, 1.0)
    val activeBlocks = (ratio * config.totalBlocks).toInt().coerceIn(0, config.totalBlocks)
    // 点滅演出: 赤ゾーンで、点滅が有効かつ暗い側のとき
    val isDimmed = currentZone == TimerZone.ZONE_1 && isBlinkDark && blinkEnabled

    val text = StringBuilder()
    if (!titlePrefix.isNullOrBlank()) {
      text.append(titlePrefix).append(" ")
    }
    text.append(renderBar(zoneOrder(barDirection), activeBlocks, barDirection, isDimmed))

    val timeColor = if (isDimmed) DIM_COLOR else zoneColor(currentZone)
    text.append(" <bold><color:$timeColor>${TimeText.clock(remainingSeconds)}</color></bold>")
    return Messages.parse(text.toString())
  }

  /**
   * ゾーンの並び。
   * - 右から減る: 赤・橙・黄・緑の順（右端の緑から消える）
   * - 左から減る: 緑・黄・橙・赤の順（左端の緑から消える）
   */
  private fun zoneOrder(direction: BarDirection): List<TimerZone> =
      if (direction == BarDirection.RIGHT_TO_LEFT) {
        listOf(TimerZone.ZONE_1, TimerZone.ZONE_2, TimerZone.ZONE_3, TimerZone.ZONE_4)
      } else {
        listOf(TimerZone.ZONE_4, TimerZone.ZONE_3, TimerZone.ZONE_2, TimerZone.ZONE_1)
      }

  private fun renderBar(
      zones: List<TimerZone>,
      activeBlocks: Int,
      direction: BarDirection,
      isDimmed: Boolean,
  ): String {
    val blocksPerZone = config.totalBlocks / ZONE_COUNT
    val inactiveBlocks = config.totalBlocks - activeBlocks
    val isRightToLeft = direction == BarDirection.RIGHT_TO_LEFT

    return zones.withIndex().joinToString(" ") { (zoneIndex, zone) ->
      val color = if (isDimmed) DIM_COLOR else zoneColor(zone)
      val blocks =
          (0 until blocksPerZone).joinToString("") { i ->
            val blockIndex = zoneIndex * blocksPerZone + i
            val isActive =
                if (isRightToLeft) blockIndex < activeBlocks else blockIndex >= inactiveBlocks
            if (isActive) {
              "<color:$color>${config.activeSymbol}</color>"
            } else {
              "<dark_gray>${config.inactiveSymbol}</dark_gray>"
            }
          }
      "<gray>[</gray>$blocks<gray>]</gray>"
    }
  }

  private fun zoneColor(zone: TimerZone): String =
      config.getZoneConfig(zone)?.colorHex ?: DEFAULT_COLOR

  private companion object {
    const val ZONE_COUNT = 4
    const val DEFAULT_COLOR = "#FFFFFF"
    const val DIM_COLOR = "#550000" // 点滅演出の暗い赤
  }
}
