package io.oyasai.anybuilder.carbuilder2.fallback

import io.oyasai.anybuilder.carbuilder2.CarViewPolicy
import io.oyasai.anybuilder.carbuilder2.pack.VanillaBlockTextures
import io.oyasai.anybuilder.schematic.SchematicToData
import java.util.Locale
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.bukkit.Material
import org.bukkit.block.data.BlockData
import org.bukkit.configuration.file.FileConfiguration
import org.bukkit.util.BoundingBox
import org.bukkit.util.Vector
import org.joml.Quaternionf
import org.joml.Vector3f

enum class FallbackDisplayMode(
    val configName: String,
    val targetBodyBoxes: Int,
    val minCellMeters: Double,
    val unifySolidMaterials: Boolean,
) {
  /** Exact Stage 1+2 BlockDisplay representation. */
  FULL("full", Int.MAX_VALUE, 0.0, false),
  MEDIUM("medium", Int.MAX_VALUE, 0.0, false),

  /** Adaptive voxel coarsening + 4-box octagonal wheels. */
  COMPACT("compact", 144, 0.22, false),

  /** Budget-capped coarsening + 4-box octagonal wheels. */
  LITE("lite", 40, 0.34, true);

  companion object {
    fun parse(raw: String?): FallbackDisplayMode? = entries.firstOrNull {
      it.configName.equals(raw?.trim(), ignoreCase = true)
    }
  }
}

/** One Display entry in a simplified pack-less part, supporting optional local X rotation. */
data class SimplifiedBoxEntry(
    val blockData: BlockData,
    val localTranslation: Vector,
    val scale: Vector,
    val rotation: Quaternionf = Quaternionf(),
)

/** 車体は粗いセルにまとめる。薄い外板・窓・灯火を優先し、車輪は交差する箱で近似する。 */
object CarFallbackSimplifier {
  internal var policy = CarViewPolicy()
  @Volatile var mode: FallbackDisplayMode = FallbackDisplayMode.COMPACT

  private val LAMP_IDS =
      setOf(
          "ochre_froglight",
          "verdant_froglight",
          "pearlescent_froglight",
          "lantern",
          "soul_lantern",
          "sea_lantern",
          "end_rod",
          "redstone_block",
          "red_nether_bricks",
          "red_nether_brick_slab",
          "red_nether_brick_stairs",
          "chiseled_nether_bricks",
          "orange_terracotta",
          "yellow_terracotta",
          "orange_shulker_box",
          "yellow_shulker_box",
      )

  fun reloadFromConfig(config: FileConfiguration) {
    val near = config.getDouble("fallbackDisplay.near", 32.0)
    val far = config.getDouble("fallbackDisplay.far", 40.0)
    policy = if (near > 0 && near < far && far <= 64) CarViewPolicy(near, far) else CarViewPolicy()
    val raw = config.getString("fallbackDisplay.mode", "compact")
    mode = FallbackDisplayMode.parse(raw) ?: FallbackDisplayMode.COMPACT
  }

  /**
   * Pure grid-level adaptive coarsening used both by runtime `simplifyBody` and offline benchmarks
   * / unit tests. Returns `(stride, coarseW, coarseH, coarseL, compressedBoxes)`.
   */
  internal data class CoarseGridResult(
      val stride: Int,
      val cw: Int,
      val ch: Int,
      val cl: Int,
      val boxes: List<SchematicToData.CompressedBox>,
  )

  // Count the first occupied voxel from both ends of each axis. Open windows otherwise
  // give every exposed interior partition a vote for the color of the outer panel.
  private fun exteriorVotes(
      width: Int,
      height: Int,
      length: Int,
      grid: IntArray,
      silhouette: BooleanArray? = null,
  ): ByteArray {
    val votes = ByteArray(grid.size)
    fun scan(start: Int, step: Int, count: Int) {
      var left = start
      var right = start + step * (count - 1)
      while (left <= right && grid[left] == 0) left += step
      if (left > right) return
      while (grid[right] == 0) right -= step
      if (silhouette != null && grid[left] == grid[right]) silhouette[grid[left]] = true
      votes[left]++
      votes[right]++
    }
    val layer = width * length
    for (y in 0 until height) {
      for (x in 0 until width) scan(y * layer + x * length, 1, length)
      for (z in 0 until length) scan(y * layer + z, length, width)
    }
    for (i in 0 until layer) scan(i, layer, height)
    return votes
  }

