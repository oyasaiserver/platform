package icu.oyasai.games.tank

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

internal fun BotPoint.cell() = RouteCell(floor(x).toInt(), y.roundToInt(), floor(z).toInt())

/** 経路上の直線ごとに加速・制動し、曲がり角に着いてから旋回する。 */
internal class TankNavigator {
  // 味方が先着しているときはこの範囲で空きを待ち、後退で隊列を押し戻さない。
  private companion object {
    const val WAIT_DISTANCE = 32.0
    const val START_SEARCH_TICKS = 56
    const val NORMAL_SEARCH_TICKS = 104
  }

  private var destination: RouteCell? = null
  private var search: TankRoute? = null
  private val corners = ArrayDeque<RouteCell>()
  private var retry = 0
  private var searchTicks = 0
  private var firstSearch = true
  private var blockedByAlly = false
  private var waiting = 0
  private var reversing = 0
  private var reverseStop: BotPoint? = null
  private var previous: BotVehicle? = null
  private var stalled = 0
  private var lastStall: BotPoint? = null
  private var extraReverse = 0

  fun backUp(ticks: Int, stop: BotPoint? = null) {
    reverseStop = stop
    reset()
    reversing = ticks
  }

  /** 同じ段差や袋小路に戻ったら、車体全体が離れるように長めに下がる。 */
  private fun recover(self: BotVehicle) {
    val repeated = lastStall?.let { it.distance(self.position) < self.spec.length } == true
    extraReverse = if (repeated) minOf(60, extraReverse + 20) else 0
    lastStall = self.position
    backUp(36 + extraReverse)
  }

  private fun reset() {
    corners.clear()
    search = null
    searchTicks = 0
    retry = 0
    stalled = 0
    previous = null
    waiting = 0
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
      if (blocker(self, allies, -1, braking) != null || !supportedBehind(self, terrain, braking)) {
        reversing = 0
        return brake()
      }
      val correction = TankRules.wrapYaw((self.yaw / 90.0).roundToInt() * 90.0 - self.yaw)
      val steer =
          if (abs(correction) <= self.spec.hullTurnDegPerSec / 40.0 || abs(correction) > 10) 0
          else correction.compareTo(0.0)
      return input(-1, steer)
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
      blockedByAlly = false
      lastStall = null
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
              ?: TankRoute(
                      self.spec,
                      at.cell(),
                      self.yaw,
                      end,
                      if (blockedByAlly) avoid(terrain, allies) else terrain,
                  )
                  .also { search = it }
      // 出撃時だけ 1 tick の探索量を増やす。時間内に見つからなくても、途中までの安全な経路を使う。
      val found = route.advance(if (firstSearch) 16 else 10)
      searchTicks++
      if (
          found == null &&
              searchTicks < (if (firstSearch) START_SEARCH_TICKS else NORMAL_SEARCH_TICKS)
      )
          return brake()
      val cells = if (found.isNullOrEmpty()) route.approach() else found
      search = null
      searchTicks = 0
      firstSearch = false
      if (cells.size < 2) {
        // 袋小路は後退して出直す。目的地の近くや味方の直後なら、停止してから再探索する。
        if (at.distance(goal) > WAIT_DISTANCE && blocker(self, allies, 1, 0.0) == null)
            recover(self)
        else retry = 40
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
      recover(self)
      return brake()
    }

    val error = TankRules.wrapYaw(Math.toDegrees(atan2(-dx, dz)) - self.yaw)
    val turn = if (abs(error) <= self.spec.hullTurnDegPerSec / 40.0) 0 else error.compareTo(0.0)
    val turning = abs(error) > 2
    if (turning && speed != 0.0) return brake()
    val friend = if (turning) blocker(self, allies, 0, 0.0) else blocker(self, allies, 1, braking)
    if (friend != null) {
      stalled = 0
      // 向かい合うと双方が同時に後退して戻るため、片方が先に道を譲る。
      val wait =
          if (self.id < friend.id && abs(TankRules.wrapYaw(friend.yaw - self.yaw)) > 135) 120
          else 20
      if (speed != 0.0) {
        retry = 1
        return brake()
      }
      if (++waiting < wait) return brake()
      // 目的地付近では後退を繰り返さず、道が空くまで待つ。
      if (at.distance(goal) > WAIT_DISTANCE) backUp(42) else reset()
      blockedByAlly = true
      retry = 5 + self.id.mod(9)
      return brake()
    }
    waiting = 0
    if (turning) return input(turn = turn)
    val throttle =
        when {
          speed > 0 && distance <= braking + speed -> -1
          speed < 0.35 -> 1
          else -> 0
        }
    return input(throttle, turn)
  }

