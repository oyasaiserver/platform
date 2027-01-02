package io.oyasai.anybuilder.carbuilder2.pack

import io.oyasai.anybuilder.schematic.SchematicToData
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class CarPackLayer(val suffix: String) {
  BASE("base"),
  LIGHT("light"),
  BRAKE("brake"),
  WINKER_LEFT("winker_l"),
  WINKER_RIGHT("winker_r"),
}

data class BakedLayerModel(
    val layer: CarPackLayer,
    val modelPath: String,
    val itemId: String,
    val modelJson: String,
    val itemJson: String,
    /** Multiply by part fixWidth to get the exact ItemDisplay scale in Minecraft 26.3. */
    val displayScaleFactor: Float,
    val quadCount: Int,
    val elementCount: Int,
)

data class BakedPartResult(
    val layers: Map<CarPackLayer, BakedLayerModel>,
    /**
     * Grid indices of voxels whose block types are not baked into cuboids (kept as BlockDisplays).
     */
    val unbakedVoxelCount: Int,
    val totalQuadCount: Int,
)

/**
 * Bakes a CarBuilder2 voxel grid into Minecraft 26.3 resource-pack custom ItemDisplay models.
 *
 * Key properties:
 * - Exterior 6-connected flood-fill removes all interior hidden voxels and hidden faces.
 * - Opaque cube faces use 2D greedy rectangle merging with 2D occlusion don't-care bridging
 *   (choosing the better of U-first vs V-first per slice) so quad count is minimized without
 *   altering any visible pixel.
 * - Coordinates are normalized symmetrically around (8, 8, 8) within [-16, 32] (Minecraft 26.3
 *   CuboidModelElement bounds). Combined with ItemDisplayTransform.NONE and rightRotation = Ry(PI),
 *   scaling by (displayScaleFactor * fixWidth) reproduces the exact BlockDisplay world geometry.
 */
object CarItemModelBaker {
  private val LIGHT_IDS =
      setOf(
          "ochre_froglight",
          "verdant_froglight",
          "pearlescent_froglight",
          "lantern",
          "soul_lantern",
          "sea_lantern",
          "end_rod",
      )
  private val BRAKE_IDS =
      setOf(
          "redstone_block",
          "red_nether_bricks",
          "red_nether_brick_slab",
          "red_nether_brick_stairs",
          "chiseled_nether_bricks",
      )
  private val WINKER_IDS =
      setOf(
          "orange_terracotta",
          "yellow_terracotta",
          "orange_shulker_box",
          "yellow_shulker_box",
      )

  private val DIR_NAMES = arrayOf("down", "up", "north", "south", "west", "east")
  private val DX = intArrayOf(0, 0, 0, 0, -1, 1)
  private val DY = intArrayOf(-1, 1, 0, 0, 0, 0)
  private val DZ = intArrayOf(0, 0, -1, 1, 0, 0)

  private data class CuboidElem(
      val x0: Double,
      val y0: Double,
      val z0: Double,
      val x1: Double,
      val y1: Double,
      val z1: Double,
      /** Face direction (0..5) -> (textureName, translucent). */
      val faces: Array<Pair<String, Boolean>?>,
  )

  private fun classifyLayer(
      blockId: String,
      isBody: Boolean,
      centeredX: Double,
  ): CarPackLayer {
    if (blockId in LIGHT_IDS) return CarPackLayer.LIGHT
    if (isBody) {
      if (blockId in BRAKE_IDS) return CarPackLayer.BRAKE
      if (blockId in WINKER_IDS) {
        return if (centeredX >= 0.0) CarPackLayer.WINKER_LEFT else CarPackLayer.WINKER_RIGHT
      }
    }
    return CarPackLayer.BASE
  }

