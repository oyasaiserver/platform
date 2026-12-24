package icu.oyasai.games.planetarium

import kotlin.math.max
import kotlin.math.min

/** 10分番組の時刻表。時刻 t は番組内の分。 */
object Show {
  const val LENGTH = 10.0

  /** 字幕を出しておく長さ（番組内の分）。 */
  private const val CAPTION_LENGTH = .4

  private class Key(val time: Double, val sidereal: Double, val latitude: Double)

  private val keys =
      listOf(
          Key(0.0, .3, 35.0),
          Key(1.2, .9, 35.0),
          Key(2.2, 4.6, 35.0),
          Key(4.2, 4.8, 35.0),
          Key(4.6, 5.0, 35.0),
          Key(5.7, 10.8, 35.0),
          Key(6.9, 11.1, 35.0),
          Key(7.7, 12.6, -35.0),
          Key(8.5, 12.8, -35.0),
          Key(9.4, 19.0, 35.0),
          Key(LENGTH, 19.3, 35.0),
      )

  /** 個別に線を出す星座の略号と、出している時間。 */
  private val figures =
      listOf(
          Triple("Ori", 2.4, 4.3),
          Triple("CMa", 2.8, 4.3),
          Triple("CMi", 3.1, 4.3),
          Triple("Tau", 3.6, 4.3),
          Triple("Gem", 3.8, 4.3),
          Triple("UMi", 4.7, 6.9),
          Triple("Cas", 5.0, 5.9),
          Triple("UMa", 5.8, 6.9),
          Triple("Cru", 7.6, 8.6),
          Triple("Cen", 7.8, 8.6),
          Triple("Car", 8.0, 8.6),
      )

  private val captions =
      listOf(
          0.0 to "西の空　日没",
          .7 to "明るい星から見えてくる",
          2.35 to "南東の空　オリオン座",
          3.3 to "シリウス・プロキオン・ベテルギウス　冬の大三角",
          4.4 to "北の空",
          5.0 to "北極星を中心に回る",
          5.8 to "北の空　北斗七星",
          6.95 to "北緯35度から南緯35度へ",
          7.7 to "南の空　南十字星",
          8.6 to "全88星座",
          9.45 to "東の空　夜明け",
      )

  /** 線・文字の進み具合と濃さ。どちらも 0..1。 */
  data class Stroke(val progress: Double, val alpha: Double)

  fun clamp(v: Double) = v.coerceIn(0.0, 1.0)

  fun sidereal(t: Double) = interpolate(t) { it.sidereal }

  fun latitude(t: Double) = interpolate(t) { it.latitude }

  private inline fun interpolate(t: Double, value: (Key) -> Double): Double {
    var i = 0
    while (i < keys.size - 2 && t > keys[i + 1].time) i++
    val a = keys[i]
    val b = keys[i + 1]
    val u = clamp((t - a.time) / (b.time - a.time))
    return value(a) + (value(b) - value(a)) * u * u * (3 - 2 * u)
  }

  /** 見える限界の等級。 */
  fun limitingMagnitude(t: Double) =
      min(-2 + 7.5 * clamp((t - .3) / 1.7), 5.5 - 7 * clamp((t - 9.4) / .5))

  /** 夕焼け・朝焼けの強さ。 */
  fun daylight(t: Double) = max(1 - clamp(t / 1.5), clamp((t - 9.4) / .6) * .9)

  /** 天の川の明るさ。不透明な板なので、夕焼け・朝焼けが消えている間だけ出す。 */
  fun milkyWay(t: Double) = clamp((t - 1.5) / .8) * clamp((9.4 - t) / .3)

  fun constellation(id: String, t: Double): Stroke {
    val all = clamp((t - 8.6) / .4) * clamp((9.5 - t) / .2)
    val own =
        figures
            .firstOrNull { it.first == id && t > it.second && t < it.third }
            ?.let { Stroke(clamp((t - it.second) / .3), clamp((it.third - t) / .2)) }
            ?: Stroke(0.0, 0.0)
    return if (all > own.alpha) Stroke(1.0, all) else own
  }

  fun winterTriangle(t: Double) =
      Stroke(clamp((t - 3.3) / .3), clamp((t - 3.3) / .2) * clamp((4.35 - t) / .2))

  fun starNames(t: Double) = clamp((t - 2) / .2) * clamp((9.4 - t) / .2)

  fun caption(t: Double): String? =
      captions.lastOrNull { t >= it.first }?.takeIf { t - it.first < CAPTION_LENGTH }?.second
}

/** 操作パネルで選べる上映。[speed] が 0 なら [start] の空で止めて [seconds] 秒見せる。 */
enum class Program(
    val title: String,
    val lore: List<String>,
    val start: Double,
    val speed: Double,
    val seconds: Int,
    val allFigures: Boolean = false,
) {
  FULL("本編", listOf("日没から夜明けまで", "約10分"), 0.0, 1.0, 600),
  SHORT("早回し", listOf("本編を3倍の速さで", "約3分20秒"), 0.0, 3.0, 200),
  WINTER("冬の星座", listOf("空を止めて全部の星座線を表示", "5分"), 3.95, 0.0, 300, true);

  /** 開始から [ticks] たったときの番組内の時刻。 */
  fun timeAt(ticks: Int) = min(Show.LENGTH, start + speed * ticks / 1200)

  val ticks
    get() = seconds * 20
}
