package io.oyasai.anybuilder.carbuilder2.pack

import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

enum class BlockShapeKind {
  CUBE,
  COLUMN,
  ORIENTABLE,
  TRANSLUCENT,
  SLAB,
  STAIRS,
  CARPET,
  TRAPDOOR,
  WALL,
  PANE,
  FENCE,
  INVISIBLE,
}

/** 6 faces ordered: 0=down, 1=up, 2=north, 3=south, 4=west, 5=east. */
data class VanillaBlockEntry(
    val kind: BlockShapeKind,
    val down: String,
    val up: String,
    val north: String,
    val south: String,
    val west: String,
    val east: String,
    val translucent: Boolean = false,
) {
  fun faceTexture(dir: Int): String =
      when (dir) {
        0 -> down
        1 -> up
        2 -> north
        3 -> south
        4 -> west
        else -> east
      }
}

data class ResolvedBlockModel(
    val kind: BlockShapeKind,
    /** Textures for directions 0=down, 1=up, 2=north(-Z), 3=south(+Z), 4=west(-X), 5=east(+X). */
    val textures: Array<String>,
    val translucent: Boolean,
    val isOpaqueFullCube: Boolean,
    val facing: String = "north",
    val half: String = "bottom",
    val slabType: String = "bottom",
    val open: Boolean = false,
    val up: Boolean = true,
    val north: String = "none",
    val south: String = "none",
    val west: String = "none",
    val east: String = "none",
)

object VanillaBlockTextures {
  private val entries: Map<String, VanillaBlockEntry> by lazy { loadTable() }

  private fun loadTable(): Map<String, VanillaBlockEntry> {
    val stream =
        VanillaBlockTextures::class
            .java
            .classLoader
            .getResourceAsStream("carbuilder_block_textures.tsv") ?: return emptyMap()
    val map = HashMap<String, VanillaBlockEntry>(768)
    BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { reader ->
      while (true) {
        val line = reader.readLine() ?: break
        if (line.isBlank()) continue
        val parts = line.split('\t')
        if (parts.size < 8) continue
        val kind =
            when (parts[1]) {
              "cube" -> BlockShapeKind.CUBE
              "column" -> BlockShapeKind.COLUMN
              "orientable" -> BlockShapeKind.ORIENTABLE
              "translucent" -> BlockShapeKind.TRANSLUCENT
              "slab" -> BlockShapeKind.SLAB
              "stairs" -> BlockShapeKind.STAIRS
              "carpet" -> BlockShapeKind.CARPET
              "trapdoor" -> BlockShapeKind.TRAPDOOR
              "wall" -> BlockShapeKind.WALL
              "pane" -> BlockShapeKind.PANE
              "pane_translucent" -> BlockShapeKind.PANE
              "fence" -> BlockShapeKind.FENCE
              "invisible" -> BlockShapeKind.INVISIBLE
              else -> continue
            }
        val translucentHint = parts[1] == "translucent" || parts[1] == "pane_translucent"
        map[parts[0]] =
            VanillaBlockEntry(
                kind = kind,
                down = parts[2],
                up = parts[3],
                north = parts[4],
                south = parts[5],
                west = parts[6],
                east = parts[7],
                translucent = translucentHint,
            )
      }
    }
    return map
  }

  fun parseBlockId(blockState: String): String {
    val bracket = blockState.indexOf('[')
    val raw = if (bracket >= 0) blockState.substring(0, bracket) else blockState
    return raw.removePrefix("minecraft:")
  }

  fun parseProperties(blockState: String): Map<String, String> {
    val open = blockState.indexOf('[')
    if (open < 0) return emptyMap()
    val close = blockState.indexOf(']', open + 1)
    if (close <= open + 1) return emptyMap()
    val map = HashMap<String, String>(4)
    val body = blockState.substring(open + 1, close)
    var start = 0
    while (start < body.length) {
      val comma = body.indexOf(',', start).let { if (it < 0) body.length else it }
      val eq = body.indexOf('=', start)
      if (eq in (start + 1) until comma) {
        map[body.substring(start, eq)] = body.substring(eq + 1, comma)
      }
      start = comma + 1
    }
    return map
  }

  fun isSupported(blockState: String): Boolean = entries.containsKey(parseBlockId(blockState))

