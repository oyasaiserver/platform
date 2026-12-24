package icu.oyasai.games.planetarium

import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import org.joml.Quaternionf
import org.joml.Vector3f

/** [course] の1回の上映。時刻 t はコース内の分。[now] は「今夜の空」を決める現実の時刻。 */
class Show(val course: Course, now: ZonedDateTime) {
  private val tonight = tonight(now)
  private val dawn = course.minutes - DAWN

  /** 線・文字の進み具合と濃さ。どちらも 0..1。 */
  data class Stroke(val progress: Double, val alpha: Double)

  /** 時刻 [t] の空。1回の更新で全部の星が使うので、まとめて求めておく。 */
  inner class Scene(val t: Double) {
    val show = this@Show
    val rotation: Quaternionf = sky(t)
    val limitingMagnitude = limitingMagnitude(t)
    val daylight = daylight(t)
    val milkyWay = milkyWay(t)
    val starNames = starNames(t)

    /** 太陽のある方位。 */
    val sun = (if (t < course.minutes / 2) course.sunset else course.sunrise) ?: 0.0
  }

  fun sky(t: Double): Quaternionf {
    val hour = interpolate(t) { it.hour }
    val sidereal =
        if (course.tonight) Sky.sidereal(tonight.toInstant(), LONGITUDE) + hour * SIDEREAL_RATE
        else hour
    return Sky.rotation(sidereal, interpolate(t) { it.latitude })
  }

  private inline fun interpolate(t: Double, value: (Course.Key) -> Double): Double {
    val keys = course.sky
    if (keys.size == 1) return value(keys[0])
    var i = 0
    while (i < keys.size - 2 && t > keys[i + 1].at) i++
    val a = keys[i]
    val b = keys[i + 1]
    val u = clamp((t - a.at) / (b.at - a.at))
    return value(a) + (value(b) - value(a)) * u * u * (3 - 2 * u)
  }

  /** 見える限界の等級。 */
  private fun limitingMagnitude(t: Double): Double {
    val dusk = if (course.sunset != null) (t - .3) / 1.7 else t / FADE_IN
    val dark = -2 + 7.5 * clamp(dusk)
    return if (course.sunrise == null) dark else min(dark, 5.5 - 7 * clamp((t - dawn) / .5))
  }

  /** 夕焼け・朝焼けの強さ。 */
  private fun daylight(t: Double) =
      max(
          if (course.sunset != null) 1 - clamp(t / DUSK) else 0.0,
          if (course.sunrise != null) clamp((t - dawn) / DAWN) * .9 else 0.0,
      )

  /** 天の川の明るさ。不透明な板なので、夕焼け・朝焼けが消えている間だけ出す。 */
  private fun milkyWay(t: Double): Double {
    if (!course.milkyWay) return 0.0
    val dusk = if (course.sunset != null) (t - DUSK) / .8 else t / FADE_IN
    return clamp(dusk) * beforeDawn(t, .3)
  }

  private fun starNames(t: Double) =
      clamp((t - if (course.sunset != null) 2.0 else FADE_IN) / .2) * beforeDawn(t, .2)

  private fun beforeDawn(t: Double, fade: Double) =
      if (course.sunrise == null) 1.0 else clamp((dawn - t) / fade)

  fun constellation(id: String, t: Double): Stroke {
    val all =
        course.allFigures?.let {
          clamp((t - it.from) / course.allFiguresFade) * clamp((it.to - t) / .2)
        } ?: 0.0
    val own = strongest(course.figures[id].orEmpty(), t)
    return if (all > own.alpha) Stroke(1.0, all) else own
  }

  fun guide(stars: List<String>, t: Double) =
      strongest(course.guides.filter { it.stars == stars }.map { it.span }, t)

  private fun strongest(spans: List<Course.Span>, t: Double) =
      spans.map { stroke(it, t) }.maxByOrNull { it.alpha } ?: HIDDEN

  private fun stroke(s: Course.Span, t: Double) =
      if (t <= s.from || t >= s.to) HIDDEN
      else Stroke(clamp((t - s.from) / .3), clamp((s.to - t) / .2))

  fun caption(t: Double): String? {
    val text = course.captions.lastOrNull { t >= it.at }?.takeIf { t - it.at < CAPTION }?.text
    if (text == null || '{' !in text) return text
    val clock = tonight.plusMinutes((interpolate(t) { it.hour } * 60).roundToLong())
    return text
        .replace("{date}", DATE.format(clock))
        .replace("{time}", TIME.format(clock))
        .replace("{brightest}", brightest(sky(t)))
  }

  /** 地平線に近すぎない、いちばん明るい星の名前と方角。 */
  private fun brightest(sky: Quaternionf): String {
    val (star, at) =
        Catalog.stars
            .filter { it.name != null }
            .map { it to sky.transform(Vector3f(it.direction)) }
            .filter { (_, p) -> p.y > .26f }
            .minBy { (s, _) -> s.magnitude }
    return "${star.name}　${direction(at)}"
  }

  companion object {
    /** 日没から暗くなるまで・夜明けにかける時間（コース内の分）。 */
    private const val DUSK = 1.5
    private const val DAWN = .6

    /** 夜から始まるコースで、星が出そろうまで。 */
    private const val FADE_IN = .15

    /** 字幕を出しておく長さ（コース内の分）。 */
    private const val CAPTION = .4

    private val HIDDEN = Stroke(0.0, 0.0)

    val JAPAN: ZoneId = ZoneId.of("Asia/Tokyo")
    private const val LONGITUDE = 139.7 // 東京

    /** 1時間に進む恒星時。 */
    private const val SIDEREAL_RATE = 1.0027379
    private val DATE = DateTimeFormatter.ofPattern("M月d日")
    private val TIME = DateTimeFormatter.ofPattern("H:mm")

    fun clamp(v: Double) = v.coerceIn(0.0, 1.0)

    /** 19時から翌3時までなら今、それ以外は次の20時。2時間後の空を見せても夜のうちに収まる。 */
    fun tonight(now: ZonedDateTime): ZonedDateTime {
      val local = now.withZoneSameInstant(JAPAN)
      return if (local.hour >= 19 || local.hour < 3) local
      else local.withHour(20).withMinute(0).withSecond(0).withNano(0)
    }

    /** 単位ベクトル [p]（X=東、Y=上、Z=南）の方角。 */
    fun direction(p: Vector3f): String {
      if (Math.toDegrees(asin(p.y.coerceIn(-1f, 1f).toDouble())) > 70) return "ほぼ真上"
      val azimuth = Math.toDegrees(atan2(p.x.toDouble(), -p.z.toDouble()))
      val names = listOf("北", "北東", "東", "南東", "南", "南西", "西", "北西")
      return names[Math.floorMod((azimuth / 45).roundToInt(), 8)] + "の空"
    }

    /** 上映していないときの、日没前の空。 */
    val IDLE =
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
                ZonedDateTime.now(JAPAN),
            )
            .Scene(0.0)
  }
}
