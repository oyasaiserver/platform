package icu.oyasai.games.planetarium

import java.io.File
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.TileState
import org.bukkit.block.data.Lightable
import org.bukkit.plugin.Plugin

/** 標準のドームを建てる・取り壊す。建てる前と後のブロックを控え、取り壊すと元へ戻す。 */
class DomeBuilder(private val plugin: Plugin, private val folder: File) {
  private val busy = HashSet<String>()

  fun isBusy(t: Theater) = t.id in busy

  private fun originals(t: Theater) = File(folder, "${t.id}.txt")

  private fun World.at(t: Theater, c: Cell): Block = getBlockAt(t.x + c.x, t.y + c.y, t.z + c.z)

  /** 建てるのに邪魔なブロック。床の高さは置き換え、それより上は空気か草花だけを許す。 */
  fun obstacles(t: Theater, world: World): List<Block> =
      DomePlan.blocks(t.entrance)
          .keys
          .map { it to world.at(t, it) }
          .filter { (c, b) ->
            if (c.y == 0) b.getState(false) is TileState
            else !b.type.isAir && (b.isLiquid || !b.isReplaceable)
          }
          .map { it.second }

  /** 少しずつ建てて、終わったら [done] を呼ぶ。 */
  fun build(t: Theater, world: World, done: () -> Unit) {
    val plan = DomePlan.blocks(t.entrance)
    folder.mkdirs()
    originals(t)
        .writeText(
            plan.entries.joinToString("\n") { (c, data) ->
              "${c.x} ${c.y} ${c.z} ${world.at(t, c).blockData.asString} $data"
            }
        )
    inBatches(t, plan.entries.toList(), done) { (c, data) ->
      val b = world.at(t, c)
      if (data != DomePlan.AIR || !b.type.isAir) {
        b.setBlockData(Bukkit.createBlockData(data), false)
      }
    }
  }

  /** 控えがあり、取り壊せるか。 */
  fun canDemolish(t: Theater) = originals(t).exists()

  /** 建てたときのままのブロックだけを元へ戻す。あとから人が変えた所には触らない。 */
  fun demolish(t: Theater, world: World, done: () -> Unit) {
    val file = originals(t)
    // 設計図はあとの版で変わりうるので、建てたときの控えだけを見る。
    // ボタンや絨毯が浮いて落ちないよう、上から戻す
    val placed =
        file
            .readLines()
            .map { l ->
              val (x, y, z, before, after) = l.split(" ")
              Triple(Cell(x.toInt(), y.toInt(), z.toInt()), before, after)
            }
            .sortedByDescending { it.first.y }
    inBatches(
        t,
        placed,
        {
          file.delete()
          done()
        },
    ) { (c, before, after) ->
      val b = world.at(t, c)
      if (b.type == Bukkit.createBlockData(after).material && before != after) {
        b.setBlockData(Bukkit.createBlockData(before), false)
      }
    }
  }

  /** 床の照明を [level]（0..1）の割合だけ点ける。 */
  fun lamps(t: Theater, world: World, level: Double) {
    val lamps = DomePlan.lamps(t.entrance)
    for ((i, c) in lamps.withIndex()) {
      val b = world.at(t, c)
      val data = b.blockData as? Lightable ?: continue
      if (b.type != Material.REDSTONE_LAMP) continue
      val lit = i >= lamps.size * (1 - level)
      if (data.isLit == lit) continue
      data.isLit = lit
      b.setBlockData(data, false)
    }
  }

  private fun <T> inBatches(t: Theater, list: List<T>, done: () -> Unit, action: (T) -> Unit) {
    busy += t.id
    val rest = list.iterator()
    Bukkit.getScheduler()
        .runTaskTimer(
            plugin,
            { task ->
              repeat(BATCH) { if (rest.hasNext()) action(rest.next()) }
              if (!rest.hasNext()) {
                task.cancel()
                busy -= t.id
                done()
              }
            },
            1,
            1,
        )
  }

  companion object {
    private const val BATCH = 2000
  }
}
