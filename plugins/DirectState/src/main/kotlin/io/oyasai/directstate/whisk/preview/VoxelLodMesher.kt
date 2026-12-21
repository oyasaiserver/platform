package io.oyasai.directstate.whisk.preview

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.block.data.BlockData

// 上限超過時に「穴あき間引き」ではなく、解像度を落とした粗視化グリッド（LOD）＋ Greedy Merge で隙間なく描画する
internal object VoxelLodMesher {
  private const val SIMILAR_COLOR_DIST_SQ = 45 * 45
  private const val LOOSE_COLOR_DIST_SQ = 60 * 60
  private const val MAX_RASTER_CELLS = 32_768L

  // 地図色と実際のテクスチャ色が素直に一致するフルブロックのみをフォールバックパレットに使う
  private val paletteMaterials =
      listOf(
          Material.WHITE_CONCRETE,
          Material.LIGHT_GRAY_CONCRETE,
          Material.GRAY_CONCRETE,
          Material.BLACK_CONCRETE,
          Material.BROWN_CONCRETE,
          Material.RED_CONCRETE,
          Material.ORANGE_CONCRETE,
          Material.YELLOW_CONCRETE,
          Material.LIME_CONCRETE,
          Material.GREEN_CONCRETE,
          Material.CYAN_CONCRETE,
          Material.LIGHT_BLUE_CONCRETE,
          Material.BLUE_CONCRETE,
          Material.PURPLE_CONCRETE,
          Material.MAGENTA_CONCRETE,
          Material.PINK_CONCRETE,
          Material.STONE,
          Material.SMOOTH_STONE,
          Material.QUARTZ_BLOCK,
          Material.DEEPSLATE,
      )

  private data class PaletteEntry(val data: BlockData, val rgb: Int)

  @Volatile private var cachedServer: Any? = null

  @Volatile private var cachedPalette: List<PaletteEntry>? = null

  private val materialToFullBlockCache = ConcurrentHashMap<Material, BlockData>()
  private val rgbToFullBlockCache = ConcurrentHashMap<Int, BlockData>()

