package icu.oyasai.games.planetarium

import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.expm1
import kotlin.math.ln
import kotlin.math.ln1p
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

  /** 星座の略号ごとの、線と名前を出しておく間。 */
  private val figures: Map<String, List<Period>> =
      Catalog.constellations.values.associateWith { Period.of(course, course.spans(it)) }

  fun figure(constellation: String) = figures.getValue(constellation)

  /** 図形 [stars] を出しておく間。 */
  fun guide(stars: List<String>) =
      Period.of(course, course.guides.filter { it.stars == stars }.map { it.span })

  /**
   * 時刻 [t] の空。1回の更新で全部の星が使うので、まとめて求めておく。
   *
   * [light] は、空を入れ替えるために全体を暗くするときの明るさ（0〜1）。
   */
  inner class Scene(val t: Double, val light: Double = 1.0) {
    val show = this@Show

    /** カードと枠の全員分を、この時刻に一度だけ求める。 */
    internal val hotspots by
        lazy(LazyThreadSafetyMode.NONE) {
          if (course.players || light <= 0) emptyList()
          else course.cosmos?.targets(this).orEmpty().filter { it.at.y > 0 }
        }

    val rotation: Quaternionf = sky(t)
    val limitingMagnitude = limitingMagnitude(t)
    val daylight = daylight(t)
    val cityLight = cityLight(t) * night(t)

    /** 太陽系からこの距離（光年）までの星を出す。 */
    val horizon = horizon(t)
    val starNames = starNames(t) * (course.cosmos?.names(t * 60) ?: 1.0)
    /** 見ている場所（太陽から、光年）。 */
    val position = glide(course.travel, t)
    val view = view(position.get(Vector3f()), t)
    val catalogLight = course.cosmos?.stars(t * 60) ?: 1.0
    val milkyWay =
        milkyWay(t) *
            (course.cosmos?.sky(t * 60) ?: 1.0) *
            clamp(1 - ln(max(1.0, view.distance / LEAVING)) / ln(GONE / LEAVING))
    val galaxies =
        if (course.galaxies.isEmpty()) 0.0
        else interpolate(course.galaxies, t, { it.at }) { it.value }
    val aurora =
        if (course.aurora.isEmpty()) null
        else
            Aurora.Key(
                t,
                interpolate(course.aurora, t, { it.at }) { it.light },
                interpolate(course.aurora, t, { it.at }) { it.rise },
            )

    /** 開始からの tick。 */
    private val tick = t * 1200 / course.speed
    val seconds = tick / 20

    /** 星座の略号 [id] の名前の濃さ。 */
    fun name(id: String) = figure(id).maxOfOrNull { it.name(tick) } ?: 0.0

    /** 空の1点に付けた印の濃さ。 */
    fun mark(mark: Course.Mark) = Period.of(course, listOf(mark.span)).maxOf { it.name(tick) }

    /** 太陽系から [lightYears] 離れた星を、どれだけの濃さで出すか。 */
    fun reached(lightYears: Double) =
        if (lightYears <= horizon) 1.0 else clamp(1 - (lightYears / horizon - 1) / HORIZON_EDGE)

    /** 太陽のある方位。 */
    val sun = (if (t < course.minutes / 2) course.sunset else course.sunrise) ?: 0.0
  }

  fun sky(t: Double): Quaternionf {
    val hour = interpolate(t) { it.hour }
    val sidereal =
        if (course.tonight) Sky.sidereal(tonight.toInstant(), LONGITUDE) + hour * SIDEREAL_RATE
        else hour
    val rotation = Sky.rotation(sidereal, interpolate(t) { it.latitude })
    val years = interpolate(t) { it.axisYear } - Course.PRESENT
    return if (years == 0.0) rotation else rotation.mul(Sky.precession(years))
  }

  private fun interpolate(t: Double, value: (Course.Key) -> Double) =
      interpolate(course.sky, t, { it.at }, value)

  private fun years(t: Double) = interpolate(t) { it.year } - Course.PRESENT

  private fun view(from: Vector3f, t: Double): View {
    val years = years(t)
    return if (from.lengthSquared() == 0f && years == 0.0) View.HOME else View(from, years)
  }

  /** 見える限界の等級。 */
  private fun limitingMagnitude(t: Double): Double {
    val dusk = if (course.sunset != null) (t - .04) / .3 else t / FADE_IN
    val dark = min(-2 + 7.5 * clamp(dusk), 5.5 - CITY_GLARE * cityLight(t))
    return if (course.sunrise == null) dark else min(dark, 5.5 - 7 * clamp((t - dawn) / DAWN))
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
    // どちらも不透明な板なので、街明かりが消えるまで出さない
    val dark = clamp(1 - cityLight(t) / .05)
    return night(t) * dark * clamp(ln(horizon(t) / 3000) / ln(GALAXY / 3000))
  }

  /** 夕焼け・朝焼けが消えている間は1。 */
  private fun night(t: Double): Double {
    val dusk = if (course.sunset != null) (t - DUSK) / MILKY_FADE else t / FADE_IN
    return clamp(dusk) * beforeDawn(t, MILKY_FADE)
  }

  private fun cityLight(t: Double) =
      if (course.cityLight.isEmpty()) 0.0
      else interpolate(course.cityLight, t, { it.at }) { it.value }

  /** 近くから遠くまで同じ調子で広がるよう、対数でつなぐ。 */
  private fun horizon(t: Double) =
      if (course.horizon.isEmpty()) Double.POSITIVE_INFINITY
      else expm1(interpolate(course.horizon, t, { it.at }) { ln1p(it.value) })

  private fun starNames(t: Double) =
      clamp((t - if (course.sunset != null) FIRST_STAR else FADE_IN) / .05) * beforeDawn(t, .08)

  private fun beforeDawn(t: Double, fade: Double) =
      if (course.sunrise == null) 1.0 else clamp((dawn - t) / fade)

  fun caption(t: Double): String? {
    val text = course.captions.lastOrNull { t >= it.at }?.takeIf { t - it.at < CAPTION }?.text
    if (text == null || '{' !in text) return text
    val clock = tonight.plusMinutes((interpolate(t) { it.hour } * 60).roundToLong())
    return text
        .replace("{date}", DATE.format(clock))
        .replace("{time}", TIME.format(clock))
        .replace("{brightest}", if ("{brightest}" in text) brightest(sky(t)) else "")
        .replace("{year}", year(interpolate(t) { it.year }))
        .replace("{distance}", distance(glide(course.travel, t).length()))
        .replace("{stars}", if ("{stars}" in text) "${Projector.visibleStars(Scene(t))}" else "")
  }

  private fun distance(lightYears: Double) =
      when {
        lightYears < 20 -> "%.1f".format(lightYears)
        lightYears < 1000 -> "${(lightYears / 10).roundToInt() * 10}"
        lightYears < 10_000 -> "${(lightYears / 100).roundToInt() * 100}"
        // 「2万2千」のように書く
        else -> {
          val thousands = (lightYears / 1000).roundToInt()
          "${thousands / 10}万" + if (thousands % 10 == 0) "" else "${thousands % 10}千"
        }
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
    private const val DUSK = .28
    private const val DAWN = .22

    /** 夕焼けが消えてから天の川が出そろうまで・朝焼けの前に消えるまで。 */
    private const val MILKY_FADE = .08

    /** 日没のあと、いちばん明るい星が見えてくるころ。 */
    private const val FIRST_STAR = .1

    /** 夜から始まるコースで、星が出そろうまで。 */
    private const val FADE_IN = .05

    /** 字幕を出しておく長さ（コース内の分）。 */
    private const val CAPTION = .12

    /** 街明かりが1のとき、見える限界を何等級下げるか。 */
    private const val CITY_GLARE = 3.5

    /** 出す距離の境目から、この割合だけ遠い星までを薄く出す。 */
    private const val HORIZON_EDGE = .15

    /** 太陽系からここまで離れたら、天の川を薄くし始める（光年）。 */
    private const val LEAVING = 1500.0
    private const val GONE = 20_000.0

    /** 天の川の中心までの距離（光年）。 */
    private const val GALAXY = 26_000.0

    val JAPAN: ZoneId = ZoneId.of("Asia/Tokyo")
    private const val LONGITUDE = 139.7 // 東京

    /** 1時間に進む恒星時。 */
    private const val SIDEREAL_RATE = 1.0027379
    private val DATE = DateTimeFormatter.ofPattern("M月d日")
    private val TIME = DateTimeFormatter.ofPattern("H:mm")

    /** 字幕の「西暦{year}年」に入る年。1万年からは「約1万4千」「約52万」のように丸める。 */
    fun year(year: Double): String {
      val sign = if (year < 0) "-" else ""
      val hundreds = (abs(year) / 100).roundToInt()
      if (hundreds < 100) return "$sign${hundreds * 100}"
      val thousands = (abs(year) / 1000).roundToInt()
      val rest = if (thousands < 100 && thousands % 10 != 0) "${thousands % 10}千" else ""
      return "約$sign${if (thousands < 100) thousands / 10 else (thousands / 10.0).roundToInt()}万$rest"
    }

    fun clamp(v: Double) = v.coerceIn(0.0, 1.0)

    /** 19時から翌1時までなら今、それ以外は次の20時。4時間後の空を見せても夜のうちに収まる。 */
    fun tonight(now: ZonedDateTime): ZonedDateTime {
      val local = now.withZoneSameInstant(JAPAN)
      return if (local.hour >= 19 || local.hour < 1) local
      else local.withHour(20).withMinute(0).withSecond(0).withNano(0)
    }

    /** 単位ベクトル [p]（X=東、Y=上、Z=南）の方角。 */
    fun direction(p: Vector3f): String {
      if (Math.toDegrees(asin(p.y.coerceIn(-1f, 1f).toDouble())) > 70) return "ほぼ真上"
      val azimuth = Math.toDegrees(atan2(p.x.toDouble(), -p.z.toDouble()))
      val names = listOf("北", "北東", "東", "南東", "南", "南西", "西", "北西")
      return names[Math.floorMod((azimuth / 45).roundToInt(), 8)] + "の空"
    }
  }
}
