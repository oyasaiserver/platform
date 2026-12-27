package icu.oyasai.games.planetarium

import java.util.UUID
import kotlin.math.asin
import kotlin.math.sin
import org.joml.Vector3f

/** プレイヤー1人の星。場所と色は UUID だけで決まり、いつ来ても変わらない。 */
class Resident(val who: UUID, var owner: String) :
    Star(
        Body.fixed(place(who)),
        QUIET,
        dice(who, 1).pick(listOf(-.1, .2, .7, 1.2)),
        null,
        "",
        "",
        null,
        null,
        "",
        idOf(who),
    ) {
  val color = dice(who, 2).pick(COLORS)

  /** 脈動の始まり（0〜1）。全員が一斉に明滅しないよう、人ごとにずらす。 */
  val phase = dice(who, 3).next()

  var online = false

  /** この人が描いた星座の名前。 */
  var figure: String? = null

  /** サーバーにいる間は一等星、いない間は静かな微光星。 */
  override val magnitude
    get() = if (online) BRIGHT else QUIET

  override val title
    get() = "$owner さんの星"

  override val lines
    get() =
        listOfNotNull(
            if (online) "オンライン中" else "いまはオフライン",
            "おやさいの空の星",
            figure?.let { "「$it」の作者" },
        )

  /** UUID から決まる乱数。計算の仕方が変わると星が動いてしまうので、標準の乱数は使わない（SplitMix64）。 */
  private class Dice(private var state: Long) {
    fun next(): Double {
      state += -0x61c8864680b583ebL
      var z = state
      z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
      z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
      return ((z xor (z ushr 31)) ushr 11) / (1L shl 53).toDouble()
    }

    fun <T> pick(from: List<T>) = from[(next() * from.size).toInt()]
  }

  companion object {
    private const val BRIGHT = 1.3
    private const val QUIET = 3.6

    /** 目に優しい、淡い色。 */
    private val COLORS =
        listOf(
            0xFFD9B8, // あんず
            0xFFE9A8, // とうもろこし
            0xD8F0B0, // 若葉
            0xB4EBC8, // きゅうり
            0xAEE6EA,
            0xB8D4FF,
            0xD2C6FF, // なす
            0xF6C4EA,
            0xFFC4C0, // トマト
        )

    private const val PREFIX = "player:"

    fun idOf(who: UUID) = "$PREFIX$who"

    /** [Star.id] が指す点。知らない星なら null。 */
    fun body(id: String): Body? =
        if (id.startsWith(PREFIX))
            runCatching { UUID.fromString(id.removePrefix(PREFIX)) }
                .getOrNull()
                ?.let {
                  Body.fixed(place(it))
                }
        else Catalog.byId[id]?.body

    private fun dice(who: UUID, salt: Int) =
        Dice(who.mostSignificantBits xor (who.leastSignificantBits * 31) xor (salt * 0x5DEECE66DL))

    /** [who] の星の向き（赤道座標）。目立つ星と重ならず、[FIRST]〜[LAST] 時の間に必ず高く昇る所を選ぶ。 */
    fun place(who: UUID): Vector3f {
      val dice = dice(who, 0)
      val (low, high) = listOf(SOUTHERN, NORTHERN).map { sin(Math.toRadians(it)) }
      repeat(TRIES) {
        val ra = dice.next() * 360
        val dec = Math.toDegrees(asin(low + (high - low) * dice.next()))
        val at = Sky.equatorial(ra, dec)
        if (clear(at) && rises(at)) return at
      }
      return Sky.equatorial(dice.next() * 360, 50 + 20 * dice.next())
    }

    private fun clear(at: Vector3f) =
        Catalog.stars.none {
          val room = if (it.magnitude < 2) 5.0 else if (it.magnitude < 3.5) 2.0 else .9
          it.direction.dot(at) > kotlin.math.cos(Math.toRadians(room))
        }

    private val hours by lazy {
      (0..(LAST - FIRST).toInt()).map { Sky.rotation(FIRST + it, LATITUDE) }
    }

    private fun rises(at: Vector3f) = hours.any { it.transform(Vector3f(at)).y > HEIGHT }

    private const val TRIES = 200
    private const val SOUTHERN = -20.0
    private const val NORTHERN = 75.0

    /** 『おやさいの空』が見せる恒星時の範囲と緯度。星が動いてしまうので、コースを変えてもここは変えない。 */
    const val FIRST = 4.0
    const val LAST = 13.0
    const val LATITUDE = 35.0

    /** 高さ25度の sin。 */
    private const val HEIGHT = .42f
  }
}
