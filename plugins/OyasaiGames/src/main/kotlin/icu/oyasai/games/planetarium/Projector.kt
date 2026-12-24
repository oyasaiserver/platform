package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.tan
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.plugin.Plugin
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f

/**
 * 星・線・文字の表示エンティティ。すべてドームの中心に置き、表示の平行移動で天井へ飛ばす。
 *
 * 既定では誰にも見せず、[show] した相手にだけ送る。ワールドには保存しない。
 */
class Projector(private val plugin: Plugin, private val center: Location) {
  /** 1枚の板または1つの文字。 */
  private class Item(
      val position: Vector3f,
      val turnsWithSky: Boolean,
      val color: (Double) -> Int,
      val alpha: (Double) -> Double,
      /** 板の向き・幅・高さ。文字なら使わない。 */
      val rotation: Quaternionf? = null,
      val width: Float = 0f,
      val height: Float = 0f,
      /** 文字と倍率・縦のずれ。 */
      val label: String? = null,
      val scale: Float = 0f,
      val drop: Float = 0f,
  ) {
    var entity: TextDisplay? = null
    var argb = 0
    var shown = false
  }

  private val items = ArrayList<Item>()
  private var spawned = 0
  private var lastRotation: Quaternionf? = null

  /** 番組に関係なく全星座の線を出す。 */
  var allFigures = false

  val size
    get() = items.size

  val visible
    get() = items.count { it.entity != null && it.shown }

  val ready
    get() = spawned == items.size

  init {
    stars()
    figures()
    names()
    milkyWay()
    twilight()
    for ((i, name) in listOf("北", "東", "南", "西").withIndex()) {
      val at = Sky.horizontal(i * 90.0, 6.0).mul(19f)
      items += Item(at, false, { 0xA03C32 }, { 1.0 }, label = name, scale = 5f)
    }
  }

  private fun stars() {
    for (s in Catalog.stars) {
      val magnitude = s.magnitude
      val bv = s.bv
      val side = Math.toRadians((.86 - .155 * magnitude).coerceIn(.17, 1.0)).toFloat() * STAR
      val tint =
          when {
            bv < 0 -> 0xAAC8FF
            bv < .4 -> 0xE1EBFF
            bv < .9 -> 0xFFF6E1
            bv < 1.4 -> 0xFFD6A0
            else -> 0xFFB278
          }
      val rgb = dim(tint, (1.15 - magnitude * .13).coerceIn(.5, 1.0))
      plate(s.direction, Vector3f(0f, 0f, 1f), STAR, side, side, true, { rgb }) {
        starAlpha(s, it)
      }
    }
  }

  private fun figures() {
    val lines = Catalog.rows("lines.csv").groupBy { it[0] }
    for ((id, segments) in lines) for ((k, s) in segments.withIndex()) {
      val (ra1, dec1, ra2, dec2) = s.drop(1).map(String::toDouble)
      val (a, b) = Sky.equatorial(ra1, dec1) to Sky.equatorial(ra2, dec2)
      line(a, b, LINE, .055f, 0x4A78B4) { t ->
        if (allFigures) .8
        else
            Show.constellation(id, t).let {
              .8 * it.alpha * Show.clamp(it.progress * segments.size - k)
            }
      }
    }
    val corners = listOf("シリウス", "プロキオン", "ベテルギウス").map { NAMED_STARS.getValue(it) }
    for (k in 0..2) {
      val (a, b) = corners[k] to corners[(k + 1) % 3]
      line(
          Sky.equatorial(a.first, a.second),
          Sky.equatorial(b.first, b.second),
          LINE - .1f,
          .09f,
          0xFFCD6E,
      ) { t ->
        Show.winterTriangle(t).let { .9 * it.alpha * Show.clamp(it.progress * 3 - k) }
      }
    }
  }

