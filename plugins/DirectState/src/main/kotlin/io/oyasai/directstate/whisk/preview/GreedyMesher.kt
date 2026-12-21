package io.oyasai.directstate.whisk.preview

import org.bukkit.Material
import org.bukkit.block.data.BlockData

// プレビュー用の Greedy Mesher（見えない中身を削って、同じ見た目のブロックを直方体にまとめる）
internal object GreedyMesher {
  private const val SIMILAR_COLOR_DIST_SQ = 45 * 45

  // prominence: 3=角, 2=辺, 1=面, 0=中
  data class MergedBox(
      val x: Int,
      val y: Int,
      val z: Int,
      val sx: Int,
      val sy: Int,
      val sz: Int,
      val data: BlockData,
      val blockEntityTag: Any?,
      val prominence: Byte,
  ) {
    val volume: Int
      get() = sx * sy * sz
  }

  data class MeshResult(
      val boxes: List<MergedBox>,
      val totalSurfaceBoxes: Int,
      val decimated: Boolean,
  ) {
    companion object {
      val EMPTY = MeshResult(emptyList(), 0, false)
    }
  }

  fun interface BlockSampler {
    fun sample(lx: Int, ly: Int, lz: Int): BlockData?
  }

  private enum class MergePolicy {
    EXACT,
    SIMILAR_COLOR,
    ANY_SOLID,
  }

  // マージ中に使う配列まとめ
  private class MergeContext(
      val snapshot: BlockSnapshot,
      val visible: BooleanArray,
      val opaque: BooleanArray,
      val stretchable: BooleanArray,
      val outerAxes: ByteArray,
      val mapRgb: IntArray?,
      val policy: MergePolicy,
      val visited: BooleanArray,
  ) {
    val sizeX: Int
      get() = snapshot.sizeX

    val sizeY: Int
      get() = snapshot.sizeY

    val sizeZ: Int
      get() = snapshot.sizeZ

    fun indexOf(x: Int, y: Int, z: Int): Int = (y * sizeZ + z) * sizeX + x

    fun canMerge(
        x: Int,
        y: Int,
        z: Int,
        baseBlock: BlockData,
        baseOpaque: Boolean,
        baseRgb: Int,
    ): Boolean {
      val candidateIndex = indexOf(x, y, z)
      if (!visible[candidateIndex] || visited[candidateIndex] || !stretchable[candidateIndex])
          return false
      if (snapshot.getBlockEntity(x, y, z) != null) return false

      return when (policy) {
        MergePolicy.EXACT -> snapshot.get(x, y, z) == baseBlock
        MergePolicy.SIMILAR_COLOR ->
            opaque[candidateIndex] == baseOpaque &&
                colorDistSq(baseRgb, mapRgb!![candidateIndex]) <= SIMILAR_COLOR_DIST_SQ
        MergePolicy.ANY_SOLID -> opaque[candidateIndex] == baseOpaque
      }
    }
  }

  // 巨大範囲の簡易サンプリング
  fun sampleHugeShell(sx: Int, sy: Int, sz: Int, maxBoxes: Int, sampler: BlockSampler): MeshResult =
      HugeShellSampler.sample(sx, sy, sz, maxBoxes, sampler)

  // 角・辺・面を優先して間引く
  fun decimate(boxes: List<MergedBox>, limit: Int): List<MergedBox> =
      MeshDecimator.decimate(boxes, limit)

  fun spatialHash(x: Int, y: Int, z: Int): Int = MeshDecimator.spatialHash(x, y, z)

