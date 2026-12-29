package icu.oyasai.games.tank

import kotlin.math.hypot
import kotlin.random.Random

internal enum class BotStyle {
  CAUTIOUS,
  FLANKER,
}

internal data class BotOrder(val controls: TankControls, val aim: BotAim?)

/** 1 両専用。試合側から与えられた目的地と、その車両から見える敵に基づいて入力を返す。 */
internal class TankBot(skill: BotSkill, private val style: BotStyle, random: Random) {
  private val gunner = TankGunner(skill, random)
  private val navigator = TankNavigator()
  private val side = if (random.nextBoolean()) 1 else -1
  private var lastShot: BotPoint? = null
  private var detour: BotPoint? = null
  private var flanked: Int? = null
  private var remaining = 0

  /** 実際に主砲を発射したときだけ呼ぶ。 */
  fun fired(aim: BotAim) {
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
    val destination =
        if (remaining > 0) {
          remaining--
          detour ?: goal
        } else goal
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
      for ((dx, dz) in listOf(-fx to -fz, fz to -fx, -fz to fx)) {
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