  /**
   * Bakes one schematic part (Body, Wheel, Wheel2, HeadLight, optionally mirrored along X).
   *
   * @param grid palette IDs laid out as `(y * width + x) * length + z`; 0 = air.
   * @param palette palette[0] = null, palette[1..K] = Minecraft block state strings.
   * @param centerX/Y/Z voxel origin shift (`box.center` subtracted from voxel coords).
   * @param extraOffsetX/Y/Z additional voxel shift (e.g. HeadLight's `(0, abs(minY), abs(minZ))`).
   */
  fun bakePart(
      namespace: String,
      partKeyPrefix: String,
      width: Int,
      height: Int,
      length: Int,
      grid: IntArray,
      palette: Array<String?>,
      centerX: Double,
      centerY: Double,
      centerZ: Double,
      extraOffsetX: Double = 0.0,
      extraOffsetY: Double = 0.0,
      extraOffsetZ: Double = 0.0,
      isBody: Boolean,
      flipX: Boolean = false,
      splitLayers: Boolean = true,
  ): BakedPartResult {
    // Optionally mirror grid along X so flipX parts have exact positive-scale geometry & normals.
    val effGrid: IntArray =
        if (!flipX) {
          grid
        } else {
          IntArray(grid.size).also { mirrored ->
            for (y in 0 until height) {
              for (x in 0 until width) {
                val mx = width - 1 - x
                val srcBase = (y * width + x) * length
                val dstBase = (y * width + mx) * length
                System.arraycopy(grid, srcBase, mirrored, dstBase, length)
              }
            }
          }
        }
    val effCenterX = if (flipX) width.toDouble() - centerX else centerX

    val resolvedPal = arrayOfNulls<ResolvedBlockModel>(palette.size)
    val opaquePal = BooleanArray(palette.size)
    val blockIds = arrayOfNulls<String>(palette.size)
    for (i in 1 until palette.size) {
      val st = palette[i] ?: continue
      blockIds[i] = VanillaBlockTextures.parseBlockId(st)
      val res = VanillaBlockTextures.resolve(st, flipX = flipX)
      resolvedPal[i] = res
      opaquePal[i] = res?.isOpaqueFullCube == true
    }

    val ext = SchematicToData.computeExteriorMask(width, height, length, effGrid, opaquePal)
    val hidden = SchematicToData.computeHiddenMask(width, height, length, effGrid, opaquePal)

    // Assign each visible supported voxel to its CarPackLayer.
    val layerElements = LinkedHashMap<CarPackLayer, MutableList<CuboidElem>>()
    var unbakedVoxels = 0

    // Precompute layer per voxel for fast slice queries (null = air / hidden / unbaked).
    val voxelLayer = arrayOfNulls<CarPackLayer>(effGrid.size)
    // Also isolate non-cube voxels into a separate grid so SchematicToData.compressGrid reproduces
    // the exact stretched BlockDisplay geometry (e.g. scaled stairs/slabs) with minimal quads.
    val nonCubeGrid = IntArray(effGrid.size)
    var hasNonCubes = false
    for (y in 0 until height) {
      for (x in 0 until width) {
        val centeredX = x.toDouble() - effCenterX + extraOffsetX
        val rowBase = (y * width + x) * length
        for (z in 0 until length) {
          val gi = rowBase + z
          val pid = effGrid[gi]
          if (pid == 0 || hidden[gi]) continue
          val res = resolvedPal[pid]
          if (res == null) {
            unbakedVoxels++
            continue
          }
          val layer =
              if (splitLayers) classifyLayer(blockIds[pid]!!, isBody, centeredX)
              else CarPackLayer.BASE
          voxelLayer[gi] = layer
          if (!res.isOpaqueFullCube && res.kind != BlockShapeKind.TRANSLUCENT) {
            nonCubeGrid[gi] = pid
            hasNonCubes = true
          }
        }
      }
    }

    val nonCubeBoxes =
        if (hasNonCubes) {
          SchematicToData.compressGrid(
              width,
              height,
              length,
              nonCubeGrid,
              BooleanArray(palette.size),
              cullHidden = false,
          )
        } else {
          emptyList()
        }

    // 1) Opaque full cubes: 2D greedy meshing per face direction & layer with 2D occlusion
    // don't-care!
    val dims = intArrayOf(width, height, length)
    val activeLayers = voxelLayer.asSequence().filterNotNull().toSet()

    for (layer in activeLayers) {
      val elems = layerElements.getOrPut(layer) { ArrayList() }
      emitOpaqueCubeFaces(
          width = width,
          height = height,
          length = length,
          dims = dims,
          grid = effGrid,
          ext = ext,
          resolvedPal = resolvedPal,
          opaquePal = opaquePal,
          voxelLayer = voxelLayer,
          targetLayer = layer,
          originX = -effCenterX + extraOffsetX,
          originY = -centerY + extraOffsetY,
          originZ = -centerZ + extraOffsetZ,
          out = elems,
      )
      emitTranslucentCubeFaces(
          width = width,
          height = height,
          length = length,
          dims = dims,
          grid = effGrid,
          ext = ext,
          resolvedPal = resolvedPal,
          opaquePal = opaquePal,
          voxelLayer = voxelLayer,
          targetLayer = layer,
          originX = -effCenterX + extraOffsetX,
          originY = -centerY + extraOffsetY,
          originZ = -centerZ + extraOffsetZ,
          out = elems,
      )
      emitNonCubeShapes(
          width = width,
          height = height,
          length = length,
          grid = effGrid,
          nonCubeBoxes = nonCubeBoxes,
          resolvedPal = resolvedPal,
          opaquePal = opaquePal,
          voxelLayer = voxelLayer,
          targetLayer = layer,
          originX = -effCenterX + extraOffsetX,
          originY = -centerY + extraOffsetY,
          originZ = -centerZ + extraOffsetZ,
          out = elems,
      )
    }

    // Build normalized Minecraft 26.3 JSON models for each non-empty layer.
    val bakedLayers = LinkedHashMap<CarPackLayer, BakedLayerModel>()
    var totalQuads = 0
    for ((layer, elems) in layerElements) {
      if (elems.isEmpty()) continue
      val modelPath = "$partKeyPrefix/${layer.suffix}"
      val itemId = "$partKeyPrefix/${layer.suffix}"
      val baked = serializeLayer(namespace, layer, modelPath, itemId, elems)
      bakedLayers[layer] = baked
      totalQuads += baked.quadCount
    }

    return BakedPartResult(
        layers = bakedLayers,
        unbakedVoxelCount = unbakedVoxels,
        totalQuadCount = totalQuads,
    )
  }

