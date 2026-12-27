package com.github.sahyuya.oyasaiMusic.audio

import com.github.sahyuya.oyasaiMusic.model.NoteEvent
import com.sk89q.worldedit.bukkit.BukkitAdapter
import com.sk89q.worldedit.extent.clipboard.Clipboard
import com.sk89q.worldedit.math.BlockVector3
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.NoteBlock as BukkitNoteBlock
import org.bukkit.block.data.type.RedstoneWire
import org.bukkit.block.data.type.Repeater

/**
 * FAWEクリップボード内のレッドストーン回路を、実際に通電させずに時刻順でシミュレーションする録音器。
 *
 * ダストはBlockDataの接続面に従って同一tick内で伝播し、リピーターだけが設定値ごとに 2 redstone tick (100ms)
 * の遅延を加える。ボタン・レバーは本体と設置先の両方を電源として扱い、 ダストは直下の導体を弱く通電させる。一方で導体同士を連鎖させないため、床全体を誤って
 * 回路と判定せず、実際のレッドストーンに近い「部品を介した」信号伝播になる。
 */
object CircuitRecorder {

  /** `/record we inspect` が表示する、FAWEクリップボードの読取結果。 */
  data class ClipboardInspection(
      val dimensions: BlockVector3,
      val origin: BlockVector3,
      val minimum: BlockVector3,
      val maximum: BlockVector3,
      val noteBlocks: Int,
      val wires: Int,
      val wiresWithoutConnectionInfo: Int,
      val repeaters: Int,
      val powerSources: Int,
  )

  private val HORIZONTAL_FACES =
      listOf(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)

  /** FAWEが保持しているブロック種別・接続状態を、録音せずに確認する。 */
  fun inspect(clipboard: Clipboard): ClipboardInspection {
    var noteBlocks = 0
    var wires = 0
    var wiresWithoutConnectionInfo = 0
    var repeaters = 0
    var powerSources = 0
    val region = clipboard.region
    val min = region.minimumPoint
    val max = region.maximumPoint
    for (x in min.x()..max.x()) for (y in min.y()..max.y()) for (z in min.z()..max.z()) {
      val data = blockDataAt(clipboard, BlockVector3.at(x, y, z)) ?: continue
      when (data) {
        is BukkitNoteBlock -> noteBlocks++
        is RedstoneWire -> {
          wires++
          if (!hasConnectionInfo(data)) wiresWithoutConnectionInfo++
        }
        is Repeater -> repeaters++
      }
      if (isPowerSource(data)) powerSources++
    }
    return ClipboardInspection(
        dimensions = clipboard.dimensions,
        origin = clipboard.origin,
        minimum = min,
        maximum = max,
        noteBlocks = noteBlocks,
        wires = wires,
        wiresWithoutConnectionInfo = wiresWithoutConnectionInfo,
        repeaters = repeaters,
        powerSources = powerSources,
    )
  }

  fun record(clipboard: Clipboard, world: World): List<NoteEvent> =
      CircuitSimulation.record(clipboard, world)

  internal fun blockDataAt(clipboard: Clipboard, pos: BlockVector3): BlockData? {
    val fullBlock = clipboard.getFullBlock(pos)
    return runCatching { BukkitAdapter.adapt(fullBlock) }
        .getOrElse { runCatching { Bukkit.createBlockData(fullBlock.asString) }.getOrNull() }
  }

  internal fun isPowerSource(data: BlockData): Boolean =
      when (data.material) {
        Material.REDSTONE_BLOCK,
        Material.REDSTONE_TORCH,
        Material.REDSTONE_WALL_TORCH,
        Material.LEVER -> true
        else -> data.material.name.endsWith("_BUTTON")
      }

  internal fun hasConnectionInfo(wire: RedstoneWire): Boolean = HORIZONTAL_FACES.any {
    wire.getFace(it) != RedstoneWire.Connection.NONE
  }
}