  // Side windows can be open. Keep the outer edge above the opening even when
  // a sloping pillar only exposes a single voxel per step.
  internal fun protectCabin(
      w: Int,
      h: Int,
      l: Int,
      grid: IntArray,
      decks: BooleanArray,
      keep: BooleanArray,
  ) {
    val layer = w * l
    for (y in 0 until h) {
      if (decks[y]) {
        for (i in y * layer until (y + 1) * layer) keep[grid[i]] = true
      }
      if (h >= w || l <= w || y <= h / 2 || y == h - 1) continue
      for (z in 0 until l) for (side in 0..1) {
        val step = if (side == 0) l else -l
        var i = y * layer + z + if (side == 0) 0 else (w - 1) * l
        for (x in 0 until w / 4) {
          if (grid[i] != 0) {
            val aboveGap =
                (1..min(3, y)).any { dy ->
                  val below = i - dy * layer
                  grid[below] == 0 ||
                      (z > 0 && grid[below - 1] == 0) ||
                      (z + 1 < l && grid[below + 1] == 0)
                }
            if (aboveGap) {
              for (depth in 0..3) {
                val id = grid[i + depth * step]
                if (id == 0) break
                keep[id] = true
              }
            }
            break
          }
          i += step
        }
      }
    }
  }

  internal fun selectExterior(area: IntArray): BooleanArray {
    val keep = BooleanArray(area.size)
    // Small parts have fewer boxes to absorb a missing detail.
    val percent = if (area.size <= 501) 5 else 6
    var budget = area.sum() * percent / 100
    for (id in (1 until area.size).sortedBy { area[it] }) {
      if (area[id] <= budget) budget -= area[id] else keep[id] = true
    }
    return keep
  }

  internal fun coarsenVoxelGrid(
      width: Int,
      height: Int,
      length: Int,
      grid: IntArray,
      palette: Array<String?>,
      fixWidth: Double,
      mode: FallbackDisplayMode,
      exterior: ByteArray = exteriorVotes(width, height, length, grid),
  ): CoarseGridResult {
    // A coarser grid can fragment large flat panels at cell boundaries.
    if (mode == FallbackDisplayMode.LITE) {
      val compact =
          coarsenVoxelGrid(
              width,
              height,
              length,
              grid,
              palette,
              fixWidth,
              FallbackDisplayMode.COMPACT,
              exterior,
          )
      if (compact.boxes.size <= mode.targetBodyBoxes) return compact
    }
    val opaquePal = BooleanArray(palette.size)
    val lampPal = BooleanArray(palette.size)
    val glassPal = BooleanArray(palette.size)
    for (i in 1 until palette.size) {
      val st = palette[i] ?: continue
      val id = VanillaBlockTextures.parseBlockId(st)
      val resolved = VanillaBlockTextures.resolve(st, flipX = false)
      opaquePal[i] = resolved?.isOpaqueFullCube == true
      lampPal[i] = id in LAMP_IDS
      glassPal[i] = "glass" in id
    }

    val hidden = SchematicToData.computeHiddenMask(width, height, length, grid, opaquePal)
    val minStride = max(2, (mode.minCellMeters / max(1e-4, fixWidth)).roundToInt())
    val maxStride = max(minStride, min(16, maxOf(width, height, length)))

    var lastResult: CoarseGridResult? = null
    for (stride in minStride..maxStride) {
      val res =
          coarsenOnce(
              width = width,
              height = height,
              length = length,
              grid = grid,
              hidden = hidden,
              opaquePal = opaquePal,
              lampPal = lampPal,
              glassPal = glassPal,
              stride = stride,
              unifyNonLampMinority = mode.unifySolidMaterials,
          )
      lastResult = res
      if (res.boxes.size <= mode.targetBodyBoxes) break
    }
    // Recolor after compression: changing the merge keys would also move the edges of
    // windows, wheel wells and lamps, and could force a different grid resolution.
    val result = requireNotNull(lastResult)
    val stride = result.stride
    val votes = IntArray(palette.size)
    return result.copy(
        boxes =
            result.boxes.map { b ->
              if (lampPal[b.paletteId] || glassPal[b.paletteId]) return@map b
              votes.fill(0)
              var best = b.paletteId
              val endX = min(width, (b.x + b.sizeX) * stride)
              val endY = min(height, (b.y + b.sizeY) * stride)
              val endZ = min(length, (b.z + b.sizeZ) * stride)
              for (y in b.y * stride until endY) for (x in b.x * stride until endX) {
                val row = (y * width + x) * length
                for (z in b.z * stride until endZ) {
                  val i = row + z
                  if (exterior[i].toInt() == 0) continue
                  val pid = grid[i]
                  if (lampPal[pid] || glassPal[pid]) continue
                  votes[pid] += exterior[i].toInt()
                  if (votes[pid] > votes[best]) best = pid
                }
              }
              if (votes[best] == votes[b.paletteId]) b else b.copy(paletteId = best)
            }
    )
  }