  // 粗視化された 3D ボクセルグリッド（各軸のセルサイズを独立管理し、1軸ずつ滑らかに縮小できる）
  internal class VoxelGrid(
      val originX: Int,
      val originY: Int,
      val originZ: Int,
      val sizeX: Int,
      val sizeY: Int,
      val sizeZ: Int,
      val cellX: Int,
      val cellY: Int,
      val cellZ: Int,
      val gx: Int,
      val gy: Int,
      val gz: Int,
      val blocks: Array<BlockData?>,
      val opaque: BooleanArray,
      val mapRgb: IntArray,
  ) {
    fun indexOf(cx: Int, cy: Int, cz: Int): Int = (cy * gz + cz) * gx + cx

    // 現在のグリッドから maxBoxes 以下になるまで、色分けを保ちつつ 1 軸ずつ粗視化しながら Greedy Merge する
    fun meshWithinLimit(maxBoxes: Int): List<GreedyMesher.MergedBox> {
      if (maxBoxes <= 0) return emptyList()
      var current = this
      while (true) {
        val similar =
            current.greedyMerge(maxColorDistSq = SIMILAR_COLOR_DIST_SQ, maxBoxes = maxBoxes)
        if (similar != null) return similar

        val loose = current.greedyMerge(maxColorDistSq = LOOSE_COLOR_DIST_SQ, maxBoxes = maxBoxes)
        if (loose != null) return loose

        if (current.gx <= 1 && current.gy <= 1 && current.gz <= 1) {
          return current.greedyMerge(maxColorDistSq = Int.MAX_VALUE, maxBoxes = Int.MAX_VALUE)
              ?: emptyList()
        }
        current = current.downsampleSingleAxis()
      }
    }

    // 解像度に最も余裕のある 1 軸だけを 2 倍に粗視化する（全軸 1/8 に急落させず予算を使い切る）
    fun downsampleSingleAxis(): VoxelGrid {
      // セルサイズが小さく、かつグリッド数が多い軸を優先して選ぶ
      val scoreX = if (gx > 1) gx.toDouble() / cellX else -1.0
      val scoreY = if (gy > 1) gy.toDouble() / cellY else -1.0
      val scoreZ = if (gz > 1) gz.toDouble() / cellZ else -1.0
      return when {
        scoreX >= scoreY && scoreX >= scoreZ -> downsample(2, 1, 1)
        scoreY >= scoreX && scoreY >= scoreZ -> downsample(1, 2, 1)
        else -> downsample(1, 1, 2)
      }
    }

    // グリッドを (fx, fy, fz) 倍に粗視化する（メモリ上で完結）
    fun downsample(fx: Int, fy: Int, fz: Int): VoxelGrid {
      val ngx = (gx + fx - 1) / fx
      val ngy = (gy + fy - 1) / fy
      val ngz = (gz + fz - 1) / fz
      val total = ngx * ngy * ngz
      val newBlocks = arrayOfNulls<BlockData>(total)
      val newOpaque = BooleanArray(total)
      val newRgb = IntArray(total)

      val counts = HashMap<BlockData, Int>()
      for (ny in 0 until ngy) {
        val y0 = ny * fy
        val y1 = minOf(gy, y0 + fy)
        for (nz in 0 until ngz) {
          val z0 = nz * fz
          val z1 = minOf(gz, z0 + fz)
          for (nx in 0 until ngx) {
            val x0 = nx * fx
            val x1 = minOf(gx, x0 + fx)

            var bestBlock: BlockData? = null
            var bestCount = 0
            var bestOpaque = false
            var bestRgb = 0
            counts.clear()

            for (cy in y0 until y1) {
              for (cz in z0 until z1) {
                val rowStart = (cy * gz + cz) * gx
                for (cx in x0 until x1) {
                  val idx = rowStart + cx
                  val block = blocks[idx] ?: continue
                  val count = (counts[block] ?: 0) + 1
                  counts[block] = count
                  val isOp = opaque[idx]
                  if (count > bestCount || (count == bestCount && isOp && !bestOpaque)) {
                    bestCount = count
                    bestBlock = block
                    bestOpaque = isOp
                    bestRgb = mapRgb[idx]
                  }
                }
              }
            }

            val chosen = bestBlock ?: continue
            val outIdx = (ny * ngz + nz) * ngx + nx
            newBlocks[outIdx] = chosen
            newOpaque[outIdx] = bestOpaque
            newRgb[outIdx] = bestRgb
          }
        }
      }

      return VoxelGrid(
          originX = originX,
          originY = originY,
          originZ = originZ,
          sizeX = sizeX,
          sizeY = sizeY,
          sizeZ = sizeZ,
          cellX = cellX * fx,
          cellY = cellY * fy,
          cellZ = cellZ * fz,
          gx = ngx,
          gy = ngy,
          gz = ngz,
          blocks = newBlocks,
          opaque = newOpaque,
          mapRgb = newRgb,
      )
    }

    // 表面カリング + Greedy Merge（maxBoxes を超えたら null で早期打ち切り）
    fun greedyMerge(maxColorDistSq: Int, maxBoxes: Int): List<GreedyMesher.MergedBox>? {
      val total = gx * gy * gz
      val visible = computeVisible()
      val visited = BooleanArray(total)
      val boxes = ArrayList<GreedyMesher.MergedBox>()

      for (cy in 0 until gy) {
        for (cz in 0 until gz) {
          for (cx in 0 until gx) {
            val idx = indexOf(cx, cy, cz)
            if (!visible[idx] || visited[idx]) continue
            val baseBlock = blocks[idx] ?: continue
            val baseOpaque = opaque[idx]
            val baseRgb = mapRgb[idx]

            var width = 1
            while (
                cx + width < gx &&
                    canMerge(
                        cx + width,
                        cy,
                        cz,
                        visible,
                        visited,
                        baseOpaque,
                        baseRgb,
                        maxColorDistSq,
                    )
            ) {
              width++
            }

            var depth = 1
            depthLoop@ while (cz + depth < gz) {
              for (dx in 0 until width) {
                if (
                    !canMerge(
                        cx + dx,
                        cy,
                        cz + depth,
                        visible,
                        visited,
                        baseOpaque,
                        baseRgb,
                        maxColorDistSq,
                    )
                ) {
                  break@depthLoop
                }
              }
              depth++
            }

            var height = 1
            heightLoop@ while (cy + height < gy) {
              for (dz in 0 until depth) {
                for (dx in 0 until width) {
                  if (
                      !canMerge(
                          cx + dx,
                          cy + height,
                          cz + dz,
                          visible,
                          visited,
                          baseOpaque,
                          baseRgb,
                          maxColorDistSq,
                      )
                  ) {
                    break@heightLoop
                  }
                }
              }
              height++
            }

            var hasMixed = false
            for (dy in 0 until height) {
              for (dz in 0 until depth) {
                for (dx in 0 until width) {
                  val cellIdx = indexOf(cx + dx, cy + dy, cz + dz)
                  visited[cellIdx] = true
                  if (!hasMixed && blocks[cellIdx] != baseBlock) {
                    hasMixed = true
                  }
                }
              }
            }

            val representative =
                if (hasMixed) pickDominantCellBlock(cx, cy, cz, width, height, depth) else baseBlock
            val rx = cx * cellX
            val ry = cy * cellY
            val rz = cz * cellZ
            val sx = minOf(sizeX, (cx + width) * cellX) - rx
            val sy = minOf(sizeY, (cy + height) * cellY) - ry
            val sz = minOf(sizeZ, (cz + depth) * cellZ) - rz

            if (sx > 0 && sy > 0 && sz > 0) {
              boxes.add(
                  GreedyMesher.MergedBox(
                      x = originX + rx,
                      y = originY + ry,
                      z = originZ + rz,
                      sx = sx,
                      sy = sy,
                      sz = sz,
                      data = representative,
                      blockEntityTag = null,
                      prominence = 1,
                  ),
              )
              if (boxes.size > maxBoxes) return null
            }
          }
        }
      }
      return boxes
    }

    private fun computeVisible(): BooleanArray {
      val visible = BooleanArray(gx * gy * gz)
      val yStride = gx * gz
      for (cy in 0 until gy) {
        for (cz in 0 until gz) {
          val rowStart = (cy * gz + cz) * gx
          for (cx in 0 until gx) {
            val idx = rowStart + cx
            if (blocks[idx] == null) continue
            val hidden =
                cx > 0 &&
                    cx + 1 < gx &&
                    cy > 0 &&
                    cy + 1 < gy &&
                    cz > 0 &&
                    cz + 1 < gz &&
                    opaque[idx - 1] &&
                    opaque[idx + 1] &&
                    opaque[idx - gx] &&
                    opaque[idx + gx] &&
                    opaque[idx - yStride] &&
                    opaque[idx + yStride]
            if (!hidden) visible[idx] = true
          }
        }
      }
      return visible
    }

    private fun canMerge(
        cx: Int,
        cy: Int,
        cz: Int,
        visible: BooleanArray,
        visited: BooleanArray,
        baseOpaque: Boolean,
        baseRgb: Int,
        maxColorDistSq: Int,
    ): Boolean {
      val idx = indexOf(cx, cy, cz)
      if (!visible[idx] || visited[idx]) return false
      if (opaque[idx] != baseOpaque) return false
      return maxColorDistSq == Int.MAX_VALUE || colorDistSq(baseRgb, mapRgb[idx]) <= maxColorDistSq
    }

    private fun pickDominantCellBlock(
        startX: Int,
        startY: Int,
        startZ: Int,
        width: Int,
        height: Int,
        depth: Int,
    ): BlockData {
      val counts = HashMap<BlockData, Int>()
      var dominant = blocks[indexOf(startX, startY, startZ)]!!
      var dominantCount = 0
      val stepX = maxOf(1, width / 4)
      val stepY = maxOf(1, height / 4)
      val stepZ = maxOf(1, depth / 4)

      for (dy in 0 until height step stepY) {
        for (dz in 0 until depth step stepZ) {
          for (dx in 0 until width step stepX) {
            val block = blocks[indexOf(startX + dx, startY + dy, startZ + dz)] ?: continue
            val count = counts.merge(block, 1, Int::plus) ?: 1
            if (count > dominantCount) {
              dominantCount = count
              dominant = block
            }
          }
        }
      }
      return dominant
    }
  }

