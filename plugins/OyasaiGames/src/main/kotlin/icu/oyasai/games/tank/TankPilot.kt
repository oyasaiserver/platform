package icu.oyasai.games.tank

import kotlin.random.Random
import org.bukkit.FluidCollisionMode
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.util.Vector

/** 試合側が毎 tick 渡す対象。敵として明示した戦車以外を照準の候補にしない。 */
internal data class BotMission(
    val destination: BattleDestination,
    val allies: Collection<Tank>,
    val enemies: Collection<Tank>,
    val recapture: Boolean,
)

/** TankModule の同期 tick だけで使う Paper との接点。 */
internal class TankPilot(
    private val tank: Tank,
    private val active: List<Tank>,
    skill: BotSkill,
    style: BotStyle,
    private val mission: (Tank) -> BotMission,
) {
  private val bot = TankBot(skill, style, Random.Default)
  private val world = tank.world
  private val terrain = TankTerrain { x, y, z ->
    y !in world.minHeight until world.maxHeight ||
        !world.isChunkLoaded(x shr 4, z shr 4) ||
        !world.getBlockAt(x, y, z).isPassable
  }

  private var pending: BotAim? = null
  private var allies = emptyList<Tank>()

  fun hit() = bot.hit()

  fun adjust(skill: BotSkill) = bot.adjust(skill)

  fun decide(): TankControls {
    val orders = mission(tank)
    val others = active.filter { it !== tank && it.world == world && it.hp > 0 }
    allies = others.filter { it in orders.allies }
    val enemies = others.filter { it in orders.enemies && it !in orders.allies }
    bot.setBattle(orders.destination, orders.recapture)
    val decision =
        bot.tick(
            tank.observation(),
            tank.speed,
            tank.gunPoint(0.0).point(),
            orders.destination.goal,
            allies.map { it.observation() },
            enemies.map { it.observation() },
            terrain,
        ) { from, to ->
          clear(from, to, emptyList())
        }
    pending = decision.aim
    return decision.controls
  }

  /** 車体と砲塔が移動し終わった同じ tick で一度だけ試す。 */
  fun shoot(fire: (Tank) -> Unit) {
    val aim = pending ?: return
    pending = null
    if (tank.reload > 0 || tank.ammo <= 0 || !aim.ready) return
    if (
        !canFireAt(
            aim,
            tank.observation(),
            tank.gunPoint(0.0).point(),
            tank.muzzle().point(),
            tank.turretYaw,
            tank.gunPitch,
        ) { from, to ->
          clear(from, to, allies)
        }
    )
        return
    fire(tank)
    bot.fired(aim)
  }

  private fun Vector.point() = BotPoint(x, y, z)

  private fun clear(from: BotPoint, to: BotPoint, allies: List<Tank>): Boolean {
    val distance = from.distance(to)
    if (distance < 1e-6) return true
    val start = Location(world, from.x, from.y, from.z)
    val dir = Vector(to.x - from.x, to.y - from.y, to.z - from.z).normalize()
    if (!loaded(world, from, to)) return false
    if (world.rayTraceBlocks(start, dir, distance, FluidCollisionMode.NEVER, true) != null)
        return false
    return allies.none { it.hitTest(start.toVector(), dir, distance) != null }
  }

  /** レイのためにチャンクを読み込まない。通過するチャンクを順に調べる。 */
  private fun loaded(world: World, from: BotPoint, to: BotPoint): Boolean {
    val endX = kotlin.math.floor(to.x).toInt() shr 4
    val endZ = kotlin.math.floor(to.z).toInt() shr 4
    var x = kotlin.math.floor(from.x).toInt() shr 4
    var z = kotlin.math.floor(from.z).toInt() shr 4
    val sx = endX.compareTo(x)
    val sz = endZ.compareTo(z)
    val dx = to.x - from.x
    val dz = to.z - from.z
    while (world.isChunkLoaded(x, z)) {
      if (x == endX && z == endZ) return true
      val tx =
          if (x == endX) Double.POSITIVE_INFINITY
          else ((if (sx > 0) x + 1 else x) * 16 - from.x) / dx
      val tz =
          if (z == endZ) Double.POSITIVE_INFINITY
          else ((if (sz > 0) z + 1 else z) * 16 - from.z) / dz
      if (tx < tz) x += sx else z += sz
    }
    return false
  }
}