  fun mesh(snapshot: BlockSnapshot, maxBoxes: Int, maxRawBoxes: Int): MeshResult {
    val sizeX = snapshot.sizeX
    val sizeY = snapshot.sizeY
    val sizeZ = snapshot.sizeZ
    val total = sizeX * sizeY * sizeZ
    if (total <= 0 || snapshot.isHugeSampled) return MeshResult.EMPTY

    val nonAir = BooleanArray(total)
    val opaque = BooleanArray(total)
    val stretchable = BooleanArray(total)
    for (y in 0 until sizeY) {
      for (z in 0 until sizeZ) {
        val rowStart = (y * sizeZ + z) * sizeX
        for (x in 0 until sizeX) {
          val material = snapshot.get(x, y, z).material
          if (!material.isAir) {
            val index = rowStart + x
            nonAir[index] = true
            opaque[index] = material.isOccluding
            stretchable[index] = isStretchable(material)
          }
        }
      }
    }

    val visible = computeVisible(nonAir, opaque, sizeX, sizeY, sizeZ)
    val outerAxes = computeOuterAxes(nonAir, sizeX, sizeY, sizeZ)
    val rawCap = maxOf(maxBoxes, maxRawBoxes)

    // 1. まずは完全一致でまとめる
    val exact =
        runPass(snapshot, visible, opaque, stretchable, outerAxes, null, MergePolicy.EXACT, rawCap)
    if (exact.size <= maxBoxes) return MeshResult(exact, exact.size, false)

    // 2a. 多すぎたら似た色同士でまとめる
    val mapRgb = IntArray(total)
    for (y in 0 until sizeY) {
      for (z in 0 until sizeZ) {
        val rowStart = (y * sizeZ + z) * sizeX
        for (x in 0 until sizeX) {
          val index = rowStart + x
          if (visible[index] && stretchable[index]) {
            mapRgb[index] = snapshot.get(x, y, z).mapColor.asRGB()
          }
        }
      }
    }
    val similar =
        runPass(
            snapshot,
            visible,
            opaque,
            stretchable,
            outerAxes,
            mapRgb,
            MergePolicy.SIMILAR_COLOR,
            rawCap,
        )
    if (similar.size <= maxBoxes) return MeshResult(similar, exact.size, true)

    // 2b. まだ多かったら不透明/半透明が同じものでまとめる
    val coalesced =
        runPass(
            snapshot,
            visible,
            opaque,
            stretchable,
            outerAxes,
            mapRgb,
            MergePolicy.ANY_SOLID,
            rawCap,
        )
    if (coalesced.size <= maxBoxes) return MeshResult(coalesced, exact.size, true)

    // 3. それでも多ければ間引く
    return MeshResult(MeshDecimator.decimate(coalesced, maxBoxes), exact.size, true)
  }

  private fun runPass(
      snapshot: BlockSnapshot,
      visible: BooleanArray,
      opaque: BooleanArray,
      stretchable: BooleanArray,
      outerAxes: ByteArray,
      mapRgb: IntArray?,
      policy: MergePolicy,
      rawCap: Int,
  ): List<MergedBox> {
    val context =
        MergeContext(
            snapshot = snapshot,
            visible = visible,
            opaque = opaque,
            stretchable = stretchable,
            outerAxes = outerAxes,
            mapRgb = mapRgb,
            policy = policy,
            visited = BooleanArray(snapshot.sizeX * snapshot.sizeY * snapshot.sizeZ),
        )
    val boxes = ArrayList<MergedBox>()

    outerLoop@ for (y in 0 until context.sizeY) {
      for (z in 0 until context.sizeZ) {
        for (x in 0 until context.sizeX) {
          val index = context.indexOf(x, y, z)
          if (!context.visible[index] || context.visited[index]) continue

          val baseBlock = snapshot.get(x, y, z)
          val blockEntityTag = snapshot.getBlockEntity(x, y, z)
          if (blockEntityTag != null || !context.stretchable[index]) {
            context.visited[index] = true
            boxes.add(MergedBox(x, y, z, 1, 1, 1, baseBlock, blockEntityTag, outerAxes[index]))
            if (boxes.size >= rawCap) break@outerLoop
            continue
          }

          val baseOpaque = context.opaque[index]
          val baseRgb = context.mapRgb?.get(index) ?: 0

          val width = measureWidth(context, x, y, z, baseBlock, baseOpaque, baseRgb)
          val depth = measureDepth(context, x, y, z, width, baseBlock, baseOpaque, baseRgb)
          val height = measureHeight(context, x, y, z, width, depth, baseBlock, baseOpaque, baseRgb)

          var maxProminence: Byte = 0
          var hasMixedBlocks = false
          for (dy in 0 until height) {
            for (dz in 0 until depth) {
              for (dx in 0 until width) {
                val cellIndex = context.indexOf(x + dx, y + dy, z + dz)
                context.visited[cellIndex] = true
                if (outerAxes[cellIndex] > maxProminence) maxProminence = outerAxes[cellIndex]
                if (
                    policy != MergePolicy.EXACT &&
                        !hasMixedBlocks &&
                        snapshot.get(x + dx, y + dy, z + dz) != baseBlock
                ) {
                  hasMixedBlocks = true
                }
              }
            }
          }

          val representative =
              if (hasMixedBlocks) pickDominantBlock(snapshot, x, y, z, width, height, depth)
              else baseBlock
          boxes.add(MergedBox(x, y, z, width, height, depth, representative, null, maxProminence))
          if (boxes.size >= rawCap) break@outerLoop
        }
      }
    }
    return boxes
  }

