package icu.oyasai.games.tank

import java.util.PriorityQueue
import java.util.UUID

enum class BattleTeam {
  RED,
  BLUE,
}

enum class CaptureState(val owner: BattleTeam? = null) {
  EMPTY,
  CONTESTED,
  RED(BattleTeam.RED),
  BLUE(BattleTeam.BLUE),
}

internal enum class CaptureMode {
  A,
  B,
}

/** 1目盛りを5分割。単独で100 tick、複数なら72 tick で中立から完全制圧。 */
internal class CaptureGauge(private val mode: CaptureMode) {
  private var units = 0
  val percent
    get() = units / 5

  val held
    get() =
        when (units) {
          500 -> BattleTeam.RED
          -500 -> BattleTeam.BLUE
          else -> null
        }

  var scoringSide: BattleTeam? = null
    private set

  fun advance(red: Int, blue: Int) {
    val contested = red > 0 && blue > 0
    if (!contested && red + blue > 0) {
      val step = if (red + blue > 1) 7 else 5
      units = (units + if (red > 0) step else -step).coerceIn(-500, 500)
    }
    scoringSide = if (contested || (mode == CaptureMode.B && red + blue == 0)) null else held
  }
}

internal data class BattleScoring(
    val seconds: Int = 480,
    val target: Int = 500,
    val capture: Int = 2,
    val kill: Int = 0,
    val loss: Int = 0,
    val mode: CaptureMode = CaptureMode.B,
)

private const val TICKS_PER_SECOND = 20

private fun secondsLeft(ticks: Int) = ((ticks + (TICKS_PER_SECOND - 1L)) / TICKS_PER_SECOND).toInt()

internal data class BattleMember(
    val team: BattleTeam,
    val vehicle: BattleVehicle,
    val alive: Boolean = false,
    val waitTicks: Int = 0,
    val bot: Boolean = false,
    val normalWaitTicks: Int = waitTicks,
) {
  val waitSeconds: Int
    get() = secondsLeft(waitTicks)
}