  private fun names() {
    for ((id, name, ra, dec) in Catalog.rows("names.csv")) {
      val at = Sky.equatorial(ra.toDouble(), dec.toDouble()).mul(LABEL)
      val alpha = { t: Double ->
        if (allFigures) 1.0
        else Show.constellation(id, t).let { it.alpha * Show.clamp(it.progress * 2 - 1) }
      }
      items += Item(at, true, { 0xAACDFA }, alpha, label = name, scale = 3.2f)
    }
    for ((name, at) in NAMED_STARS) {
      val pos = Sky.equatorial(at.first, at.second).mul(LABEL)
      items +=
          Item(pos, true, { 0xEBE1C8 }, Show::starNames, label = name, scale = 2.6f, drop = -.75f)
    }
  }

  /**
   * 天の川。全天写真を、色の変わり目で大小の長方形に分けた表から作る。
   *
   * 半透明だと重なりが筋になるので、不透明のまま色の明るさで濃淡とフェードを付ける。
   */
  private fun milkyWay() {
    for ((k, r) in Catalog.rows("milkyway.csv").withIndex()) {
      val (l, b, w, h) = r.map { it.toDoubleOrNull() ?: 0.0 }
      val rgb = r[4].toInt(16)
      val p = Sky.galactic(l, b)
      val along = Sky.galactic(l + 1, b).sub(p)
      // すき間が出ないよう少し重ね、重なった所がちらつかないよう奥行きをずらす
      val radius = MILKY_WAY + k % 7 * .04f
      val near = Math.toRadians(max(0.0, abs(b) - h / 2)) // 板の中で、いちばん幅の広い所
      val width = 2 * tan(Math.toRadians(w / 2)) * cos(near) * radius + .06
      val height = 2 * tan(Math.toRadians(h / 2)) * radius + .06
      val color = { t: Double -> dim(rgb, MILKY_WAY_LIGHT * Show.milkyWay(t)) }
      plate(p, along, radius, width.toFloat(), height.toFloat(), true, color) {
        if (Show.milkyWay(it) > .02) 1.0 else 0.0
      }
    }
  }

  /** 夕焼け・朝焼け。不透明な板の色を変え、暗くなったら消す。 */
  private fun twilight() {
    val bands = listOf(-4.0, 4.0, 13.0, 25.0, 40.0, 58.0, 76.0).zipWithNext()
    val colors = listOf(0xF09A58, 0xD67A62, 0x8C5A78, 0x4C4684, 0x28346E, 0x18264E)
    for ((k, band) in bands.withIndex()) {
      val n = if (k < 4) 30 else if (k == 4) 20 else 12
      val (low, high) = band
      val w = 2 * tan(PI / n) * cos(Math.toRadians(max(0.0, low))) * TWILIGHT * 1.03
      val h = Math.toRadians(high - low) * TWILIGHT * 1.06
      for (i in 0 until n) {
        val az = 360.0 * i / n
        val p = Sky.horizontal(az, (low + high) / 2)
        val along = Sky.horizontal(az + 1, (low + high) / 2).sub(p)
        val color = { t: Double ->
          val sun = if (t < 5) 245 else 115 // 日没は西南西、日の出は東南東
          dim(colors[k], Show.daylight(t) * (.55 + .45 * cos(Math.toRadians(az - sun))))
        }
        plate(p, along, TWILIGHT, w.toFloat(), h.toFloat(), false, color) {
          if (Show.daylight(it) > .01) 1.0 else 0.0
        }
      }
    }
  }

  private fun plate(
      direction: Vector3f,
      along: Vector3f,
      radius: Float,
      width: Float,
      height: Float,
      turnsWithSky: Boolean,
      color: (Double) -> Int,
      alpha: (Double) -> Double,
  ) {
    items +=
        Item(
            Vector3f(direction).mul(radius),
            turnsWithSky,
            color,
            alpha,
            Sky.facing(direction, along),
            width,
            height,
        )
  }

  private fun line(
      a: Vector3f,
      b: Vector3f,
      radius: Float,
      width: Float,
      rgb: Int,
      alpha: (Double) -> Double,
  ) {
    // 弦の中点は球面より内側。端が星の位置へ来るよう、正規化せずに置く
    val middle = Vector3f(a).add(b).mul(.5f)
    val along = Vector3f(b).sub(a)
    plate(middle, along, radius, along.length() * radius, width, true, { rgb }, alpha)
  }

