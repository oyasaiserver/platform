package io.oyasai.anybuilder.schematic

import com.sk89q.jnbt.CompoundTag
import com.sk89q.jnbt.NBTInputStream
import com.sk89q.jnbt.NBTOutputStream
import com.sk89q.jnbt.Tag
import com.sk89q.worldedit.bukkit.BukkitAdapter
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.*
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import org.bukkit.block.data.BlockData
import org.bukkit.util.BoundingBox
import org.bukkit.util.Vector

object SchematicToData {
  private val STRIPPED_SCHEMATIC_KEYS = setOf("BlockEntities", "TileEntities", "Entities")

  @Suppress("DEPRECATION")
  internal fun stripEntitiesFromSchematicStream(rawBytes: ByteArray): InputStream {
    return try {
      val namedTag =
          NBTInputStream(GZIPInputStream(ByteArrayInputStream(rawBytes))).use { nbtIn ->
            nbtIn.readNamedTag()
          }
      val rootTag = namedTag.tag as? CompoundTag ?: return ByteArrayInputStream(rawBytes)
      val strippedRoot = stripEntitiesFromRootCompound(rootTag)
      val outBytes = ByteArrayOutputStream()
      GZIPOutputStream(outBytes).use { gzipOut ->
        NBTOutputStream(gzipOut).use { nbtOut -> nbtOut.writeNamedTag(namedTag.name, strippedRoot) }
      }
      ByteArrayInputStream(outBytes.toByteArray())
    } catch (_: Exception) {
      ByteArrayInputStream(rawBytes)
    }
  }

  @Suppress("DEPRECATION")
  internal fun stripEntitiesFromRootCompound(root: CompoundTag): CompoundTag {
    val rootMap = LinkedHashMap<String, Tag<*, *>>(root.value)
    val schematicChild = rootMap["Schematic"] as? CompoundTag
    if (schematicChild != null) {
      rootMap["Schematic"] = stripEntitiesFromSchematicCompound(schematicChild)
      return CompoundTag(rootMap)
    }
    return stripEntitiesFromSchematicCompound(root)
  }

  @Suppress("DEPRECATION")
  private fun stripEntitiesFromSchematicCompound(schematic: CompoundTag): CompoundTag {
    val map = LinkedHashMap<String, Tag<*, *>>(schematic.value)
    for (key in STRIPPED_SCHEMATIC_KEYS) {
      map.remove(key)
    }
    val blocksTag = map["Blocks"] as? CompoundTag
    if (blocksTag != null) {
      val blocksMap = LinkedHashMap<String, Tag<*, *>>(blocksTag.value)
      for (key in STRIPPED_SCHEMATIC_KEYS) {
        blocksMap.remove(key)
      }
      map["Blocks"] = CompoundTag(blocksMap)
    }
    return CompoundTag(map)
  }

  fun fileToRawBlockData(file: File): MutableMap<Vector, BlockData>? {
    val rawBlockData = LinkedHashMap<Vector, BlockData>()
    if (file.isFile && file.exists()) {
      val format = ClipboardFormats.findByFile(file) ?: return null
      try {
        val rawBytes = FileInputStream(file).use { it.readBytes() }
        format.getReader(stripEntitiesFromSchematicStream(rawBytes)).use { reader ->
          val clipboard = reader.read()
          val region = clipboard.region
          val min = clipboard.minimumPoint

          for (y in 0 until region.getHeight()) {
            for (x in 0 until region.getWidth()) {
              for (z in 0 until region.getLength()) {
                val block = clipboard.getBlock(min.add(x, y, z))
                val bukkitBlockData = BukkitAdapter.adapt(block)
                if (!bukkitBlockData.material.isAir) {
                  rawBlockData[Vector(x, y, z)] = bukkitBlockData
                }
              }
            }
          }
        }
      } catch (e: Exception) {
        e.printStackTrace()
        return null
      }
      return rawBlockData
    }
    return null
  }

  fun size(raw: MutableMap<Vector, BlockData>): Pair<BoundingBox, Pair<Vector, Vector>> {
    if (raw.isEmpty()) throw NoSuchElementException()

    var minX = Double.MAX_VALUE
    var minY = Double.MAX_VALUE
    var minZ = Double.MAX_VALUE
    var maxX = -Double.MAX_VALUE
    var maxY = -Double.MAX_VALUE
    var maxZ = -Double.MAX_VALUE

    for (v in raw.keys) {
      if (v.x < minX) minX = v.x
      if (v.y < minY) minY = v.y
      if (v.z < minZ) minZ = v.z
      if (v.x > maxX) maxX = v.x
      if (v.y > maxY) maxY = v.y
      if (v.z > maxZ) maxZ = v.z
    }

    val minVec = Vector(minX, minY, minZ)
    val maxVec = Vector(maxX, maxY, maxZ)

    val sizeVec = Vector(maxX - minX + 1.0, maxY - minY + 1.0, maxZ - minZ + 1.0)
    val box = BoundingBox.of(Vector(0, 0, 0), sizeVec)

    return Pair(box, Pair(maxVec, minVec))
  }

