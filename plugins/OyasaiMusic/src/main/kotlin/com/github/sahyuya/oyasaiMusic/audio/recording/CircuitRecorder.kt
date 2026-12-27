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
import org.bukkit.block.data.Directional
import org.bukkit.block.data.FaceAttachable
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

  private const val QUARTER_NOTE_MS = 500.0
  private val OCCLUDING_BLOCK = CircuitBlock.Other(isOccluding = true)
  private val NON_OCCLUDING_BLOCK = CircuitBlock.Other(isOccluding = false)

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
      CircuitSimulation.record(capture(clipboard, world))

  /** 呼び出し元のメインスレッドで読み取りを完了し、シミュレーションには値だけを渡す。 */
  internal fun capture(clipboard: Clipboard, world: World): CircuitSnapshot {
    val region = clipboard.region
    val min = region.minimumPoint.toCircuitPos()
    val max = region.maximumPoint.toCircuitPos()
    val excluded = HashSet<CircuitPos>()
    val blocks =
        LinkedHashMap<CircuitPos, CircuitBlock>().apply {
          val notePositions = mutableListOf<CircuitPos>()
          var hasSources = false
          for (x in min.x..max.x) for (y in min.y..max.y) for (z in min.z..max.z) {
            val point = BlockVector3.at(x, y, z)
            val pos = CircuitPos(x, y, z)
            if (!region.contains(point)) excluded += pos
            val data = blockDataAt(clipboard, point) ?: continue
            val block = captureBlock(pos, data)
            if (block is CircuitBlock.Source) hasSources = true
            if (block is CircuitBlock.Note) notePositions += pos
            put(pos, block)
          }

          // 電源があるときだけ、音ブロックごとに一度、コピー元の座標から看板の値を確定する。
          if (hasSources) {
            for (pos in notePositions) {
              val sign =
                  SignOverrideProcessor.extractCircuitOverrides(
                      world,
                      pos.x,
                      pos.y,
                      pos.z,
                      QUARTER_NOTE_MS,
                  ) ?: continue
              val note = getValue(pos) as CircuitBlock.Note
              this[pos] =
                  note.copy(
                      delayMs = sign.delayMs ?: note.delayMs,
                      volume = sign.volume ?: note.volume,
                      pan = sign.pan ?: note.pan,
                      customSound = sign.customSound?.eventKey,
                      customSoundSeed = sign.customSound?.seed,
                  )
            }
          }
        }
    return CircuitSnapshot(CircuitRegion(min, max, excluded), blocks)
  }

  private fun BlockVector3.toCircuitPos() = CircuitPos(x(), y(), z())

  private fun captureBlock(pos: CircuitPos, data: BlockData): CircuitBlock {
    val occluding = data.material.isOccluding
    return when {
      isPowerSource(data) -> CircuitBlock.Source(attachedSupport(pos, data), occluding)
      data is RedstoneWire -> captureWire(data)
      data is Repeater ->
          CircuitBlock.Repeater(CircuitDirection.valueOf(data.facing.name), data.delay, occluding)
      data is BukkitNoteBlock ->
          CircuitBlock.Note(
              instrument = InstrumentMapper.toId(data.instrument),
              pitch = data.note.id,
              isOccluding = occluding,
          )
      data.material == Material.REDSTONE_WIRE -> CircuitBlock.Other(occluding, isWire = true)
      occluding -> OCCLUDING_BLOCK
      else -> NON_OCCLUDING_BLOCK
    }
  }

  private fun hasConnectionInfo(wire: RedstoneWire): Boolean =
      CircuitDirection.HORIZONTAL_FACES.any { face ->
        wire.getFace(BlockFace.valueOf(face.name)) != RedstoneWire.Connection.NONE
      }

  private fun captureWire(wire: RedstoneWire): CircuitBlock.Wire {
    val connections = buildMap {
      for (face in CircuitDirection.HORIZONTAL_FACES) {
        val connection = wire.getFace(BlockFace.valueOf(face.name))
        if (connection != RedstoneWire.Connection.NONE) {
          put(face, WireConnection.valueOf(connection.name))
        }
      }
    }
    return CircuitBlock.Wire(connections, wire.material.isOccluding)
  }

  private fun attachedSupport(pos: CircuitPos, data: BlockData): CircuitPos? =
      when {
        data is FaceAttachable && data is Directional ->
            when (data.attachedFace) {
              FaceAttachable.AttachedFace.FLOOR -> pos.add(0, -1, 0)
              FaceAttachable.AttachedFace.CEILING -> pos.add(0, 1, 0)
              FaceAttachable.AttachedFace.WALL -> {
                val face = data.facing.oppositeFace
                pos.add(face.modX, face.modY, face.modZ)
              }
            }
        else -> null
      }

  private fun blockDataAt(clipboard: Clipboard, pos: BlockVector3): BlockData? {
    val fullBlock = clipboard.getFullBlock(pos)
    return runCatching { BukkitAdapter.adapt(fullBlock) }
        .getOrElse { runCatching { Bukkit.createBlockData(fullBlock.asString) }.getOrNull() }
  }

  private fun isPowerSource(data: BlockData): Boolean =
      when (data.material) {
        Material.REDSTONE_BLOCK,
        Material.REDSTONE_TORCH,
        Material.REDSTONE_WALL_TORCH,
        Material.LEVER -> true
        else -> data.material.name.endsWith("_BUTTON")
      }
}