  /** まだ出していないものを [limit] 体まで出す。 */
  fun spawnSome(t: Double, limit: Int) {
    val rotation = Sky.rotation(Show.sidereal(t), Show.latitude(t))
    val end = min(items.size, spawned + limit)
    while (spawned < end) {
      val item = items[spawned++]
      item.argb = argb(item, t, rotation)
      item.shown = item.argb ushr 24 != 0
      item.entity =
          center.world.spawn(center, TextDisplay::class.java) { e ->
            e.isPersistent = false
            e.isVisibleByDefault = false
            e.addScoreboardTag(TAG)
            e.brightness = Display.Brightness(15, 15)
            e.billboard = Display.Billboard.FIXED
            e.lineWidth = 1000
            if (item.label != null) {
              e.text(Component.text(item.label, TextColor.color(item.color(t))))
              e.backgroundColor = Color.fromARGB(0)
            } else {
              e.text(Component.text(" "))
            }
            e.viewRange = if (item.shown) 1f else 0f
            paint(e, item)
            e.setTransformation(transformation(item, rotation))
          }
    }
    if (ready && lastRotation == null) lastRotation = rotation
  }

  /** [from] 番目から [limit] 体までを見せる（または隠す）。次に始める番号を返す。 */
  fun show(player: Player, from: Int, limit: Int, visible: Boolean): Int {
    val end = min(spawned, from + limit)
    for (i in from until end) {
      val e = items[i].entity ?: continue
      if (visible) player.showEntity(plugin, e) else player.hideEntity(plugin, e)
    }
    return max(from, end)
  }

  fun remove() {
    for (i in items) {
      i.entity?.remove()
      i.entity = null
    }
    spawned = 0
    lastRotation = null
  }

  /** チャンクの読み込み解除などで消えていないか。 */
  fun intact() = spawned == 0 || items[0].entity?.isValid == true

  /** 番組内の時刻 [t] の姿へ [ticks] かけて動かす。更新した数を返す。 */
  fun update(t: Double, ticks: Int): Int {
    val rotation = Sky.rotation(Show.sidereal(t), Show.latitude(t))
    val moved = lastRotation?.let { abs(rotation.dot(it)) < 1 - 1e-9f } ?: true
    var updated = 0
    for (i in items) {
      val e = i.entity ?: continue
      val before = i.argb
      i.argb = argb(i, t, rotation)
      val visible = i.argb ushr 24 != 0 || before ushr 24 != 0
      if (i.argb == before && !(moved && i.turnsWithSky && visible)) {
        if (!visible && i.shown) {
          i.shown = false
          e.viewRange = 0f
        }
        continue
      }
      updated++
      if (!i.shown) {
        i.shown = true
        e.viewRange = 1f
        // 隠れている間は動かしていないので、まず今の位置へ合わせる
        e.interpolationDuration = 0
      } else {
        e.interpolationDuration = ticks
      }
      e.interpolationDelay = 0
      paint(e, i)
      e.setTransformation(transformation(i, rotation))
    }
    lastRotation = rotation
    return updated
  }

  /** 床より下にあるものは濃さ0として扱い、送らず描かせない。 */
  private fun argb(i: Item, t: Double, sky: Quaternionf): Int {
    val a = if (i.turnsWithSky && belowFloor(i, sky)) 0 else (255 * i.alpha(t)).roundToInt()
    return (if (a < MIN_ALPHA) 0 else a) shl 24 or i.color(t)
  }

  private fun belowFloor(i: Item, sky: Quaternionf): Boolean {
    val reach = if (i.label != null) i.scale else max(i.width, i.height) / 2
    return isBelowFloor(sky.transform(Vector3f(i.position)).y, reach)
  }

  private fun paint(e: TextDisplay, i: Item) {
    if (i.label != null) {
      // 0..3 は不透明扱いになるので、消すときは 4 にする
      e.textOpacity = max(4, i.argb ushr 24).toByte()
    } else {
      e.backgroundColor = Color.fromARGB(i.argb)
    }
  }