  private fun coarsenOnce(
      width: Int,
      height: Int,
      length: Int,
      grid: IntArray,
      hidden: BooleanArray,
      opaquePal: BooleanArray,
      lampPal: BooleanArray,
      glassPal: BooleanArray,
      stride: Int,
      unifyNonLampMinority: Boolean,
  ): CoarseGridResult {
    val cw = (width + stride - 1) / stride
    val ch = (height + stride - 1) / stride
    val cl = (length + stride - 1) / stride
    val cgrid = IntArray(cw * ch * cl)
    val counts = IntArray(opaquePal.size)
    val visCounts = IntArray(opaquePal.size)
    val touched = IntArray(opaquePal.size)

    for (cy in 0 until ch) {
      val y0 = cy * stride
      val y1 = min(height, y0 + stride)
      for (cx in 0 until cw) {
        val x0 = cx * stride
        val x1 = min(width, x0 + stride)
        for (cz in 0 until cl) {
          val z0 = cz * stride
          val z1 = min(length, z0 + stride)
          val cellVol = (y1 - y0) * (x1 - x0) * (z1 - z0)
          var filled = 0
          var touchedLen = 0

          for (y in y0 until y1) {
            for (x in x0 until x1) {
              val row = (y * width + x) * length
              for (z in z0 until z1) {
                val gi = row + z
                val pid = grid[gi]
                if (pid == 0) continue
                filled++
                if (counts[pid] == 0) touched[touchedLen++] = pid
                counts[pid]++
                if (!hidden[gi]) visCounts[pid]++
              }
            }
          }
          if (filled == 0) continue

          var bestLamp = 0
          var bestLampCnt = 0
          var bestGlass = 0
          var bestGlassCnt = 0
          var bestOpaqueVis = 0
          var bestOpaqueVisCnt = 0
          var bestVis = 0
          var bestVisCnt = 0
          var bestAny = 0
          var bestAnyCnt = 0

          for (ti in 0 until touchedLen) {
            val pid = touched[ti]
            val c = counts[pid]
            val vc = visCounts[pid]

            if (lampPal[pid] && c > bestLampCnt) {
              bestLamp = pid
              bestLampCnt = c
            }
            if (vc > 0 && glassPal[pid] && vc > bestGlassCnt) {
              bestGlass = pid
              bestGlassCnt = vc
            }
            if (vc > 0 && opaquePal[pid] && vc > bestOpaqueVisCnt) {
              bestOpaqueVis = pid
              bestOpaqueVisCnt = vc
            }
            if (vc > bestVisCnt) {
              bestVis = pid
              bestVisCnt = vc
            }
            if (c > bestAnyCnt) {
              bestAny = pid
              bestAnyCnt = c
            }
            counts[pid] = 0
            visCounts[pid] = 0
          }

          val chosen =
              when {
                bestLamp != 0 -> bestLamp
                bestGlass != 0 && bestGlassCnt * 3 >= bestVisCnt -> bestGlass
                // Even a single layer of sheet metal can occupy less than 30% of a cell.
                filled * max(4, stride * 2) >= cellVol ->
                    when {
                      unifyNonLampMinority && bestOpaqueVis != 0 -> bestOpaqueVis
                      bestVis != 0 -> bestVis
                      else -> bestAny
                    }
                else -> 0
              }
          cgrid[(cy * cw + cx) * cl + cz] = chosen
        }
      }
    }

    // In LITE mode, replace isolated 1-cell non-lamp/non-glass outliers surrounded by another solid
    // block so greedy compression merges into larger, cleaner panels.
    if (unifyNonLampMinority) {
      val smoothed = cgrid.copyOf()
      val dx = intArrayOf(1, -1, 0, 0, 0, 0)
      val dy = intArrayOf(0, 0, 1, -1, 0, 0)
      val dz = intArrayOf(0, 0, 0, 0, 1, -1)
      for (y in 0 until ch) {
        for (x in 0 until cw) {
          for (z in 0 until cl) {
            val idx = (y * cw + x) * cl + z
            val pid = cgrid[idx]
            if (pid == 0 || lampPal[pid] || glassPal[pid]) continue
            var sameNeighbors = 0
            var domNeighbor = 0
            var domCount = 0
            for (d in 0 until 6) {
              val nx = x + dx[d]
              val ny = y + dy[d]
              val nz = z + dz[d]
              if (nx !in 0 until cw || ny !in 0 until ch || nz !in 0 until cl) continue
              val np = cgrid[(ny * cw + nx) * cl + nz]
              if (np == pid) {
                sameNeighbors++
              } else if (np != 0 && opaquePal[np] && !lampPal[np] && !glassPal[np]) {
                counts[np]++
                if (counts[np] > domCount) {
                  domCount = counts[np]
                  domNeighbor = np
                }
              }
            }
            for (d in 0 until 6) {
              val nx = x + dx[d]
              val ny = y + dy[d]
              val nz = z + dz[d]
              if (nx in 0 until cw && ny in 0 until ch && nz in 0 until cl) {
                counts[cgrid[(ny * cw + nx) * cl + nz]] = 0
              }
            }
            if (sameNeighbors == 0 && domCount >= 2 && domNeighbor != 0) {
              smoothed[idx] = domNeighbor
            }
          }
        }
      }
      System.arraycopy(smoothed, 0, cgrid, 0, cgrid.size)
    }

    // A coarse solid next to a narrow light strip can falsely enclose it.
    val lights = IntArray(cgrid.size)
    for (i in cgrid.indices) if (lampPal[cgrid[i]]) {
      lights[i] = cgrid[i]
      cgrid[i] = 0
    }
    val boxes =
        SchematicToData.compressGrid(cw, ch, cl, cgrid, opaquePal, cullHidden = true) +
            SchematicToData.compressGrid(cw, ch, cl, lights, opaquePal, cullHidden = false)
    return CoarseGridResult(stride, cw, ch, cl, boxes)
  }