  private fun measureWidth(
      context: MergeContext,
      startX: Int,
      startY: Int,
      startZ: Int,
      baseBlock: BlockData,
      baseOpaque: Boolean,
      baseRgb: Int,
  ): Int {
    var width = 1
    while (
        startX + width < context.sizeX &&
            context.canMerge(startX + width, startY, startZ, baseBlock, baseOpaque, baseRgb)
    ) {
      width++
    }
    return width
  }

  private fun measureDepth(
      context: MergeContext,
      startX: Int,
      startY: Int,
      startZ: Int,
      width: Int,
      baseBlock: BlockData,
      baseOpaque: Boolean,
      baseRgb: Int,
  ): Int {
    var depth = 1
    while (startZ + depth < context.sizeZ) {
      for (dx in 0 until width) {
        if (
            !context.canMerge(startX + dx, startY, startZ + depth, baseBlock, baseOpaque, baseRgb)
        ) {
          return depth
        }
      }
      depth++
    }
    return depth
  }

  private fun measureHeight(
      context: MergeContext,
      startX: Int,
      startY: Int,
      startZ: Int,
      width: Int,
      depth: Int,
      baseBlock: BlockData,
      baseOpaque: Boolean,
      baseRgb: Int,
  ): Int {
    var height = 1
    while (startY + height < context.sizeY) {
      for (dz in 0 until depth) {
        for (dx in 0 until width) {
          if (
              !context.canMerge(
                  startX + dx,
                  startY + height,
                  startZ + dz,
                  baseBlock,
                  baseOpaque,
                  baseRgb,
              )
          ) {
            return height
          }
        }
      }
      height++
    }
    return height
  }

  private fun computeVisible(
      nonAir: BooleanArray,
      opaque: BooleanArray,
      sizeX: Int,
      sizeY: Int,
      sizeZ: Int,
  ): BooleanArray {
    val visible = BooleanArray(sizeX * sizeY * sizeZ)
    val yStride = sizeX * sizeZ
    for (y in 0 until sizeY) {
      for (z in 0 until sizeZ) {
        val rowStart = (y * sizeZ + z) * sizeX
        for (x in 0 until sizeX) {
          val index = rowStart + x
          if (!nonAir[index]) continue
          val hiddenByNeighbors =
              x > 0 &&
                  x + 1 < sizeX &&
                  y > 0 &&
                  y + 1 < sizeY &&
                  z > 0 &&
                  z + 1 < sizeZ &&
                  opaque[index - 1] &&
                  opaque[index + 1] &&
                  opaque[index - sizeX] &&
                  opaque[index + sizeX] &&
                  opaque[index - yStride] &&
                  opaque[index + yStride]
          if (!hiddenByNeighbors) visible[index] = true
        }
      }
    }
    return visible
  }

