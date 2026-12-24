package icu.oyasai.games.timer.gui

import org.bukkit.Material

/** コントロールパネル（54マス）の、ボタンの場所。 */
object TimerSlots {
  const val SIZE = 54

  // 2行目: 時間設定 & ポモドーロ（時間ボタンは TimeButtons を参照）
  const val CLEAR = 14
  const val POMODORO = 15

  // 3行目: コントロールボタン
  const val PAUSE_RESUME = 22
  const val STOP = 24
  const val RESET = 25

  // 5行目: 設定ボタン
  const val WORLD_TIMER = 37 // 🔭 ワールド設置型タイマー
  const val BAR_DIRECTION = 38 // 🧭 目盛りの減る向き
  const val BLINK_EFFECT = 39 // 💡 赤ゾーン点滅演出
  const val NAME = 40 // 🏷 タイマーの名前
  const val GROUP = 41 // 👥 グループ
  const val LEAVE = 42 // 🚪 グループから抜ける
  const val GLOBAL = 43 // 📢 全体表示

  // 6行目: 閉じる・ステータス・スタート
  const val CLOSE = 45
  const val STATUS = 52
  const val START = 53
}

/**
 * 時間を増減するボタン。左クリックで増やし、右クリックで減らす。
 *
 * @param amountText 増減する量の説明（例: 「60分」）
 */
class TimeButton(
    val slot: Int,
    val material: Material,
    val color: String,
    val label: String,
    val amountText: String,
    val seconds: Long,
)

/** 2行目に並ぶ時間ボタンの一覧。 */
object TimeButtons {
  val all =
      listOf(
          TimeButton(10, Material.BLUE_DYE, "blue", "1時間", "60分", 3600L),
          TimeButton(11, Material.CYAN_DYE, "aqua", "10分", "10分", 600L),
          TimeButton(12, Material.LIME_DYE, "green", "1分", "1分", 60L),
          TimeButton(13, Material.YELLOW_DYE, "gold", "1秒", "1秒", 1L),
      )

  private val bySlot = all.associateBy { it.slot }

  fun at(slot: Int): TimeButton? = bySlot[slot]
}
