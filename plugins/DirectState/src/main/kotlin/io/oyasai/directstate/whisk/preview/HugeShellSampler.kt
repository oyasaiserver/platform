package io.oyasai.directstate.whisk.preview

import kotlin.math.ceil
import org.bukkit.block.data.BlockData

// 大きすぎる範囲は全ブロックを読まず、粗視化 3D グリッドでサンプリングして LOD メッシュ化する
internal object HugeShellSampler {
  private const val MAX_SAMPLE_CELLS = 24_576L

  fun sample(
      sizeX: Int,
      sizeY: Int,
      sizeZ: Int,
      maxBoxes: Int,
      sampler: GreedyMesher.BlockSampler,
  ): GreedyMesher.MeshResult {
    if (sizeX <= 0 || sizeY <= 0 || sizeZ <= 0 || maxBoxes <= 0) {
      return GreedyMesher.MeshResult.EMPTY
    }

    val volume = sizeX.toLong() * sizeY.toLong() * sizeZ.toLong()
    var cellSize =
        if (volume <= MAX_SAMPLE_CELLS) {
          1
        } else {
          maxOf(2, ceil(Math.cbrt(volume.toDouble() / MAX_SAMPLE_CELLS.toDouble())).toInt())
        }
    while (VoxelLodMesher.gridCellCount(sizeX, sizeY, sizeZ, cellSize) > MAX_SAMPLE_CELLS) {
      cellSize++
    }

    val gx = (sizeX + cellSize - 1) / cellSize
    val gy = (sizeY + cellSize - 1) / cellSize
    val gz = (sizeZ + cellSize - 1) / cellSize
    val total = gx * gy * gz

    val blocks = arrayOfNulls<BlockData>(total)
    val opaque = BooleanArray(total)
    val mapRgb = IntArray(total)
    var occupiedCount = 0

    for (cy in 0 until gy) {
      val y0 = cy * cellSize
      val y1 = minOf(sizeY, y0 + cellSize)
      val midY = y0 + (y1 - y0) / 2
      for (cz in 0 until gz) {
        val z0 = cz * cellSize
        val z1 = minOf(sizeZ, z0 + cellSize)
        val midZ = z0 + (z1 - z0) / 2
        val rowStart = (cy * gz + cz) * gx
        for (cx in 0 until gx) {
          val x0 = cx * cellSize
          val x1 = minOf(sizeX, x0 + cellSize)
          val midX = x0 + (x1 - x0) / 2

          val hit =
              sampleCell(
                  cx,
                  cy,
                  cz,
                  gx,
                  gy,
                  gz,
                  x0,
                  x1,
                  midX,
                  y0,
                  y1,
                  midY,
                  z0,
                  z1,
                  midZ,
                  cellSize,
                  sampler,
              ) ?: continue
          val resolved = VoxelLodMesher.resolveFullBlock(hit)
          val idx = rowStart + cx
          blocks[idx] = resolved
          opaque[idx] = resolved.material.isOccluding
          mapRgb[idx] = VoxelLodMesher.safeMapRgb(hit)
          occupiedCount++
        }
      }
    }

    if (occupiedCount == 0) return GreedyMesher.MeshResult.EMPTY

    val grid =
        VoxelLodMesher.VoxelGrid(
            originX = 0,
            originY = 0,
            originZ = 0,
            sizeX = sizeX,
            sizeY = sizeY,
            sizeZ = sizeZ,
            cellX = cellSize,
            cellY = cellSize,
            cellZ = cellSize,
            gx = gx,
            gy = gy,
            gz = gz,
            blocks = blocks,
            opaque = opaque,
            mapRgb = mapRgb,
        )
    val boxes = grid.meshWithinLimit(maxBoxes)
    return GreedyMesher.MeshResult(boxes, occupiedCount, true)
  }

  // 外縁セルでは外壁（範囲の端）を優先し、内装より外装の色・窓を正確に拾う
  private fun sampleCell(
      cx: Int,
      cy: Int,
      cz: Int,
      gx: Int,
      gy: Int,
      gz: Int,
      x0: Int,
      x1: Int,
      midX: Int,
      y0: Int,
      y1: Int,
      midY: Int,
      z0: Int,
      z1: Int,
      midZ: Int,
      cellSize: Int,
      sampler: GreedyMesher.BlockSampler,
  ): BlockData? {
    // 選択範囲の外縁に接しているセルは、まず一番外側の面をサンプルする
    val px =
        when (cx) {
          0 -> x0
          gx - 1 -> x1 - 1
          else -> midX
        }
    val py =
        when (cy) {
          0 -> y0
          gy - 1 -> y1 - 1
          else -> midY
        }
    val pz =
        when (cz) {
          0 -> z0
          gz - 1 -> z1 - 1
          else -> midZ
        }
    sampler
        .sample(px, py, pz)
        ?.takeIf { !GreedyMesher.isInvisibleForPreview(it.material) }
        ?.let {
          return it
        }

    if (px != midX || py != midY || pz != midZ) {
      sampler
          .sample(midX, midY, midZ)
          ?.takeIf { !GreedyMesher.isInvisibleForPreview(it.material) }
          ?.let {
            return it
          }
    }
    if (cellSize < 3) return null

    val wx = x1 - x0
    val wz = z1 - z0
    val lowX = x0 + wx / 4
    val highX = x1 - 1 - wx / 4
    val lowZ = z0 + wz / 4
    val highZ = z1 - 1 - wz / 4
    sampler
        .sample(lowX, y0, lowZ)
        ?.takeIf { !GreedyMesher.isInvisibleForPreview(it.material) }
        ?.let {
          return it
        }
    sampler
        .sample(highX, y1 - 1, highZ)
        ?.takeIf { !GreedyMesher.isInvisibleForPreview(it.material) }
        ?.let {
          return it
        }
    sampler
        .sample(highX, y0, lowZ)
        ?.takeIf { !GreedyMesher.isInvisibleForPreview(it.material) }
        ?.let {
          return it
        }
    return sampler.sample(lowX, y1 - 1, highZ)?.takeIf {
      !GreedyMesher.isInvisibleForPreview(it.material)
    }
  }
}
