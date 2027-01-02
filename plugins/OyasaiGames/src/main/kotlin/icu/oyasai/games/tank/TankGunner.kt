package icu.oyasai.games.tank

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sign
import kotlin.random.Random

/** [point] は視界を確かめた車体上の点。砲の向きには落下補正と狙いのずれが入る。 */
internal data class BotAim(
    val target: BotVehicle,
    val point: BotPoint,
    val yaw: Double,
    val pitch: Double,
    val ready: Boolean,
)

/** 1 両分の照準。毎 tick 視界を確かめ、遮られたら見つけ直しから始める。 */
internal class TankGunner(private var skill: BotSkill, private val random: Random) {
  companion object {
    private const val SIGHT = 256.0
    const val RANGE = 150.0
    private const val SEARCH_PER_TICK = 2
  }

  private var tracked: Int? = null
  private var visibleTicks = 0
  private var searchIndex = 0
  private var aimTicks = 0
  private var yawError = 0.0
  private var pitchError = 0.0
  private var seekWeakSpot = false

  fun adjust(next: BotSkill) {
    if (next == skill) return
    skill = next
    tracked = null
  }

  fun aim(
      self: BotVehicle,
      gunRoot: BotPoint,
      enemies: List<BotVehicle>,
      clear: (BotPoint, BotPoint) -> Boolean,
  ): BotAim? {
    val target = acquire(self, gunRoot, enemies, clear)
    if (target == null) {
      tracked = null
      return null
    }
    if (tracked != target.id) {
      tracked = target.id
      visibleTicks = 0
      rollAim()
    } else {
      visibleTicks++
      // ずれた射線が地面や遮蔽に当たり続けても、同じ狙いで永久に待たない。
      if (++aimTicks >= 80) rollAim()
    }

    val weak = if (seekWeakSpot) weakPoint(target, gunRoot) else null
    val point = if (weak != null && clear(gunRoot, weak)) weak else center(target)
    val dx = point.x - gunRoot.x
    val dy = point.y - gunRoot.y
    val dz = point.z - gunRoot.z
    val horizontal = hypot(dx, dz)
    val yaw = TankRules.wrapYaw(Math.toDegrees(atan2(-dx, dz)) + yawError)
    val distance = hypot(horizontal, dy)
    val drop = shellDrop(self.spec, distance)
    val pitch = -Math.toDegrees(atan2(dy + drop, horizontal)) + pitchError
    val ready =
        visibleTicks >= skill.reactionTicks &&
            self.position.distance(target.position) <= RANGE &&
            distance > self.spec.gunLength &&
            pitch == TankRules.clampGunPitch(self.spec, pitch)
    return BotAim(target, point, yaw, pitch, ready)
  }

  /** 砲塔が追いつけるよう、狙いのずれは少なくとも照準中の短い間は固定する。 */
  fun fired() = rollAim()

  private fun rollAim() {
    aimTicks = 0
    yawError = (random.nextDouble() * 2 - 1) * skill.errorDegrees
    pitchError = (random.nextDouble() * 2 - 1) * skill.errorDegrees
    seekWeakSpot = random.nextDouble() < skill.weakSpotChance
  }

  private fun center(target: BotVehicle) =
      target.position.copy(y = target.position.y + target.deck * 0.55)

  private fun acquire(
      self: BotVehicle,
      gunRoot: BotPoint,
      enemies: List<BotVehicle>,
      clear: (BotPoint, BotPoint) -> Boolean,
  ): BotVehicle? {
    fun distance(enemy: BotVehicle) = self.position.distance(enemy.position)
    val current = enemies.firstOrNull {
      it.id == tracked && distance(it) <= SIGHT && clear(gunRoot, center(it))
    }
    if (current != null && distance(current) <= RANGE) return current

    // 射程外の車両を追っている間も、射程内に見える敵を優先。遮蔽物の裏に何両いても探索を分割する。
    val limit = if (current == null) SIGHT else RANGE
    val candidates =
        enemies
            .filter { it.id != tracked && it.id != self.id && distance(it) <= limit }
            .sortedBy(::distance)
    repeat(minOf(SEARCH_PER_TICK, candidates.size)) {
      val enemy = candidates[searchIndex % candidates.size]
      searchIndex = (searchIndex + 1) % candidates.size
      if (clear(gunRoot, center(enemy))) {
        searchIndex = 0
        return enemy
      }
    }
    return current
  }

