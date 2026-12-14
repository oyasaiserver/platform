package icu.oyasai.games.timer

/** タイマーの3つの時間（秒）。全体・残り・画面に出すセット時間。 */
data class TimerSeconds(val total: Long, val remaining: Long, val setup: Long)

/** 動いているタイマーに、後から足した（引いた）時間を覚えておき、まとめて取り消せるようにする。 */
class TimeAdjustments {
  private var total = 0L
  private var remaining = 0L
  private var setup = 0L

  val isEmpty: Boolean
    get() = total == 0L && remaining == 0L && setup == 0L

  /** 増減の前後を記録する。 */
  fun record(before: TimerSeconds, after: TimerSeconds) {
    total += after.total - before.total
    remaining += after.remaining - before.remaining
    setup += after.setup - before.setup
  }

  /** 記録した増減を取り消した時間を返し、記録を空にする。 足した分より多く時間が進んでいた場合も、残りは 1 秒より少なくしない。 */
  fun revert(current: TimerSeconds): TimerSeconds {
    val revertedRemaining = (current.remaining - remaining).coerceAtLeast(1L)
    val reverted =
        TimerSeconds(
            total = (current.total - total).coerceAtLeast(revertedRemaining),
            remaining = revertedRemaining,
            setup = (current.setup - setup).coerceAtLeast(0L),
        )
    clear()
    return reverted
  }

  fun clear() {
    total = 0L
    remaining = 0L
    setup = 0L
  }
}
