package io.oyasai.directstate.edit

import io.oyasai.directstate.edit.hand.HangingEditor
import io.oyasai.directstate.update.UpdateMode
import java.util.UUID
import org.bukkit.DyeColor
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Server
import org.bukkit.block.BlockState
import org.bukkit.block.data.BlockData
import org.bukkit.entity.Cushion
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

/** DSが変更する状態を保存する。 */
internal data class BlockSnapshot(
    val world: UUID,
    val x: Int,
    val y: Int,
    val z: Int,
    val data: BlockData,
    val body: Boolean?,
    val updates: UpdateMode.EditState,
    val tile: BlockState? = null,
)

internal class EditHistory(
    private val server: Server,
    private val restoreBlocks: (Player, List<BlockSnapshot>) -> Boolean,
) {
  private sealed interface Change {
    data class Blocks(val before: List<BlockSnapshot>, val after: List<BlockSnapshot>) : Change

    data class Hanging(
        val entity: UUID,
        val position: Position,
        val before: HangingEditor.State,
        val after: HangingEditor.State,
    ) : Change

    data class CushionMove(val entity: UUID, val before: Position, val after: Position) : Change

    data class CushionColor(
        val entity: UUID,
        val position: Position,
        val before: DyeColor?,
        val after: DyeColor?,
    ) : Change
  }

  private data class Position(
      val world: UUID,
      val x: Double,
      val y: Double,
      val z: Double,
      val yaw: Float,
      val pitch: Float,
  ) {
    constructor(
        location: Location
    ) : this(location.world!!.uid, location.x, location.y, location.z, location.yaw, location.pitch)

    fun location(server: Server): Location? =
        server.getWorld(world)?.let { Location(it, x, y, z, yaw, pitch) }
  }

  private class History(var name: String) {
    val entries = mutableListOf<Change>()
    var cursor = 0
  }

  data class Result(val applied: Int, val skipped: Int)

  data class ReplayDetail(
      val result: Result,
      val blocksAffected: Int,
      val location: Location?,
      val primaryMaterial: Material?,
  )

  private val histories = mutableMapOf<UUID, History>()

  fun findPlayer(name: String): UUID? =
      server.getPlayerExact(name)?.uniqueId
          ?: histories.entries.firstOrNull { it.value.name.equals(name, true) }?.key

  fun playerNames(): List<String> = histories.values.map { it.name }

  fun recordBlocks(player: Player, before: List<BlockSnapshot>, after: List<BlockSnapshot>) {
    record(player, Change.Blocks(before, after))
  }

  fun recordCushion(player: Player, cushion: Cushion, before: Location) {
    val after = cushion.location
    if (before != after)
        record(player, Change.CushionMove(cushion.uniqueId, Position(before), Position(after)))
  }

  fun recordCushionColor(player: Player, cushion: Cushion, before: DyeColor?) {
    val after = cushion.color
    if (before != after)
        record(
            player,
            Change.CushionColor(cushion.uniqueId, Position(cushion.location), before, after),
        )
  }

  fun recordHanging(player: Player, entity: Entity, before: HangingEditor.State) {
    val after = HangingEditor.snapshot(entity) ?: return
    if (before != after)
        record(player, Change.Hanging(entity.uniqueId, Position(entity.location), before, after))
  }

  private fun record(player: Player, change: Change) {
    val history = histories.getOrPut(player.uniqueId) { History(player.name) }
    history.name = player.name
    history.entries.subList(history.cursor, history.entries.size).clear()
    history.entries += change
    if (history.entries.size > 100) history.entries.removeAt(0)
    history.cursor = history.entries.size
  }

  /** WEと同じく履歴位置を前後させ、毎回保存済みのbefore/afterを再生する。 */
  fun replay(player: Player, owner: UUID, count: Int, redo: Boolean): Result =
      replayDetailed(player, owner, count, redo).result

  /** 履歴を再生し、操作件数と合わせて実変更数・代表座標・代表材質も返す。 */
  fun replayDetailed(player: Player, owner: UUID, count: Int, redo: Boolean): ReplayDetail {
    require(count > 0)
    val history = histories[owner] ?: return ReplayDetail(Result(0, 0), 0, null, null)
    var applied = 0
    var skipped = 0
    var blocksAffected = 0
    var firstLocation: Location? = null
    var firstMaterial: Material? = null
    repeat(count) {
      val index = if (redo) history.cursor else history.cursor - 1
      val change =
          history.entries.getOrNull(index)
              ?: return ReplayDetail(
                  Result(applied, skipped),
                  blocksAffected,
                  firstLocation,
                  firstMaterial,
              )
      if (restore(player, change, redo)) {
        applied++
        blocksAffected += changeCount(change)
        if (firstLocation == null) firstLocation = changeLocation(change, redo)
        if (firstMaterial == null) firstMaterial = changeMaterial(change, redo)
      } else {
        skipped++
      }
      history.cursor += if (redo) 1 else -1
    }
    return ReplayDetail(Result(applied, skipped), blocksAffected, firstLocation, firstMaterial)
  }

  private fun changeCount(change: Change): Int =
      when (change) {
        is Change.Blocks -> change.after.size
        is Change.Hanging,
        is Change.CushionMove,
        is Change.CushionColor -> 1
      }

  private fun changeLocation(change: Change, redo: Boolean): Location? =
      when (change) {
        is Change.Blocks -> {
          val first = (if (redo) change.after else change.before).firstOrNull() ?: return null
          server.getWorld(first.world)?.let {
            Location(it, first.x.toDouble(), first.y.toDouble(), first.z.toDouble())
          }
        }
        is Change.Hanging -> change.position.location(server)
        is Change.CushionMove -> (if (redo) change.after else change.before).location(server)
        is Change.CushionColor -> change.position.location(server)
      }

  private fun changeMaterial(change: Change, redo: Boolean): Material? =
      when (change) {
        is Change.Blocks ->
            (if (redo) change.after else change.before).firstOrNull()?.data?.material
        is Change.Hanging,
        is Change.CushionMove,
        is Change.CushionColor -> null
      }

  private fun restore(player: Player, change: Change, redo: Boolean): Boolean =
      when (change) {
        is Change.Blocks -> {
          val states = if (redo) change.after else change.before
          restoreBlocks(player, states)
        }
        is Change.Hanging -> {
          change.position.location(server)?.let {
            it.world!!.getChunkAt(it.blockX shr 4, it.blockZ shr 4)
          }
          val entity = server.getEntity(change.entity)
          entity != null &&
              entity.isValid &&
              HangingEditor.restore(entity, if (redo) change.after else change.before)
        }
        is Change.CushionMove -> {
          // 読込範囲外にあるクッションも、記録したチャンクを読み込んで探す。
          for (position in listOf(change.before, change.after)) position.location(server)?.let {
            it.world!!.getChunkAt(it.blockX shr 4, it.blockZ shr 4)
          }
          val cushion = server.getEntity(change.entity) as? Cushion
          val destination = (if (redo) change.after else change.before).location(server)
          cushion != null && cushion.isValid && destination != null && cushion.teleport(destination)
        }
        is Change.CushionColor -> {
          change.position.location(server)?.let {
            it.world!!.getChunkAt(it.blockX shr 4, it.blockZ shr 4)
          }
          val cushion = server.getEntity(change.entity) as? Cushion
          if (cushion == null || !cushion.isValid) return false
          cushion.color = if (redo) change.after else change.before
          true
        }
      }
}