  private fun emitOpaqueCubeFaces(
      width: Int,
      height: Int,
      length: Int,
      dims: IntArray,
      grid: IntArray,
      ext: BooleanArray,
      resolvedPal: Array<ResolvedBlockModel?>,
      opaquePal: BooleanArray,
      voxelLayer: Array<CarPackLayer?>,
      targetLayer: CarPackLayer,
      originX: Double,
      originY: Double,
      originZ: Double,
      out: MutableList<CuboidElem>,
  ) {
    // Direction 0=down(-Y), 1=up(+Y), 2=north(-Z), 3=south(+Z), 4=west(-X), 5=east(+X)
    val pw = width + 2
    val pl = length + 2
    val texToId = HashMap<String, Int>()
    val idToTex = ArrayList<String>()
    idToTex.add("") // 0 = empty, -1 = don't-care

    for (dir in 0 until 6) {
      val ax =
          when (dir) {
            0,
            1 -> 1 // Y
            2,
            3 -> 2 // Z
            else -> 0 // X
          }
      val uAx = if (ax == 0) 1 else 0
      val vAx = if (ax == 2) 1 else 2
      val du = dims[uAx]
      val dv = dims[vAx]
      val ds = dims[ax]
      val isPositive = (dir == 1 || dir == 3 || dir == 5)
      val mask = IntArray(du * dv)
      val c = IntArray(3)

      for (s in 0 until ds) {
        var anyRequired = false
        mask.fill(0)
        c[ax] = s
        for (u in 0 until du) {
          c[uAx] = u
          for (v in 0 until dv) {
            c[vAx] = v
            val gi = (c[1] * width + c[0]) * length + c[2]
            val nx = c[0] + DX[dir]
            val ny = c[1] + DY[dir]
            val nz = c[2] + DZ[dir]
            val frontUnreachable = !ext[((ny + 1) * pw + (nx + 1)) * pl + (nz + 1)]
            if (frontUnreachable) {
              // Occluded by opaque cube or sealed interior cavity -> safe 2D don't-care wildcard!
              mask[u * dv + v] = -1
              continue
            }
            if (voxelLayer[gi] != targetLayer) continue
            val pid = grid[gi]
            if (!opaquePal[pid]) continue
            val res = resolvedPal[pid] ?: continue
            val tex = res.textures[dir]
            val tid =
                texToId.getOrPut(tex) {
                  val id = idToTex.size
                  idToTex.add(tex)
                  id
                }
            mask[u * dv + v] = tid
            anyRequired = true
          }
        }
        if (!anyRequired) continue

        // Run 2D greedy merging in BOTH orientations (V-first and U-first) and keep fewer quads!
        val quadsA = greedyMerge2D(mask, du, dv, vFirst = true)
        val quadsB = greedyMerge2D(mask, du, dv, vFirst = false)
        val best = if (quadsA.size <= quadsB.size) quadsA else quadsB

        val planePos = s + if (isPositive) 1.0 else 0.0
        for (q in best) {
          val u0 = q[0].toDouble()
          val v0 = q[1].toDouble()
          val u1 = (q[0] + q[2]).toDouble()
          val v1 = (q[1] + q[3]).toDouble()
          val tex = idToTex[q[4]]
          val lo = DoubleArray(3)
          val hi = DoubleArray(3)
          lo[ax] = planePos
          hi[ax] = planePos
          lo[uAx] = u0
          hi[uAx] = u1
          lo[vAx] = v0
          hi[vAx] = v1
          val faces = arrayOfNulls<Pair<String, Boolean>>(6)
          faces[dir] = tex to false
          out.add(
              CuboidElem(
                  lo[0] + originX,
                  lo[1] + originY,
                  lo[2] + originZ,
                  hi[0] + originX,
                  hi[1] + originY,
                  hi[2] + originZ,
                  faces,
              )
          )
        }
      }
    }
  }

