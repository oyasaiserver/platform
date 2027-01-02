package io.oyasai.directstate.whisk

import io.oyasai.directstate.whisk.preview.BlockSnapshot
import io.oyasai.directstate.whisk.preview.GreedyMesher
import io.oyasai.directstate.whisk.tool.ScaleAnchor
import io.oyasai.directstate.whisk.tool.ScaleFactors
import org.bukkit.Axis
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.BlockFace
import org.bukkit.entity.Player
import org.bukkit.util.BlockVector

// FAWE 依存を whisk.fawe だけに閉じ込めるためのハンドル
internal interface WhiskClipboardHandle {
  fun rotateCW()

  fun flip(axis: Axis)

  fun isIdentityTransform(): Boolean

  fun retain() {}

  fun release() {}
}

// 選択範囲の境界（非 Cuboid の情報も持つ）
internal data class WhiskSelectionBounds(
    val world: World,
    val pos1: BlockVector,
    val pos2: BlockVector,
    val nonCuboidRegionName: String?,
    val nativeRegion: Any?,
) {
  val isNonCuboid: Boolean
    get() = nonCuboidRegionName != null
}

// プレビュー用のスナップショットとメッシュ
internal data class WhiskPreviewBuild(
    val snapshot: BlockSnapshot,
    val mesh: GreedyMesher.MeshResult,
)

// 非同期適用結果
internal data class WhiskApplyResult(
    val applied: Boolean,
    val blocksChanged: Int = 0,
    val primaryMaterial: Material? = null,
    val hitLimit: Boolean = false,
)

// FAWE とやり取りする窓口。Undo/Redo は FAWE 標準の //undo / //redo に任せる
internal interface WhiskWorldEditBackend {
  fun getSelection(player: Player): WhiskSelectionBounds?

  fun setPos1(player: Player, world: World, pos1: BlockVector)

  fun setPos2(player: Player, world: World, pos2: BlockVector)

  fun setSelection(player: Player, world: World, pos1: BlockVector, pos2: BlockVector)

  fun clearSelection(player: Player)

  fun shiftNativeRegion(nativeRegion: Any, ox: Int, oy: Int, oz: Int): Any?

  fun captureSelectionAsync(
      player: Player,
      world: World,
      minX: Int,
      minY: Int,
      minZ: Int,
      maxX: Int,
      maxY: Int,
      maxZ: Int,
      selectedMask: Set<Long>?,
      sourceRegion: Any?,
      onCompleteSync: (WhiskClipboardHandle?) -> Unit,
  )

  fun capturePlayerClipboard(player: Player): WhiskClipboardHandle?

  fun buildPreview(world: World, handle: WhiskClipboardHandle): WhiskPreviewBuild

  fun applyMoveAsync(
      player: Player,
      world: World,
      handle: WhiskClipboardHandle,
      offsetX: Int,
      offsetY: Int,
      offsetZ: Int,
      ignoreAir: Boolean,
      keepExisting: Boolean,
      copyEntities: Boolean,
      copyBiomes: Boolean,
      onCompleteSync: (WhiskApplyResult) -> Unit,
  )

  fun applyPasteAsync(
      player: Player,
      world: World,
      handle: WhiskClipboardHandle,
      offsets: List<IntArray>,
      ignoreAir: Boolean,
      keepExisting: Boolean,
      copyEntities: Boolean,
      copyBiomes: Boolean,
      onCompleteSync: (WhiskApplyResult) -> Unit,
  )

  fun applySmearAsync(
      player: Player,
      world: World,
      handle: WhiskClipboardHandle,
      offsetX: Int,
      offsetY: Int,
      offsetZ: Int,
      ignoreAir: Boolean,
      keepExisting: Boolean,
      onCompleteSync: (WhiskApplyResult) -> Unit,
  )

  fun applyExtrudeAsync(
      player: Player,
      world: World,
      origin: BlockVector,
      face: BlockFace,
      isExpand: Boolean,
      keepExisting: Boolean,
      radius: Int,
      onCompleteSync: (WhiskApplyResult) -> Unit,
  )

  fun applyScaleAsync(
      player: Player,
      world: World,
      handle: WhiskClipboardHandle,
      scale: ScaleFactors,
      anchor: ScaleAnchor,
      ignoreAir: Boolean,
      keepExisting: Boolean,
      maxVolume: Long,
      onCompleteSync: (WhiskApplyResult) -> Unit,
  )
}