  /**
   * Simplifies a CarBuilder2 body/headlight compressed block map into a compact `BlockData` map
   * ready for `BuilderSpawnSupport.spawnBlockDisplay`.
   */
  fun simplifyBlockMap(
      source: Map<Vector, Pair<BlockData, Vector>>,
      box: BoundingBox?,
      partSize: Double,
      mode: FallbackDisplayMode,
      isHeadLight: Boolean = false,
  ): MutableMap<Vector, Pair<BlockData, Vector>> {
    if (mode == FallbackDisplayMode.FULL || source.isEmpty() || box == null) {
      return LinkedHashMap(source)
    }
    val w = max(1, box.maxX.roundToInt())
    val h = max(1, box.maxY.roundToInt())
    val l = max(1, box.maxZ.roundToInt())
    val center = box.center
    val extraY = if (isHeadLight) center.y else 0.0
    val extraZ = if (isHeadLight) center.z else 0.0

    val medium = mode == FallbackDisplayMode.MEDIUM
    val palList = ArrayList<BlockData?>()
    palList.add(null)
    val palStrList = ArrayList<String?>()
    palStrList.add(null)
    val palMap = HashMap<BlockData, Int>()
    val grid = IntArray(w * h * l)

    for ((pos, pair) in source) {
      val bd = pair.first
      val pid =
          if (medium) palList.size.also { palList.add(bd) }
          else
              palMap.getOrPut(bd) {
                val id = palList.size
                palList.add(bd)
                palStrList.add(bd.asString)
                id
              }
      val x0 = (pos.x + center.x).roundToInt().coerceIn(0, w - 1)
      val y0 = (pos.y + center.y - extraY).roundToInt().coerceIn(0, h - 1)
      val z0 = (pos.z + center.z - extraZ).roundToInt().coerceIn(0, l - 1)
      val x1 = (x0 + max(1, pair.second.x.roundToInt())).coerceAtMost(w)
      val y1 = (y0 + max(1, pair.second.y.roundToInt())).coerceAtMost(h)
      val z1 = (z0 + max(1, pair.second.z.roundToInt())).coerceAtMost(l)
      for (y in y0 until y1) {
        for (x in x0 until x1) {
          val row = (y * w + x) * l
          for (z in z0 until z1) {
            grid[row + z] = pid
          }
        }
      }
    }

    val fixWidth = partSize / max(1.0, box.maxX)
    val silhouette = if (medium) BooleanArray(source.size + 1) else null
    val exterior = exteriorVotes(w, h, l, grid, silhouette)
    if (silhouette != null) {
      // Keep the original coordinates of the boxes that carry the exterior silhouette.
      val area = IntArray(source.size + 1)
      for (i in grid.indices) area[grid[i]] += exterior[i].toInt()
      val keep = selectExterior(area)
      val decks = BooleanArray(h)
      if (h >= w && l >= 2 * w)
          for ((pos, pair) in source) {
            val size = pair.second
            val y = (pos.y + center.y).roundToInt()
            if (y in h / 3..2 * h / 3 && size.x >= w * 0.4 && size.z >= l * 0.4 && size.y <= 2) {
              for (level in max(0, y - h / 12)..min(h - 1, y + 1)) decks[level] = true
            }
          }
      protectCabin(w, h, l, grid, decks, keep)
      val result = LinkedHashMap<Vector, Pair<BlockData, Vector>>()
      source.entries.forEachIndexed { i, (pos, part) ->
        val id = VanillaBlockTextures.parseBlockId(part.first.asString)
        if (keep[i + 1] || silhouette[i + 1] || id in LAMP_IDS || "glass" in id) result[pos] = part
      }
      return result
    }
    val coarse =
        coarsenVoxelGrid(
            width = w,
            height = h,
            length = l,
            grid = grid,
            palette = palStrList.toTypedArray(),
            fixWidth = fixWidth,
            exterior = exterior,
            mode = mode,
        )

    val out = LinkedHashMap<Vector, Pair<BlockData, Vector>>(coarse.boxes.size)
    val lamp =
        BooleanArray(palList.size) { i ->
          palStrList[i]?.let { VanillaBlockTextures.parseBlockId(it) in LAMP_IDS } == true
        }
    val glass =
        BooleanArray(palList.size) { i ->
          palStrList[i]?.let { "glass" in VanillaBlockTextures.parseBlockId(it) } == true
        }
    val stride = coarse.stride
    for (b in coarse.boxes) {
      val x0 = b.x * stride
      val y0 = b.y * stride
      val z0 = b.z * stride
      val x1 = min(w, (b.x + b.sizeX) * stride)
      val y1 = min(h, (b.y + b.sizeY) * stride)
      val z1 = min(l, (b.z + b.sizeZ) * stride)
      val bd = palList[b.paletteId]?.clone() ?: continue
      // Clip the coarse shell to occupied voxels so thin panels don't fill window and wheel
      // openings.
      var minX = x1
      var minY = y1
      var minZ = z1
      var maxX = x0
      var maxY = y0
      var maxZ = z0
      for (y in y0 until y1) for (x in x0 until x1) for (z in z0 until z1) {
        if (grid[(y * w + x) * l + z] == 0) continue
        minX = min(minX, x)
        minY = min(minY, y)
        minZ = min(minZ, z)
        maxX = max(maxX, x + 1)
        maxY = max(maxY, y + 1)
        maxZ = max(maxZ, z + 1)
      }
      if (lamp[b.paletteId]) {
        // Recompress just this region at original resolution. Lamps retain their exact positions
        // and materials while the panel around them uses a single dominant color.
        val width = maxX - minX
        val height = maxY - minY
        val length = maxZ - minZ
        val panel = IntArray(width * height * length)
        val counts = IntArray(lamp.size)
        val outerCounts = IntArray(lamp.size)
        var dominant = 0
        var outer = 0
        var cursor = 0
        for (y in minY until maxY) for (x in minX until maxX) for (z in minZ until maxZ) {
          val pid = grid[(y * w + x) * l + z]
          panel[cursor] = pid
          if (pid != 0 && !lamp[pid] && !glass[pid]) {
            counts[pid]++
            if (counts[pid] > counts[dominant]) dominant = pid
            outerCounts[pid] += exterior[(y * w + x) * l + z].toInt()
            if (outerCounts[pid] > outerCounts[outer]) outer = pid
          }
          cursor++
        }
        // Don't turn an opaque lamp surround into a window (or the reverse).
        if (outerCounts[outer] > outerCounts[dominant]) dominant = outer
        for (i in panel.indices) if (panel[i] != 0 && !lamp[panel[i]] && !glass[panel[i]])
            panel[i] = dominant
        for (part in
            SchematicToData.compressGrid(
                width,
                height,
                length,
                panel,
                BooleanArray(lamp.size),
                false,
            )) {
          val pos =
              Vector(
                  minX + part.x - center.x,
                  minY + part.y - center.y + extraY,
                  minZ + part.z - center.z + extraZ,
              )
          out[pos] =
              requireNotNull(palList[part.paletteId]) to Vector(part.sizeX, part.sizeY, part.sizeZ)
        }
        continue
      }
      out[Vector(minX - center.x, minY - center.y + extraY, minZ - center.z + extraZ)] =
          bd to Vector(maxX - minX, maxY - minY, maxZ - minZ)
    }
    return if (out.isEmpty() || out.size >= source.size) LinkedHashMap(source) else out
  }

