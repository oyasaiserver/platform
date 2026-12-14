package icu.oyasai.games.timer.util

import java.util.Locale

/** 時間の「文字 ⇔ 秒」の変換をまとめたもの。 */
object TimeText {
  private const val SECONDS_PER_MINUTE = 60L
  private const val SECONDS_PER_HOUR = 3600L

  private val unitPattern = Regex("(\\d+)([hms])")

  /**
   * コマンドで入力された時間を秒にする。
   * - 数字だけなら秒（例: `300`）
   * - `1h30m`・`5m`・`90s` のように、時間（h）・分（m）・秒（s）を組み合わせられる
   *
   * @return 秒数。書き方が正しくない・0 以下・大きすぎる場合は null
   */
  fun parse(input: String): Long? {
    val text = input.trim().lowercase()
    if (text.isEmpty()) return null

    text.toLongOrNull()?.let {
      return it.takeIf { seconds -> seconds > 0 }
    }

    val matches = unitPattern.findAll(text).toList()
    if (matches.isEmpty()) return null

    var total = 0L
    var parsedLength = 0
    for (match in matches) {
      val amount = match.groupValues[1].toLongOrNull() ?: return null
      val unitSeconds = secondsPerUnit(match.groupValues[2])
      // 桁があふれるほど大きな指定は不正
      if (amount > (Long.MAX_VALUE - total) / unitSeconds) return null
      total += amount * unitSeconds
      parsedLength += match.value.length
    }

    // 時間・分・秒以外の文字が混ざっていたら不正
    if (parsedLength != text.length) return null
    return total.takeIf { it > 0 }
  }

  /** 残り時間の表示用。1時間以上なら `01:05:30`、1時間未満なら `05:30`。 */
  fun clock(seconds: Long): String {
    val total = seconds.coerceAtLeast(0L)
    val hours = total / SECONDS_PER_HOUR
    val minutes = (total % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
    val secs = total % SECONDS_PER_MINUTE
    return if (hours > 0) {
      String.format(Locale.ROOT, "%02d:%02d:%02d", hours, minutes, secs)
    } else {
      String.format(Locale.ROOT, "%02d:%02d", minutes, secs)
    }
  }

  /** 読みやすい日本語の時間（例: `1時間5分30秒`）。0 以下は `0秒`。 */
  fun japanese(seconds: Long): String {
    if (seconds <= 0L) return "0秒"
    val hours = seconds / SECONDS_PER_HOUR
    val minutes = (seconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
    val secs = seconds % SECONDS_PER_MINUTE
    return buildString {
      if (hours > 0) append("${hours}時間")
      if (minutes > 0) append("${minutes}分")
      if (secs > 0 || (hours == 0L && minutes == 0L)) append("${secs}秒")
    }
  }

  private fun secondsPerUnit(unit: String): Long =
      when (unit) {
        "h" -> SECONDS_PER_HOUR
        "m" -> SECONDS_PER_MINUTE
        else -> 1L
      }
}