  data class CompressedBox(
      val x: Int,
      val y: Int,
      val z: Int,
      val sizeX: Int,
      val sizeY: Int,
      val sizeZ: Int,
      val paletteId: Int,
  )

  private val AXIS_ORDERS =
      arrayOf(
          intArrayOf(1, 0, 2), // YXZ
          intArrayOf(0, 2, 1), // XZY
          intArrayOf(1, 2, 0), // YZX
          intArrayOf(0, 1, 2), // XYZ
          intArrayOf(2, 0, 1), // ZXY
          intArrayOf(2, 1, 0), // ZYX
      )

  internal fun isOpaqueFullCube(blockData: BlockData): Boolean {
    val material = blockData.material
    return !material.isAir && material.isOccluding
  }

  /**
   * 6-connected exterior flood-fill on a padded `(width+2) x (height+2) x (length+2)` grid. Returns
   * `ext[(gy+1)*pw*pl + (gx+1)*pl + (gz+1)] == true` for every non-opaque cell reachable from
   * outside the bounding box.
   */
  internal fun computeExteriorMask(
      width: Int,
      height: Int,
      length: Int,
      grid: IntArray,
      opaquePalette: BooleanArray,
  ): BooleanArray {
    val pw = width + 2
    val ph = height + 2
    val pl = length + 2
    val ext = BooleanArray(pw * ph * pl)
    val queue = IntArray(pw * ph * pl)
    var head = 0
    var tail = 0
    ext[0] = true
    queue[tail++] = 0

    val dx = intArrayOf(1, -1, 0, 0, 0, 0)
    val dy = intArrayOf(0, 0, 1, -1, 0, 0)
    val dz = intArrayOf(0, 0, 0, 0, 1, -1)

    while (head < tail) {
      val cur = queue[head++]
      val cz = cur % pl
      val tmp = cur / pl
      val cx = tmp % pw
      val cy = tmp / pw
      for (d in 0 until 6) {
        val nx = cx + dx[d]
        val ny = cy + dy[d]
        val nz = cz + dz[d]
        if (nx < 0 || nx >= pw || ny < 0 || ny >= ph || nz < 0 || nz >= pl) continue
        val nIdx = (ny * pw + nx) * pl + nz
        if (ext[nIdx]) continue
        val gx = nx - 1
        val gy = ny - 1
        val gz = nz - 1
        val passable =
            if (gx in 0 until width && gy in 0 until height && gz in 0 until length) {
              val pid = grid[(gy * width + gx) * length + gz]
              pid == 0 || !opaquePalette[pid]
            } else {
              true
            }
        if (passable) {
          ext[nIdx] = true
          queue[tail++] = nIdx
        }
      }
    }
    return ext
  }

  internal fun computeHiddenMask(
      width: Int,
      height: Int,
      length: Int,
      grid: IntArray,
      opaquePalette: BooleanArray,
  ): BooleanArray {
    val pw = width + 2
    val pl = length + 2
    val ext = computeExteriorMask(width, height, length, grid, opaquePalette)
    val dx = intArrayOf(1, -1, 0, 0, 0, 0)
    val dy = intArrayOf(0, 0, 1, -1, 0, 0)
    val dz = intArrayOf(0, 0, 0, 0, 1, -1)

    val hidden = BooleanArray(width * height * length)
    for (y in 0 until height) {
      for (x in 0 until width) {
        for (z in 0 until length) {
          val gi = (y * width + x) * length + z
          val pid = grid[gi]
          if (pid == 0 || !opaquePalette[pid]) {
            hidden[gi] = !ext[((y + 1) * pw + (x + 1)) * pl + (z + 1)]
          } else {
            var visible = false
            for (d in 0 until 6) {
              val nx = x + 1 + dx[d]
              val ny = y + 1 + dy[d]
              val nz = z + 1 + dz[d]
              if (ext[(ny * pw + nx) * pl + nz]) {
                visible = true
                break
              }
            }
            hidden[gi] = !visible
          }
        }
      }
    }
    return hidden
  }

  internal fun compressGrid(
      width: Int,
      height: Int,
      length: Int,
      grid: IntArray,
      opaquePalette: BooleanArray,
      cullHidden: Boolean,
  ): List<CompressedBox> {
    val hidden =
        if (cullHidden) computeHiddenMask(width, height, length, grid, opaquePalette) else null
    val orders = if (cullHidden) AXIS_ORDERS else arrayOf(AXIS_ORDERS[0], AXIS_ORDERS[1])
    var best: List<CompressedBox>? = null
    for (order in orders) {
      val candidate = compressGridOrder(width, height, length, grid, hidden, order)
      if (best == null || candidate.size < best.size) {
        best = candidate
      }
    }
    return best ?: emptyList()
  }