  // BlockSnapshot から LOD 粗視化メッシュを生成する（cellSize = 2 → 3 → 以降は 1 軸ずつ縮小）
  fun meshSnapshotLod(
      snapshot: BlockSnapshot,
      nonAir: BooleanArray,
      opaque: BooleanArray,
      stretchable: BooleanArray,
      mapRgb: IntArray,
      maxBoxes: Int,
  ): List<GreedyMesher.MergedBox> {
    if (maxBoxes <= 0) return emptyList()

    val grid2 = buildFromSnapshot(snapshot, nonAir, opaque, stretchable, mapRgb, cellSize = 2)
    grid2.greedyMerge(maxColorDistSq = SIMILAR_COLOR_DIST_SQ, maxBoxes = maxBoxes)?.let {
      return it
    }
    grid2.greedyMerge(maxColorDistSq = LOOSE_COLOR_DIST_SQ, maxBoxes = maxBoxes)?.let {
      return it
    }

    val maxDim = maxOf(snapshot.sizeX, maxOf(snapshot.sizeY, snapshot.sizeZ))
    if (maxDim >= 3) {
      val grid3 = buildFromSnapshot(snapshot, nonAir, opaque, stretchable, mapRgb, cellSize = 3)
      grid3.greedyMerge(maxColorDistSq = SIMILAR_COLOR_DIST_SQ, maxBoxes = maxBoxes)?.let {
        return it
      }
      grid3.greedyMerge(maxColorDistSq = LOOSE_COLOR_DIST_SQ, maxBoxes = maxBoxes)?.let {
        return it
      }
      return grid3.downsampleSingleAxis().meshWithinLimit(maxBoxes)
    }

    return grid2.downsampleSingleAxis().meshWithinLimit(maxBoxes)
  }