  private fun emitTranslucentCubeFaces(
      width: Int,
      height: Int,
      length: Int,
      dims: IntArray,
      grid: IntArray,
      ext: BooleanArray,
      resolvedPal: Array<ResolvedBlockModel?>,
      opaquePal: BooleanArray,
      voxelLayer: Array<CarPackLayer?>,
      targetLayer: CarPackLayer,
      originX: Double,
      originY: Double,
      originZ: Double,
      out: MutableList<CuboidElem>,
  ) {
    val pw = width + 2
    val pl = length + 2
    val texToId = HashMap<String, Int>()
    val idToTex = ArrayList<String>()
    idToTex.add("")

    for (dir in 0 until 6) {
      val ax =
          when (dir) {
            0,
            1 -> 1
            2,
            3 -> 2
            else -> 0
          }
      val uAx = if (ax == 0) 1 else 0
      val vAx = if (ax == 2) 1 else 2
      val du = dims[uAx]
      val dv = dims[vAx]
      val ds = dims[ax]
      val isPositive = (dir == 1 || dir == 3 || dir == 5)
      val mask = IntArray(du * dv)
      val c = IntArray(3)

      for (s in 0 until ds) {
        var any = false
        mask.fill(0)
        c[ax] = s
        for (u in 0 until du) {
          c[uAx] = u
          for (v in 0 until dv) {
            c[vAx] = v
            val gi = (c[1] * width + c[0]) * length + c[2]
            if (voxelLayer[gi] != targetLayer) continue
            val pid = grid[gi]
            val res = resolvedPal[pid] ?: continue
            if (res.kind != BlockShapeKind.TRANSLUCENT) continue
            val nx = c[0] + DX[dir]
            val ny = c[1] + DY[dir]
            val nz = c[2] + DZ[dir]
            if (!ext[((ny + 1) * pw + (nx + 1)) * pl + (nz + 1)]) continue
            if (nx in 0 until width && ny in 0 until height && nz in 0 until length) {
              val npid = grid[(ny * width + nx) * length + nz]
              // Skip internal faces between identical glass or against opaque cubes.
              if (npid == pid || opaquePal[npid]) continue
            }
            val tex = res.textures[dir]
            val tid =
                texToId.getOrPut(tex) {
                  val id = idToTex.size
                  idToTex.add(tex)
                  id
                }
            mask[u * dv + v] = tid
            any = true
          }
        }
        if (!any) continue

        val quadsA = greedyMerge2D(mask, du, dv, vFirst = true)
        val quadsB = greedyMerge2D(mask, du, dv, vFirst = false)
        val quads = if (quadsA.size <= quadsB.size) quadsA else quadsB
        val planePos = s + if (isPositive) 1.0 else 0.0
        for (q in quads) {
          val lo = DoubleArray(3)
          val hi = DoubleArray(3)
          lo[ax] = planePos
          hi[ax] = planePos
          lo[uAx] = q[0].toDouble()
          hi[uAx] = (q[0] + q[2]).toDouble()
          lo[vAx] = q[1].toDouble()
          hi[vAx] = (q[1] + q[3]).toDouble()
          val faces = arrayOfNulls<Pair<String, Boolean>>(6)
          faces[dir] = idToTex[q[4]] to true
          out.add(
              CuboidElem(
                  lo[0] + originX,
                  lo[1] + originY,
                  lo[2] + originZ,
                  hi[0] + originX,
                  hi[1] + originY,
                  hi[2] + originZ,
                  faces,
              )
          )
        }
      }
    }
  }

