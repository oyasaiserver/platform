package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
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
 * 既定では誰にも見せず、[show] した相手にだけ送る。ワールドには保存しない。[courses] で使う星の名前と図形も用意しておく。
 */
class Projector(
    private val plugin: Plugin,
    private val center: Location,
    private val courses: List<Course>,
) {
  /** 置く場所と大きさ。文字なら幅と高さは倍率で、[rotation] は使わない。 */
  private class Shape(
      val position: Vector3f,
      val rotation: Quaternionf?,
      val width: Float,
      val height: Float,
  )

  /** 文字。[x]・[y] は左右と上下のずれで、倍率を掛ける前の値。[reach] は倍率1での中心から端まで。 */
  private class Label(val text: Component, val x: Float, val y: Float, val reach: Float)

  /** 星座または図形の線の集まり。 */
  private class Figure(
      val lines: List<Pair<Body, Body>>,
      val color: Int,
      val alpha: Double,
      val radius: Float,
      val width: Float,
      /** 年を進めたとき、これより多く（度）歪んだ線は消す。 */
      val slack: Double,
      val periods: (Show) -> List<Period>,
  )

  /** [figure] の線1本の、今の出し方。 */
  private class Line(val figure: Figure, val from: Body, val to: Body) {
    var periods: List<Period> = emptyList()

    /** 今出しているもの。出していなければ null。 */
    var period: Period? = null

    /** 浮かぶ・消える途中で、[draw] だけが動かす。 */
    var busy = false
  }

  /** 1枚の板または1つの文字。 */
  private class Item(
      val base: Shape,
      val turnsWithSky: Boolean,
      val color: (Show.Scene) -> Int,
      val alpha: (Show.Scene) -> Double,
      /** 文字。濃さを滑らかに変えるため、[animate] が動かす。 */
      val label: Label? = null,
      /** 空の中で動くものの、その時刻の姿。動いていなければ [base] そのものを返す。 */
      val moving: ((Show.Scene, Shape) -> Shape)? = null,
      val line: Line? = null,
      /** 不透明な板。重なりが筋にならないよう、濃さではなく色の明るさで消す。 */
      val solid: Boolean = false,
  ) {
    var shape = base
    var entity: TextDisplay? = null
    var argb = 0
    var shown = false
    var fading = false
    var sent: Transformation? = null

    /** 見えないまま今の位置に置いてあり、この tick 数のあと動き始める。0 なら待っていない。 */
    var waiting = 0

    /** 文字の向きが、次に送り直すまでに大きく変わる。 */
    var swift = false
  }

  private val items = ArrayList<Item>()
  private var spawned = 0
  private var lastRotation: Quaternionf? = null
  private var show: Show? = null

  /** 文字を奥行きを比べずに描くか。半透明の群れはどんな物の手前にも重なるので、文字も同じ描き方にして上に出す。 */
  private var through = false

  /** 空を入れ替えた・暗くし始めた・出し直したので、次の [advance] ですぐ送る。 */
  private var dirty = true

  /** 暗くしている間は空を止めるので、線の予定も進めない。 */
  private var leaving = false

  /** 次に星を送り直すまでの tick 数。 */
  var rest = 0
    private set

  val size
    get() = items.size

  val visible
    get() = items.count { it.entity != null && it.shown }

  val ready
    get() = spawned == items.size

  init {
    stars()
    figures()
    if (courses.any { it.cityLight.isNotEmpty() }) cityLight()
    names()
    marks()
    milkyWay()
    twilight()
    for ((i, name) in listOf("北", "東", "南", "西").withIndex()) {
      val at = Sky.horizontal(i * 90.0, 6.0).mul(19f)
      label(at, name, 5f, false, 0xA03C32) { it.catalogLight }
    }
  }

  private val lines = items.filter { it.line != null }

  /**
   * 空を [show] に入れ替える。null なら上映していない。[tick] は開始からの tick。
   *
   * 出ているものは前の位置から動かさずに消し、次の [advance] で新しい位置へ置き直す。
   */
  fun stage(show: Show?, tick: Int) {
    this.show = show
    dirty = true
    leaving = false
    for (i in items) {
      i.waiting = 0
      i.fading = false
      i.argb = 0
      if (i.shown) i.entity?.let { hide(it, i) }
    }
    through = show?.course?.swarms?.any { it.blended } == true
    for (i in items) if (i.label != null) i.entity?.isSeeThrough = through
    for ((figure, group) in lines.groupBy { it.line!!.figure }) {
      val periods = show?.let(figure.periods).orEmpty()
      for (i in group) {
        val line = i.line!!
        line.periods = periods
        line.period = periods.firstOrNull { tick in it.start until it.fade }
        line.busy = false
      }
    }
  }

  /** 今の空を、その場で暗くし始める。[tick] は開始からの tick。 */
  fun leave(tick: Int) {
    dirty = true
    leaving = true
    for (i in lines) {
      val line = i.line!!
      // 消えかけの線は、また濃くせずそのまま消す
      if (line.period?.let { tick >= it.fade } == true) line.period = null
      line.busy = false
    }
  }

  private fun stars() = (Catalog.stars + Catalog.sun).forEach(::star)

  private fun star(s: Star) {
    val tint = tint(s.bv)
    fun shape(direction: Vector3f, magnitude: Double, largest: Double): Shape {
      val side = Math.toRadians((.86 - .155 * magnitude).coerceIn(.17, largest)).toFloat() * STAR
      return shape(direction, Vector3f(0f, 0f, 1f), STAR, side, side)
    }
    items +=
        Item(
            shape(s.direction, s.magnitude, 1.0),
            true,
            {
              val light = 1.15 - it.view.magnitude(s) * .13
              if (it.show.course.cosmos != Cosmos.FLIGHT) dim(tint, light.coerceIn(.5, 1.0))
              else {
                val (seen, now) = direction(it, s.body) to it.t * 60
                val gain = .4 * RelativisticFlight.brighter(seen, now)
                dim(RelativisticFlight.color(s.bv, seen, now), (light + gain).coerceIn(.5, 1.0))
              }
            },
            { starAlpha(s, it) },
            moving = { scene, base ->
              // 近くを通る星は、地球からのシリウスより大きく見せる
              if (scene.show.course.cosmos?.bends == true) {
                val world = direction(scene, s.body)
                val gain =
                    if (scene.show.course.cosmos == Cosmos.FLIGHT)
                        RelativisticFlight.brighter(world, scene.t * 60)
                    else .0
                shape(scene.rotation.transformInverse(world), s.magnitude - gain, 1.0)
              } else if (scene.view.plain) base
              else shape(scene.view.direction(s.body), scene.view.magnitude(s), 2.4)
            },
        )
  }

  private fun figures() {
    for ((id, segments) in Catalog.segments.groupBy { it.constellation }) {
      val lines = segments.map { it.a to it.b }
      figure(Figure(lines, 0x4A78B4, .8, LINE, .055f, 15.0) { it.figure(id) })
    }
    for (guide in courses.flatMap { it.guides }.map { it.stars }.distinct()) {
      val corners = guide.map { Catalog.named.getValue(it).body }
      // 2つなら線1本、3つ以上なら閉じた図形
      val sides = if (corners.size == 2) 1 else corners.size
      val lines = (0 until sides).map { corners[it] to corners[(it + 1) % corners.size] }
      figure(Figure(lines, 0xFFCD6E, .9, LINE - .1f, .09f, 22.0) { it.guide(guide) })
    }
  }

  private fun figure(f: Figure) {
    for ((a, b) in f.lines) {
      val line = Line(f, a, b)
      // 遠くへ行って両端の星が離れたら、客席を横切る前に消す
      val length = degrees(a.direction, b.direction)
      val apart = max(LOOSE, length + 15)
      val slack = length.coerceIn(6.0, f.slack)
      items +=
          Item(
              between(f, a.direction, b.direction),
              true,
              { f.color },
              { scene ->
                val alpha = f.alpha * min(scene.reached(a.lightYears), scene.reached(b.lightYears))
                if (line.period == null) 0.0
                else if (scene.view.plain) alpha
                else {
                  val (from, to) = scene.view.direction(a) to scene.view.direction(b)
                  if (scene.view.distance > 0) alpha * Show.clamp((apart - degrees(from, to)) / 15)
                  // 年を進めたときは、伸びても縮んでも向きが変わっても、歪んだ線から順にほどく
                  else alpha * Show.clamp(2 - 2 * distortion(a, b, from, to) / slack)
                }
              },
              moving = { scene, base ->
                if (scene.show.course.cosmos?.bends == true)
                    between(f, bent(scene, a.direction), bent(scene, b.direction))
                else if (scene.view.plain) base
                else between(f, scene.view.direction(a), scene.view.direction(b))
              },
              line = line,
          )
    }
  }

  /** [a] と [b] を結ぶ線が、[from] と [to] へ動いて元の形からどれだけずれたか（度）。 */
  private fun distortion(a: Body, b: Body, from: Vector3f, to: Vector3f): Double {
    val before = Vector3f(b.direction).sub(a.direction)
    return Math.toDegrees(Vector3f(to).sub(from).distance(before).toDouble())
  }

  /** [a] と [b] を結ぶ線。 */
  private fun between(f: Figure, a: Vector3f, b: Vector3f): Shape {
    // 弦の中点は球面より内側。端が星の位置へ来るよう、正規化せずに置く
    val along = Vector3f(b).sub(a)
    val middle = Vector3f(a).add(b).div(2f)
    val facing = Sky.facing(middle, along)
    return Shape(middle.mul(f.radius), facing, along.length() * f.radius, f.width)
  }

  private fun degrees(a: Vector3f, b: Vector3f) =
      Math.toDegrees(acos(a.dot(b).toDouble().coerceIn(-1.0, 1.0)))

  private fun names() {
    for ((id, name, ra, dec) in Catalog.rows("names.csv")) {
      val at = Sky.equatorial(ra.toDouble(), dec.toDouble()).mul(LABEL)
      // 遠くへ行くか、長い年がたって星座の形が崩れたら、名前は消す
      val alpha = { it: Show.Scene ->
        it.name(id) *
            Show.clamp(1.5 - it.view.distance / 6) *
            Show.clamp(2 - abs(it.view.years) / 40_000)
      }
      val label = Label(Component.text(name), 0f, -.125f, 1f)
      val moving = { scene: Show.Scene, base: Shape ->
        if (scene.show.course.cosmos?.bends == true)
            Shape(bent(scene, Vector3f(at).normalize()).mul(LABEL), null, 3.2f, 3.2f)
        else base
      }
      items += Item(Shape(at, null, 3.2f, 3.2f), true, { 0xAACDFA }, alpha, label, moving)
    }
    for (name in courses.flatMap { it.starNames }.distinct()) {
      val star = Catalog.named.getValue(name)
      label(star.body, name, 2.6f, -.75f, 0xEBE1C8) {
        if (name in it.show.course.starNames) it.starNames * starAlpha(star, it) else 0.0
      }
    }
  }

  /** 空の1点を示す、細いひし形の枠と名前。 */
  private fun marks() {
    for (course in courses) for (mark in course.marks) {
      val alpha = { scene: Show.Scene ->
        if (scene.show.course.id == course.id) scene.mark(mark) else 0.0
      }
      val p = mark.place
      val across = Vector3f(0f, 0f, 1f).cross(p).normalize()
      val up = Vector3f(p).cross(across)
      fun corner(quarter: Int): Vector3f {
        val a = quarter * PI / 2
        return Vector3f(across).mul(cos(a).toFloat()).add(Vector3f(up).mul(sin(a).toFloat()))
      }
      for (side in 0 until 4) {
        val (a, b) = corner(side) to corner(side + 1)
        fun end(k: Float) = Vector3f(p).mul(LINE).add(Vector3f(a).lerp(b, k).mul(MARK))
        val (from, to) = end(.2f) to end(.8f)
        val along = Vector3f(to).sub(from)
        val middle = Vector3f(from).add(to).div(2f)
        val shape = Shape(middle, Sky.facing(middle, along), along.length(), .07f)
        items += Item(shape, true, { MARK_COLOR }, { .85 * alpha(it) })
      }
      val label = Label(Component.text(mark.text), 0f, -(MARK + .35f) / 3f - .25f, 1f)
      items += Item(Shape(Vector3f(p).mul(LABEL), null, 3f, 3f), true, { MARK_COLOR }, alpha, label)
    }
  }

  private fun label(
      at: Vector3f,
      text: String,
      scale: Float,
      turnsWithSky: Boolean,
      rgb: Int,
      alpha: (Show.Scene) -> Double,
  ) {
    val label = Label(Component.text(text), 0f, -.125f, 1f)
    items += Item(Shape(at, null, scale, scale), turnsWithSky, { rgb }, alpha, label)
  }

  /** [on] に付いて動く文字。[drop] は下へずらす距離。 */
  private fun label(
      on: Body,
      text: String,
      scale: Float,
      drop: Float,
      rgb: Int,
      alpha: (Show.Scene) -> Double,
  ) {
    fun at(direction: Vector3f) = Shape(Vector3f(direction).mul(LABEL), null, scale, scale)
    val label = Label(Component.text(text), 0f, drop / scale - .125f, 1f)
    val moving = { scene: Show.Scene, base: Shape ->
      if (scene.view.plain) base else at(scene.view.direction(on))
    }
    items += Item(at(on.direction), true, { rgb }, alpha, label, moving)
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
      val color = { scene: Show.Scene -> dim(rgb, MILKY_WAY_LIGHT * scene.milkyWay) }
      plate(p, along, radius, width.toFloat(), height.toFloat(), true, color) {
        if (it.milkyWay > .02) 1.0 else 0.0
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
        val color = { scene: Show.Scene ->
          dim(colors[k], scene.daylight * (.55 + .45 * cos(Math.toRadians(az - scene.sun))))
        }
        plate(p, along, TWILIGHT, w.toFloat(), h.toFloat(), false, color) {
          if (it.daylight > .01) 1.0 else 0.0
        }
      }
    }
  }

  /** 街明かりの霞。地平線から上へ、段差が目立たないよう同じ幅ずつ暗くする。 */
  private fun cityLight() {
    // 高さ h 度の明るさを e^(-h/17) とし、それが等間隔に下がる高さで区切る
    val edges = (0 until HAZE).map { -17 * ln(1 - it.toDouble() / HAZE) } + 64.0
    var low = -4.0
    for ((k, high) in edges.withIndex()) {
      val n = if (low < 37) 20 else 14
      // 上下に重なる所がちらつかないよう、1段おきに奥行きをずらす
      val radius = CITY + k % 2 * .06f
      val w = 2 * tan(PI / n) * cos(Math.toRadians(max(0.0, low))) * radius * 1.03
      val h = Math.toRadians(high - low) * radius + .1
      val strength = CITY_LIGHT * (1 - k.toDouble() / HAZE).coerceAtLeast(.02)
      for (i in 0 until n) {
        val az = 360.0 * i / n
        val p = Sky.horizontal(az, (low + high) / 2)
        val along = Sky.horizontal(az + 1, (low + high) / 2).sub(p)
        val color = { scene: Show.Scene -> dim(0xFFD9AC, strength * scene.cityLight) }
        plate(p, along, radius, w.toFloat(), h.toFloat(), false, color) {
          if (it.cityLight > .01) 1.0 else 0.0
        }
      }
      low = high
    }
  }

  private fun shape(
      direction: Vector3f,
      along: Vector3f,
      radius: Float,
      width: Float,
      height: Float,
  ) = Shape(Vector3f(direction).mul(radius), Sky.facing(direction, along), width, height)

  private fun plate(
      direction: Vector3f,
      along: Vector3f,
      radius: Float,
      width: Float,
      height: Float,
      turnsWithSky: Boolean,
      color: (Show.Scene) -> Int,
      alpha: (Show.Scene) -> Double,
  ) {
    val shape = shape(direction, along, radius, width, height)
    items += Item(shape, turnsWithSky, color, alpha, solid = true)
  }

  /** まだ出していないものを [limit] 体まで出す。 */
  fun spawnSome(scene: Show.Scene, limit: Int) {
    val rotation = scene.rotation
    val end = min(items.size, spawned + limit)
    while (spawned < end) {
      val item = items[spawned++]
      reshape(item, scene)
      item.argb = argb(item, scene)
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
              e.isSeeThrough = through
              e.text(item.label.text.colorIfAbsent(TextColor.color(item.color(scene))))
              e.backgroundColor = Color.fromARGB(0)
            } else {
              e.text(Component.text(" "))
            }
            e.viewRange = if (item.shown) 1f else 0f
            paint(e, item)
            transformation(item, rotation).let {
              item.sent = it
              e.setTransformation(it)
            }
          }
    }
    if (ready && lastRotation == null) lastRotation = rotation
    dirty = true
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

  /**
   * 1 tick 進める。[tick] は開始からの tick で、[scene] は今から何 tick か後の姿。星を送り直したら true。
   *
   * 星は着くころの姿をまとめて送り、間はクライアントに補わせる。[steady] tick より先の姿は送らない。
   */
  fun advance(
      tick: Int,
      steady: Int = Int.MAX_VALUE,
      scene: (Int) -> Show.Scene,
  ): Boolean {
    rest--
    val update = dirty || rest <= 0
    dirty = false
    if (update) rest = min(interval(scene), steady)
    animate(tick, scene, update)
    if (update) lastUpdated = update(scene(0), scene(rest), rest + LAG)
    return update
  }

  var lastUpdated = 0
    private set

  /** 星を送り直す間隔。飛んでいるときと年が進むときは星ごとに動きが違い、速く回るときは弧を描くので、こまめに送る。 */
  private fun interval(scene: (Int) -> Show.Scene): Int {
    val (from, to) = scene(0) to scene(STEP)
    val (now, next) = from.view to to.view
    val scattering =
        from.show.course.cosmos != null ||
            now.distance > 0 ||
            next.distance > 0 ||
            now.years != next.years
    // 補間は直線なので、空を速く回すと弧から外れる
    val spinning = abs(from.rotation.dot(to.rotation)) < cos(Math.toRadians(SPIN / 2))
    val step = if (scattering) STEP / 4 else if (spinning) STEP / 2 else STEP
    return (step / (show?.course?.speed ?: 1.0)).roundToInt().coerceAtLeast(4)
  }

  /**
   * 星・天の川・出そろった線を、[ticks] かけて [next] の姿へ動かす。更新した数を返す。
   *
   * 新しく見えるものは、先に見えないまま [now] の位置へ置き、[animate] がほかの星と同じ動きに乗せる。いきなり [next] の
   * 位置に出すと、まだそこへ着いていない星を待つことになる。
   */
  private fun update(now: Show.Scene, next: Show.Scene, ticks: Int): Int {
    val rotation = next.rotation
    val turned = lastRotation?.let { abs(rotation.dot(it)) < 1 - 1e-9f } ?: true
    var updated = 0
    for (i in items) {
      if (i.label != null || i.line?.busy == true || i.waiting > 0) continue
      val e = i.entity ?: continue
      val before = i.argb
      val old = i.shape.position
      val moved = reshape(i, next) || turned && i.turnsWithSky
      i.argb = argb(i, next)
      if (before ushr 24 == 0) {
        if (i.argb ushr 24 != 0) {
          updated++
          reshape(i, now)
          i.argb = argb(i, now)
          // 真っ暗な所から明るくする不透明な板は、黒いまま先に置く。透かすと重なりが筋になる
          if (!i.solid || now.light == 1.0) i.argb = i.argb and 0xFFFFFF
          place(e, i, now)
          i.waiting = Period.LEAD
        } else if (i.shown) hide(e, i)
      } else if (moved || i.argb != before) {
        updated++
        glide(e, i, old, next, ticks)
      }
    }
    lastRotation = rotation
    return updated
  }

  /** 文字と、浮かぶ・消える途中の線を1 tick 進める。[updated] なら星も今送り直した。 */
  private fun animate(
      tick: Int,
      scene: (Int) -> Show.Scene,
      updated: Boolean,
  ) {
    for (i in items) {
      val e = i.entity ?: continue
      if (i.label != null) write(e, i, scene, updated)
      else {
        if (i.line != null && !leaving) draw(e, i, i.line, tick, scene)
        if (i.waiting > 0 && --i.waiting == 0) join(e, i, scene)
      }
    }
  }

  /** ほかの星と同じ時刻に同じ姿へ着くように動かし始める。 */
  private fun join(e: TextDisplay, i: Item, scene: (Int) -> Show.Scene) {
    val next = scene(rest)
    val old = i.shape.position
    reshape(i, next)
    i.argb = argb(i, next)
    glide(e, i, old, next, rest + LAG)
  }

  /** 位置 [old] から [next] の姿へ、[ticks] かけて動かす。大きく回り込む星は、見えないまま先へ置き、次に送るときから浮かばせる。 */
  private fun glide(e: TextDisplay, i: Item, old: Vector3f, next: Show.Scene, ticks: Int) {
    if (i.line != null || !swings(old, i.shape.position)) return move(e, i, next, ticks)
    i.argb = i.argb and 0xFFFFFF
    place(e, i, next)
  }

  private fun draw(
      e: TextDisplay,
      i: Item,
      line: Line,
      tick: Int,
      scene: (Int) -> Show.Scene,
  ) {
    val s = line.periods.firstOrNull { tick <= it.end } ?: return
    /** [end] にちょうど着く姿。クライアントに見えている空は [LAG] だけ遅れている。 */
    fun until(end: Int, change: (Int) -> Int) {
      val next = scene(end - tick - LAG)
      reshape(i, next)
      i.argb = change(argb(i, next))
      move(e, i, next, end - tick)
    }
    when (tick) {
      s.start - Period.LEAD -> {
        line.period = s
        val next = scene(s.full - tick)
        reshape(i, next)
        // 床の下にある線は送らない。昇ってきたら [update] が出す
        if (argb(i, next) ushr 24 == 0) return
        line.busy = true
        reshape(i, scene(0))
        i.argb = line.figure.color
        place(e, i, scene(0))
      }
      s.start -> if (line.busy) until(s.full) { it }
      s.full -> {
        if (!line.busy) return
        line.busy = false
        join(e, i, scene)
      }
      s.fade -> {
        i.waiting = 0
        if (i.shown) {
          line.busy = true
          until(s.end) { it and 0xFFFFFF }
        } else line.period = null
      }
      s.end -> {
        line.period = null
        line.busy = false
        if (i.shown) hide(e, i)
      }
    }
  }

  /** 文字の濃さはクライアントの補間に任せると途中で飛ぶので、浮かぶ・消える間は1 tick ずつ送る。 */
  private fun write(
      e: TextDisplay,
      i: Item,
      scene: (Int) -> Show.Scene,
      updated: Boolean,
  ) {
    // 星の見えている位置に合わせる
    val now = scene(-LAG)
    reshape(i, now)
    i.argb = argb(i, now)
    val alpha = i.argb ushr 24
    if (alpha == 0) {
      if (i.shown) hide(e, i)
      i.fading = false
      return
    }
    val steady = alpha == 255
    val again = updated || i.swift && rest % QUICK == 0
    if (steady && !i.fading && i.shown && !again) return
    // 昇ってきたばかりなら、前に隠した所から滑ってこないよう、いったん今の位置に置く
    i.fading = !steady || !i.shown
    if (i.fading) return place(e, i, now)
    // 頭上をよぎる文字は急に向きが変わる。直線の補間では星から離れるので、こまめに送る
    if (updated) i.swift = turns(i, scene(0), scene(rest))
    val ahead = if (i.swift) min(rest, QUICK) else rest
    val next = scene(ahead)
    reshape(i, next)
    move(e, i, next, ahead + LAG)
  }

  private fun turns(i: Item, from: Show.Scene, to: Show.Scene): Boolean {
    val (a, b) =
        listOf(from, to).map {
          reshape(i, it)
          transformation(i, it.rotation).leftRotation
        }
    return abs(a.dot(b)) < cos(Math.toRadians(SWIFT / 2))
  }

  /** 見て分からないほどの違いか。飛んでいる間、遠くの星まで毎回送らずに済む。 */
  private fun still(a: Transformation, b: Transformation) =
      a.translation.equals(b.translation, .01f) &&
          a.scale.equals(b.scale, .02f) &&
          abs(a.leftRotation.dot(b.leftRotation)) > 1 - 1e-7f

  private fun hide(e: TextDisplay, i: Item) {
    i.shown = false
    i.argb = 0
    e.viewRange = 0f
  }

  /** すぐに [scene] の姿にする。 */
  private fun place(e: TextDisplay, i: Item, scene: Show.Scene) = move(e, i, scene, 0)

  /** [ticks] かけて [scene] の姿にする。 */
  private fun move(e: TextDisplay, i: Item, scene: Show.Scene, ticks: Int) {
    if (!i.shown) e.viewRange = 1f
    i.shown = true
    val painted = paint(e, i)
    val to = transformation(i, scene.rotation)
    // 同じ姿を送り直すと、クライアントは直前の動きを最初から再生してしまう
    if (!painted && i.sent?.let { still(it, to) } == true) return
    i.sent = to
    e.interpolationDelay = 0
    e.interpolationDuration = ticks
    e.setTransformation(to)
  }

  /** その時刻の姿にする。変わったら true。 */
  private fun reshape(i: Item, scene: Show.Scene): Boolean {
    val next = i.moving?.invoke(scene, i.base) ?: return false
    val before = i.shape
    i.shape = next
    return next !== before
  }

  /** 床より下にあるものは濃さ0として扱い、送らず描かせない。 */
  private fun argb(i: Item, scene: Show.Scene): Int {
    val hidden = i.turnsWithSky && belowFloor(i, scene.rotation)
    val light = if (i.solid) 1.0 else scene.light
    val a = if (hidden) 0 else (255 * i.alpha(scene) * light).roundToInt()
    val color = i.color(scene).let { if (i.solid) dim(it, scene.light) else it }
    return (if (a < MIN_ALPHA) 0 else a) shl 24 or color
  }

  private fun belowFloor(i: Item, sky: Quaternionf): Boolean {
    val reach = max(i.shape.width, i.shape.height) * (i.label?.reach ?: .5f)
    return isBelowFloor(sky.transform(Vector3f(i.shape.position)).y, reach)
  }

  /** 補間し直す必要があれば true。 */
  private fun paint(e: TextDisplay, i: Item): Boolean {
    if (i.label != null) {
      // 0..3 は不透明扱いになるので、消すときは 4 にする
      e.textOpacity = max(4, i.argb ushr 24).toByte()
      return false
    }
    val color = Color.fromARGB(i.argb)
    if (e.backgroundColor == color) return false
    e.backgroundColor = color
    return true
  }

  private fun transformation(i: Item, sky: Quaternionf): Transformation {
    val s = i.shape
    val p = Vector3f(s.position)
    if (i.turnsWithSky) sky.transform(p)
    if (i.label == null) {
      val own = checkNotNull(s.rotation)
      val rotation = if (i.turnsWithSky) Quaternionf(sky).mul(own) else Quaternionf(own)
      return plateAt(p, rotation, s.width, s.height)
    }
    return textAt(p, i.label.x * s.width, i.label.y * s.height, s.width)
  }

  companion object {
    private fun starAlpha(s: Star, scene: Show.Scene) =
        Show.clamp((scene.limitingMagnitude - scene.view.magnitude(s)) / 1.2) *
            scene.catalogLight *
            veil(s, scene) *
            scene.reached(s.body.lightYears) *
            // 地球のすぐそばでは太陽を出さない
            if (s === Catalog.sun) Show.clamp(scene.view.distance - .3) else 1.0

    private fun veil(s: Star, scene: Show.Scene): Double {
      val cosmos = scene.show.course.cosmos ?: return 1.0
      return cosmos.veil(s, direction(scene, s.body), scene.t * 60)
    }

    /** 星 [body] の、ゲーム内での向き。 */
    fun direction(scene: Show.Scene, body: Body): Vector3f =
        scene.rotation.transform(Vector3f(scene.view.direction(body))).let {
          scene.show.course.cosmos?.bend(it, scene.t * 60) ?: it
        }

    /** 空に貼り付いた向き [fixed]（赤道座標）の、演目の曲げ方に合わせた向き。 */
    private fun bent(scene: Show.Scene, fixed: Vector3f): Vector3f {
      val world = scene.rotation.transform(Vector3f(fixed))
      return scene.rotation.transformInverse(
          scene.show.course.cosmos?.bend(world, scene.t * 60) ?: world
      )
    }

    /** 天井での星 [s] の位置。見えていなければ null。 */
    fun position(scene: Show.Scene, s: Star): Vector3f? =
        direction(scene, s.body).mul(STAR).takeIf {
          it.y > HORIZON && 255 * starAlpha(s, scene) >= MIN_ALPHA
        }

    /** 地平線より上に見えている星の数。 */
    fun visibleStars(scene: Show.Scene) = Catalog.stars.count { position(scene, it) != null }

    /** [eye]（中心からの位置）から [look] の方向を見て、照準に合う星。[others] はプレイヤーの星。 */
    fun starAt(
        scene: Show.Scene,
        eye: Vector3f,
        look: Vector3f,
        others: Collection<Star> = emptyList(),
    ): Star? = Star.pick(Catalog.stars + Catalog.sun + others, eye, look) { position(scene, it) }

    /** [a] から [b] までの、太さ [width] の線。短くても [along] に沿わせる。 */
    fun barAt(a: Vector3f, b: Vector3f, width: Float, along: Vector3f = b): Transformation {
      val to = Vector3f(b).sub(a)
      val length = to.length()
      val middle = Vector3f(a).add(b).div(2f)
      val facing = Sky.facing(middle, if (length > 1e-3f) to else Vector3f(along).sub(a))
      return plateAt(middle, facing, length, width)
    }

    /** 中心から見て水平な、倍率 [scale] の文字。[p] から右へ [x]、上へ [y] ずらす。 */
    fun textAt(
        p: Vector3f,
        x: Float,
        y: Float,
        scale: Float,
    ): Transformation {
      val rotation = Sky.facing(p, Sky.level(p))
      val at = Vector3f(p).add(rotation.transform(Vector3f(x, y, 0f)))
      return Transformation(at, rotation, Vector3f(scale, scale, 1f), Quaternionf())
    }

    /** 空白1文字の背景板を、中心が [at] にある幅 [width]・高さ [height] の板にする。 */
    fun plateAt(at: Vector3f, rotation: Quaternionf, width: Float, height: Float): Transformation {
      val scale = Vector3f(width * 8, height * 4, 1f)
      val corner = Vector3f(at).sub(rotation.transform(Vector3f(PLATE_CENTER).mul(scale)))
      return Transformation(corner, rotation, scale, Quaternionf())
    }

    const val TAG = "oyasai_planetarium"

    /** クライアントに見えている星は、これだけ遅れて動いている。次の更新が少し遅れても止まって見えないようにするため。 */
    const val LAG = 2

    /** 星を送り直す間隔（tick）。 */
    private const val STEP = 40

    /** 次に星を送り直すまでに向きがこれより変わる文字は、[QUICK] tick ごとに送る（度）。 */
    private const val SWIFT = 12.0
    private const val QUICK = 5

    /** [STEP] の間に空がこれより大きく（度）回るなら、倍の頻度で送る。 */
    private const val SPIN = 4.0

    /** 線の両端がこの角度（度）まで離れたら、消しておく。 */
    private const val LOOSE = 45.0

    // 重なり順。文字がいちばん手前
    const val LABEL = 21f
    const val STAR = 21.4f
    const val LINE = 21.6f
    private const val MILKY_WAY = 22.2f
    private const val MILKY_WAY_LIGHT = .75
    private const val TWILIGHT = 22.9f
    private const val CITY = 22.7f
    private const val CITY_LIGHT = .5

    /** 印の枠の、中心から角まで。 */
    private const val MARK = 1.1f
    private const val MARK_COLOR = 0xF2D9A0

    /** 霞の段の数。 */
    private const val HAZE = 20

    /** これより低い星は、地平線のでこぼこに隠れている。 */
    private const val HORIZON = -.5f

    /** 目の高さから床までは約1.6。昇ってくる星が急に現れないよう、床の下に入ってからさらに2ブロック余裕を見る。 */
    private const val FLOOR = -3.6f

    /** すぐ脇を通り過ぎる星は、一度に大きく回り込む。直線の補間では客席の中を突っ切るので、つながずに消す。 */
    fun swings(from: Vector3f, to: Vector3f) = from.angle(to) > SWING

    /** これより大きく（ラジアン）回り込んだら、つながない。 */
    private const val SWING = .9f

    /** 中心からの高さ [y]、広がり [reach] のものが、床に隠れて見えないか。 */
    fun isBelowFloor(y: Float, reach: Float) = y + reach < FLOOR

    /** クライアントはこれより薄いものを描かない。 */
    const val MIN_ALPHA = 26

    /** 空白1文字の text_display の背景板は幅1/8・高さ1/4で、中心がここにある。 */
    val PLATE_CENTER = Vector3f(.0125f, .125f, 0f)

    /** 星の色指数 [bv] から色。 */
    fun tint(bv: Double) =
        when {
          bv < 0 -> 0xAAC8FF
          bv < .4 -> 0xE1EBFF
          bv < .9 -> 0xFFF6E1
          bv < 1.4 -> 0xFFD6A0
          else -> 0xFFB278
        }

    fun dim(rgb: Int, k: Double): Int {
      val c = Show.clamp(k)
      return ((rgb shr 16 and 255) * c).toInt() shl
          16 or
          (((rgb shr 8 and 255) * c).toInt() shl 8) or
          ((rgb and 255) * c).toInt()
    }
  }
}