  // 既存の MergedBox リストから、limit 以下になるように LOD 粗視化で縮小する（スタック時など）
  fun meshBoxesLod(boxes: List<GreedyMesher.MergedBox>, limit: Int): List<GreedyMesher.MergedBox> {
    if (limit <= 0 || boxes.isEmpty()) return emptyList()
    if (boxes.size <= limit) return boxes

    var minX = Int.MAX_VALUE
    var minY = Int.MAX_VALUE
    var minZ = Int.MAX_VALUE
    var maxX = Int.MIN_VALUE
    var maxY = Int.MIN_VALUE
    var maxZ = Int.MIN_VALUE
    for (box in boxes) {
      if (box.x < minX) minX = box.x
      if (box.y < minY) minY = box.y
      if (box.z < minZ) minZ = box.z
      if (box.x + box.sx > maxX) maxX = box.x + box.sx
      if (box.y + box.sy > maxY) maxY = box.y + box.sy
      if (box.z + box.sz > maxZ) maxZ = box.z + box.sz
    }

    val sizeX = maxX - minX
    val sizeY = maxY - minY
    val sizeZ = maxZ - minZ
    if (sizeX <= 0 || sizeY <= 0 || sizeZ <= 0) return emptyList()

    if (limit == 1) {
      val dominant = pickDominantFromBoxes(boxes)
      return listOf(
          GreedyMesher.MergedBox(
              x = minX,
              y = minY,
              z = minZ,
              sx = sizeX,
              sy = sizeY,
              sz = sizeZ,
              data = resolveFullBlock(dominant),
              blockEntityTag = null,
              prominence = 3,
          ),
      )
    }

    val volume = sizeX.toLong() * sizeY.toLong() * sizeZ.toLong()
    var cellSize =
        maxOf(2, ceil(Math.cbrt(volume.toDouble() / MAX_RASTER_CELLS.toDouble())).toInt())
    while (gridCellCount(sizeX, sizeY, sizeZ, cellSize) > MAX_RASTER_CELLS) {
      cellSize++
    }

    val gx = (sizeX + cellSize - 1) / cellSize
    val gy = (sizeY + cellSize - 1) / cellSize
    val gz = (sizeZ + cellSize - 1) / cellSize
    val total = gx * gy * gz
    val gridBlocks = arrayOfNulls<BlockData>(total)
    val gridOpaque = BooleanArray(total)
    val gridRgb = IntArray(total)
    val bestScore = IntArray(total)

    for (box in boxes) {
      val fullData = resolveFullBlock(box.data)
      val isOpaque = fullData.material.isOccluding
      val rgb = safeMapRgb(box.data)
      val score = box.volume * 2 + if (isOpaque) 1 else 0

      val cx0 = (box.x - minX) / cellSize
      val cy0 = (box.y - minY) / cellSize
      val cz0 = (box.z - minZ) / cellSize
      val cx1 = (box.x + box.sx - 1 - minX) / cellSize
      val cy1 = (box.y + box.sy - 1 - minY) / cellSize
      val cz1 = (box.z + box.sz - 1 - minZ) / cellSize

      for (cy in cy0..cy1) {
        for (cz in cz0..cz1) {
          val rowStart = (cy * gz + cz) * gx
          for (cx in cx0..cx1) {
            val idx = rowStart + cx
            if (gridBlocks[idx] == null || score > bestScore[idx]) {
              gridBlocks[idx] = fullData
              gridOpaque[idx] = isOpaque
              gridRgb[idx] = rgb
              bestScore[idx] = score
            }
          }
        }
      }
    }

    val grid =
        VoxelGrid(
            originX = minX,
            originY = minY,
            originZ = minZ,
            sizeX = sizeX,
            sizeY = sizeY,
            sizeZ = sizeZ,
            cellX = cellSize,
            cellY = cellSize,
            cellZ = cellSize,
            gx = gx,
            gy = gy,
            gz = gz,
            blocks = gridBlocks,
            opaque = gridOpaque,
            mapRgb = gridRgb,
        )
    return grid.meshWithinLimit(limit)
  }

