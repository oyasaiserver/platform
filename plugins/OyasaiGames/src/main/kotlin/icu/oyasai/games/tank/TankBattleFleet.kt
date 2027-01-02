package icu.oyasai.games.tank

import java.util.UUID
import org.bukkit.World
import org.bukkit.plugin.Plugin

/** 出撃中の車両だけを共有し、試乗車や別チームの射撃を味方として扱わない。 */
internal class TankBattleFleet(
    private val plugin: Plugin,
    private val module: TankModule,
    private val config: TankBattleConfig,
    private val match: TankBattleMatch,
    private val world: World,
) {
  private val active = mutableMapOf<UUID, Tank>()
  private val destinations = mutableMapOf<UUID, BattleDestination>()
  private var chunks: TankBattleChunks? = null
  private var ticks = 0
  private var rushing: BattleTeam? = null

  fun position(id: UUID): BotPoint? = active[id]?.let { BotPoint(it.x, it.y, it.z) }

  fun occupied(team: BattleTeam): Set<Int> {
    val points = config.spawnPoints.getValue(team)
    return points.indices.filterTo(mutableSetOf()) { index ->
      val at = points[index]
      active.values.any { tank ->
        val dx = tank.x - at.x
        val dz = tank.z - at.z
        dx * dx + dz * dz < 36.0
      }
    }
  }

  fun register(id: UUID, tank: Tank) {
    check(active.putIfAbsent(id, tank) == null)
  }

  /** 参加枠の交代・終了時には飛行中の砲弾も取り除く。 */
  fun release(id: UUID) {
    module.staging.release(id)
    module.clearBattleShells(id)
    destinations.remove(id)
    active.remove(id)?.let(module::destroy)
  }

  fun lost(tank: Tank): Boolean {
    val id = tank.participant ?: return false
    destinations.remove(id)
    return active.remove(id, tank)
  }

  fun updateAssignments() {
    if (match.bots.isEmpty()) {
      close()
      return
    }
    if (chunks == null) {
      chunks = TankBattleChunks(plugin, world)
      chunks?.hold(config)
    }
    rushing = match.rules.rushing
    // 交代で担当地点が変わっても、移動中の車両を出撃時の経由点まで引き返させない。
    for (id in match.bots) {
      val tank = active[id] ?: continue
      val from =
          BattleSpawn(tank.x, destinations.getValue(id).goal.y, tank.z, tank.hullYaw.toFloat())
      val updated = match.destination(id, from)
      val level = match.difficulty(match.rules.members.getValue(id).team)
      tank.pilot?.adjust(level.read { (plugin.config.get(it) as? Number)?.toDouble() })
      val current = destinations.getValue(id)
      if (
          current.goal != updated.goal ||
              current.support != updated.support ||
              current.guard != updated.guard ||
              current.direct != updated.direct
      ) {
        val changed = updated.copy(waypoints = emptyList())
        destinations[id] = changed
        chunks?.route(from, changed)
      }
    }
  }

  fun tick() {
    if (rushing != match.rules.rushing) updateAssignments()
    chunks?.tick()
    if (++ticks % 20 == 0) chunks?.update(active.values)
    dispatch()
  }

  fun dispatch() {
    match.dispatchBots({ id ->
      val team = match.rules.members.getValue(id).team
      chooseSpawn(config.spawnPoints.getValue(team).size, match.home(id), null, occupied(team))
    }) { id, index ->
      val member = match.rules.members.getValue(id)
      val team = member.team
      val point = config.spawnPoints.getValue(team)[index]
      val order = match.destination(id, point)
      chunks?.route(point, order)
      destinations[id] = order
      val tank =
          module.spawnBot(
              config.spawns(team, world)[index],
              member.vehicle.spec,
              match.difficulty(team),
              match.style(id),
              team,
              id,
              match.stats.row(id).name,
          ) { self ->
            val target = destinations.getValue(id)
            val (allies, enemies) =
                active.values.filter { it !== self }.partition { it.team == team }
            val owner = match.rules.gauge.scoringSide
            BotMission(target, allies, enemies, owner != null && owner != team)
          }
      register(id, tank)
    }
  }

  fun close() {
    chunks?.close()
    chunks = null
  }
}