  /**
   * 2D greedy rectangle cover where `mask[u*dv+v] > 0` is a required texture ID, `0` is empty
   * (forbidden), and `-1` is a don't-care cell (occluded by an opaque neighbor in front) that may
   * be bridged to reduce quad count. Trailing don't-care columns/rows are trimmed.
   */
  private fun greedyMerge2D(mask: IntArray, du: Int, dv: Int, vFirst: Boolean): List<IntArray> {
    val work = mask.copyOf()
    val result = ArrayList<IntArray>()

    for (u in 0 until du) {
      for (v in 0 until dv) {
        val tid = work[u * dv + v]
        if (tid <= 0) continue

        var hu = 1
        var wv = 1
        if (vFirst) {
          var bestW = 1
          var curW = 1
          while (v + curW < dv) {
            val cell = work[u * dv + v + curW]
            if (cell == tid) {
              curW++
              bestW = curW
            } else if (cell == -1) {
              curW++
            } else {
              break
            }
          }
          wv = bestW

          var bestH = 1
          var curH = 1
          while (u + curH < du) {
            var ok = true
            var hasReal = false
            val row = (u + curH) * dv + v
            for (k in 0 until wv) {
              val cell = work[row + k]
              if (cell == tid) {
                hasReal = true
              } else if (cell != -1) {
                ok = false
                break
              }
            }
            if (!ok) break
            curH++
            if (hasReal) bestH = curH
          }
          hu = bestH
        } else {
          var bestH = 1
          var curH = 1
          while (u + curH < du) {
            val cell = work[(u + curH) * dv + v]
            if (cell == tid) {
              curH++
              bestH = curH
            } else if (cell == -1) {
              curH++
            } else {
              break
            }
          }
          hu = bestH

          var bestW = 1
          var curW = 1
          while (v + curW < dv) {
            var ok = true
            var hasReal = false
            for (k in 0 until hu) {
              val cell = work[(u + k) * dv + v + curW]
              if (cell == tid) {
                hasReal = true
              } else if (cell != -1) {
                ok = false
                break
              }
            }
            if (!ok) break
            curW++
            if (hasReal) bestW = curW
          }
          wv = bestW
        }

        // Mark covered required cells as done (-1 keeps don't-care reusable behind opaque blocks!)
        for (iu in 0 until hu) {
          val row = (u + iu) * dv + v
          for (iv in 0 until wv) {
            if (work[row + iv] == tid) work[row + iv] = -1
          }
        }
        result.add(intArrayOf(u, v, hu, wv, tid))
      }
    }
    return result
  }

