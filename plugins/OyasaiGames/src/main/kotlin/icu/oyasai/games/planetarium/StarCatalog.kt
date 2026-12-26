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

  /** 名前のある星。 */
  val named: Map<String, Star> by lazy {
    stars.filter { it.name != null }.associateBy { it.name!! }
  }

  val stars: List<Star> by lazy {
    val constellations = rows("names.csv").associate { it[0] to it[1] }
    val details = rows("details.csv").associateBy { it[0] }
    val notes = rows("notes.csv").associate { it[0] to it[1] }
    rows("stars.csv").map { (ra, dec, magnitude, bv, id, constellation, symbol, name) ->
      val detail = details[id]
      Star(
          Sky.equatorial(ra.toDouble(), dec.toDouble()),
          magnitude.toDouble(),
          bv.toDouble(),
          name.ifEmpty { null },
          checkNotNull(constellations[constellation]) { "$id の星座が分かりません" } +
              if (symbol.isEmpty()) "の星（HIP $id）" else "${symbol}星",
          distance(detail?.get(1)?.toDouble() ?: 0.0, detail?.get(2)),
          temperature(detail?.get(3)),
          notes[id],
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

/** 4.5等までの恒星1つ。 */
class Star(
    /** 赤道座標での向き（長さ1）。 */
    val direction: Vector3f,
    val magnitude: Double,
    val bv: Double,
    val name: String?,
    val designation: String,
    val distance: String,
    val temperature: String?,
    val note: String?,
) {
  val title
    get() = name ?: designation

  /** -0.0 と出ないよう、先に丸める。 */
  private val brightness
    get() = "${(magnitude * 10).roundToInt() / 10.0}等星"

  /** 詳細カードの2行目から下。 */
  val lines: List<String>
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