  // X/Y/Z の何軸で一番外側にあるか（0..3）を数える
  private fun computeOuterAxes(
      nonAir: BooleanArray,
      sizeX: Int,
      sizeY: Int,
      sizeZ: Int,
  ): ByteArray {
    val outer = ByteArray(sizeX * sizeY * sizeZ)
    // X 端
    for (y in 0 until sizeY) {
      for (z in 0 until sizeZ) {
        val rowStart = (y * sizeZ + z) * sizeX
        val first = (0 until sizeX).firstOrNull { nonAir[rowStart + it] } ?: continue
        outer[rowStart + first]++
        val last = (sizeX - 1 downTo first).first { nonAir[rowStart + it] }
        if (last > first) outer[rowStart + last]++
      }
    }
    // Y 端
    for (z in 0 until sizeZ) {
      for (x in 0 until sizeX) {
        val first =
            (0 until sizeY).firstOrNull { nonAir[indexOf(x, it, z, sizeX, sizeZ)] } ?: continue
        outer[indexOf(x, first, z, sizeX, sizeZ)]++
        val last = (sizeY - 1 downTo first).first { nonAir[indexOf(x, it, z, sizeX, sizeZ)] }
        if (last > first) outer[indexOf(x, last, z, sizeX, sizeZ)]++
      }
    }
    // Z 端
    for (y in 0 until sizeY) {
      for (x in 0 until sizeX) {
        val first =
            (0 until sizeZ).firstOrNull { nonAir[indexOf(x, y, it, sizeX, sizeZ)] } ?: continue
        outer[indexOf(x, y, first, sizeX, sizeZ)]++
        val last = (sizeZ - 1 downTo first).first { nonAir[indexOf(x, y, it, sizeX, sizeZ)] }
        if (last > first) outer[indexOf(x, y, last, sizeX, sizeZ)]++
      }
    }
    return outer
  }

  private fun pickDominantBlock(
      snapshot: BlockSnapshot,
      startX: Int,
      startY: Int,
      startZ: Int,
      width: Int,
      height: Int,
      depth: Int,
  ): BlockData {
    val counts = HashMap<BlockData, Int>()
    var dominant = snapshot.get(startX, startY, startZ)
    var dominantCount = 0
    val stepX = maxOf(1, width / 4)
    val stepY = maxOf(1, height / 4)
    val stepZ = maxOf(1, depth / 4)

    for (dy in 0 until height step stepY) {
      for (dz in 0 until depth step stepZ) {
        for (dx in 0 until width step stepX) {
          val blockData = snapshot.get(startX + dx, startY + dy, startZ + dz)
          val count = counts.merge(blockData, 1, Int::plus) ?: 1
          if (count > dominantCount) {
            dominantCount = count
            dominant = blockData
          }
        }
      }
    }
    return dominant
  }

  private fun colorDistSq(rgb1: Int, rgb2: Int): Int {
    val dr = ((rgb1 shr 16) and 0xFF) - ((rgb2 shr 16) and 0xFF)
    val dg = ((rgb1 shr 8) and 0xFF) - ((rgb2 shr 8) and 0xFF)
    val db = (rgb1 and 0xFF) - (rgb2 and 0xFF)
    return dr * dr + dg * dg + db * db
  }

  private fun indexOf(x: Int, y: Int, z: Int, sizeX: Int, sizeZ: Int): Int =
      (y * sizeZ + z) * sizeX + x

  private fun isStretchable(material: Material): Boolean {
    if (!material.isBlock || material.isAir) return false
    if (material.isOccluding) return true
    val name = material.name
    return (name.endsWith("GLASS") && !name.endsWith("GLASS_PANE")) ||
        name.endsWith("ICE") ||
        name.endsWith("LEAVES") ||
        material == Material.SLIME_BLOCK ||
        material == Material.HONEY_BLOCK
  }
}
