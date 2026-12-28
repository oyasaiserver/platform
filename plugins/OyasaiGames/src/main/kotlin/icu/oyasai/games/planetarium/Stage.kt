package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import kotlin.math.max

/**
 * 天井に今映している空と、その入れ替え。
 *
 * 空の向きを変えるのは真っ暗な間だけにする。映している空は向きを止めたままその場で暗くし、消えきってから次の空へ替えて、その場で明るくする。
 * どちらの空も同じ向きのまま明るさだけが変わるので、星が天井を走って次の位置へ移ることはない。
 */
class Stage {
  /** 映している上映。null なら待機中のたそがれ。 */
  var show: Show? = null
    private set

  /** [show] の開始からの tick。暗くしている間は進めない。 */
  var elapsed = 0
    private set

  /** 映し始めてからの tick。 */
  private var lit = 0

  /** 暗くし始めてからの tick。暗くしていなければ null。 */
  private var closing: Int? = null

  /** 暗くし始めたときの明るさ。 */
  private var from = 1.0
  private var next: Show? = null

  /** 今の空を閉じようとしている。 */
  val leaving
    get() = closing != null

  /** 見えなくなるまでの tick。もう見えないか、暗くしていなければ0。 */
  val fading
    get() = closing?.let { max(0, FADE_OUT - it) } ?: 0

  private val rise
    get() = if (show == null) DUSK_IN else FADE_IN

  /** 明るさが同じ調子で変わり続ける、今からの tick。これをまたぐ姿は送らない。 */
  val steady: Int
    get() =
        when {
          fading > 0 -> fading
          closing == null && lit < rise -> rise - lit
          else -> Int.MAX_VALUE
        }

  /** [show]（null なら待機）へ替える。暗くしている途中なら、次に映すものだけを替える。 */
  fun change(show: Show?) {
    next = show
    if (closing != null) return
    from = light(0)
    closing = 0
  }

  /** 1 tick 進める。空を入れ替えたら true。 */
  fun tick(): Boolean {
    val c = closing
    if (c == null) {
      lit++
      if (show != null) elapsed++
      return false
    }
    closing = c + 1
    if (c + 1 < FADE_OUT + DARK) return false
    open(next)
    return true
  }

  /** 暗くせず、すぐに [show] へ替える。真っ暗な所から明るくなる。 */
  fun open(show: Show?) {
    this.show = show
    next = null
    closing = null
    elapsed = 0
    lit = 0
  }

  private fun light(ahead: Int): Double {
    val c = closing ?: return Show.clamp((lit + ahead) / rise.toDouble())
    return from * Show.clamp(1 - (c + ahead) / FADE_OUT.toDouble())
  }

  /** 今から [ahead] tick 後の空。 */
  fun scene(ahead: Int = 0): Show.Scene {
    val light = light(ahead)
    val s = show ?: return if (light == 1.0) IDLE_SCENE else IDLE.Scene(0.0, light)
    return s.Scene(s.course.timeAt(max(0, elapsed + if (leaving) 0 else ahead)), light)
  }

  companion object {
    /** 映している空を消す長さと、消えきってから次の空を置くまでの間（tick）。 */
    const val FADE_OUT = 28
    const val DARK = 8

    /** 上映の始まりと、待機のたそがれを明るくする長さ（tick）。 */
    const val FADE_IN = 24
    const val DUSK_IN = 44

    /** 上映していないときの、日没前の空。 */
    private val IDLE =
        Show(
            Course.parse(
                "idle",
                mapOf(
                    "title" to "待機",
                    "icon" to "CLOCK",
                    "minutes" to 3,
                    "sunset" to 245,
                    "sky" to listOf(mapOf("at" to 0, "hour" to .3, "latitude" to 35)),
                ),
            ),
            ZonedDateTime.now(Show.JAPAN),
        )
    private val IDLE_SCENE = IDLE.Scene(0.0)
  }
}
