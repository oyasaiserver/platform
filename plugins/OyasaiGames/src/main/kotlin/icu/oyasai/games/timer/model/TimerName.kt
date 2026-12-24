package icu.oyasai.games.timer.model

/** タイマーに付ける名前のルール。 */
object TimerName {
  const val MAX_LENGTH = 16

  /**
   * 入力された文字を、名前として使える形に整える。 前後の空白を取り、連続する空白をひとつにし、制御文字を除いて、[MAX_LENGTH] 文字までにする。
   *
   * @return 整えた名前。空になるなら null（名前なし）
   */
  fun normalize(raw: String): String? {
    val cleaned =
        raw.filterNot { it.isISOControl() }
            .trim()
            .replace(Regex("\\s+"), " ")
            .take(MAX_LENGTH)
            .trim()
    return cleaned.ifEmpty { null }
  }
}
