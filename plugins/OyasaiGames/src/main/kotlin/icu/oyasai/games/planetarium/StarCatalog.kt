package icu.oyasai.games.planetarium

import kotlin.math.acos
import kotlin.math.roundToInt
import org.joml.Vector3f

/** 同梱の表（resources/planetarium）。列の意味は CREDITS.txt と各行の読み取りを参照。 */
object Catalog {
  fun rows(name: String): List<List<String>> =
      checkNotNull(javaClass.getResourceAsStream("/planetarium/$name")) { "$name がありません" }
          .bufferedReader()
          .useLines { l -> l.filter(String::isNotBlank).map { it.split(",") }.toList() }

  /** 星座の日本語名から略号。 */
  val constellations: Map<String, String> by lazy {
    rows("names.csv").associate { it[1] to it[0] }
  }

  /** 星座の略号から、名前とそれを書く位置。 */
  val figureNames: Map<String, Pair<String, Vector3f>> by lazy {
    rows("names.csv").associate { (id, name, ra, dec) ->
      id to (name to Sky.equatorial(ra.toDouble(), dec.toDouble()))
    }
  }

  private val names: Map<String, String> by lazy {
    rows("names.csv").associate { it[0] to it[1] }
  }

  /** 名前のある星。 */
  val named: Map<String, Star> by lazy {
    (stars + sun).filter { it.name != null }.associateBy { it.name!! }
  }

  /** 保存に使う [Star.id] から星。 */
  val byId: Map<String, Star> by lazy { stars.associateBy(Star::id) }

  /** 星と、星座線の端になる暗い星の、距離と動き。先頭は [stars] と同じ並び。 */
  private val bodies: List<Body> by lazy {
    rows("space.csv").map { r ->
      val (ra, dec, lightYears, east, north) = r.map(String::toDouble)
      Body.of(ra, dec, lightYears, east, north)
    }
  }

  /** 遠くから振り返ったときの太陽。地球にいる間は出さない。 */
  val sun =
      Star(
          Body(Vector3f(1f, 0f, 0f), 0.0),
          -26.7,
          .65,
          "太陽",
          "私たちの太陽",
          "地球はこの星のまわりを回っている",
          temperature("G"),
          null,
          "",
          "sun",
      )

  /** 星座線1本。両端は星なので、星が動けば線も動く。 */
  class Segment(val constellation: String, val a: Body, val b: Body)

  val segments: List<Segment> by lazy {
    fun nearest(ra: String, dec: String): Body {
      val at = Sky.equatorial(ra.toDouble(), dec.toDouble())
      return bodies.maxBy { it.direction.dot(at) }
    }
    rows("lines.csv").map { Segment(it[0], nearest(it[1], it[2]), nearest(it[3], it[4])) }
  }

  val stars: List<Star> by lazy {
    val details = rows("details.csv").associateBy { it[0] }
    val notes = rows("notes.csv").associate { it[0] to it[1] }
    rows("stars.csv").mapIndexed { i, (_, _, magnitude, bv, id, constellation, symbol, name) ->
      val detail = details[id]
      Star(
          bodies[i],
          magnitude.toDouble(),
          bv.toDouble(),
          name.ifEmpty { null },
          checkNotNull(names[constellation]) { "$id の星座が分かりません" } +
              if (symbol.isEmpty()) "の星（HIP $id）" else "${symbol}星",
          distance(detail?.get(1)?.toDouble() ?: 0.0, detail?.get(2)),
          temperature(detail?.get(3)),
          notes[id],
          constellation,
          "hip:$id",
      )
    }
  }

  /** [certainty] は `=`（測れている）・`~`（誤差が2割より大きい）・`>`（遠すぎて下限だけ分かる）。 */
  fun distance(lightYears: Double, certainty: String?): String {
    val n =
        when {
          lightYears < 20 -> "%.1f".format(lightYears)
          lightYears < 100 -> "${lightYears.roundToInt()}"
          lightYears < 1000 -> "${(lightYears / 10).roundToInt() * 10}"
          else -> "%,d".format((lightYears / 100).roundToInt() * 100)
        }
    return when (certainty) {
      "=" -> "地球から約${n}光年"
      "~" -> "地球から約${n}光年（誤差が大きい）"
      ">" -> "地球から1,000光年より遠い"
      else -> "距離のデータなし"
    }
  }

  /** スペクトル型の1文字目から、色と表面温度の範囲。 */
  fun temperature(type: String?): String? =
      when (type) {
        "O",
        "W" -> "青い星・表面は約3万度以上"
        "B" -> "青白い星・表面は約1万〜3万度"
        "A" -> "白い星・表面は約7,500〜1万度"
        "F" -> "黄色みのある白い星・表面は約6,000〜7,500度"
        "G" -> "黄色い星・表面は約5,000〜6,000度"
        "K" -> "オレンジ色の星・表面は約3,500〜5,000度"
        "M" -> "赤い星・表面は約3,500度以下"
        else -> null
      }

  private operator fun <T> List<T>.component6() = this[5]

  private operator fun <T> List<T>.component7() = this[6]

  private operator fun <T> List<T>.component8() = this[7]
}

/** 4.5等までの恒星1つ。[Resident] はプレイヤーの星。 */
open class Star(
    val body: Body,
    open val magnitude: Double,
    val bv: Double,
    val name: String?,
    val designation: String,
    val distance: String,
    val temperature: String?,
    val note: String?,
    /** 属する星座の略号。太陽は空。 */
    val constellation: String,
    override val id: String,
) : CelestialTarget {
  /** 地球から見た向き（赤道座標、長さ1）。 */
  val direction
    get() = body.direction

  override val title: String
    get() = name ?: designation

  /** -0.0 と出ないよう、先に丸める。 */
  private val brightness
    get() = "${(magnitude * 10).roundToInt() / 10.0}等星"

  /** 詳細カードの2行目から下。 */
  override val lines: List<String>
    get() =
        listOfNotNull(
            if (name == null) brightness else "$designation　$brightness",
            distance,
            temperature,
        ) + note?.chunked(NOTE_WIDTH).orEmpty()

  companion object {
    /** 一言を折り返す文字数。 */
    private const val NOTE_WIDTH = 20

    /** 照準からこの角度（度）までの星を選ぶ。 */
    private const val REACH = 3.0

    /** 1等級の差を、この角度の近さとみなす。すき間の暗い星より、目立つ星を選びやすくする。 */
    private const val BRIGHTNESS = .25

    /**
     * [eye] から [look]（長さ1）の方向を見て、照準にいちばん合う星。
     *
     * [position] は星の今の位置で、見えていなければ null を返す。
     */
    fun pick(
        stars: List<Star>,
        eye: Vector3f,
        look: Vector3f,
        position: (Star) -> Vector3f?,
    ): Star? =
        stars
            .mapNotNull { s ->
              val to = position(s)?.sub(eye)?.normalize() ?: return@mapNotNull null
              val angle = Math.toDegrees(acos(to.dot(look).toDouble().coerceIn(-1.0, 1.0)))
              if (angle > REACH) null else s to angle + BRIGHTNESS * s.magnitude
            }
            .minByOrNull { it.second }
            ?.first
  }
}
