package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/** 1か所のドームの上映。人がいる間だけ星を出し、中にいる人にだけ見せる。 */
class Screening(
    private val plugin: Plugin,
    private val builder: DomeBuilder,
    private val library: CourseLibrary,
    var theater: Theater,
) {
  private class Viewer(val player: Player) {
    var inside = true
    /** 見せ終わった数。 */
    var sent = 0
    var card: StarCard? = null
    var lastClick = 0

    fun close() {
      card?.remove()
      card = null
    }
  }

  private var projector: Projector? = null
  private val viewers = HashMap<UUID, Viewer>()
  private var tick = 0
  private var emptyFor = 0
  private var dirty = false
  private var lamps = 1.0

  private var playing: Show? = null

  /** 上映中にコースが読み直された。終わったら新しいコースに合わせて作り直す。 */
  private var stale = false

  val course
    get() = playing?.course

  private var elapsed = 0
  private var starter: UUID? = null

  var lastUpdated = 0
    private set

  var worstMillis = 0.0
    private set

  val audience: List<Player>
    get() = viewers.values.filter { it.inside }.map { it.player }

  val entities
    get() = projector?.size ?: 0

  val visibleEntities
    get() = projector?.visible ?: 0

  /** 今から [ahead] tick 後の空。上映していなければ、日没前の空で待つ。 */
  private fun scene(ahead: Int = 0) =
      playing?.let { it.Scene(it.course.timeAt(elapsed + ahead)) } ?: Show.IDLE

  val remainingSeconds
    get() = course?.let { (it.ticks - elapsed) / 20 } ?: 0

  fun start(player: Player, chosen: Course): Boolean {
    if (playing != null) return false
    playing = Show(chosen, ZonedDateTime.now())
    starter = player.uniqueId
    elapsed = 0
    dirty = true
    announce("${player.name} さんが「${chosen.title}」を始めました")
    announce("星に照準を合わせて左クリックすると、名前や距離が出ます")
    return true
  }

  /** 見ている方向の星の説明を、その人にだけ出す。 */
  fun inspect(player: Player) {
    val viewer = viewers[player.uniqueId]?.takeIf { it.inside } ?: return
    val world = theater.bukkitWorld() ?: return
    if (playing == null || projector?.ready != true) return
    if (tick - viewer.lastClick < CLICK_INTERVAL) return
    viewer.lastClick = tick
    val eye = player.eyeLocation
    val center = theater.center(world)
    val from = eye.toVector().subtract(center.toVector()).toVector3f()
    val star = Projector.starAt(scene(), from, eye.direction.toVector3f()) ?: return
    viewer.close()
    viewer.card = StarCard(plugin, center, player, star, scene().rotation)
  }

  /** 始めた人と運営は止められる。始めた人が中にいなければ誰でも止められる。 */
  fun canStop(player: Player) =
      mayStop(player.uniqueId, starter, audience.map { it.uniqueId }) || player.hasPermission(ADMIN)

  fun stop(message: String?) {
    if (playing == null) return
    playing = null
    starter = null
    elapsed = 0
    viewers.values.forEach(Viewer::close)
    dirty = true
    if (stale) discard()
    message?.let(::announce)
  }

  /** コースが変わったので、星の名前や図形を作り直す。上映中なら終わるまで待つ。 */
  fun reloaded() = if (playing == null) discard() else stale = true

  private fun discard() {
    stale = false
    projector?.remove()
    projector = null
    viewers.values.forEach { it.sent = 0 }
  }

  /** 星を消し、照明を戻す。 */
  fun close() {
    discard()
    viewers.values.forEach(Viewer::close)
    viewers.clear()
    playing = null
    if (lamps < 1) light(1.0)
  }

  private fun announce(message: String) = audience.forEach {
    it.sendMessage(Component.text(message, NamedTextColor.AQUA))
  }

  fun tick() {
    tick++
    if (tick % 10 == 0) look()
    if (viewers.isEmpty()) {
      if (projector == null) return
      emptyFor++
      if (emptyFor < LINGER) return
      close()
      return
    }
    emptyFor = 0
    val p = projector()
    if (!p.ready) p.spawnSome(scene(), SPAWN_PER_TICK)
    send(p)
    fadeLamps()
    if (!p.ready) return
    advance(p)
  }

  private fun projector(): Projector {
    projector?.let {
      if (it.intact()) return it
      it.remove()
      viewers.values.forEach { v -> v.sent = 0 }
    }
    val world = checkNotNull(theater.bukkitWorld())
    return (projector ?: Projector(plugin, theater.center(world), library.all)).also {
      projector = it
    }
  }

  /** 中にいる人を調べ直す。境目で行き来しても点滅しないよう、出る距離は入る距離より長くする。 */
  private fun look() {
    val world = theater.bukkitWorld() ?: return
    val center = theater.center(world)
    viewers.values.removeIf { v ->
      (!v.player.isConnected || v.player.world != world).also { gone -> if (gone) v.close() }
    }
    for (v in viewers.values) {
      v.inside = v.player.location.distanceSquared(center) < LEAVE * LEAVE
      if (!v.inside) v.close()
    }
    for (player in world.players) {
      if (isBedrock(player)) continue
      if (player.location.distanceSquared(center) >= ENTER * ENTER) continue
      viewers.getOrPut(player.uniqueId) { Viewer(player) }.inside = true
    }
  }

  /** 2千体あまりを一度に送らず、人ごとに少しずつ見せる・隠す。 */
  private fun send(p: Projector) {
    val done = ArrayList<UUID>()
    for ((id, v) in viewers) {
      if (v.inside) {
        v.sent = p.show(v.player, v.sent, SEND_PER_TICK, true)
      } else {
        val from = max(0, v.sent - SEND_PER_TICK)
        p.show(v.player, from, v.sent - from, false)
        v.sent = from
        if (from == 0) done += id
      }
    }
    done.forEach(viewers::remove)
  }

  private fun fadeLamps() {
    if (tick % 2 != 0) return
    val target = if (playing == null) 1.0 else 0.0
    if (lamps == target) return
    light(if (target > lamps) min(target, lamps + .05) else max(target, lamps - .05))
  }

  private fun light(level: Double) {
    lamps = level
    val world = theater.bukkitWorld() ?: return
    if (theater.built && world.isChunkLoaded(theater.x shr 4, theater.z shr 4)) {
      builder.lamps(theater, world, level)
    }
  }

  private fun advance(p: Projector) {
    val current = course
    if (current != null) {
      elapsed++
      if (tick % 20 == 0) {
        playing?.caption(current.timeAt(elapsed))?.let { l ->
          audience.forEach { it.sendActionBar(Component.text(l)) }
        }
      }
    }
    val step = (40 / (current?.speed ?: 1.0)).roundToInt()
    val update = dirty || tick % step == 0
    // 星は次の更新の時刻へ向けて動いている途中なので、カードも同じ所を目指す
    val rest = if (update) step else step - tick % step
    for (v in viewers.values) {
      val card = v.card ?: continue
      if (!card.tick(rest, update) { scene(it).rotation }) v.close()
    }
    if (update) {
      val from = System.nanoTime()
      // 着くころの姿を送り、間はクライアントに補わせる。少し長めにして、次が遅れても止まって見えないようにする
      lastUpdated = p.update(scene(step), if (dirty) 10 else step + 2)
      worstMillis = max(worstMillis, (System.nanoTime() - from) / 1e6)
      dirty = false
    }
    if (current != null && elapsed >= current.ticks) stop("上映が終わりました")
  }

  companion object {
    const val ADMIN = "oyasaigames.planetarium.admin"
    private const val ENTER = 30.0
    private const val LEAVE = 34.0

    /** 誰もいなくなってから片付けるまで。 */
    private const val LINGER = 200

    /** 星を選ぶ操作の間隔（tick）。 */
    private const val CLICK_INTERVAL = 4
    private const val SPAWN_PER_TICK = 250
    private const val SEND_PER_TICK = 250

    fun mayStop(who: UUID, starter: UUID?, inside: Collection<UUID>) =
        who == starter || starter !in inside

    /** 統合版には表示エンティティがない。Floodgate の UUID は上位64ビットが0。 */
    fun isBedrock(player: Player) =
        player.uniqueId.mostSignificantBits == 0L || player.name.startsWith(".")
  }
}
