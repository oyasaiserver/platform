package icu.oyasai.games.planetarium

import java.time.ZonedDateTime
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/** 1か所のドームの上映。人がいる間だけ星を出し、中にいる人にだけ見せる。 */
class Screening(
    private val plugin: Plugin,
    private val builder: DomeBuilder,
    private val library: CourseLibrary,
    private val music: MusicBridge,
    private val community: Community,
    var theater: Theater,
) {
  internal class Viewer(val player: Player) {
    var inside = true
    /** 見せ終わった数。 */
    var sent = 0
    var card: StarCard? = null

    var lastClick = 0

    /** カードが出ている間に同じ対象を選んだら、全員へ知らせる。 */
    fun select(
        target: CelestialTarget,
        scene: Show.Scene,
        pointing: Pointing,
        audience: List<Player>,
        introduce: (CelestialTarget) -> StarCard,
    ) {
      if (card?.target?.id == target.id) pointing.point(player, target, scene, audience)
      else {
        close()
        card = introduce(target)
      }
    }

    fun close() {
      card?.remove()
      card = null
    }
  }

  private var projector: Projector? = null
  private val viewers = HashMap<UUID, Viewer>()
  private var tick = 0
  private var emptyFor = 0
  private var lamps = 1.0

  /** 選ばれている上映。[stage] が今の空を消し終えるまでは、まだ映っていない。 */
  private var playing: Show? = null
  private val stage = Stage()
  private var meteors: Meteors? = null
  private var trails: Trails? = null

  /** 星団・オーロラ・銀河。コースが使うときだけ出す。 */
  private var swarms: List<Swarm>? = null
  private var pointing: Pointing? = null

  /** プレイヤーの星とみんなの星座。コースが使うときだけ出す。 */
  private var gathering: Gathering? = null

  private var song: MusicBridge.Playback? = null

  private var caption: String? = null

  /** 上映中にコースが読み直された。終わったら新しいコースに合わせて作り直す。 */
  private var stale = false

  val course
    get() = playing?.course

  private var starter: UUID? = null
  private var series: Series? = null
  private var pause = 0

  /** 幕間は course が空でも、開始者と停止ボタンを保つ。 */
  val active
    get() = playing != null || series != null

  val continuous
    get() = series != null

  val upcoming
    get() = if (playing == null) series?.next else null

  private fun world() = plugin.server.getWorld(theater.world)

  val lastUpdated
    get() = projector?.lastUpdated ?: 0

  var peakVisible = 0
    private set

  var worstMillis = 0.0
    private set

  val audience: List<Player>
    get() = viewers.values.filter { it.inside }.map { it.player }

  val entities
    get() = (projector?.size ?: 0) + extra

  val visibleEntities
    get() = (projector?.visible ?: 0) + extra

  /** 上映の途中で足した、流れ星・跡・印などの数。 */
  private val extra
    get() =
        (trails?.size ?: 0) +
            (pointing?.size ?: 0) +
            (meteors?.size ?: 0) +
            (gathering?.size ?: 0) +
            swarms.orEmpty().sumOf { it.size }

  /** 選ばれている上映が、もう空に映っている。 */
  private val showing
    get() = playing != null && stage.show === playing && !stage.leaving

  val remainingSeconds
    get() = course?.let { (it.ticks - if (showing) stage.elapsed else 0) / 20 } ?: 0

  fun startSeries(player: Player, category: Category?): Boolean {
    if (active) return false
    val order = Series(category, library.all)
    val first = order.take() ?: return false
    return begin(player, first, order.takeIf { it.next != null })
  }

  fun start(player: Player, chosen: Course): Boolean {
    if (active) return false
    return begin(player, chosen, null)
  }

  private fun begin(player: Player, chosen: Course, order: Series?): Boolean {
    series = order
    val show = Show(chosen, ZonedDateTime.now())
    playing = show
    starter = player.uniqueId
    emptyFor = 0
    peakVisible = 0
    worstMillis = 0.0
    change(show)
    announce(
        "${player.name} さんが" +
            if (continuous) "連続上映を始めました　最初は「${chosen.title}」です" else "「${chosen.title}」を始めました"
    )
    if (chosen.players) Drafts.HOW.forEach(::announce)
    else if (chosen.cosmos != null) {
      announce("気になる天体や光の筋に照準を合わせて左クリックすると、解説が出ます")
      announce("同じところをもう一度左クリックすると、みんなに印が見えます")
    } else {
      announce("星に照準を合わせて左クリックすると、名前や距離が出ます")
      announce("同じ星をもう一度左クリックすると、ほかの人にも印が見えます")
    }
    return true
  }

  /** 今の空をその場で暗くし、消えきってから [show]（null なら待機）へ替える。 */
  private fun change(show: Show?) {
    if (!stage.leaving) projector?.leave(stage.elapsed)
    stage.change(show)
  }

  /** 真っ暗になったので、次の空を置く。曲も上映の始まりに合わせる。 */
  private fun open() {
    clearExtras()
    caption = null
    projector?.stage(stage.show, 0)
    if (stale) discard()
    val course = stage.show?.course ?: return
    gathering = gathering()
    song = play(course)
  }

  private fun play(course: Course) =
      when (val m = course.music) {
        null -> null
        is Music.Song -> music.start(m.id, audience, course.musicLoop)
        is Music.Score -> library.score(m.name)?.let { music.start(it, audience, course.musicLoop) }
      }

  /** [player] が見ている方向の星。続けて選ぶには早すぎるときも null。 */
  fun aim(player: Player): Star? = pick(player, starsOnly = true) as? Star

  private fun pick(player: Player, starsOnly: Boolean): CelestialTarget? {
    val viewer = viewers[player.uniqueId]?.takeIf { it.inside } ?: return null
    val world = world() ?: return null
    if (!showing || projector?.ready != true) return null
    if (tick - viewer.lastClick < CLICK_INTERVAL) return null
    viewer.lastClick = tick
    val eye = player.eyeLocation
    val from = eye.toVector().subtract(theater.center(world).toVector()).toVector3f()
    val residents = gathering?.stars.orEmpty()
    val look = eye.direction.toVector3f()
    if (starsOnly) return Projector.starAt(stage.scene(), from, look, residents)
    // 回転する光束も、クライアントに見えている時刻の位置で選ぶ。
    val scene = stage.scene(if (course?.cosmos != null) -Projector.LAG else 0)
    return scene.targetAt(from, look, residents)
  }

  /** 初回は本人のカード、同じ対象をもう一度選ぶとみんなの印。 */
  fun select(player: Player) {
    if (canDraw(player)) return
    val target = pick(player, starsOnly = false) ?: return
    val viewer = viewers.getValue(player.uniqueId)
    val scene = stage.scene()
    val world = world() ?: return
    viewer.select(target, scene, pointing ?: return, audience) {
      StarCard(plugin, theater.center(world), player, it, scene)
    }
  }

  /** [player] にだけ、[target] の説明を出す。 */
  fun introduce(player: Player, target: CelestialTarget) {
    val viewer = viewers[player.uniqueId] ?: return
    val world = world() ?: return
    viewer.close()
    viewer.card = StarCard(plugin, theater.center(world), player, target, stage.scene())
  }

  /** [player] に出ている説明を消し始める。 */
  fun dismiss(player: Player) {
    viewers[player.uniqueId]?.card?.release()
  }

  /** 選んだ [star] の音を、[player] にだけ鳴らす。 */
  fun ring(player: Player, star: Star) = pointing?.ring(player, star, stage.scene())

  /** [player] が中にいて、星座を描ける上映の途中か。 */
  fun canDraw(player: Player) = course?.players == true && viewers[player.uniqueId]?.inside == true

  /** [player] が描いている途中の [draft] を、本人に見せる。 */
  fun sketch(player: Player, draft: Draft) = gathering?.sketch(player, draft)

  fun stopSketch(who: UUID) = gathering?.stopSketch(who)

  /** できたばかりの星座を全員に見せる。星座を出さない上映なら false。 */
  fun reveal(d: Drawing): Boolean {
    val g = gathering?.takeIf { course?.players == true } ?: return false
    g.reveal(d, stage.scene())
    announce("${d.owner} さんが「${d.name}」を描きました")
    return true
  }

  /** 始めた人と運営は止められる。始めた人が中にいなければ誰でも止められる。 */
  fun canStop(player: Player) =
      mayStop(player.uniqueId, starter, audience.map { it.uniqueId }) || player.hasPermission(ADMIN)

  /** 上映中は予約と曲を先に止め、単発と同じように暗転する。幕間はそのまま片付ける。 */
  fun stop(message: String?) {
    if (!active) return
    message?.let(::announce)
    if (playing == null) return close()
    series = null
    finish()
  }

  /** 自然に終わったときだけ、次の演目を予告する。単発は待機の空に戻す。 */
  private fun finish() {
    playing = null
    viewers.values.forEach { it.card?.release() }
    song?.stop()
    song = null
    change(null)
    val next = upcoming
    if (next == null) {
      starter = null
      series = null
    } else {
      pause = INTERMISSION
      announce("次の上映は「${next.title}」です")
    }
  }

  /** コースが変わったので、星の名前や図形を作り直す。上映中なら終わるまで待つ。 */
  fun reloaded() {
    series?.let { order ->
      order.reload(library.all)
      if (playing == null) {
        val next = order.next ?: return stop("連続上映が終わりました")
        announce("次の上映は「${next.title}」です")
      }
    }
    if (stage.show != null || stage.leaving) {
      stale = true
      return
    }
    discard()
    stage.open(null)
  }

  private fun discard() {
    stale = false
    projector?.remove()
    projector = null
    viewers.values.forEach { it.sent = 0 }
  }

  /** 星を消し、照明を戻す。 */
  fun close() {
    discard()
    clearExtras()
    viewers.values.forEach(Viewer::close)
    viewers.clear()
    playing = null
    series = null
    starter = null
    caption = null
    emptyFor = 0
    stage.open(null)
    if (lamps < 1) light(1.0)
  }

  private fun clearExtras() {
    meteors?.clear()
    trails?.clear()
    pointing?.clear()
    gathering?.clear()
    gathering = null
    clearSwarms()
    song?.stop()
    song = null
  }

  private fun announce(message: String) = audience.forEach {
    it.sendMessage(Component.text(message, NamedTextColor.AQUA))
  }

  fun tick() {
    tick++
    if (tick % 10 == 0) look()
    if (viewers.values.none { it.inside }) {
      // 退場者の表示を少しずつ隠す間も無人時間に含める。次の上映は進めない。
      if (projector == null && !active) return
      if (++emptyFor >= LINGER) close() else if (viewers.isNotEmpty()) projector?.let { send(it) }
      return
    }
    emptyFor = 0
    val p = projector()
    if (!p.ready) {
      p.spawnSome(stage.scene(), SPAWN_PER_TICK)
    }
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
    val world = checkNotNull(world())
    projector?.let {
      return it
    }
    return Projector(plugin, theater.center(world), library.all).also {
      stage.show?.let { show -> it.stage(show, stage.elapsed) }
      if (stage.leaving) it.leave(stage.elapsed)
      projector = it
      meteors?.clear()
      trails?.clear()
      pointing?.clear()
      clearSwarms()
      val center = theater.center(world)
      meteors = Meteors(plugin, center)
      trails = Trails(plugin, center)
      pointing = Pointing(plugin, center)
      gathering?.clear()
      gathering = gathering()
    }
  }

  private fun gathering(): Gathering? {
    if (stage.show?.course?.players != true) return null
    val center = theater.center(world() ?: return null)
    return Gathering(plugin, center, community, ::introduce)
  }

  /** 中にいる人を調べ直す。境目で行き来しても点滅しないよう、出る距離は入る距離より長くする。 */
  private fun look() {
    val world = world() ?: return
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
    val now = System.currentTimeMillis() / 1000
    audience.forEach { community.visitors.visit(it.uniqueId, it.name, now) }
    song?.sync(audience)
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
    // 待機の空が暗くなるのと一緒に消し、次の待機の空と一緒に点ける
    val target = if (!active && stage.show == null && !stage.leaving) 1.0 else 0.0
    if (lamps == target) return
    light(
        if (target > lamps) min(target, lamps + 2.0 / Stage.DUSK_IN)
        else max(target, lamps - 2.0 / Stage.FADE_OUT)
    )
  }

  private fun light(level: Double) {
    lamps = level
    val world = world() ?: return
    if (theater.built && world.isChunkLoaded(theater.x shr 4, theater.z shr 4)) {
      builder.lamps(theater, world, level)
    }
  }

  private fun advance(p: Projector) {
    // フェード後は待機の夕空を明るくせず、真っ暗な所から次の空を開く。
    if (upcoming != null && !stage.leaving) {
      if (--pause > 0) return
      val chosen = checkNotNull(series?.take())
      playing = Show(chosen, ZonedDateTime.now())
      stage.open(playing)
      open()
    } else if (stage.tick()) {
      open()
      if (projector !== p || upcoming != null) return
    }
    val show = stage.show
    val leaving = stage.leaving
    val from = System.nanoTime()
    val scenes = HashMap<Int, Show.Scene>()
    val memo = { ahead: Int -> scenes.getOrPut(ahead) { stage.scene(ahead) } }
    if (show != null && !leaving) subtitle(show.caption(memo(0).t))
    val updated = p.advance(stage.elapsed, stage.steady, memo)
    // 星は次の更新の時刻へ向けて動いている途中なので、カードも同じ所を目指す
    for (v in viewers.values) {
      val card = v.card ?: continue
      if (!card.tick(p.rest, updated, memo)) v.close()
    }
    if (show != null) {
      val audience = audience
      meteors?.tick(memo(0), audience, leaving)
      val swarms = swarms ?: swarms(show.course).also { swarms = it }
      if (leaving) {
        swarms.forEach { it.leave(stage.fading, memo, audience) }
        trails?.leave(stage.fading)
      } else {
        swarms.forEach { it.tick(memo, audience) }
        trails?.tick(p.rest, updated, memo, audience)
      }
      pointing?.let {
        // Cosmos は1人の画面に出るカード（文字と光）も含めて4,800体まで。
        val limit =
            if (show.course.cosmos != null && it.size > 0)
                COSMOS_LIMIT - 2 - (visibleEntities - it.size)
            else Int.MAX_VALUE
        it.tick(memo, audience, limit)
      }
      gathering?.tick(memo, audience)
    }
    if (showing) peakVisible = max(peakVisible, visibleEntities)
    worstMillis = max(worstMillis, (System.nanoTime() - from) / 1e6)
    if (showing && stage.elapsed >= checkNotNull(show).course.ticks) {
      if (series?.next == null) announce("上映が終わりました")
      finish()
    }
  }

  private fun swarms(course: Course): List<Swarm> {
    val center = theater.center(checkNotNull(world()))
    return course.swarms.map { Swarm(plugin, center, it) }
  }

  private fun clearSwarms() {
    swarms?.forEach(Swarm::clear)
    swarms = null
  }

  /** 変わったらすぐに出す。消えないよう、同じ字幕も1秒ごとに送り直す。 */
  private fun subtitle(text: String?) {
    val changed = text != caption
    caption = text
    if (text == null || !changed && stage.elapsed % 20 != 0) return
    // 星座を描いている人には、操作の案内を出している
    for (p in audience) if (p.uniqueId !in community.drawing) p.sendActionBar(Component.text(text))
  }

  companion object {
    const val ADMIN = "oyasaigames.planetarium.admin"
    internal const val COSMOS_LIMIT = 4800
    private const val ENTER = 30.0
    private const val LEAVE = 34.0

    /** 誰もいなくなってから片付けるまで。 */
    private const val LINGER = 200

    /** 消えきってから次の上映まで、4秒間暗く保つ。 */
    private const val INTERMISSION = 80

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
