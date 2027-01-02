package icu.oyasai.games.planetarium

import kotlin.math.max
import kotlin.math.min
import net.kyori.adventure.text.Component
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.plugin.Plugin
import org.bukkit.util.Transformation
import org.joml.Vector3f

/**
 * 特定のコースだけで使う板の群れ（星団・オーロラ・銀河）。
 *
 * 使うときだけ少しずつ出す。姿は1枚ごとに [STEP] tick おきに送り、間はクライアントに補わせる。送る tick をずらすので、枚数が多くても負荷が偏らない。
 */
class Swarm(
    plugin: Plugin,
    private val center: Location,
    private val plan: Plan,
) {
  /** 板1枚。その時刻の姿を答える。床の下にあるなど、描かなくてよければ null。 */
  fun interface Part {
    fun pose(scene: Show.Scene): Pose?
  }

  /**
   * 出す板と、使い始める時刻（コース内の分）。それまでは出さない。[groups] の1組は、1つの星や銀河を作る板で、ずれて見えないよう同じ tick に送る。
   *
   * 先頭から [swift] 組は、速く回る光。[SWIFT] tick おきに送り、弧を描いて見せる。
   *
   * [blended] なら、奥行きを比べずに重ねる。長い板どうしは互いを突き抜けるので、比べると交わる所で切れて継ぎ目が見える。手前の物も透けるので、空の高い所だけで使う。
   */
  class Plan(
      val from: Double,
      val groups: List<List<Part>>,
      val blended: Boolean = false,
      swift: Int = 0,
  ) {
    val parts = groups.flatten()

    /** [parts] の先頭から何枚が速い光か。 */
    val swift = groups.take(swift).sumOf { it.size }
  }

  /**
   * 位置・向き・大きさと色（ARGB）。
   *
   * [solid] は、隙間なく敷いた不透明な板。空を暗くするとき、重なりが筋にならないよう、濃さではなく色を暗くする。
   */
  class Pose(val at: Transformation, val argb: Int, val solid: Boolean = false) {
    /** 板の中心。 */
    fun middle(): Vector3f {
      val p = at.rightRotation.transform(Vector3f(Projector.PLATE_CENTER)).mul(at.scale)
      return at.leftRotation.transform(p).add(at.translation)
    }
  }

  private class Plate(val part: Part, val entity: TextDisplay) {
    var shown = false
    var argb = 0
    var middle = Vector3f()
  }

  private val parts = ArrayList(plan.parts)

  /** [parts] のそれぞれを、何 tick 目に送るか。 */
  private val phases =
      plan.groups.flatMapIndexedTo(ArrayList(parts.size)) { i, group -> group.map { i % STEP } }
  private val plates = ArrayList<Plate>(parts.size)
  private val entities = ArrayList<TextDisplay>(parts.size)
  private val crowd = Crowd(plugin)
  private var tick = 0

  val size
    get() = plates.count { it.shown }

  /** 途中から、組にした板を足す。 */
  fun add(group: List<Part>) {
    val phase = parts.size % STEP
    parts += group
    group.mapTo(phases) { phase }
  }

  /** 1 tick 進める。[scene] は今から何 tick か後の空。 */
  fun tick(scene: (Int) -> Show.Scene, audience: List<Player>) {
    if (scene(0).t < plan.from) return
    tick++
    for (k in plates.size until min(parts.size, plates.size + SPAWN_PER_TICK)) {
      val entity = spawnPlate(center).also { it.isSeeThrough = plan.blended }
      plates += Plate(parts[k], entity)
      entities += entity
    }
    val (next, soon) = scene(STEP) to scene(SWIFT)
    for ((k, plate) in plates.withIndex()) {
      if (k < plan.swift) {
        if (tick % SWIFT == 0) refresh(plate, soon, SWIFT)
      } else if (phases[k] == tick % STEP) refresh(plate, next, STEP)
    }
    crowd.sync(audience, entities)
  }

  /**
   * その場で消していく。暗くしている間、[tick] の代わりに毎 tick 呼ぶ。[left] は見えなくなるまでの tick。
   *
   * 先の姿へ動いている途中の板が空より行き過ぎないよう、最初の数 tick で全部に止まる所を送る。
   */
  fun leave(left: Int, scene: (Int) -> Show.Scene, audience: List<Player>) {
    val turn = Stage.FADE_OUT - 1 - left
    if (turn in 0 until LEAVE_SPREAD) {
      val dark = scene(left)
      for ((k, plate) in plates.withIndex()) if (phases[k] % LEAVE_SPREAD == turn)
          refresh(plate, dark, left)
    }
    crowd.sync(audience, entities)
  }

  private fun refresh(p: Plate, next: Show.Scene, ticks: Int) {
    val pose = p.part.pose(next)
    val argb =
        pose
            ?.let { if (it.solid) shade(it.argb, next.light) else fade(it.argb, next.light) }
            ?.takeIf { it ushr 24 >= Projector.MIN_ALPHA } ?: 0
    if (pose == null || argb == 0 && p.argb == 0) {
      if (p.shown) p.entity.viewRange = 0f
      p.shown = false
      p.argb = 0
      return
    }
    val e = p.entity
    val middle = pose.middle()
    val passing = p.shown && Projector.swings(p.middle, middle)
    p.middle = middle
    e.interpolationDelay = 0
    if (p.shown && !passing) {
      e.interpolationDuration = ticks + Projector.LAG
      p.argb = argb
      // 消えるときは、色を保ったまま透明にする
      e.backgroundColor = Color.fromARGB(if (argb == 0) pose.argb and 0xFFFFFF else argb)
    } else {
      // 見えないまま次の位置へ置き、次に送るときから浮かばせる
      p.shown = true
      p.argb = 0
      e.interpolationDuration = 0
      e.backgroundColor = Color.fromARGB(pose.argb and 0xFFFFFF)
      e.viewRange = 1f
    }
    e.setTransformation(pose.at)
  }

  fun clear() {
    entities.forEach(TextDisplay::remove)
    plates.clear()
    entities.clear()
    crowd.clear()
  }

  companion object {
    /** [course] が使う群れ。 */
    fun of(course: Course): List<Plan> {
      // 出そろうまでの分だけ早く置き始める
      fun early(at: Double) = max(0.0, at - EARLY * course.speed / 1200)
      return listOfNotNull(
          course.cosmos?.plan(),
          course.cluster?.let { Plan(0.0, it.parts()) },
          course.aurora.firstOrNull()?.let {
            Plan(early(it.at), Aurora.parts().map(::listOf), blended = true)
          },
          course.galaxies.lit()?.let { Plan(early(it), Galaxies.parts()) },
      )
    }

    /** 初めて灯る時刻。 */
    private fun List<Course.Level>.lit(): Double? {
      val first = indexOfFirst { it.value > 0 }
      return if (first < 0) null else this[max(0, first - 1)].at
    }

    private const val EARLY = 60

    /** 1枚の姿を送り直す間隔（tick）。 */
    const val STEP = 10

    /** 速く回る光を送り直す間隔（tick）。 */
    const val SWIFT = 2
    private const val SPAWN_PER_TICK = 50

    /** 消すとき、全部の板に送り終わるまで（tick）。 */
    private const val LEAVE_SPREAD = 3

    /** 見えない板を [center] に出す。 */
    fun spawnPlate(center: Location): TextDisplay =
        center.world.spawn(center, TextDisplay::class.java) { e ->
          e.isPersistent = false
          e.isVisibleByDefault = false
          e.addScoreboardTag(Projector.TAG)
          e.brightness = Display.Brightness(15, 15)
          e.billboard = Display.Billboard.FIXED
          e.text(Component.text(" "))
          e.backgroundColor = Color.fromARGB(0)
          e.viewRange = 0f
        }

    /**
     * 濃さ [alpha]（0〜1）の [rgb]。
     *
     * クライアントは薄すぎる板を描かないので、それより薄くしたいときは色のほうを暗くする。ごく薄いものは0にする。
     */
    fun argb(rgb: Int, alpha: Double): Int {
      if (alpha < .008) return rgb and 0xFFFFFF
      val a = alpha.coerceIn(THINNEST, 1.0)
      return (255 * a).toInt() shl 24 or Projector.dim(rgb, alpha / a)
    }

    /** [argb] を、明るさ [light]（0〜1）まで弱める。 */
    fun fade(argb: Int, light: Double) =
        if (light == 1.0) argb else argb(argb and 0xFFFFFF, (argb ushr 24) / 255.0 * light)

    /** [argb] の濃さを変えずに、色を明るさ [light]（0〜1）まで暗くする。真っ暗になったら片付ける。 */
    private fun shade(argb: Int, light: Double) =
        if (light <= .0) 0 else (argb ushr 24 shl 24) or Projector.dim(argb and 0xFFFFFF, light)

    private const val THINNEST = .11

    /** これより薄い光は、[argb] が色の暗い板に変える。奥の光を遮るので、光を重ねて形を作るときは出さない。 */
    const val FAINTEST = .114
  }
}
