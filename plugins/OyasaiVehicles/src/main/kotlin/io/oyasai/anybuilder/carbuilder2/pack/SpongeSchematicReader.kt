package io.oyasai.anybuilder.carbuilder2.pack

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.util.zip.GZIPInputStream

/**
 * Compact voxel grid cropped to the tight bounding box of non-air blocks, matching
 * `SchematicToData.size` + `SchematicToData.compressBlockData` coordinates.
 */
data class VoxelGrid(
    val width: Int,
    val height: Int,
    val length: Int,
    /** Palette IDs laid out as `(y * width + x) * length + z`; 0 = air. */
    val grid: IntArray,
    /** `palette[0] = null`; `palette[1..K]` = full Minecraft block state strings. */
    val palette: Array<String?>,
    val nonAirCount: Int,
)

/**
 * Lightweight, thread-safe, WorldEdit-free reader for Sponge Schematic v2 and v3 (`.schem`).
 *
 * Used by the async resource-pack baker so baking never touches Bukkit/WorldEdit state and runs in
 * pure JUnit tests as well as background server threads.
 */
object SpongeSchematicReader {
  private val AIR_IDS =
      setOf(
          "minecraft:air",
          "minecraft:cave_air",
          "minecraft:void_air",
          "minecraft:__reserved__",
      )
  private val HEAD_MARKER_IDS =
      setOf(
          "minecraft:skeleton_skull",
          "minecraft:skeleton_wall_skull",
          "minecraft:zombie_head",
          "minecraft:zombie_wall_head",
          "minecraft:creeper_head",
          "minecraft:creeper_wall_head",
      )

  fun read(file: File, stripHeadMarkers: Boolean): VoxelGrid? {
    if (!file.isFile) return null
    val root =
        try {
          DataInputStream(BufferedInputStream(GZIPInputStream(FileInputStream(file)))).use { dis ->
            val tagType = dis.readUnsignedByte()
            if (tagType != 10) return null
            dis.readUTF() // root name
            readCompound(dis)
          }
        } catch (_: Exception) {
          return null
        }

    @Suppress("UNCHECKED_CAST") val schem = (root["Schematic"] as? Map<String, Any>) ?: root
    val rawW = (schem["Width"] as? Number)?.toInt() ?: return null
    val rawH = (schem["Height"] as? Number)?.toInt() ?: return null
    val rawL = (schem["Length"] as? Number)?.toInt() ?: return null
    if (rawW <= 0 || rawH <= 0 || rawL <= 0) return null

    @Suppress("UNCHECKED_CAST") val blocksComp = schem["Blocks"] as? Map<String, Any>
    @Suppress("UNCHECKED_CAST")
    val rawPalette =
        (blocksComp?.get("Palette") as? Map<String, Any>)
            ?: (schem["Palette"] as? Map<String, Any>)
            ?: return null
    val blockBytes =
        (blocksComp?.get("Data") as? ByteArray) ?: (schem["BlockData"] as? ByteArray) ?: return null

    var maxPalId = 0
    for (v in rawPalette.values) {
      val id = (v as? Number)?.toInt() ?: continue
      if (id > maxPalId) maxPalId = id
    }
    val invPal = arrayOfNulls<String>(maxPalId + 1)
    for ((state, v) in rawPalette) {
      val id = (v as? Number)?.toInt() ?: continue
      if (id in invPal.indices) invPal[id] = state
    }

    val remap = HashMap<String, Int>()
    val compactPal = ArrayList<String?>()
    compactPal.add(null)
    val oldToNew = IntArray(invPal.size)
    for (i in invPal.indices) {
      val st = invPal[i] ?: continue
      val base = baseId(st)
      if (base in AIR_IDS) continue
      if (stripHeadMarkers && base in HEAD_MARKER_IDS) continue
      val nid =
          remap.getOrPut(st) {
            val idx = compactPal.size
            compactPal.add(st)
            idx
          }
      oldToNew[i] = nid
    }

    val rawGrid = IntArray(rawW * rawH * rawL)
    var minX = rawW
    var minY = rawH
    var minZ = rawL
    var maxX = -1
    var maxY = -1
    var maxZ = -1
    var nonAir = 0

    var bi = 0
    val blen = blockBytes.size
    for (y in 0 until rawH) {
      for (z in 0 until rawL) {
        for (x in 0 until rawW) {
          var value = 0
          var shift = 0
          while (bi < blen) {
            val b = blockBytes[bi++].toInt() and 0xFF
            value = value or ((b and 0x7F) shl shift)
            if ((b and 0x80) == 0) break
            shift += 7
          }
          val nid = if (value in oldToNew.indices) oldToNew[value] else 0
          if (nid != 0) {
            rawGrid[(y * rawW + x) * rawL + z] = nid
            nonAir++
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
            if (z < minZ) minZ = z
            if (z > maxZ) maxZ = z
          }
        }
      }
    }
    if (nonAir == 0) return null

    // Crop to tight bounding box so coordinates match SchematicToData.compressBlockData exactly.
    val cw = maxX - minX + 1
    val ch = maxY - minY + 1
    val cl = maxZ - minZ + 1
    val cropped =
        if (minX == 0 && minY == 0 && minZ == 0 && cw == rawW && ch == rawH && cl == rawL) {
          rawGrid
        } else {
          IntArray(cw * ch * cl).also { out ->
            for (y in 0 until ch) {
              for (x in 0 until cw) {
                val srcPos = ((y + minY) * rawW + (x + minX)) * rawL + minZ
                val dstPos = (y * cw + x) * cl
                System.arraycopy(rawGrid, srcPos, out, dstPos, cl)
              }
            }
          }
        }

    return VoxelGrid(
        width = cw,
        height = ch,
        length = cl,
        grid = cropped,
        palette = compactPal.toTypedArray(),
        nonAirCount = nonAir,
    )
  }

  private fun baseId(state: String): String {
    val bracket = state.indexOf('[')
    return if (bracket >= 0) state.substring(0, bracket) else state
  }

  private fun readCompound(dis: DataInputStream): Map<String, Any> {
    val map = LinkedHashMap<String, Any>()
    while (true) {
      val type =
          try {
            dis.readUnsignedByte()
          } catch (_: EOFException) {
            break
          }
      if (type == 0) break
      val name = dis.readUTF()
      val value = readTag(dis, type)
      if (value != null) map[name] = value
    }
    return map
  }

  private fun readTag(dis: DataInputStream, type: Int): Any? =
      when (type) {
        1 -> dis.readByte()
        2 -> dis.readShort()
        3 -> dis.readInt()
        4 -> dis.readLong()
        5 -> dis.readFloat()
        6 -> dis.readDouble()
        7 -> ByteArray(dis.readInt()).also { dis.readFully(it) }
        8 -> dis.readUTF()
        9 -> {
          val elemType = dis.readUnsignedByte()
          val count = dis.readInt()
          for (i in 0 until count) readTag(dis, elemType)
          null
        }
        10 -> readCompound(dis)
        11 -> {
          val len = dis.readInt()
          for (i in 0 until len) dis.readInt()
          null
        }
        12 -> {
          val len = dis.readInt()
          for (i in 0 until len) dis.readLong()
          null
        }
        else -> throw IllegalArgumentException("Unsupported NBT tag type: $type")
      }
}