  // 非フルブロック（階段・ハーフ・フェンス・ガラス板等）を元の素材や色味に最も近いフルブロックに変換する
  fun resolveFullBlock(blockData: BlockData): BlockData {
    val material = blockData.material
    if (GreedyMesher.isStretchable(material)) return blockData
    ensureServerCacheValid()

    materialToFullBlockCache[material]?.let {
      return it
    }

    // 1. ガラス板・階段・ハーフ・壁・フェンス等の素材名から対応するフルブロックを直接引く
    val direct = resolveByMaterialName(material)
    if (direct != null) {
      materialToFullBlockCache[material] = direct
      return direct
    }

    // 2. 名前から解決できない装飾ブロックは色味の近いフルブロックパレットに近似する
    val palette = getOrInitPalette()
    if (palette.isEmpty()) return blockData
    val rgb = safeMapRgb(blockData)
    val resolved =
        rgbToFullBlockCache.computeIfAbsent(rgb) { targetRgb ->
          var best = palette[0]
          var bestDist = colorDistSq(targetRgb, best.rgb)
          for (i in 1 until palette.size) {
            val entry = palette[i]
            val dist = colorDistSq(targetRgb, entry.rgb)
            if (dist < bestDist) {
              bestDist = dist
              best = entry
            }
          }
          best.data
        }
    materialToFullBlockCache[material] = resolved
    return resolved
  }

  private fun resolveByMaterialName(material: Material): BlockData? {
    val name = material.name
    // ガラス板は対応するガラスブロックへ
    if (name.endsWith("GLASS_PANE")) {
      return createBlockDataIfStretchable(name.removeSuffix("_PANE"))
    }
    // 階段・ハーフ・壁・フェンス・トラップドア・ドア・感圧板・ボタン等からベース素材名を推測
    val suffixes =
        arrayOf(
            "_STAIRS",
            "_SLAB",
            "_WALL",
            "_FENCE_GATE",
            "_FENCE",
            "_TRAPDOOR",
            "_DOOR",
            "_PRESSURE_PLATE",
            "_BUTTON",
            "_CARPET",
        )
    val base =
        suffixes.firstOrNull { name.endsWith(it) }?.let { name.removeSuffix(it) } ?: return null
    val candidates =
        arrayOf(
            base,
            "${base}S",
            "${base}_BLOCK",
            "${base}_PLANKS",
            "${base}_WOOL",
            "${base}_BRICKS",
        )
    for (candidate in candidates) {
      createBlockDataIfStretchable(candidate)?.let {
        return it
      }
    }
    return null
  }

  private fun createBlockDataIfStretchable(materialName: String): BlockData? {
    val mat = Material.matchMaterial(materialName) ?: return null
    if (!GreedyMesher.isStretchable(mat)) return null
    return try {
      Bukkit.createBlockData(mat)
    } catch (_: Throwable) {
      null
    }
  }

  fun safeMapRgb(blockData: BlockData): Int =
      try {
        blockData.mapColor.asRGB()
      } catch (_: Throwable) {
        (blockData.material.ordinal * 0x45D9F3B) and 0xFFFFFF
      }

  fun colorDistSq(rgb1: Int, rgb2: Int): Int {
    val dr = ((rgb1 shr 16) and 0xFF) - ((rgb2 shr 16) and 0xFF)
    val dg = ((rgb1 shr 8) and 0xFF) - ((rgb2 shr 8) and 0xFF)
    val db = (rgb1 and 0xFF) - (rgb2 and 0xFF)
    return dr * dr + dg * dg + db * db
  }

