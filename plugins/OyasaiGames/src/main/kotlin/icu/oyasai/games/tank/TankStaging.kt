package icu.oyasai.games.tank

import org.bukkit.Location
import org.bukkit.World

/** 出撃地点は両チームを通じて一意。参加者の交代でも同じ車種なら準備済みの表示をそのまま使う。 */
internal class TankStaging(private val create: (TankSpec, Location) -> TankVisuals) {
  private class Preview(val key: String, val visuals: TankVisuals)

  private val previews = mutableMapOf<Location, Preview>()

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
  fun take(at: Location, spec: TankSpec): TankVisuals {
    val preview = previews.remove(at)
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
  }
}