  private fun transformation(i: Item, sky: Quaternionf): Transformation {
    val p = Vector3f(i.position)
    if (i.turnsWithSky) sky.transform(p)
    val rotation: Quaternionf
    val scale: Vector3f
    if (i.rotation == null) {
      // 文字は空と一緒に回さず、いつも水平線に対してまっすぐにする
      rotation = Sky.facing(p, Vector3f(0f, 1f, 0f).cross(Vector3f(p).negate()))
      scale = Vector3f(i.scale, i.scale, 1f)
      p.add(rotation.transform(Vector3f(0f, i.drop - .125f * i.scale, 0f)))
    } else {
      rotation = if (i.turnsWithSky) Quaternionf(sky).mul(i.rotation) else Quaternionf(i.rotation)
      return plateAt(p, rotation, i.width, i.height)
    }
    return Transformation(p, rotation, scale, Quaternionf())
  }

  companion object {
    /** 時刻 [t] の星の濃さ。 */
    private fun starAlpha(s: Star, t: Double) =
        Show.clamp((Show.limitingMagnitude(t) - s.magnitude) / 1.2)

    /** 時刻 [t] に [eye]（中心からの位置）から [look] の方向を見て、照準に合う星。 */
    fun starAt(t: Double, eye: Vector3f, look: Vector3f): Star? {
      val sky = Sky.rotation(Show.sidereal(t), Show.latitude(t))
      return Star.pick(Catalog.stars, eye, look) { s ->
        sky.transform(Vector3f(s.direction)).mul(STAR).takeIf {
          it.y > HORIZON && 255 * starAlpha(s, t) >= MIN_ALPHA
        }
      }
    }

    /** 空白1文字の背景板を、中心が [at] にある幅 [width]・高さ [height] の板にする。 */
    fun plateAt(at: Vector3f, rotation: Quaternionf, width: Float, height: Float): Transformation {
      val scale = Vector3f(width * 8, height * 4, 1f)
      val corner = Vector3f(at).sub(rotation.transform(Vector3f(PLATE_CENTER).mul(scale)))
      return Transformation(corner, rotation, scale, Quaternionf())
    }

    const val TAG = "oyasai_planetarium"

    // 重なり順。文字がいちばん手前
    private const val LABEL = 21f
    const val STAR = 21.4f
    private const val LINE = 21.6f
    private const val MILKY_WAY = 22.2f
    private const val MILKY_WAY_LIGHT = .75
    private const val TWILIGHT = 22.9f

    /** これより低い星は、地平線のでこぼこに隠れている。 */
    private const val HORIZON = -.5f

    /** 目の高さから床までは約1.6。昇ってくる星が急に現れないよう、床の下に入ってからさらに2ブロック余裕を見る。 */
    private const val FLOOR = -3.6f

    /** 中心からの高さ [y]、広がり [reach] のものが、床に隠れて見えないか。 */
    fun isBelowFloor(y: Float, reach: Float) = y + reach < FLOOR

    /** クライアントはこれより薄いものを描かない。 */
    private const val MIN_ALPHA = 26

    /** 空白1文字の text_display の背景板は幅1/8・高さ1/4で、中心がここにある。 */
    private val PLATE_CENTER = Vector3f(.0125f, .125f, 0f)

    private val NAMED_STARS =
        linkedMapOf(
            "シリウス" to (101.29 to -16.72),
            "ベテルギウス" to (88.79 to 7.41),
            "リゲル" to (78.63 to -8.2),
            "プロキオン" to (114.83 to 5.22),
            "アルデバラン" to (68.98 to 16.51),
            "北極星" to (37.95 to 89.26),
            "カペラ" to (79.17 to 46.0),
            "フォーマルハウト" to (344.41 to -29.62),
            "カノープス" to (95.99 to -52.7),
        )

    private fun dim(rgb: Int, k: Double): Int {
      val c = Show.clamp(k)
      return ((rgb shr 16 and 255) * c).toInt() shl
          16 or
          (((rgb shr 8 and 255) * c).toInt() shl 8) or
          ((rgb and 255) * c).toInt()
    }
  }
}