  fun gridCellCount(sizeX: Int, sizeY: Int, sizeZ: Int, cellSize: Int): Long {
    val gx = ((sizeX + cellSize - 1) / cellSize).toLong()
    val gy = ((sizeY + cellSize - 1) / cellSize).toLong()
    val gz = ((sizeZ + cellSize - 1) / cellSize).toLong()
    return gx * gy * gz
  }

  private fun buildFromSnapshot(
      snapshot: BlockSnapshot,
      nonAir: BooleanArray,
      opaque: BooleanArray,
      stretchable: BooleanArray,
      mapRgb: IntArray,
      cellSize: Int,
  ): VoxelGrid {
    val sizeX = snapshot.sizeX
    val sizeY = snapshot.sizeY
    val sizeZ = snapshot.sizeZ
    val gx = (sizeX + cellSize - 1) / cellSize
    val gy = (sizeY + cellSize - 1) / cellSize
    val gz = (sizeZ + cellSize - 1) / cellSize
    val total = gx * gy * gz
    val gridBlocks = arrayOfNulls<BlockData>(total)
    val gridOpaque = BooleanArray(total)
    val gridRgb = IntArray(total)

    val counts = HashMap<BlockData, Int>()
    for (cy in 0 until gy) {
      val y0 = cy * cellSize
      val y1 = minOf(sizeY, y0 + cellSize)
      for (cz in 0 until gz) {
        val z0 = cz * cellSize
        val z1 = minOf(sizeZ, z0 + cellSize)
        for (cx in 0 until gx) {
          val x0 = cx * cellSize
          val x1 = minOf(sizeX, x0 + cellSize)

          var bestBlock: BlockData? = null
          var bestCount = 0
          var bestOpaque = false
          var bestRgb = 0
          counts.clear()

          for (y in y0 until y1) {
            for (z in z0 until z1) {
              val rowStart = (y * sizeZ + z) * sizeX
              for (x in x0 until x1) {
                val idx = rowStart + x
                if (!nonAir[idx]) continue
                val raw = snapshot.get(x, y, z)
                val resolved = if (stretchable[idx]) raw else resolveFullBlock(raw)
                val isOp = if (stretchable[idx]) opaque[idx] else resolved.material.isOccluding
                val count = (counts[resolved] ?: 0) + 1
                counts[resolved] = count
                if (count > bestCount || (count == bestCount && isOp && !bestOpaque)) {
                  bestCount = count
                  bestBlock = resolved
                  bestOpaque = isOp
                  bestRgb = mapRgb[idx]
                }
              }
            }
          }

          val chosen = bestBlock ?: continue
          val outIdx = (cy * gz + cz) * gx + cx
          gridBlocks[outIdx] = chosen
          gridOpaque[outIdx] = bestOpaque
          gridRgb[outIdx] = bestRgb
        }
      }
    }

    return VoxelGrid(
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
        blocks = gridBlocks,
        opaque = gridOpaque,
        mapRgb = gridRgb,
    )
  }

  private fun pickDominantFromBoxes(boxes: List<GreedyMesher.MergedBox>): BlockData {
    val weights = HashMap<BlockData, Long>()
    var dominant = boxes[0].data
    var bestWeight = -1L
    for (box in boxes) {
      val weight = (weights[box.data] ?: 0L) + box.volume.toLong()
      weights[box.data] = weight
      if (weight > bestWeight) {
        bestWeight = weight
        dominant = box.data
      }
    }
    return dominant
  }

  private fun ensureServerCacheValid() {
    val server =
        try {
          Bukkit.getServer()
        } catch (_: Throwable) {
          null
        }
    if (cachedServer !== server) {
      cachedServer = server
      cachedPalette = null
      materialToFullBlockCache.clear()
      rgbToFullBlockCache.clear()
    }
  }

  private fun getOrInitPalette(): List<PaletteEntry> {
    ensureServerCacheValid()
    cachedPalette?.let {
      return it
    }
    val entries = ArrayList<PaletteEntry>(paletteMaterials.size)
    for (material in paletteMaterials) {
      try {
        val data = Bukkit.createBlockData(material)
        entries.add(PaletteEntry(data, safeMapRgb(data)))
      } catch (_: Throwable) {
        // テスト環境等で未サポートのマテリアルはスキップ
      }
    }
    cachedPalette = entries
    return entries
  }
}
