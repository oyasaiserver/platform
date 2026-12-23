package icu.oyasai.games.timer.model

/** タイマーを表示する場所。望遠鏡のボタンを押すたびに、この順番で切り替わる。 */
enum class DisplayMode(
    val displayName: String,
    val usesActionBar: Boolean,
    val usesWorld: Boolean,
) {
  ACTIONBAR("ホットバーの上", usesActionBar = true, usesWorld = false),
  WORLD("ワールド設置型", usesActionBar = false, usesWorld = true),
  BOTH("両方", usesActionBar = true, usesWorld = true);

  fun next(): DisplayMode = entries[(ordinal + 1) % entries.size]
}
