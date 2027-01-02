package icu.oyasai.games.tank

import java.util.UUID
import org.bukkit.Location
import org.bukkit.World

/** 最後の数 tick は乗客の同期に残す。交代で待ち時間が短くても一度に大量生成しない。 */
internal fun respawnBatch(remaining: Int, waitTicks: Int): Int {
  if (remaining == 0) return 0
  val ticks = (waitTicks - 5).coerceAtLeast(1)
  return minOf(48, 1 + (remaining - 1) / ticks)
}

/** 出撃地点は両チームを通じて一意。参加者の交代でも同じ車種なら準備済みの表示をそのまま使う。 */
internal class TankStaging(private val create: (TankSpec, Location) -> TankVisuals) {
  private class Preview(val key: String, val visuals: TankVisuals)

  private val previews = mutableMapOf<Location, Preview>()
  private val respawns = mutableMapOf<UUID, Preview>()

  /** 出直しは地点別でなく参加枠別。陣営共通の位置で準備し、実際の地点は出撃まで決めない。 */
  fun advanceRespawns(world: World, config: TankBattleConfig, members: Map<UUID, BattleMember>) {
    for ((id, member) in members) {
      if (member.alive || member.waitTicks == 0) continue
      val previous = respawns[id]
      if (previous != null && previous.key != member.vehicle.spec.key) release(id)
      val view =
          respawns
              .getOrPut(id) {
                val spec = member.vehicle.spec
                val base = config.spawns(member.team, world).first()
                Preview(spec.key, create(spec, base))
              }
              .visuals
      if (view.remaining > 0) {
        view.build(respawnBatch(view.remaining, member.waitTicks), concealed = true)
      } else view.mount()
    }
  }

  fun release(id: UUID) {
    respawns.remove(id)?.visuals?.remove()
  }

  fun advance(world: World, lineup: Map<BattleSpawn, TankSpec>) {
    val wanted = lineup.mapKeys { (p, _) -> Location(world, p.x, p.y, p.z, p.yaw, 0f) }
    previews.entries.removeIf { (at, preview) ->
      (wanted[at]?.key != preview.key).also { if (it) preview.visuals.remove() }
    }
    var budget = 48
    for ((at, spec) in wanted) {
      val view = previews.getOrPut(at) { Preview(spec.key, create(spec, at)) }.visuals
      if (view.remaining == 0) {
        view.mount()
        continue
      }
      val amount = minOf(budget, view.remaining)
      view.build(amount)
      budget -= amount
      if (budget == 0) break
    }
  }

  /** 直前の変更・チャンクの再読込・再出撃では、不足分をその場で完成させる。 */
  fun take(id: UUID, at: Location, spec: TankSpec): TankVisuals {
    val preview = respawns.remove(id) ?: previews.remove(at)
    val view =
        if (preview != null && preview.key == spec.key && preview.visuals.valid) preview.visuals
        else {
          preview?.visuals?.remove()
          create(spec, at)
        }
    try {
      view.build(view.remaining)
      view.mount()
      return view
    } catch (failure: Exception) {
      view.remove()
      throw failure
    }
  }

  fun clear() {
    previews.values.forEach { it.visuals.remove() }
    previews.clear()
    respawns.values.forEach { it.visuals.remove() }
    respawns.clear()
  }
}
