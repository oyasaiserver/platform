package icu.oyasai.games.tank

import java.util.concurrent.CompletableFuture
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import org.bukkit.Chunk
import org.bukkit.World
import org.bukkit.plugin.Plugin

private typealias ChunkPos = Pair<Int, Int>

/**
 * 無人車の表示は永続化されず、操縦側は未読込の地形を壁として扱う。 試合ごとに実際に使った経路だけを先読みし、発砲後など経路を離れた車両の周囲も保つ。
 * 操作はすべて試合の同期スレッドから。非同期読み込みの完了処理も tick で行う。
 */
internal class TankBattleChunks(private val plugin: Plugin, private val world: World) {
  private val owned = mutableSetOf<ChunkPos>()
  private val routes = mutableSetOf<ChunkPos>()
  private val nearby = mutableSetOf<ChunkPos>()
  private val queued = linkedSetOf<ChunkPos>()
  private val loading = mutableMapOf<ChunkPos, CompletableFuture<Chunk>>()
  private lateinit var xs: IntRange
  private lateinit var zs: IntRange

  private fun chunk(value: Double) = floor(value).toInt() shr 4

  fun hold(config: TankBattleConfig) {
    xs = chunk(config.xRange.start)..chunk(config.xRange.endInclusive)
    zs = chunk(config.zRange.start)..chunk(config.zRange.endInclusive)
    // 座標の指定ミスで遠くの地形を延々と読まない。全域を一度に展開しない。
    val points = config.spawnPoints.values.flatten()
    val (west, east, north, south) = config.baseBounds
    require(
        points.all {
          maxOf(abs(it.x - west), abs(it.x - east), abs(it.z - north), abs(it.z - south)) <=
              16 * MAX_ROUTE_CHUNKS
        }
    ) {
      "拠点と出撃地点が離れすぎています。"
    }
  }

  private fun around(points: MutableSet<ChunkPos>, x: Double, z: Double, margin: Double) {
    for (cx in chunk(x - margin)..chunk(x + margin)) {
      if (cx !in xs) continue
      for (cz in chunk(z - margin)..chunk(z + margin)) if (cz in zs) points.add(cx to cz)
    }
  }

  fun route(spawn: BattleSpawn, destination: BattleDestination) {
    val plan = linkedSetOf<ChunkPos>()
    var from = BotPoint(spawn.x, spawn.y, spawn.z)
    for (to in destination.waypoints + destination.goal) {
      val dx = to.x - from.x
      val dz = to.z - from.z
      val steps = ceil(maxOf(abs(dx), abs(dz)) / 8).toInt().coerceAtLeast(1)
      require(steps <= MAX_ROUTE_CHUNKS * 2) { "経由点が離れすぎています。" }
      for (step in 0..steps) {
        around(plan, from.x + dx * step / steps, from.z + dz * step / steps, 8.0)
      }
      from = to
    }
    require(routes.size + plan.count { it !in routes } <= MAX_ROUTE_CHUNKS) { "戦車の経路が広すぎます。" }
    routes.addAll(plan)
    // 座席を置くチャンクだけは出撃直後から必要。
    acquire(chunk(spawn.x) to chunk(spawn.z))
    enqueue(plan)
  }

  /** 毎秒、経路から外れた車両の周囲を差し替える。 */
  fun update(tanks: Iterable<Tank>) {
    nearby.clear()
    for (tank in tanks) {
      if (tank.pilot != null && tank.world == world) around(nearby, tank.x, tank.z, 22.0)
    }
    queued.removeIf { !needed(it) }
    owned.removeIf { pos ->
      if (needed(pos)) false
      else {
        world.removePluginChunkTicket(pos.first, pos.second, plugin)
        true
      }
    }
    enqueue(nearby)
    enqueue(routes)
  }

  private fun needed(pos: ChunkPos) = pos in routes || pos in nearby

  private fun enqueue(points: Set<ChunkPos>) {
    for (pos in points) if (pos !in owned && pos !in loading) queued.add(pos)
  }

  private fun acquire(pos: ChunkPos) {
    // 同じプラグインの別のゲームが先に取得していた分は終了時に解放しない。
    if (pos !in owned && world.addPluginChunkTicket(pos.first, pos.second, plugin)) owned.add(pos)
  }

  fun tick() {
    if (loading.isEmpty() && queued.isEmpty()) return
    loading.entries.removeIf { (pos, request) ->
      if (!request.isDone) false
      else {
        if (
            !request.isCompletedExceptionally &&
                needed(pos) &&
                world.isChunkLoaded(pos.first, pos.second)
        )
            acquire(pos)
        true
      }
    }
    val next = queued.iterator()
    repeat(4) {
      if (loading.size >= 8 || !next.hasNext()) return
      val pos = next.next()
      next.remove()
      if (world.isChunkLoaded(pos.first, pos.second)) acquire(pos)
      else loading[pos] = world.getChunkAtAsync(pos.first, pos.second)
    }
  }

  fun close() {
    queued.clear()
    loading.clear()
    routes.clear()
    nearby.clear()
    owned.forEach { (x, z) -> world.removePluginChunkTicket(x, z, plugin) }
    owned.clear()
  }

  private companion object {
    const val MAX_ROUTE_CHUNKS = 256
  }
}
