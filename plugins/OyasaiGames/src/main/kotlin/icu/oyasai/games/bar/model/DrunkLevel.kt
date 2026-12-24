package icu.oyasai.games.bar.model

import net.kyori.adventure.bossbar.BossBar
import net.kyori.adventure.text.format.NamedTextColor

/**
 * プレイヤーの体内魔力段階（ステージ） 進行順: 平穏 -> ほんのり (薄ピンク) -> キラキラ覚醒 (金) -> 過熱 (真っ赤) -> 魔力過負荷 (青) -> 魔力暴走 (白 &
 * 蒸気泡)
 */
enum class DrunkLevel(
    val minBac: Double,
    val maxBac: Double,
    val displayName: String,
    val glowColor: NamedTextColor?, // 体の発光色（null は光らない）
    val colorTag: String, // ボスバーの文字色 (MiniMessage)
    val barColor: BossBar.Color,
    val isBlackout: Boolean = false,
) {
  SOBER(0.0, 20.0, "平穏（通常）", null, "<green>", BossBar.Color.GREEN),
  TIPSY(20.0, 40.0, "ほんのり（微マナ）", null, "<light_purple>", BossBar.Color.PINK),
  ECSTASY(40.0, 55.0, "キラキラ覚醒", NamedTextColor.GOLD, "<gold>", BossBar.Color.YELLOW),
  DRUNK(55.0, 80.0, "過熱（魔力過剰）", NamedTextColor.RED, "<red>", BossBar.Color.RED),
  VERY_DRUNK(80.0, 100.0, "魔力過負荷（限界）", NamedTextColor.BLUE, "<blue>", BossBar.Color.BLUE),
  BLACKOUT(
      100.0,
      Double.MAX_VALUE,
      "魔力暴走（気絶）",
      NamedTextColor.WHITE,
      "<white>",
      BossBar.Color.WHITE,
      isBlackout = true,
  );

  companion object {
    fun fromBac(bac: Double): DrunkLevel {
      val clamped = bac.coerceAtLeast(0.0)
      return entries.firstOrNull { clamped >= it.minBac && clamped < it.maxBac } ?: BLACKOUT
    }
  }
}
