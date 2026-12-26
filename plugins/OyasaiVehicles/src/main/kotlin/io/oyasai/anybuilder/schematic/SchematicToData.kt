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
import org.bukkit.Material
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
                if (bukkitBlockData.material != Material.AIR) {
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

  fun compressBlockData(
      raw: MutableMap<Vector, BlockData>
  ): MutableMap<Vector, Pair<BlockData, Vector>> {
    if (raw.isEmpty()) return LinkedHashMap()
    val (box, bounds) = size(raw)
    val min = bounds.second
    val yxz = compress(raw, box, min, Order.YXZ)
    val xzy = compress(raw, box, min, Order.XZY)
    return if (yxz.size <= xzy.size) yxz else xzy
  }

  private enum class Order {
    YXZ,
    XZY,
  }

  private fun compress(
      raw: Map<Vector, BlockData>,
      box: BoundingBox,
      min: Vector,
      order: Order,
  ): MutableMap<Vector, Pair<BlockData, Vector>> {
    val claimed = mutableSetOf<Vector>()
    val result = LinkedHashMap<Vector, Pair<BlockData, Vector>>()
    val center = box.center
    for ((origin, block) in raw) {
      if (!claimed.add(origin)) continue
      val pos = origin.clone().subtract(min).subtract(center)
      val extent = Cuboid(raw, claimed, origin, block).grow(order)
      result[pos] = block.clone() to extent
    }
    return result
  }

  private class Cuboid(
      val raw: Map<Vector, BlockData>,
      val claimed: MutableSet<Vector>,
      val origin: Vector,
      val block: BlockData,
  ) {
    fun grow(order: Order): Vector {
      val x: Int
      val y: Int
      val z: Int
      when (order) {
        Order.YXZ -> {
          y = line { dy -> Vector(0, dy, 0) }
          x = layers(y) { dx, dy, _ -> Vector(dx, dy, 0) }
          z = layers(x, y) { dz, dx, dy -> Vector(dx, dy, dz) }
        }
        Order.XZY -> {
          x = line { dx -> Vector(dx, 0, 0) }
          z = layers(x) { dz, dx, _ -> Vector(dx, 0, dz) }
          y = layers(x, z) { dy, dx, dz -> Vector(dx, dy, dz) }
        }
      }
      return Vector(x, y, z)
    }

    private inline fun line(offset: (Int) -> Vector): Int {
      var length = 1
      while (true) {
        val next = origin.clone().add(offset(length))
        if (raw[next] != block || !claimed.add(next)) return length
        length++
      }
    }

    // A partial layer must remain available to later cuboids in the input order.
    private inline fun layers(
        width: Int,
        depth: Int = 1,
        offset: (Int, Int, Int) -> Vector,
    ): Int {
      var length = 1
      while (true) {
        for (i in 0 until width) {
          for (j in 0 until depth) {
            val next = origin.clone().add(offset(length, i, j))
            if (raw[next] != block || next in claimed) return length
          }
        }
        for (i in 0 until width) {
          for (j in 0 until depth) {
            claimed.add(origin.clone().add(offset(length, i, j)))
          }
        }
        length++
      }
    }
  }
}