  // Some models put an entire track or decorative assembly in a wheel slot.
  fun canRoundWheel(box: BoundingBox?, size: Double, bodySize: Double): Boolean {
    if (box == null || box.maxX <= 0 || box.maxZ <= 0) return false
    val diameter = box.maxY * size / box.maxX
    return box.maxY / box.maxZ in 0.9..1.1 && diameter <= bodySize * 0.52 && box.maxY > box.maxX
  }

  /**
   * Builds a 4-box wheel or a rounded wheel of up to 12 boxes in world-scaled coordinates matching
   * the exact bounding cylinder & dominant tire/rim materials of the original voxel wheel.
   */
  fun buildWheel(
      source: Map<Vector, Pair<BlockData, Vector>>,
      box: BoundingBox?,
      partSize: Double,
      rounded: Boolean = false,
  ): List<SimplifiedBoxEntry> {
    if (source.isEmpty()) return emptyList()
    val fixWidth = partSize / (box?.maxX?.takeIf { it > 0.0 } ?: 1.0)

    var minX = Double.POSITIVE_INFINITY
    var minY = Double.POSITIVE_INFINITY
    var minZ = Double.POSITIVE_INFINITY
    var maxX = Double.NEGATIVE_INFINITY
    var maxY = Double.NEGATIVE_INFINITY
    var maxZ = Double.NEGATIVE_INFINITY

    val outerVol = HashMap<BlockData, Double>()
    val innerVol = HashMap<BlockData, Double>()

    for ((pos, pair) in source) {
      val x0 = pos.x * fixWidth
      val y0 = pos.y * fixWidth
      val z0 = pos.z * fixWidth
      val sx = pair.second.x * fixWidth
      val sy = pair.second.y * fixWidth
      val sz = pair.second.z * fixWidth
      minX = min(minX, x0)
      minY = min(minY, y0)
      minZ = min(minZ, z0)
      maxX = max(maxX, x0 + sx)
      maxY = max(maxY, y0 + sy)
      maxZ = max(maxZ, z0 + sz)
    }
    val cx = (minX + maxX) * 0.5
    val cy = (minY + maxY) * 0.5
    val cz = (minZ + maxZ) * 0.5
    val widthX = max(0.05, maxX - minX)
    val diameter = max(0.1, max(maxY - minY, maxZ - minZ))
    val outerThreshSq = (diameter * 0.34) * (diameter * 0.34)

    for ((pos, pair) in source) {
      val bd = pair.first
      if (bd.material.isAir || bd.material == Material.LIGHT) continue

      val by = (pos.y + pair.second.y * 0.5) * fixWidth - cy
      val bz = (pos.z + pair.second.z * 0.5) * fixWidth - cz
      val vol = pair.second.x * pair.second.y * pair.second.z
      val rSq = by * by + bz * bz
      if (rSq >= outerThreshSq) {
        outerVol[bd] = (outerVol[bd] ?: 0.0) + vol
      } else {
        innerVol[bd] = (innerVol[bd] ?: 0.0) + vol
      }
      // Keep outerVol fallback if wheel is very small

    }

    val tireBlock =
        (outerVol.maxByOrNull { it.value }?.key
                ?: innerVol.maxByOrNull { it.value }?.key
                ?: source.values.first().first)
            .let { normalizeWheelBlock(it) }
    val rimBlock =
        innerVol.entries
            .filter { it.key.material != tireBlock.material }
            .maxByOrNull { it.value }
            ?.key
            ?.let { normalizeWheelBlock(it) }

    if (rounded) {
      // Each strip joins two opposite sides of a regular polygon. Vary the axial
      // thickness slightly so the overlapping end faces never share a plane.
      return buildList {
        fun disc(material: BlockData, size: Double, width: Double, strips: Int) {
          val angle = PI / strips
          for (i in 0 until strips) {
            add(
                centeredWheelBox(
                    material,
                    cx,
                    cy,
                    cz,
                    width * (1 - i * 0.001),
                    size * kotlin.math.cos(angle / 2),
                    Quaternionf().rotateX((angle * i).toFloat()),
                    size * kotlin.math.sin(angle / 2),
                )
            )
          }
        }
        disc(tireBlock, diameter, widthX, 6)
        if (rimBlock != null) {
          // Stagger the spoke depths so their faces do not flicker at the hub.
          for (i in 0 until 5) add(
              centeredWheelBox(
                  rimBlock,
                  cx,
                  cy,
                  cz,
                  widthX * (1.012 - i * 0.001),
                  diameter * 0.64,
                  Quaternionf().rotateX((i * PI / 5).toFloat()),
                  diameter * 0.05,
              )
          )
          add(
              centeredWheelBox(
                  tireBlock,
                  cx,
                  cy,
                  cz,
                  widthX * 1.018,
                  diameter * 0.105,
                  Quaternionf(),
              )
          )
        }
      }
    }

    // Regular octagon from two crossed squares: side = diameter / sqrt(2) * 1.04 so tips touch
    // the exact wheel diameter.
    val tireSide = diameter * (1.0 / sqrt(2.0)) * 1.02
    val rot45 = Quaternionf().rotateX((PI / 4.0).toFloat())
    val entries = ArrayList<SimplifiedBoxEntry>(4)

    entries.add(centeredWheelBox(tireBlock, cx, cy, cz, widthX, tireSide, Quaternionf()))
    entries.add(centeredWheelBox(tireBlock, cx, cy, cz, widthX * 0.994, tireSide, rot45))

    if (rimBlock != null) {
      val rimSide = tireSide * 0.56
      entries.add(centeredWheelBox(rimBlock, cx, cy, cz, widthX * 1.012, rimSide, Quaternionf()))
      entries.add(centeredWheelBox(rimBlock, cx, cy, cz, widthX * 1.006, rimSide, rot45))
    }
    return entries
  }

