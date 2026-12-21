package io.oyasai.directstate.whisk.preview

import org.bukkit.block.data.BlockData

// プレビュー用のスナップショット（巨大範囲のときはサイズとエンティティ数だけ持つ）
internal class BlockSnapshot
private constructor(
    val originX: Int,
    val originY: Int,
    val originZ: Int,
    val sizeX: Int,
    val sizeY: Int,
    val sizeZ: Int,
    private val blocks: Array<BlockData>?,
    private val blockEntities: Array<Any?>?,
    val entityCount: Int,
) {
  val isHugeSampled: Boolean
    get() = blocks == null

  fun get(x: Int, y: Int, z: Int): BlockData = blocks!![indexOf(x, y, z)]

  fun getBlockEntity(x: Int, y: Int, z: Int): Any? = blockEntities?.get(indexOf(x, y, z))

  fun collectNonAirWorldCoords(offsetX: Int, offsetY: Int, offsetZ: Int): Set<Long>? {
    if (blocks == null) return null
    val worldCoords = HashSet<Long>()
    for (y in 0 until sizeY) {
      for (z in 0 until sizeZ) {
        for (x in 0 until sizeX) {
          if (!get(x, y, z).material.isAir) {
            worldCoords.add(
                pack(originX + offsetX + x, originY + offsetY + y, originZ + offsetZ + z)
            )
          }
        }
      }
    }
    return worldCoords
  }

  private fun indexOf(x: Int, y: Int, z: Int): Int = (y * sizeZ + z) * sizeX + x

  companion object {
    fun hugeSampled(
        originX: Int,
        originY: Int,
        originZ: Int,
        sizeX: Int,
        sizeY: Int,
        sizeZ: Int,
        entityCount: Int,
    ): BlockSnapshot =
        BlockSnapshot(originX, originY, originZ, sizeX, sizeY, sizeZ, null, null, entityCount)

    fun fromBlocks(
        originX: Int,
        originY: Int,
        originZ: Int,
        sizeX: Int,
        sizeY: Int,
        sizeZ: Int,
        blocks: Array<BlockData>,
        entityCount: Int = 0,
    ): BlockSnapshot =
        BlockSnapshot(
            originX,
            originY,
            originZ,
            sizeX,
            sizeY,
            sizeZ,
            blocks,
            arrayOfNulls(blocks.size),
            entityCount,
        )

    fun fromRaw(
        originX: Int,
        originY: Int,
        originZ: Int,
        sizeX: Int,
        sizeY: Int,
        sizeZ: Int,
        blocks: Array<BlockData>,
        blockEntities: Array<Any?>?,
        entityCount: Int,
    ): BlockSnapshot {
      val entityArray =
          if (blockEntities != null && blockEntities.size == blocks.size) {
            blockEntities
          } else {
            arrayOfNulls(blocks.size)
          }
      return BlockSnapshot(
          originX,
          originY,
          originZ,
          sizeX,
          sizeY,
          sizeZ,
          blocks,
          entityArray,
          entityCount,
      )
    }

    // (x, y, z) を 1 つの Long に詰める（X:26bit | Z:26bit | Y:12bit）
    fun pack(x: Int, y: Int, z: Int): Long =
        ((x.toLong() and 0x3FFFFFFL) shl 38) or
            ((z.toLong() and 0x3FFFFFFL) shl 12) or
            (y.toLong() and 0xFFFL)

    fun unpackX(packed: Long): Int = (packed shr 38).toInt()

    fun unpackY(packed: Long): Int = ((packed shl 52) shr 52).toInt()

    fun unpackZ(packed: Long): Int = ((packed shl 26) shr 38).toInt()
  }
}