  /** こちらを向いた面だけを候補にする。履帯の前面も TankRules.hitBoxes では側面厚。 */
  private fun weakPoint(target: BotVehicle, from: BotPoint): BotPoint? {
    val dx = from.x - target.position.x
    val dz = from.z - target.position.z
    val fx = TankRules.forwardX(target.yaw)
    val fz = TankRules.forwardZ(target.yaw)
    val side = dx * fz - dz * fx
    val along = dx * fx + dz * fz
    val spec = target.spec
    val armor = spec.armor
    val endArmor = if (along > 0) armor.front else armor.rear
    val sideVisible = abs(side) > maxOf(spec.width / 2, abs(along) * TankRules.RICOCHET_COS)
    val endVisible = abs(along) > maxOf(spec.length / 2, abs(side) * TankRules.RICOCHET_COS)

    fun point(x: Double, y: Double, z: Double) =
        BotPoint(
            target.position.x + x * fz + z * fx,
            target.position.y + y * target.deck,
            target.position.z - x * fx + z * fz,
        )

    return when {
      sideVisible && (!endVisible || armor.side <= endArmor) ->
          point(sign(side) * spec.width / 2, 0.35, 0.0)
      endVisible && armor.side < endArmor ->
          point(
              (if (side < 0) -1 else 1) * (spec.width - spec.trackWidth) / 2,
              0.35,
              sign(along) * spec.length / 2,
          )
      endVisible && along < 0 -> point(0.0, 0.55, -spec.length / 2)
      else -> null
    }
  }

  /** 砲口からの飛行時間を直線距離で近似。stepShell は移動の後に重力を加えるので初速の 1 tick は落ちない。 */
  private fun shellDrop(spec: TankSpec, distance: Double): Double {
    val ticks = (distance - spec.gunLength).coerceAtLeast(0.0) / (spec.muzzleVelocity / 20.0)
    val whole = ticks.toInt()
    return TankRules.GRAVITY * whole * ((whole - 1) / 2.0 + (ticks - whole))
  }
}

/** 移動・旋回後の発射判定。砲口だけが壁を抜けている場合や、ずれた射線に味方がいる場合も撃たない。 */
internal fun canFireAt(
    aim: BotAim,
    self: BotVehicle,
    root: BotPoint,
    muzzle: BotPoint,
    yaw: Double,
    pitch: Double,
    clear: (BotPoint, BotPoint) -> Boolean,
): Boolean {
  if (
      !aim.ready ||
          self.position.distance(aim.target.position) > TankGunner.RANGE ||
          abs(TankRules.wrapYaw(yaw - aim.yaw)) > 0.1 ||
          abs(pitch - aim.pitch) > 0.1
  )
      return false
  val center = self.position.copy(y = root.y)
  if (!clear(center, root) || !clear(root, aim.point) || !clear(root, muzzle)) return false
  // 目標の手前まで、実際の砲身方向と stepShell の tick ごとの重力を使う。
  var from = muzzle
  var remaining = root.distance(aim.point) - root.distance(muzzle)
  if (remaining <= 0.0) return false
  val speed = self.spec.muzzleVelocity / 20
  val horizontal = speed * kotlin.math.cos(Math.toRadians(pitch))
  val vx = horizontal * TankRules.forwardX(yaw)
  val vz = horizontal * TankRules.forwardZ(yaw)
  var vy = -speed * kotlin.math.sin(Math.toRadians(pitch))
  while (remaining > 0) {
    val length = hypot(horizontal, vy)
    val step = minOf(remaining / length, 1.0)
    val to = BotPoint(from.x + vx * step, from.y + vy * step, from.z + vz * step)
    if (!clear(from, to)) return false
    remaining -= length
    vy -= TankRules.GRAVITY
    from = to
  }
  return true
}
