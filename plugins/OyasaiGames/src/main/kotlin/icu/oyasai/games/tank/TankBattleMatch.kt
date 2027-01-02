package icu.oyasai.games.tank

import java.util.UUID
import kotlin.random.Random

internal data class BattlePlace(val team: BattleTeam, val home: Int, val replaces: UUID? = null)

/** 人と自動操縦車の交代を同じ参加枠と時計で管理する。車両の生成・消去は試合側で行う。 */
internal class TankBattleMatch(
    private val config: TankBattleConfig,
    random: Random = Random.Default,
) {
  // 同じ試合の再出撃・途中交代でも見張りの側をそろえる。
  val guardNorth = random.nextBoolean()

  // 自動補充の順がそのまま初回の出撃・更新順になる。毎試合、先に動く側も抽選する。
  val fillOrder = if (random.nextBoolean()) BattleTeam.entries else BattleTeam.entries.reversed()

  val rules =
      TankBattleRules(config.scoring, config.heavyLimits, config.minTeamSize, config.maxTeamSize)
  val stats = TankBattleStats()
  private val homes = linkedMapOf<UUID, Int>()
  private val requested = mutableMapOf<UUID, Int>()
  private val yieldHeavy = mutableSetOf<UUID>()
  private val styles = mutableMapOf<UUID, BotStyle>()
  val bots: Set<UUID>
    get() = styles.keys

  private var countdownTicks = 0
  val countdownSeconds: Int
    get() = (countdownTicks + 19) / 20

  fun requestStart(id: UUID?, admin: Boolean): Boolean {
    if (rules.running || rules.finished || homes.isEmpty() || countdownTicks > 0) return false
    if (!admin && (id !in homes || id in bots)) return false
    countdownTicks = 15 * 20
    return true
  }

  /** 予告中は待機状態のまま。出撃の可否は最後の tick に最新の編成で判定する。 */
  fun countdown(): Boolean = countdownTicks > 0 && --countdownTicks == 0

  fun home(id: UUID) = homes.getValue(id)

  fun point(id: UUID): Int? = requested[id]

  fun heavyCount(team: BattleTeam, except: UUID? = null) =
      rules.members.count { (id, m) ->
        id != except && !m.bot && m.team == team && m.vehicle.heavy && (!rules.running || m.alive)
      }

  fun canReserve(id: UUID, vehicle: BattleVehicle): Boolean {
    val member = rules.members[id] ?: return false
    return !member.alive &&
        !rules.finished &&
        (!vehicle.heavy || heavyCount(member.team, id) < config.heavyLimits[rules.teamSize - 1])
  }

  /** 地点は1始まり。開始前は空き地点に移り、再出撃時は希望が埋まっていれば別の空きを使う。 */
  fun reserve(id: UUID, vehicle: BattleVehicle, point: Int?): Boolean {
    val member = rules.members[id] ?: return false
    if (!canReserve(id, vehicle)) return false
    if (point != null) {
      if (point !in 1..config.spawnPoints.getValue(member.team).size) return false
      if (!rules.running && teamIds(member.team).any { it != id && home(it) == point - 1 })
          return false
    }
    if (!rules.select(id, vehicle)) return false
    if (point == null) requested.remove(id) else requested[id] = point
    if (!rules.running && point != null) homes[id] = point - 1
    if (
        vehicle.heavy && heavyCount(member.team, id) + 1 >= config.heavyLimits[rules.teamSize - 1]
    ) {
      yieldHeavy += bots.filter {
        rules.members.getValue(it).let { m -> m.team == member.team && m.vehicle.heavy }
      }
      switchWaitingBots()
    }
    return true
  }

  fun deployed(id: UUID) {
    requested.remove(id)
  }

  private fun substitute() =
      config.vehicles["sherman"]?.takeUnless { it.heavy }
          ?: config.vehicles.values.firstOrNull { !it.heavy }

  private fun switchWaitingBots() {
    val vehicle = substitute() ?: return
    yieldHeavy.removeIf { id -> id !in bots || rules.select(id, vehicle) }
  }

  fun style(id: UUID) = styles.getValue(id)

  private fun teamIds(team: BattleTeam) = rules.members.filterValues { it.team == team }.keys

  /** チームを省略した人は人の少ない側を優先する。重戦車を希望した場合は同じ枠を先に譲る。 */
  fun place(team: BattleTeam?, vehicle: BattleVehicle): BattlePlace? {
    if (rules.finished) return null
    val teams =
        if (team != null) listOf(team)
        else BattleTeam.entries.sortedBy { side -> teamIds(side).count { it !in bots } }
    for (side in teams) {
      val ids = teamIds(side)
      if (!rules.running) {
        val index = (0 until config.maxTeamSize).firstOrNull { it !in ids.map(::home) } ?: continue
        return BattlePlace(side, index)
      }
      val replacement =
          ids.filter { it in bots }
              .sortedBy { rules.members.getValue(it).vehicle.heavy != vehicle.heavy }
              .firstOrNull { rules.canReplace(it, vehicle) } ?: continue
      return BattlePlace(side, home(replacement), replacement)
    }
    return null
  }

  fun join(
      id: UUID,
      place: BattlePlace,
      vehicle: BattleVehicle,
      name: String = "参加者",
  ): Boolean {
    if (place != place(place.team, vehicle)) return false
    val old = place.replaces
    if (old == null) {
      if (!rules.join(id, place.team, vehicle)) return false
    } else {
      if (!rules.replace(old, id, vehicle, false)) return false
      homes.remove(old)
      yieldHeavy.remove(old)
      styles.remove(old)
      stats.leave(old)
    }
    stats.register(id, place.team, name)
    homes[id] = place.home
    return true
  }

  /** 出撃可否・参加枠・乱数には触れず、予告中の最新の希望と補充車種を求める。 */
  fun preview(): Map<BattleSpawn, TankSpec> = buildMap {
    for (side in fillOrder) {
      val points = config.spawnPoints.getValue(side)
      val vehicles =
          teamIds(side).associate { home(it) to rules.members.getValue(it).vehicle }.toMutableMap()
      var hasHeavyBot = false
      if (config.fillBots) {
        for (index in 0 until rules.teamSize) {
          if (vehicles.size == rules.teamSize) break
          if (index in vehicles) continue
          val vehicle = botVehicle(vehicles.values, hasHeavyBot) ?: break
          vehicles[index] = vehicle
          if (vehicle.heavy) hasHeavyBot = true
        }
      }
      for ((index, vehicle) in vehicles) put(points[index], vehicle.spec)
    }
  }

  private fun botVehicle(others: Collection<BattleVehicle>, hasHeavyBot: Boolean): BattleVehicle? {
    val ordinary = config.vehicles.values.filterNot { it.heavy }
    val heavy = config.vehicles.values.firstOrNull { it.heavy }
    val allowHeavy = others.count { it.heavy } < config.heavyLimits[rules.teamSize - 1]
    return if (heavy != null && allowHeavy && !hasHeavyBot) heavy
    else ordinary.minByOrNull { v -> others.count { it.spec.key == v.spec.key } }
  }

  private fun addBot(team: BattleTeam, home: Int, old: UUID? = null): Boolean {
    val ids = teamIds(team).filter { it != old }
    val others = ids.map { rules.members.getValue(it).vehicle }
    val vehicle =
        botVehicle(others, ids.any { it in bots && rules.members.getValue(it).vehicle.heavy })
            ?: return false
    val id = UUID.randomUUID()
    if (old == null) {
      if (!rules.join(id, team, vehicle, bot = true)) return false
    } else {
      if (!rules.replace(old, id, vehicle, true, bot = true)) return false
      homes.remove(old)
    }
    stats.register(id, team, null)
    homes[id] = home
    styles[id] = BotStyle.entries.minBy { style -> ids.count { styles[it] == style } }
    return true
  }

  /** 自動補充できない設定や人の重戦車超過で開始できない場合、待機中の人だけに戻す。 */
  fun start(): Boolean {
    if (rules.running || rules.finished || homes.isEmpty()) return false
    if (config.fillBots) {
      for (team in fillOrder) {
        val used = teamIds(team).map(::home)
        for (index in 0 until rules.teamSize) {
          if (rules.missing(team) == 0) break
          if (index !in used) addBot(team, index)
        }
      }
    }
    if (rules.start()) return true
    for (id in bots) {
      rules.leave(id)
      homes.remove(id)
    }
    styles.clear()
    return false
  }

  fun leave(id: UUID) {
    val member = rules.members[id] ?: return
    requested.remove(id)
    yieldHeavy.remove(id)
    stats.leave(id)
    if (
        rules.running &&
            config.fillBots &&
            id !in bots &&
            homes.size - bots.size > 1 &&
            addBot(member.team, home(id), id)
    )
        return
    homes.remove(id)
    styles.remove(id)
    rules.leave(id)
    if (homes.isEmpty()) countdownTicks = 0
  }

  fun difficulty(team: BattleTeam): BotDifficulty {
    val people = rules.members.values.filterNot { it.bot }
    val gap = people.count { it.team == team } * 2 - people.size
    return when {
      gap < 0 -> BotDifficulty.HARD
      gap > 0 -> BotDifficulty.EASY
      else -> config.difficulty
    }
  }

  fun destination(id: UUID, spawn: BattleSpawn): BattleDestination {
    val side = rules.members.getValue(id).team
    val vehicles = teamIds(side).filter { it in bots }.sortedBy(::home)
    val plan =
        battleDestination(config, side, vehicles.indexOf(id), vehicles.size, spawn, guardNorth)
    return if (rules.rushing == side) plan.rush() else plan
  }

  /** 人に重戦車の空きを譲った車両は、出撃できる軽・中戦車に切り替える。 */
  fun dispatchBots(
      openPoint: (UUID) -> Int?,
      spawn: (UUID, Int) -> Unit,
  ) {
    if (!rules.running) return
    for (id in bots.toList()) {
      val member = rules.members[id] ?: continue
      if (member.alive || member.waitTicks > 0) continue
      val index = openPoint(id) ?: continue
      if (!rules.deploy(id)) {
        val fallback = substitute() ?: continue
        if (!rules.select(id, fallback) || !rules.deploy(id)) continue
      }
      spawn(id, index)
    }
  }

  fun tick(position: (UUID) -> BotPoint?) {
    val inside =
        rules.members.keys.filterTo(mutableSetOf()) { id ->
          position(id)?.let { config.inBase(it.x, it.z) } == true
        }
    if (!rules.running) return
    switchWaitingBots()
    rules.tick(inside)
    stats.advance(rules.gauge.scoringSide, inside, rules.members)
  }
}