  private fun emitNonCubeShapes(
      width: Int,
      height: Int,
      length: Int,
      grid: IntArray,
      nonCubeBoxes: List<SchematicToData.CompressedBox>,
      resolvedPal: Array<ResolvedBlockModel?>,
      opaquePal: BooleanArray,
      voxelLayer: Array<CarPackLayer?>,
      targetLayer: CarPackLayer,
      originX: Double,
      originY: Double,
      originZ: Double,
      out: MutableList<CuboidElem>,
  ) {
    if (nonCubeBoxes.isEmpty()) return

    fun isFullNeighborOpaque(x: Int, y: Int, z: Int): Boolean =
        x in 0 until width &&
            y in 0 until height &&
            z in 0 until length &&
            opaquePal[grid[(y * width + x) * length + z]]

    for (box in nonCubeBoxes) {
      val x = box.x
      val y = box.y
      val z = box.z
      val sx = box.sizeX
      val sy = box.sizeY
      val sz = box.sizeZ
      val gi = (y * width + x) * length + z
      if (voxelLayer[gi] != targetLayer) continue
      val res = resolvedPal[box.paletteId] ?: continue

      when (res.kind) {
        BlockShapeKind.SLAB,
        BlockShapeKind.CARPET,
        BlockShapeKind.TRAPDOOR -> {
          var bx0 = x.toDouble()
          var by0 = y.toDouble()
          var bz0 = z.toDouble()
          var bx1 = (x + sx).toDouble()
          var by1 = (y + sy).toDouble()
          var bz1 = (z + sz).toDouble()

          val faces = Array<Pair<String, Boolean>?>(6) { d -> res.textures[d] to false }
          when (res.kind) {
            BlockShapeKind.SLAB -> {
              if (res.slabType == "top") {
                by0 = y + 0.5 * sy
                if (
                    (x until x + sx).all { cx ->
                      (z until z + sz).all { cz -> isFullNeighborOpaque(cx, y + sy, cz) }
                    }
                ) {
                  faces[1] = null
                }
              } else {
                by1 = y + 0.5 * sy
                if (
                    (x until x + sx).all { cx ->
                      (z until z + sz).all { cz -> isFullNeighborOpaque(cx, y - 1, cz) }
                    }
                ) {
                  faces[0] = null
                }
              }
            }
            BlockShapeKind.CARPET -> {
              by1 = y + sy / 16.0
              if (
                  (x until x + sx).all { cx ->
                    (z until z + sz).all { cz -> isFullNeighborOpaque(cx, y - 1, cz) }
                  }
              ) {
                faces[0] = null
              }
            }
            BlockShapeKind.TRAPDOOR -> {
              val thickY = sy * (3.0 / 16.0)
              val thickX = sx * (3.0 / 16.0)
              val thickZ = sz * (3.0 / 16.0)
              if (!res.open) {
                if (res.half == "top") {
                  by0 = y + sy - thickY
                } else {
                  by1 = y + thickY
                }
              } else {
                when (res.facing) {
                  "north" -> bz0 = z + sz - thickZ
                  "south" -> bz1 = z + thickZ
                  "west" -> bx0 = x + sx - thickX
                  "east" -> bx1 = x + thickX
                }
              }
            }
            BlockShapeKind.CUBE,
            BlockShapeKind.COLUMN,
            BlockShapeKind.ORIENTABLE,
            BlockShapeKind.TRANSLUCENT,
            BlockShapeKind.STAIRS,
            BlockShapeKind.WALL,
            BlockShapeKind.PANE,
            BlockShapeKind.FENCE,
            BlockShapeKind.INVISIBLE -> Unit
          }

          out.add(
              CuboidElem(
                  bx0 + originX,
                  by0 + originY,
                  bz0 + originZ,
                  bx1 + originX,
                  by1 + originY,
                  bz1 + originZ,
                  faces,
              )
          )
        }
        BlockShapeKind.STAIRS -> {
          val isTop = res.half == "top"
          val baseFaces = Array<Pair<String, Boolean>?>(6) { d -> res.textures[d] to false }
          if (
              !isTop &&
                  (x until x + sx).all { cx ->
                    (z until z + sz).all { cz -> isFullNeighborOpaque(cx, y - 1, cz) }
                  }
          ) {
            baseFaces[0] = null
          }
          if (
              isTop &&
                  (x until x + sx).all { cx ->
                    (z until z + sz).all { cz -> isFullNeighborOpaque(cx, y + sy, cz) }
                  }
          ) {
            baseFaces[1] = null
          }
          val baseY0 = if (isTop) y + 0.5 * sy else y.toDouble()
          val baseY1 = if (isTop) y + sy.toDouble() else y + 0.5 * sy
          out.add(
              CuboidElem(
                  x + originX,
                  baseY0 + originY,
                  z + originZ,
                  x + sx + originX,
                  baseY1 + originY,
                  z + sz + originZ,
                  baseFaces,
              )
          )
          val stepFaces = Array<Pair<String, Boolean>?>(6) { d -> res.textures[d] to false }
          if (isTop) stepFaces[1] = null else stepFaces[0] = null
          val stepY0 = if (isTop) y.toDouble() else y + 0.5 * sy
          val stepY1 = if (isTop) y + 0.5 * sy else y + sy.toDouble()
          var sx0 = x.toDouble()
          var sx1 = x + sx.toDouble()
          var sz0 = z.toDouble()
          var sz1 = z + sz.toDouble()
          when (res.facing) {
            "north" -> sz1 = z + 0.5 * sz
            "south" -> sz0 = z + 0.5 * sz
            "west" -> sx1 = x + 0.5 * sx
            "east" -> sx0 = x + 0.5 * sx
          }
          out.add(
              CuboidElem(
                  sx0 + originX,
                  stepY0 + originY,
                  sz0 + originZ,
                  sx1 + originX,
                  stepY1 + originY,
                  sz1 + originZ,
                  stepFaces,
              )
          )
        }
        BlockShapeKind.WALL -> {
          val faces = Array<Pair<String, Boolean>?>(6) { d -> res.textures[d] to false }
          if (res.up) {
            out.add(
                CuboidElem(
                    x + sx * (4.0 / 16.0) + originX,
                    y + originY,
                    z + sz * (4.0 / 16.0) + originZ,
                    x + sx * (12.0 / 16.0) + originX,
                    y + sy + originY,
                    z + sz * (12.0 / 16.0) + originZ,
                    faces,
                )
            )
          }
          fun addArm(side: String, ax0: Double, ax1: Double, az0: Double, az1: Double) {
            if (side == "none") return
            val h = if (side == "tall") 1.0 else 14.0 / 16.0
            out.add(
                CuboidElem(
                    x + sx * ax0 + originX,
                    y + originY,
                    z + sz * az0 + originZ,
                    x + sx * ax1 + originX,
                    y + sy * h + originY,
                    z + sz * az1 + originZ,
                    faces,
                )
            )
          }
          addArm(res.north, 5.0 / 16.0, 11.0 / 16.0, 0.0, 8.0 / 16.0)
          addArm(res.south, 5.0 / 16.0, 11.0 / 16.0, 8.0 / 16.0, 1.0)
          addArm(res.west, 0.0, 8.0 / 16.0, 5.0 / 16.0, 11.0 / 16.0)
          addArm(res.east, 8.0 / 16.0, 1.0, 5.0 / 16.0, 11.0 / 16.0)
        }
        BlockShapeKind.PANE -> {
          val faces = Array<Pair<String, Boolean>?>(6) { d -> res.textures[d] to res.translucent }
          val hasN = res.north != "none"
          val hasS = res.south != "none"
          val hasW = res.west != "none"
          val hasE = res.east != "none"
          if (!hasN && !hasS && !hasW && !hasE) {
            out.add(
                CuboidElem(
                    x + sx * (7.0 / 16.0) + originX,
                    y + originY,
                    z + sz * (7.0 / 16.0) + originZ,
                    x + sx * (9.0 / 16.0) + originX,
                    y + sy + originY,
                    z + sz * (9.0 / 16.0) + originZ,
                    faces,
                )
            )
          } else {
            if (hasN || hasS) {
              val z0 = if (hasN) 0.0 else 7.0 / 16.0
              val z1 = if (hasS) 1.0 else 9.0 / 16.0
              out.add(
                  CuboidElem(
                      x + sx * (7.0 / 16.0) + originX,
                      y + originY,
                      z + sz * z0 + originZ,
                      x + sx * (9.0 / 16.0) + originX,
                      y + sy + originY,
                      z + sz * z1 + originZ,
                      faces,
                  )
              )
            }
            if (hasW || hasE) {
              val x0 = if (hasW) 0.0 else 7.0 / 16.0
              val x1 = if (hasE) 1.0 else 9.0 / 16.0
              out.add(
                  CuboidElem(
                      x + sx * x0 + originX,
                      y + originY,
                      z + sz * (7.0 / 16.0) + originZ,
                      x + sx * x1 + originX,
                      y + sy + originY,
                      z + sz * (9.0 / 16.0) + originZ,
                      faces,
                  )
              )
            }
          }
        }
        BlockShapeKind.FENCE -> {
          val faces = Array<Pair<String, Boolean>?>(6) { d -> res.textures[d] to false }
          out.add(
              CuboidElem(
                  x + sx * (6.0 / 16.0) + originX,
                  y + originY,
                  z + sz * (6.0 / 16.0) + originZ,
                  x + sx * (10.0 / 16.0) + originX,
                  y + sy + originY,
                  z + sz * (10.0 / 16.0) + originZ,
                  faces,
              )
          )
          fun addFenceBar(connected: Boolean, ax0: Double, ax1: Double, az0: Double, az1: Double) {
            if (!connected) return
            for (barY in arrayOf(6.0 / 16.0 to 9.0 / 16.0, 12.0 / 16.0 to 15.0 / 16.0)) {
              out.add(
                  CuboidElem(
                      x + sx * ax0 + originX,
                      y + sy * barY.first + originY,
                      z + sz * az0 + originZ,
                      x + sx * ax1 + originX,
                      y + sy * barY.second + originY,
                      z + sz * az1 + originZ,
                      faces,
                  )
              )
            }
          }
          addFenceBar(res.north != "none", 7.0 / 16.0, 9.0 / 16.0, 0.0, 8.0 / 16.0)
          addFenceBar(res.south != "none", 7.0 / 16.0, 9.0 / 16.0, 8.0 / 16.0, 1.0)
          addFenceBar(res.west != "none", 0.0, 8.0 / 16.0, 7.0 / 16.0, 9.0 / 16.0)
          addFenceBar(res.east != "none", 8.0 / 16.0, 1.0, 7.0 / 16.0, 9.0 / 16.0)
        }
        BlockShapeKind.INVISIBLE,
        BlockShapeKind.CUBE,
        BlockShapeKind.COLUMN,
        BlockShapeKind.ORIENTABLE,
        BlockShapeKind.TRANSLUCENT -> Unit
      }
    }
  }