  /** 味方の車体を進行方向とその垂直方向に投影し、両車の制動分を残す。 */
  private fun blocker(
      self: BotVehicle,
      allies: List<BotVehicle>,
      direction: Int,
      braking: Double,
  ): BotVehicle? = allies.firstOrNull { friend ->
    val dx = friend.position.x - self.position.x
    val dz = friend.position.z - self.position.z
    if (direction == 0) {
      // 旋回中は車体の四隅が描く円を空ける。
      val x = abs(dx * TankRules.forwardZ(friend.yaw) - dz * TankRules.forwardX(friend.yaw))
      val z = abs(dx * TankRules.forwardX(friend.yaw) + dz * TankRules.forwardZ(friend.yaw))
      return@firstOrNull hypot(
          maxOf(0.0, x - friend.spec.width / 2),
          maxOf(0.0, z - friend.spec.length / 2),
      ) < hypot(self.spec.width, self.spec.length) / 2 + 0.25
    }
    val along = dx * TankRules.forwardX(self.yaw) + dz * TankRules.forwardZ(self.yaw)
    val across = dx * TankRules.forwardZ(self.yaw) - dz * TankRules.forwardX(self.yaw)
    val angle = Math.toRadians(friend.yaw - self.yaw)
    val c = abs(kotlin.math.cos(angle))
    val s = abs(kotlin.math.sin(angle))
    val width = (self.spec.width + friend.spec.width * c + friend.spec.length * s) / 2
    val length = (self.spec.length + friend.spec.width * s + friend.spec.length * c) / 2
    // 交差する車両には横方向にも制動分を取る。
    along * direction > 0 &&
        abs(across) < width + 0.4 + s * (braking + 1.8) &&
        abs(along) < length + 2 * braking + 1.8
  }

  private fun supportedBehind(self: BotVehicle, terrain: TankTerrain, braking: Double): Boolean {
    val d = self.spec.length / 2 + braking + 0.5
    val x = floor(self.position.x - TankRules.forwardX(self.yaw) * d).toInt()
    val z = floor(self.position.z - TankRules.forwardZ(self.yaw) * d).toInt()
    val y = self.position.y.roundToInt()
    return !terrain.solid(x, y + 1, z) &&
        (terrain.solid(x, y - 1, z) || terrain.solid(x, y, z) || terrain.solid(x, y - 2, z))
  }

  private fun avoid(terrain: TankTerrain, allies: List<BotVehicle>): TankTerrain {
    if (allies.isEmpty()) return terrain
    // 探索中は味方の観測位置が変わらない。列ごとの三角関数の再計算を避ける。
    val fx = DoubleArray(allies.size) { TankRules.forwardX(allies[it].yaw) }
    val fz = DoubleArray(allies.size) { TankRules.forwardZ(allies[it].yaw) }
    return TankTerrain { x, y, z ->
      allies.indices.any { i ->
        val friend = allies[i]
        val dx = x + 0.5 - friend.position.x
        val dz = z + 0.5 - friend.position.z
        val along = dx * fx[i] + dz * fz[i]
        val across = dx * fz[i] - dz * fx[i]
        abs(along) < friend.spec.length / 2 + 1.8 && abs(across) < friend.spec.width / 2 + 0.35
      } || terrain.solid(x, y, z)
    }
  }
}