  fun resolve(blockState: String, flipX: Boolean = false): ResolvedBlockModel? {
    val blockId = parseBlockId(blockState)
    val entry = entries[blockId] ?: return null
    val props = parseProperties(blockState)

    val rawFacing = props["facing"] ?: "north"
    val facing =
        if (flipX) {
          when (rawFacing) {
            "east" -> "west"
            "west" -> "east"
            else -> rawFacing
          }
        } else {
          rawFacing
        }

    return when (entry.kind) {
      BlockShapeKind.CUBE -> {
        val tex =
            arrayOf(
                entry.down,
                entry.up,
                entry.north,
                entry.south,
                if (flipX) entry.east else entry.west,
                if (flipX) entry.west else entry.east,
            )
        ResolvedBlockModel(
            kind = BlockShapeKind.CUBE,
            textures = tex,
            translucent = false,
            isOpaqueFullCube = true,
        )
      }
      BlockShapeKind.TRANSLUCENT -> {
        val tex = arrayOf(entry.down, entry.up, entry.north, entry.south, entry.west, entry.east)
        ResolvedBlockModel(
            kind = BlockShapeKind.TRANSLUCENT,
            textures = tex,
            translucent = true,
            isOpaqueFullCube = false,
        )
      }
      BlockShapeKind.COLUMN -> {
        val axis = props["axis"] ?: "y"
        val end = entry.up
        val side = entry.north
        val tex =
            when (axis) {
              "x" -> arrayOf(side, side, side, side, end, end)
              "z" -> arrayOf(side, side, end, end, side, side)
              else -> arrayOf(end, end, side, side, side, side)
            }
        ResolvedBlockModel(
            kind = BlockShapeKind.COLUMN,
            textures = tex,
            translucent = false,
            isOpaqueFullCube = true,
        )
      }
      BlockShapeKind.ORIENTABLE -> {
        val front = entry.north
        val side = entry.south
        val tex =
            when (facing) {
              "south" -> arrayOf(entry.down, entry.up, side, front, side, side)
              "west" -> arrayOf(entry.down, entry.up, side, side, front, side)
              "east" -> arrayOf(entry.down, entry.up, side, side, side, front)
              else -> arrayOf(entry.down, entry.up, front, side, side, side)
            }
        ResolvedBlockModel(
            kind = BlockShapeKind.ORIENTABLE,
            textures = tex,
            translucent = false,
            isOpaqueFullCube = true,
            facing = facing,
        )
      }
      BlockShapeKind.SLAB -> {
        val slabType = props["type"] ?: "bottom"
        val tex = arrayOf(entry.down, entry.up, entry.north, entry.south, entry.west, entry.east)
        ResolvedBlockModel(
            kind = if (slabType == "double") BlockShapeKind.CUBE else BlockShapeKind.SLAB,
            textures = tex,
            translucent = false,
            isOpaqueFullCube = slabType == "double",
            slabType = slabType,
        )
      }
      BlockShapeKind.STAIRS -> {
        val half = props["half"] ?: "bottom"
        val tex = arrayOf(entry.down, entry.up, entry.north, entry.south, entry.west, entry.east)
        ResolvedBlockModel(
            kind = BlockShapeKind.STAIRS,
            textures = tex,
            translucent = false,
            isOpaqueFullCube = false,
            facing = facing,
            half = half,
        )
      }
      BlockShapeKind.CARPET -> {
        val tex = arrayOf(entry.down, entry.up, entry.north, entry.south, entry.west, entry.east)
        ResolvedBlockModel(
            kind = BlockShapeKind.CARPET,
            textures = tex,
            translucent = false,
            isOpaqueFullCube = false,
        )
      }
      BlockShapeKind.TRAPDOOR -> {
        val half = props["half"] ?: "bottom"
        val open = props["open"] == "true"
        val tex = arrayOf(entry.down, entry.up, entry.north, entry.south, entry.west, entry.east)
        ResolvedBlockModel(
            kind = BlockShapeKind.TRAPDOOR,
            textures = tex,
            translucent = false,
            isOpaqueFullCube = false,
            facing = facing,
            half = half,
            open = open,
        )
      }
      BlockShapeKind.WALL -> {
        val tex = arrayOf(entry.down, entry.up, entry.north, entry.south, entry.west, entry.east)
        val rawWest = props["west"] ?: "none"
        val rawEast = props["east"] ?: "none"
        ResolvedBlockModel(
            kind = BlockShapeKind.WALL,
            textures = tex,
            translucent = false,
            isOpaqueFullCube = false,
            up = (props["up"] ?: "true") == "true",
            north = props["north"] ?: "none",
            south = props["south"] ?: "none",
            west = if (flipX) rawEast else rawWest,
            east = if (flipX) rawWest else rawEast,
        )
      }
      BlockShapeKind.PANE,
      BlockShapeKind.FENCE -> {
        val tex = arrayOf(entry.down, entry.up, entry.north, entry.south, entry.west, entry.east)
        val rawWest = if (props["west"] == "true") "true" else "none"
        val rawEast = if (props["east"] == "true") "true" else "none"
        ResolvedBlockModel(
            kind = entry.kind,
            textures = tex,
            translucent = entry.translucent,
            isOpaqueFullCube = false,
            north = if (props["north"] == "true") "true" else "none",
            south = if (props["south"] == "true") "true" else "none",
            west = if (flipX) rawEast else rawWest,
            east = if (flipX) rawWest else rawEast,
        )
      }
      BlockShapeKind.INVISIBLE -> {
        val tex = arrayOf(entry.down, entry.up, entry.north, entry.south, entry.west, entry.east)
        ResolvedBlockModel(
            kind = BlockShapeKind.INVISIBLE,
            textures = tex,
            translucent = false,
            isOpaqueFullCube = false,
        )
      }
    }
  }
}