/** 1 試合の参加枠・出撃・得点。操縦者の種類やワールドとの対応は呼び出し側が持つ。 */
internal class TankBattleRules(
    private val scoring: BattleScoring,
    private val heavyLimits: List<Int>,
    private val minTeamSize: Int = 3,
    private val maxTeamSize: Int = 5,
) {
  init {
    require(minTeamSize in 1..maxTeamSize && maxTeamSize <= 5)
  }

  val gauge = CaptureGauge(scoring.mode)
  var rushing: BattleTeam? = null
    private set

  val finale
    get() = remainingSeconds <= 60 || scores.values.any { it >= 160 }

  private fun updateLead() {
    val difference = score(BattleTeam.RED).toLong() - score(BattleTeam.BLUE)
    rushing =
        when {
          difference >= 50 -> BattleTeam.BLUE
          difference <= -50 -> BattleTeam.RED
          difference > 20 && rushing == BattleTeam.BLUE -> rushing
          difference < -20 && rushing == BattleTeam.RED -> rushing
          else -> null
        }
  }

  private val roster = linkedMapOf<UUID, BattleMember>()
  val members: Map<UUID, BattleMember>
    get() = roster

  private val scores = BattleTeam.entries.associateWith { 0 }.toMutableMap()
  private var remainingTicks = scoring.seconds * TICKS_PER_SECOND
  val remainingSeconds: Int
    get() = secondsLeft(remainingTicks)

  // 途中退出で出撃済みの重戦車が上限を超えないよう、開始時の人数で固定する。
  private var initialTeamSize = 0

  private fun size(team: BattleTeam) = roster.values.count { it.team == team }

  val teamSize: Int
    get() =
        if (initialTeamSize > 0) initialTeamSize
        else maxOf(minTeamSize, size(BattleTeam.RED), size(BattleTeam.BLUE))

  fun missing(team: BattleTeam): Int = if (finished) 0 else teamSize - size(team)

  // 退出した枠は補充前にも待ち時間が進む。複数なら出撃可能になるのが早い枠から使う。
  private val vacantReadyAt = BattleTeam.entries.associateWith { PriorityQueue<Long>() }
  private val elapsedTicks: Long
    get() = scoring.seconds.toLong() * TICKS_PER_SECOND - remainingTicks

  val running: Boolean
    get() = initialTeamSize > 0 && !finished

  var capture = CaptureState.EMPTY
    private set

  var contestedTicks = 0
    private set

  var emptyTicks = 0
    private set

  var finished = false
    private set

  /** finished かつ winner が null なら引き分け。 */
  var winner: BattleTeam? = null
    private set

  fun score(team: BattleTeam): Int = scores.getValue(team)

  fun join(id: UUID, team: BattleTeam, vehicle: BattleVehicle, bot: Boolean = false): Boolean {
    if (finished || id in roster || size(team) >= maxTeamSize) return false
    val wait =
        if (running) {
          val readyAt = vacantReadyAt.getValue(team).poll() ?: return false
          (readyAt - elapsedTicks).coerceAtLeast(0).toInt()
        } else 0
    roster[id] = BattleMember(team, vehicle, waitTicks = wait, bot = bot)
    return true
  }

  fun canReplace(old: UUID, vehicle: BattleVehicle, bot: Boolean = false): Boolean {
    val member = roster[old] ?: return false
    if (!running) return false
    return !vehicle.heavy ||
        roster.count { (id, other) ->
          id != old &&
              (bot || !other.bot) &&
              other.team == member.team &&
              other.alive &&
              other.vehicle.heavy
        } < heavyLimits[initialTeamSize - 1]
  }

  /** 交代で一時的に空のチームを作らず、撃破済みなら元の車両の残り時間をそのまま引き継ぐ。 */
  fun replace(
      old: UUID,
      id: UUID,
      vehicle: BattleVehicle,
      waitForRespawn: Boolean,
      bot: Boolean = false,
  ): Boolean {
    if (id in roster || !canReplace(old, vehicle, bot)) return false
    val member = roster.remove(old) ?: return false
    val wait =
        if (member.alive && waitForRespawn) member.vehicle.respawnSeconds * TICKS_PER_SECOND
        else member.normalWaitTicks
    roster[id] = BattleMember(member.team, vehicle, waitTicks = wait, bot = bot)
    return true
  }

  fun leave(id: UUID) {
    val member = roster.remove(id) ?: return
    if (!running) return
    if (size(member.team) == 0) {
      finish(roster.values.first().team)
      return
    }
    val wait =
        if (member.alive) member.vehicle.respawnSeconds * TICKS_PER_SECOND else member.waitTicks
    vacantReadyAt.getValue(member.team).add(elapsedTicks + wait)
  }

  fun start(): Boolean {
    if (running || finished) return false
    val size = teamSize
    if (roster.size != 2 * size) return false
    if (
        BattleTeam.entries.any { team ->
          roster.values.count { it.team == team && it.vehicle.heavy } > heavyLimits[size - 1]
        }
    )
        return false
    initialTeamSize = size
    return true
  }

  // 出直しの待機中は枠を予約しない。出撃時にもう一度、現在の台数と照合する。
  private fun available(member: BattleMember, vehicle: BattleVehicle): Boolean =
      !running ||
          !vehicle.heavy ||
          roster.values.count {
            it.team == member.team && it.alive && it.vehicle.heavy && (member.bot || !it.bot)
          } < heavyLimits[initialTeamSize - 1]

  fun select(id: UUID, vehicle: BattleVehicle): Boolean {
    val member = roster[id] ?: return false
    if (finished || member.alive || !available(member, vehicle)) return false
    roster[id] = member.copy(vehicle = vehicle)
    return true
  }

  fun deploy(id: UUID): Boolean {
    val member = roster[id] ?: return false
    if (!running || member.alive || member.waitTicks > 0 || !available(member, member.vehicle))
        return false
    roster[id] = member.copy(alive = true, normalWaitTicks = 0)
    return true
  }

  fun destroy(id: UUID, killer: UUID?) {
    val victim = roster[id] ?: return
    if (!running || !victim.alive) return
    val normal = victim.vehicle.respawnSeconds * TICKS_PER_SECOND
    val wait = if (victim.bot && rushing == victim.team) (normal * 7L / 10).toInt() else normal
    roster[id] = victim.copy(alive = false, waitTicks = wait, normalWaitTicks = normal)
    val attacker = roster[killer]
    if (attacker != null && attacker.team != victim.team) add(attacker.team, scoring.kill)
    add(victim.team, scoring.loss)
    checkResult()
  }

  /** 毎 tick、拠点内の参加枠を渡す。入場状態と得点する側を分け、得点は試合開始から 1 秒ごとに判定。 */
  fun tick(inside: Set<UUID>) {
    if (!running) return
    for (entry in roster.entries) {
      val member = entry.value
      if (member.normalWaitTicks > 0)
          entry.setValue(
              member.copy(
                  waitTicks = (member.waitTicks - 1).coerceAtLeast(0),
                  normalWaitTicks = member.normalWaitTicks - 1,
              )
          )
    }

    fun present(team: BattleTeam) = roster.count { (id, member) ->
      member.alive && member.team == team && id in inside
    }
    val reds = present(BattleTeam.RED)
    val blues = present(BattleTeam.BLUE)
    val red = reds > 0
    val blue = blues > 0
    gauge.advance(reds, blues)
    capture =
        when {
          red && blue -> CaptureState.CONTESTED
          red -> CaptureState.RED
          blue -> CaptureState.BLUE
          else -> CaptureState.EMPTY
        }

    if (capture == CaptureState.CONTESTED) contestedTicks++
    if (capture == CaptureState.EMPTY) emptyTicks++
    remainingTicks--
    if (remainingTicks % TICKS_PER_SECOND == 0) {
      gauge.scoringSide?.let { add(it, scoring.capture) }
      checkResult()
    }
  }

  private fun add(team: BattleTeam, delta: Int) {
    scores[team] =
        (score(team).toLong() + delta)
            .coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
            .toInt()
  }

  private fun checkResult() {
    updateLead()
    val red = score(BattleTeam.RED)
    val blue = score(BattleTeam.BLUE)
    if (remainingTicks == 0 || maxOf(red, blue) >= scoring.target) {
      finish(
          when {
            red > blue -> BattleTeam.RED
            blue > red -> BattleTeam.BLUE
            else -> null
          }
      )
    }
  }

  private fun finish(team: BattleTeam?) {
    winner = team
    finished = true
  }
}