  private fun compressGridOrder(
      width: Int,
      height: Int,
      length: Int,
      grid: IntArray,
      hidden: BooleanArray?,
      axes: IntArray,
  ): List<CompressedBox> {
    val dims = intArrayOf(width, height, length)
    val used = BooleanArray(width * height * length)
    val boxes = ArrayList<CompressedBox>()
    val pos = IntArray(3)
    val sz = IntArray(3)

    for (y in 0 until height) {
      for (x in 0 until width) {
        for (z in 0 until length) {
          val gi = (y * width + x) * length + z
          val pid = grid[gi]
          if (pid == 0 || used[gi]) continue

          pos[0] = x
          pos[1] = y
          pos[2] = z
          sz[0] = 1
          sz[1] = 1
          sz[2] = 1
          used[gi] = true
          var anyVisible = hidden == null || !hidden[gi]

          for (ai in 0 until 3) {
            val ax = axes[ai]
            while (pos[ax] + sz[ax] < dims[ax]) {
              val x0 = if (ax == 0) pos[0] + sz[0] else pos[0]
              val x1 = if (ax == 0) x0 + 1 else pos[0] + sz[0]
              val y0 = if (ax == 1) pos[1] + sz[1] else pos[1]
              val y1 = if (ax == 1) y0 + 1 else pos[1] + sz[1]
              val z0 = if (ax == 2) pos[2] + sz[2] else pos[2]
              val z1 = if (ax == 2) z0 + 1 else pos[2] + sz[2]

              var canExpand = true
              outer@ for (cy in y0 until y1) {
                for (cx in x0 until x1) {
                  val rowBase = (cy * width + cx) * length
                  for (cz in z0 until z1) {
                    val ni = rowBase + cz
                    if (grid[ni] != pid || used[ni]) {
                      canExpand = false
                      break@outer
                    }
                  }
                }
              }
              if (!canExpand) break

              for (cy in y0 until y1) {
                for (cx in x0 until x1) {
                  val rowBase = (cy * width + cx) * length
                  for (cz in z0 until z1) {
                    val ni = rowBase + cz
                    used[ni] = true
                    if (!anyVisible && hidden != null && !hidden[ni]) {
                      anyVisible = true
                    }
                  }
                }
              }
              sz[ax]++
            }
          }

          if (anyVisible) {
            boxes.add(CompressedBox(pos[0], pos[1], pos[2], sz[0], sz[1], sz[2], pid))
          }
        }
      }
    }
    return boxes
  }

  fun compressBlockData(
      raw: MutableMap<Vector, BlockData>,
      cullHidden: Boolean = false,
  ): MutableMap<Vector, Pair<BlockData, Vector>> {
    if (raw.isEmpty()) return LinkedHashMap()
    val sizeResult = size(raw)
    val box = sizeResult.first
    val maxVec = sizeResult.second.first
    val minVec = sizeResult.second.second

    val minX = minVec.blockX
    val minY = minVec.blockY
    val minZ = minVec.blockZ
    val width = (maxVec.blockX - minX) + 1
    val height = (maxVec.blockY - minY) + 1
    val length = (maxVec.blockZ - minZ) + 1

    val palette = ArrayList<BlockData?>()
    palette.add(null)
    val paletteMap = HashMap<BlockData, Int>()
    val grid = IntArray(width * height * length)

    for ((vec, blockData) in raw) {
      val gx = vec.blockX - minX
      val gy = vec.blockY - minY
      val gz = vec.blockZ - minZ
      val pid =
          paletteMap.getOrPut(blockData) {
            val id = palette.size
            palette.add(blockData)
            id
          }
      grid[(gy * width + gx) * length + gz] = pid
    }

    val opaquePalette = BooleanArray(palette.size)
    for (i in 1 until palette.size) {
      opaquePalette[i] = isOpaqueFullCube(palette[i]!!)
    }

    val compressedBoxes = compressGrid(width, height, length, grid, opaquePalette, cullHidden)
    val center = box.center
    val result = LinkedHashMap<Vector, Pair<BlockData, Vector>>(compressedBoxes.size)
    for (b in compressedBoxes) {
      val blockData = palette[b.paletteId]!!.clone()
      val pos =
          Vector(b.x.toDouble() - center.x, b.y.toDouble() - center.y, b.z.toDouble() - center.z)
      result[pos] =
          Pair(blockData, Vector(b.sizeX.toDouble(), b.sizeY.toDouble(), b.sizeZ.toDouble()))
    }
    return result
  }
}
