package icu.oyasai.games.tank

import kotlin.math.hypot
import kotlin.random.Random

internal enum class BotStyle {
  CAUTIOUS,
  FLANKER,
}

internal data class BotOrder(val controls: TankControls, val aim: BotAim?)

/** 同じ経由点列を毎 tick 渡しても、通過した場所には戻らない。進捗は 1 両ごとに持つ。 */
internal class TankWaypoints {
  private var points = emptyList<BotPoint>()
  private var index = 0
  private var closest = Double.POSITIVE_INFINITY
  private var waiting = 0

  fun update(route: List<BotPoint>) {
    if (route == points) return
    points = route.toList()
    index = 0
    resetProgress()
  }

  /** 交差点では中心まで押し合わずに通過させる。戦闘での退避・回り込み中は待ち時間を数えない。 */
  fun next(at: BotPoint, goal: BotPoint, onRoute: Boolean): BotPoint {
    while (index < points.size) {
      val point = points[index]
      val distance = at.distance(point)
      if (distance > 4.0) {
        if (closest - distance >= 0.5) {
          closest = distance
          waiting = 0
        } else if (onRoute) {
          waiting++
        }
        // 味方や障害物に塞がれ、20 秒間近づけない経由点は飛ばす。
        if (waiting < 400) return point
      }
      index++
      resetProgress()
    }
    return goal
  }

  private fun resetProgress() {
    closest = Double.POSITIVE_INFINITY
    waiting = 0
  }
}

/** 作戦が変わるまで同じ目標を保持する。外周を通過中の無射撃では経由点を捨てない。 */
internal class BattlePatrol {
  var order: BattleDestination? = null
    private set

  private var quiet = 0
  private var helping = false

  fun assign(next: BattleDestination, recapture: Boolean) {
    if (next !== order) {
      order = next
      quiet = 0
      helping = false
    }
    if (recapture && next.guard) {
      helping = true
      quiet = 0
    }
  }

  fun contact() {
    quiet = 0
  }

  fun destination(at: BotPoint, fallback: BotPoint): BotPoint {
    val plan = order ?: return fallback
    // 30秒ごとに広場周辺で位置を変える。走行中の経由点や射撃後の退避は優先する。
    if (++quiet >= 600 && at.distance(plan.goal) <= 36.0) {
      helping = !helping
      quiet = 0
    }
    return if (helping) plan.support else plan.goal
  }
}

/** 1 両専用。試合側から与えられた目的地と、その車両から見える敵に基づいて入力を返す。 */
internal class TankBot(skill: BotSkill, private val style: BotStyle, random: Random) {
  private val gunner = TankGunner(skill, random)
  private val navigator = TankNavigator()
  private val waypoints = TankWaypoints()
  private val side = if (random.nextBoolean()) 1 else -1
  private var lastShot: BotPoint? = null
  private var detour: BotPoint? = null
  private var flanked: Int? = null
  private var remaining = 0

  private val patrol = BattlePatrol()

  fun setBattle(order: BattleDestination, recapture: Boolean) {
    if (order !== patrol.order) {
      setWaypoints(order.waypoints)
      if (order.direct) {
        remaining = 0
        lastShot = null
        detour = null
        navigator.backUp(0)
      }
    }
    patrol.assign(order, recapture)
  }

  fun hit() = patrol.contact()

  fun adjust(skill: BotSkill) = gunner.adjust(skill)

  fun setWaypoints(points: List<BotPoint>) = waypoints.update(points)

  /** 実際に主砲を発射したときだけ呼ぶ。 */
  fun fired(aim: BotAim) {
    patrol.contact()
    gunner.fired()
    if (style == BotStyle.CAUTIOUS) lastShot = aim.point
  }

  fun tick(
      self: BotVehicle,
      speed: Double,
      gunRoot: BotPoint,
      goal: BotPoint,
      allies: List<BotVehicle>,
      enemies: List<BotVehicle>,
      terrain: TankTerrain,
      clear: (BotPoint, BotPoint) -> Boolean,
  ): BotOrder {
    val aim = gunner.aim(self, gunRoot, enemies, clear)
    // 反撃の照準は維持しつつ、見張り・迂回・発砲後の退避は奪還まで中断。
    if (patrol.order?.direct == true) {
      lastShot = null
      val drive = navigator.drive(self, speed, goal, allies, terrain)
      return BotOrder(if (aim == null) drive else drive.copy(yaw = aim.yaw, pitch = aim.pitch), aim)
    }
    val shot = lastShot
    if (shot != null) {
      lastShot = null
      detour = cover(self, gunRoot, shot, terrain, clear)
      remaining = (self.spec.reloadSeconds * 20).toInt().coerceAtLeast(120)
      val cover = detour
      if (cover == null) {
        navigator.backUp(40)
      } else {
        val along =
            (cover.x - self.position.x) * TankRules.forwardX(self.yaw) +
                (cover.z - self.position.z) * TankRules.forwardZ(self.yaw)
        if (along < -1) navigator.backUp(remaining, cover)
      }
    } else if (
        remaining <= 0 && style == BotStyle.FLANKER && aim != null && aim.target.id != flanked
    ) {
      flanked = aim.target.id
      detour =
          listOf(side, -side)
              .map { flank(self.position, aim.target.position, it) }
              .firstOrNull {
                val cell = it.cell()
                !terrain.solid(cell.x, cell.y + 1, cell.z)
              }
      remaining = 240
    }
    if (aim == null && remaining <= 0) flanked = null
    val next =
        waypoints.next(self.position, patrol.destination(self.position, goal), remaining <= 0)
    val destination =
        if (remaining > 0) {
          remaining--
          detour ?: next
        } else next
    val drive = navigator.drive(self, speed, destination, allies, terrain)
    return BotOrder(if (aim == null) drive else drive.copy(yaw = aim.yaw, pitch = aim.pitch), aim)
  }

  /** 相手に正対する線から横へずらした中継点。位置は決めた時のままで、見えない敵を追跡しない。 */
  private fun flank(at: BotPoint, enemy: BotPoint, side: Int): BotPoint {
    val dx = enemy.x - at.x
    val dz = enemy.z - at.z
    val distance = hypot(dx, dz).coerceAtLeast(1.0)
    val scale = minOf(0.5, 24 / distance)
    return BotPoint(
        at.x + dx * scale + side * dz / distance * 14,
        at.y,
        at.z + dz * scale - side * dx / distance * 14,
    )
  }

  /** 発砲時の相手の位置から砲が隠れる停止候補を後ろ・両脇から選ぶ。通れるかは通常の経路探索に任せる。 */
  private fun cover(
      self: BotVehicle,
      root: BotPoint,
      target: BotPoint,
      terrain: TankTerrain,
      clear: (BotPoint, BotPoint) -> Boolean,
  ): BotPoint? {
    val fx = TankRules.forwardX(self.yaw)
    val fz = TankRules.forwardZ(self.yaw)
    for (d in listOf(6.0, 10.0)) {
      for ((dx, dz) in listOf(-fx to -fz, side * fz to -side * fx, -side * fz to side * fx)) {
        val p = self.position.copy(x = self.position.x + dx * d, z = self.position.z + dz * d)
        val cell = p.cell()
        if (
            !terrain.solid(cell.x, cell.y, cell.z) &&
                terrain.solid(cell.x, cell.y - 1, cell.z) &&
                !clear(root.copy(x = root.x + dx * d, z = root.z + dz * d), target)
        )
            return p
      }
    }
    return null
  }
}