  private fun serializeLayer(
      namespace: String,
      layer: CarPackLayer,
      modelPath: String,
      itemId: String,
      elems: List<CuboidElem>,
  ): BakedLayerModel {
    var maxAbs = 1.0
    for (e in elems) {
      maxAbs = max(maxAbs, abs(e.x0))
      maxAbs = max(maxAbs, abs(e.y0))
      maxAbs = max(maxAbs, abs(e.z0))
      maxAbs = max(maxAbs, abs(e.x1))
      maxAbs = max(maxAbs, abs(e.y1))
      maxAbs = max(maxAbs, abs(e.z1))
    }
    // Map [-maxAbs, +maxAbs] cleanly inside [-16, 32] centered at (8, 8, 8).
    val modelScale = min(23.9 / maxAbs, 16.0)
    val displayScaleFactor = (16.0 / modelScale).toFloat()

    // Collect deduplicated texture palette: key -> (sprite, translucent)
    val texKeyMap = LinkedHashMap<Pair<String, Boolean>, String>()
    for (e in elems) {
      for (f in e.faces) {
        if (f != null && !texKeyMap.containsKey(f)) {
          texKeyMap[f] = texKeyMap.size.toString()
        }
      }
    }

    val sb = StringBuilder(elems.size * 96 + texKeyMap.size * 48)
    sb.append("{\"ambientocclusion\":false,\"gui_light\":\"front\",\"textures\":{")
    var firstTex = true
    texKeyMap.keys.firstOrNull()?.let { particlePair ->
      sb.append("\"particle\":\"minecraft:block/").append(particlePair.first).append('"')
      firstTex = false
    }
    for ((pair, key) in texKeyMap) {
      if (!firstTex) sb.append(',')
      firstTex = false
      sb.append('"').append(key).append("\":")
      if (pair.second) {
        sb.append("{\"force_translucent\":true,\"sprite\":\"minecraft:block/")
            .append(pair.first)
            .append("\"}")
      } else {
        sb.append("\"minecraft:block/").append(pair.first).append('"')
      }
    }
    sb.append("},\"elements\":[")

    var quadCount = 0
    for (idx in elems.indices) {
      if (idx > 0) sb.append(',')
      val e = elems[idx]
      val fx0 = (8.0 + e.x0 * modelScale).coerceIn(-16.0, 32.0)
      val fy0 = (8.0 + e.y0 * modelScale).coerceIn(-16.0, 32.0)
      val fz0 = (8.0 + e.z0 * modelScale).coerceIn(-16.0, 32.0)
      val fx1 = (8.0 + e.x1 * modelScale).coerceIn(-16.0, 32.0)
      val fy1 = (8.0 + e.y1 * modelScale).coerceIn(-16.0, 32.0)
      val fz1 = (8.0 + e.z1 * modelScale).coerceIn(-16.0, 32.0)
      sb.append("{\"from\":[")
      appendCoord(sb, fx0)
      sb.append(',')
      appendCoord(sb, fy0)
      sb.append(',')
      appendCoord(sb, fz0)
      sb.append("],\"to\":[")
      appendCoord(sb, fx1)
      sb.append(',')
      appendCoord(sb, fy1)
      sb.append(',')
      appendCoord(sb, fz1)
      sb.append("],\"faces\":{")
      var firstFace = true
      for (d in 0 until 6) {
        val f = e.faces[d] ?: continue
        if (!firstFace) sb.append(',')
        firstFace = false
        val tKey = texKeyMap.getValue(f)
        sb.append('"')
            .append(DIR_NAMES[d])
            .append("\":{\"uv\":[0,0,16,16],\"texture\":\"#")
            .append(tKey)
            .append("\"}")
        quadCount++
      }
      sb.append("}}")
    }
    sb.append("]}")

    val itemJson = "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"$namespace:$modelPath\"}}"
    return BakedLayerModel(
        layer = layer,
        modelPath = modelPath,
        itemId = itemId,
        modelJson = sb.toString(),
        itemJson = itemJson,
        displayScaleFactor = displayScaleFactor,
        quadCount = quadCount,
        elementCount = elems.size,
    )
  }

  private fun appendCoord(sb: StringBuilder, value: Double) {
    val rounded = Math.round(value * 1000.0) / 1000.0
    if (rounded == rounded.toLong().toDouble()) {
      sb.append(rounded.toLong())
    } else {
      sb.append(String.format(Locale.ROOT, "%.3f", rounded).trimEnd('0').trimEnd('.'))
    }
  }
}