  private fun centeredWheelBox(
      blockData: BlockData,
      cx: Double,
      cy: Double,
      cz: Double,
      wx: Double,
      side: Double,
      rotX: Quaternionf,
      depth: Double = side,
  ): SimplifiedBoxEntry {
    // Rotate half-extents by rotX so the box's geometric center sits at exact (cx, cy, cz).
    val half = Vector3f((wx * 0.5).toFloat(), (side * 0.5).toFloat(), (depth * 0.5).toFloat())
    rotX.transform(half)
    val tx = cx - half.x.toDouble()
    val ty = cy - half.y.toDouble()
    val tz = cz - half.z.toDouble()
    return SimplifiedBoxEntry(
        blockData = blockData.clone(),
        localTranslation = Vector(tx, ty, tz),
        scale = Vector(wx, side, depth),
        rotation = Quaternionf(rotX),
    )
  }

  /**
   * Maps non-cube wheel rim blocks (stairs/slabs) to full solid blocks so octagon hubs stay solid.
   */
  private fun normalizeWheelBlock(blockData: BlockData): BlockData {
    val name = blockData.material.name.lowercase(Locale.ROOT)
    val baseName =
        when {
          name.endsWith("_stairs") -> name.removeSuffix("_stairs")
          name.endsWith("_slab") -> name.removeSuffix("_slab")
          else -> return blockData
        }
    val candidate =
        Material.matchMaterial(baseName)
            ?: Material.matchMaterial("${baseName}s")
            ?: Material.matchMaterial("${baseName}_block")
    return if (candidate != null && candidate.isBlock && candidate.isOccluding) {
      candidate.createBlockData()
    } else {
      blockData
    }
  }
}
