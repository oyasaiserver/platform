package io.oyasai.directstate.whisk.preview

import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

// 大きすぎる範囲は全部読まずに、角 → 辺 → 面 → 内部グリッドで軽く拾う
internal object HugeShellSampler {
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
    val sampled = ArrayList<GreedyMesher.MergedBox>(maxBoxes)
    val seenPositions = HashSet<Long>()
    val maxProbeDepth = minOf(12, maxOf(sizeX, maxOf(sizeY, sizeZ)))

    sampleCorners(sizeX, sizeY, sizeZ, maxProbeDepth, sampler, seenPositions, sampled)
    sampleEdges(sizeX, sizeY, sizeZ, maxProbeDepth, sampler, seenPositions, sampled)
    sampleFaces(sizeX, sizeY, sizeZ, maxBoxes, maxProbeDepth, sampler, seenPositions, sampled)

    // 外側がほぼ空っぽだったときだけ中身をグリッドで拾う
    if (sampled.size < maxBoxes / 4) {
      sampleFallbackGrid(sizeX, sizeY, sizeZ, maxBoxes, sampler, seenPositions, sampled)
    }

    val finalBoxes =
        if (sampled.size <= maxBoxes) {
          sampled
        } else {
          MeshDecimator.decimate(sampled, maxBoxes)
        }
    return GreedyMesher.MeshResult(finalBoxes, sampled.size, true)
  }

  // 8 つの角から内側を探す (prominence = 3)
  private fun sampleCorners(
      sizeX: Int,
      sizeY: Int,
      sizeZ: Int,
      maxProbeDepth: Int,
      sampler: GreedyMesher.BlockSampler,
      seenPositions: MutableSet<Long>,
      out: MutableList<GreedyMesher.MergedBox>,
  ) {
    for (x in intArrayOf(0, sizeX - 1)) {
      for (y in intArrayOf(0, sizeY - 1)) {
        for (z in intArrayOf(0, sizeZ - 1)) {
          val stepX = if (x == 0) 1 else -1
          val stepY = if (y == 0) 1 else -1
          val stepZ = if (z == 0) 1 else -1
          probeInward(
              x,
              y,
              z,
              stepX,
              stepY,
              stepZ,
              sizeX,
              sizeY,
              sizeZ,
              maxProbeDepth,
              3,
              sampler,
              seenPositions,
              out,
          )
        }
      }
    }
  }

  // 12 本の辺を一定間隔で探す (prominence = 2)
  private fun sampleEdges(
      sizeX: Int,
      sizeY: Int,
      sizeZ: Int,
      maxProbeDepth: Int,
      sampler: GreedyMesher.BlockSampler,
      seenPositions: MutableSet<Long>,
      out: MutableList<GreedyMesher.MergedBox>,
  ) {
    val edgeStride = maxOf(1, (sizeX + sizeY + sizeZ) / 120)

    for (x in 0 until sizeX step edgeStride) {
      probeInward(
          x,
          0,
          0,
          0,
          1,
          1,
          sizeX,
          sizeY,
          sizeZ,
          maxProbeDepth,
          2,
          sampler,
          seenPositions,
          out,
      )
      probeInward(
          x,
          0,
          sizeZ - 1,
          0,
          1,
          -1,
          sizeX,
          sizeY,
          sizeZ,
          maxProbeDepth,
          2,
          sampler,
          seenPositions,
          out,
      )
      probeInward(
          x,
          sizeY - 1,
          0,
          0,
          -1,
          1,
          sizeX,
          sizeY,
          sizeZ,
          maxProbeDepth,
          2,
          sampler,
          seenPositions,
          out,
      )
      probeInward(
          x,
          sizeY - 1,
          sizeZ - 1,
          0,
          -1,
          -1,
          sizeX,
          sizeY,
          sizeZ,
          maxProbeDepth,
          2,
          sampler,
          seenPositions,
          out,
      )
    }
    for (z in 0 until sizeZ step edgeStride) {
      probeInward(
          0,
          0,
          z,
          1,
          1,
          0,
          sizeX,
          sizeY,
          sizeZ,
          maxProbeDepth,
          2,
          sampler,
          seenPositions,
          out,
      )
      probeInward(
          sizeX - 1,
          0,
          z,
          -1,
          1,
          0,
          sizeX,
          sizeY,
          sizeZ,
          maxProbeDepth,
          2,
          sampler,
          seenPositions,
          out,
      )
      probeInward(
          0,
          sizeY - 1,
          z,
          1,
          -1,
          0,
          sizeX,
          sizeY,
          sizeZ,
          maxProbeDepth,
          2,
          sampler,
          seenPositions,
          out,
      )
      probeInward(
          sizeX - 1,
          sizeY - 1,
          z,
          -1,
          -1,
          0,
          sizeX,
          sizeY,
          sizeZ,
          maxProbeDepth,
          2,
          sampler,
          seenPositions,
          out,
      )
    }
    for (y in 0 until sizeY step edgeStride) {
      probeInward(
          0,
          y,
          0,
          1,
          0,
          1,
          sizeX,
          sizeY,
          sizeZ,
          maxProbeDepth,
          2,
          sampler,
          seenPositions,
          out,
      )
      probeInward(
          sizeX - 1,
          y,
          0,
          -1,
          0,
          1,
          sizeX,
          sizeY,
          sizeZ,
          maxProbeDepth,
          2,
          sampler,
          seenPositions,
          out,
      )
      probeInward(
          0,
          y,
          sizeZ - 1,
          1,
          0,
          -1,
          sizeX,
          sizeY,
          sizeZ,
          maxProbeDepth,
          2,
          sampler,
          seenPositions,
          out,
      )
      probeInward(
          sizeX - 1,
          y,
          sizeZ - 1,
          -1,
          0,
          -1,
          sizeX,
          sizeY,
          sizeZ,
          maxProbeDepth,
          2,
          sampler,
          seenPositions,
          out,
      )
    }
  }

  // 6 面を一定間隔で探す (prominence = 1)
  private fun sampleFaces(
      sizeX: Int,
      sizeY: Int,
      sizeZ: Int,
      maxBoxes: Int,
      maxProbeDepth: Int,
      sampler: GreedyMesher.BlockSampler,
      seenPositions: MutableSet<Long>,
      out: MutableList<GreedyMesher.MergedBox>,
  ) {
    val surfaceArea =
        2L * (sizeX.toLong() * sizeY + sizeX.toLong() * sizeZ + sizeY.toLong() * sizeZ)
    val stride =
        maxOf(1L, sqrt(surfaceArea.toDouble() / maxOf(1, maxBoxes * 2)).roundToInt().toLong())
            .toInt()

    for (y in 0 until sizeY step stride) {
      for (z in 0 until sizeZ step stride) {
        probeInward(
            0,
            y,
            z,
            1,
            0,
            0,
            sizeX,
            sizeY,
            sizeZ,
            maxProbeDepth,
            1,
            sampler,
            seenPositions,
            out,
        )
        probeInward(
            sizeX - 1,
            y,
            z,
            -1,
            0,
            0,
            sizeX,
            sizeY,
            sizeZ,
            maxProbeDepth,
            1,
            sampler,
            seenPositions,
            out,
        )
      }
    }
    for (x in 0 until sizeX step stride) {
      for (z in 0 until sizeZ step stride) {
        probeInward(
            x,
            0,
            z,
            0,
            1,
            0,
            sizeX,
            sizeY,
            sizeZ,
            maxProbeDepth,
            1,
            sampler,
            seenPositions,
            out,
        )
        probeInward(
            x,
            sizeY - 1,
            z,
            0,
            -1,
            0,
            sizeX,
            sizeY,
            sizeZ,
            maxProbeDepth,
            1,
            sampler,
            seenPositions,
            out,
        )
      }
    }
    for (y in 0 until sizeY step stride) {
      for (x in 0 until sizeX step stride) {
        probeInward(
            x,
            y,
            0,
            0,
            0,
            1,
            sizeX,
            sizeY,
            sizeZ,
            maxProbeDepth,
            1,
            sampler,
            seenPositions,
            out,
        )
        probeInward(
            x,
            y,
            sizeZ - 1,
            0,
            0,
            -1,
            sizeX,
            sizeY,
            sizeZ,
            maxProbeDepth,
            1,
            sampler,
            seenPositions,
            out,
        )
      }
    }
  }

  // 3D グリッドで中身のブロックを拾う
  private fun sampleFallbackGrid(
      sizeX: Int,
      sizeY: Int,
      sizeZ: Int,
      maxBoxes: Int,
      sampler: GreedyMesher.BlockSampler,
      seenPositions: MutableSet<Long>,
      out: MutableList<GreedyMesher.MergedBox>,
  ) {
    val volume = sizeX.toLong() * sizeY * sizeZ
    val step = maxOf(1, ceil(Math.cbrt(volume / maxOf(1, maxBoxes * 2).toDouble())).toInt())

    for (y in 0 until sizeY step step) {
      for (z in 0 until sizeZ step step) {
        for (x in 0 until sizeX step step) {
          val key = BlockSnapshot.pack(x, y, z)
          if (key in seenPositions) continue
          val blockData = sampler.sample(x, y, z) ?: continue
          if (blockData.material.isAir) continue
          seenPositions.add(key)
          out.add(GreedyMesher.MergedBox(x, y, z, 1, 1, 1, blockData, null, 1))
        }
      }
    }
  }

  // 始点から内側へ進んで最初に見つかったブロックを足す
  private fun probeInward(
      startX: Int,
      startY: Int,
      startZ: Int,
      stepX: Int,
      stepY: Int,
      stepZ: Int,
      sizeX: Int,
      sizeY: Int,
      sizeZ: Int,
      maxProbeDepth: Int,
      prominence: Byte,
      sampler: GreedyMesher.BlockSampler,
      seenPositions: MutableSet<Long>,
      out: MutableList<GreedyMesher.MergedBox>,
  ) {
    for (depth in 0 until maxProbeDepth) {
      val x = startX + stepX * depth
      val y = startY + stepY * depth
      val z = startZ + stepZ * depth
      if (x !in 0 until sizeX || y !in 0 until sizeY || z !in 0 until sizeZ) return

      val blockData = sampler.sample(x, y, z)
      if (blockData != null && !blockData.material.isAir) {
        if (seenPositions.add(BlockSnapshot.pack(x, y, z))) {
          out.add(GreedyMesher.MergedBox(x, y, z, 1, 1, 1, blockData, null, prominence))
        }
        return
      }
    }
  }
}
