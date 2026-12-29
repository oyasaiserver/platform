package icu.oyasai.games.tank

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

internal fun BotPoint.cell() = RouteCell(floor(x).toInt(), y.roundToInt(), floor(z).toInt())

/** 経路上の直線ごとに加速・制動し、曲がり角に着いてから旋回する。 */
internal class TankNavigator {
  private var destination: RouteCell? = null
  private var search: TankRoute? = null
  private val corners = ArrayDeque<RouteCell>()
  private var retry = 0
  private var reversing = 0
  private var reverseStop: BotPoint? = null
  private var previous: BotVehicle? = null
  private var stalled = 0

  fun backUp(ticks: Int, stop: BotPoint? = null) {
    reverseStop = stop
    reset()
    reversing = ticks
  }

  private fun reset() {
    corners.clear()
    search = null
    retry = 0
    stalled = 0
    previous = null
  }

  fun drive(
      self: BotVehicle,
      speed: Double,
      goal: BotPoint,
      allies: List<BotVehicle>,
      terrain: TankTerrain,
  ): TankControls {
    val at = self.position
    val accel = TankRules.accel(self.spec)
    val braking = speed * speed / (6 * accel)
    fun input(throttle: Int = 0, turn: Int = 0) =
        TankControls(throttle > 0, throttle < 0, turn < 0, turn > 0, self.yaw, 0.0)
    fun brake() = input(-speed.compareTo(0.0))

    if (reversing > 0) {
      if (speed > 0) return brake()
      reversing--
      val stop = reverseStop
      if (stop != null && hypot(stop.x - at.x, stop.z - at.z) <= braking + 0.35) {
        reversing = 0
        return brake()
      }
      if (!roomAhead(self, allies, -1, braking) || !supportedBehind(self, terrain, braking)) {
        reversing = 0
        return brake()
      }
      return input(-1)
    }

    // 移動中の目標が少し動くたびに探索を破棄しない。旧経路の終点では最新の位置へ更新する。
    val requested = goal.cell()
    val end =
        destination?.takeIf {
          (search != null || corners.isNotEmpty()) &&
              abs(it.x - requested.x) + abs(it.z - requested.z) <= 8 &&
              abs(it.y - requested.y) <= 1
        } ?: requested
    if (destination != end) {
      reset()
      destination = end
    }
    if (at.cell() == end && corners.isEmpty()) return brake()
    if (retry > 0) {
      retry--
      return brake()
    }

    if (corners.isEmpty()) {
      // 先に止めて探索中に出発地点を通り過ぎないようにする。
      if (speed != 0.0) return brake()
      val route =
          search
              ?: TankRoute(self.spec, at.cell(), self.yaw, end, avoid(terrain, allies)).also {
                search = it
              }
      val cells = route.advance(4) ?: return brake()
      search = null
      if (cells.isEmpty()) {
        retry = 40
        return brake()
      }
      for (i in 1 until cells.lastIndex) {
        val a = cells[i - 1]
        val b = cells[i + 1]
        if (abs(a.x - b.x) != 2 && abs(a.z - b.z) != 2) corners.addLast(cells[i])
      }
      corners.addLast(cells.last())
    }

    val corner = corners.first()
    val dx = corner.x + 0.5 - at.x
    val dz = corner.z + 0.5 - at.z
    val distance = hypot(dx, dz)
    if (distance < 0.16) {
      if (speed == 0.0) corners.removeFirst()
      previous = null
      stalled = 0
      return brake()
    }
    val last = previous
    previous = self
    val stuck = last != null && last.position.distance(at) < 0.001 && last.yaw == self.yaw
    stalled = if (stuck) stalled + 1 else 0
    if (stalled >= 24) {
      backUp(32)
      return brake()
    }

    val error = TankRules.wrapYaw(Math.toDegrees(atan2(-dx, dz)) - self.yaw)
    val turn = if (abs(error) <= self.spec.hullTurnDegPerSec / 40.0) 0 else error.compareTo(0.0)
    if (abs(error) > 6) return if (speed != 0.0) brake() else input(turn = turn)
    if (!roomAhead(self, allies, 1, braking)) {
      // 味方が予定経路へ入った。制動して、最新の位置を織り込んで探し直す。
      reset()
      retry = 10
      return brake()
    }
    val throttle =
        when {
          speed > 0 && distance <= braking + speed -> -1
          speed < 0.35 -> 1
          else -> 0
        }
    return input(throttle, turn)
  }

  private fun radius(v: BotVehicle) = hypot(v.spec.length, v.spec.width) / 2

  /** 旋回しても触れない外接円の間に、自車と対向車の制動分を残す。 */
  private fun roomAhead(
      self: BotVehicle,
      allies: List<BotVehicle>,
      direction: Int,
      braking: Double,
  ): Boolean = allies.none { friend ->
    val dx = friend.position.x - self.position.x
    val dz = friend.position.z - self.position.z
    val along = dx * TankRules.forwardX(self.yaw) + dz * TankRules.forwardZ(self.yaw)
    val across = dx * TankRules.forwardZ(self.yaw) - dz * TankRules.forwardX(self.yaw)
    val gap = radius(self) + radius(friend)
    along * direction > 0 && abs(across) < gap && hypot(dx, dz) < gap + 2 * braking + 1.0
  }

  private fun supportedBehind(self: BotVehicle, terrain: TankTerrain, braking: Double): Boolean {
    val d = self.spec.length / 2 + braking + 0.5
    val x = floor(self.position.x - TankRules.forwardX(self.yaw) * d).toInt()
    val z = floor(self.position.z - TankRules.forwardZ(self.yaw) * d).toInt()
    val y = self.position.y.roundToInt()
    return !terrain.solid(x, y + 1, z) && (terrain.solid(x, y - 1, z) || terrain.solid(x, y, z))
  }

  private fun avoid(terrain: TankTerrain, allies: List<BotVehicle>): TankTerrain {
    if (allies.isEmpty()) return terrain
    return TankTerrain { x, y, z ->
      allies.any { friend ->
        val dx = x + 0.5 - friend.position.x
        val dz = z + 0.5 - friend.position.z
        val r = radius(friend) + 0.5
        dx * dx + dz * dz < r * r
      } || terrain.solid(x, y, z)
    }
  }
}
