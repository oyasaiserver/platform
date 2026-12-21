package io.oyasai.directstate.whisk.fawe

import com.sk89q.jnbt.NBTOutputStream
import com.sk89q.worldedit.bukkit.BukkitAdapter
import com.sk89q.worldedit.extent.clipboard.Clipboard
import com.sk89q.worldedit.extent.transform.BlockTransformExtent
import com.sk89q.worldedit.math.BlockVector3
import com.sk89q.worldedit.math.Vector3
import com.sk89q.worldedit.math.transform.Transform
import com.sk89q.worldedit.regions.CuboidRegion
import io.oyasai.directstate.whisk.WhiskConfig
import io.oyasai.directstate.whisk.WhiskPreviewBuild
import io.oyasai.directstate.whisk.preview.BlockSnapshot
import io.oyasai.directstate.whisk.preview.GreedyMesher
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import kotlin.math.roundToInt
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.NbtAccounter
import net.minecraft.nbt.NbtIo
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.data.BlockData

// FAWE クリップボードや大きい範囲からプレビュー用データを作る
internal class WhiskPreviewBuilder(private val config: WhiskConfig) {
  // 回転・反転したあとの範囲
  private data class TransformedBounds(
      val minX: Int,
      val minY: Int,
      val minZ: Int,
      val maxX: Int,
      val maxY: Int,
      val maxZ: Int,
  ) {
    val sizeX: Int
      get() = maxX - minX + 1

    val sizeY: Int
      get() = maxY - minY + 1

    val sizeZ: Int
      get() = maxZ - minZ + 1

    val volume: Long
      get() = sizeX.toLong() * sizeY.toLong() * sizeZ.toLong()
  }

  @Suppress("DEPRECATION")
  fun build(world: World, clipboardSession: WhiskClipboardSession): WhiskPreviewBuild {
    val transform = clipboardSession.transform

    if (clipboardSession.isHugeSelection || clipboardSession.holder == null) {
      return buildHugeWorldPreview(world, clipboardSession, transform)
    }

    val clipboard = clipboardSession.holder.clipboard
    val region = clipboard.region
    val min = region.minimumPoint
    val max = region.maximumPoint
    val origin = clipboard.origin
    val bounds = computeTransformedBounds(min, max, origin, transform)
    val entityCount = countNonPlayerEntities(clipboard)

    val snapX = clipboardSession.baseOrigin.x() + bounds.minX
    val snapY = clipboardSession.baseOrigin.y() + bounds.minY
    val snapZ = clipboardSession.baseOrigin.z() + bounds.minZ

    if (bounds.volume <= 0) {
      return WhiskPreviewBuild(
          BlockSnapshot.hugeSampled(snapX, snapY, snapZ, 1, 1, 1, entityCount),
          GreedyMesher.MeshResult.EMPTY,
      )
    }

    val isNonCuboid = region !is CuboidRegion
    if (bounds.volume > config.previewFullCaptureLimit) {
      val inverse = if (transform.isIdentity) null else transform.inverse()
      val mesh =
          GreedyMesher.sampleHugeShell(
              bounds.sizeX,
              bounds.sizeY,
              bounds.sizeZ,
              config.previewMaxEntities,
          ) { lx, ly, lz ->
            val sourcePos =
                inverseToSource(
                    lx + bounds.minX,
                    ly + bounds.minY,
                    lz + bounds.minZ,
                    origin,
                    inverse,
                )
            if (!isInBounds(sourcePos, min, max) || (isNonCuboid && !region.contains(sourcePos))) {
              return@sampleHugeShell null
            }
            var state = clipboard.getBlock(sourcePos)
            if (!transform.isIdentity) {
              state =
                  BlockTransformExtent.transform(state.toBaseBlock(), transform).toImmutableState()
            }
            BukkitAdapter.adapt(state)
          }
      val snapshot =
          BlockSnapshot.hugeSampled(
              snapX,
              snapY,
              snapZ,
              bounds.sizeX,
              bounds.sizeY,
              bounds.sizeZ,
              entityCount,
          )
      return WhiskPreviewBuild(snapshot, mesh)
    }

    val airData = Bukkit.createBlockData(Material.AIR)
    val totalBlocks = bounds.volume.toInt()
    val blocks = Array<BlockData>(totalBlocks) { airData }
    val blockEntities = arrayOfNulls<Any>(totalBlocks)

    for (y in min.y()..max.y()) {
      for (z in min.z()..max.z()) {
        for (x in min.x()..max.x()) {
          val pos = BlockVector3.at(x, y, z)
          if (isNonCuboid && !region.contains(pos)) continue

          var fullBlock = clipboard.getFullBlock(pos)
          if (fullBlock.blockType.material.isAir) continue
          if (!transform.isIdentity) {
            fullBlock = BlockTransformExtent.transform(fullBlock, transform)
          }

          val localX: Int
          val localY: Int
          val localZ: Int
          if (transform.isIdentity) {
            localX = (x - origin.x()) - bounds.minX
            localY = (y - origin.y()) - bounds.minY
            localZ = (z - origin.z()) - bounds.minZ
          } else {
            val transformed =
                transform.apply(
                    Vector3.at(
                        (x - origin.x()).toDouble(),
                        (y - origin.y()).toDouble(),
                        (z - origin.z()).toDouble(),
                    ),
                )
            localX = transformed.x().roundToInt() - bounds.minX
            localY = transformed.y().roundToInt() - bounds.minY
            localZ = transformed.z().roundToInt() - bounds.minZ
          }

          if (
              localX in 0 until bounds.sizeX &&
                  localY in 0 until bounds.sizeY &&
                  localZ in 0 until bounds.sizeZ
          ) {
            val index = (localY * bounds.sizeZ + localZ) * bounds.sizeX + localX
            blocks[index] = BukkitAdapter.adapt(fullBlock.toImmutableState())
            if (fullBlock.hasNbtData()) {
              val tag = convertJnbtToNms(fullBlock.nbtData)
              if (tag != null) {
                tag.remove("x")
                tag.remove("y")
                tag.remove("z")
                blockEntities[index] = tag
              }
            }
          }
        }
      }
    }

    val snapshot =
        BlockSnapshot.fromRaw(
            snapX,
            snapY,
            snapZ,
            bounds.sizeX,
            bounds.sizeY,
            bounds.sizeZ,
            blocks,
            blockEntities,
            entityCount,
        )
    val mesh = GreedyMesher.mesh(snapshot, config.previewMaxEntities, config.previewMaxRawBoxes)
    return WhiskPreviewBuild(snapshot, mesh)
  }

  private fun buildHugeWorldPreview(
      world: World,
      clipboardSession: WhiskClipboardSession,
      transform: Transform,
  ): WhiskPreviewBuild {
    val min = clipboardSession.sourceMin
    val max = clipboardSession.sourceMax
    val origin = clipboardSession.baseOrigin
    val bounds = computeTransformedBounds(min, max, origin, transform)
    val sourceRegion = clipboardSession.sourceRegion
    val isNonCuboid = sourceRegion != null && sourceRegion !is CuboidRegion
    val inverse = if (transform.isIdentity) null else transform.inverse()

    val mesh =
        GreedyMesher.sampleHugeShell(
            bounds.sizeX,
            bounds.sizeY,
            bounds.sizeZ,
            config.previewMaxEntities,
        ) { lx, ly, lz ->
          val worldPos =
              inverseToSource(lx + bounds.minX, ly + bounds.minY, lz + bounds.minZ, origin, inverse)
          if (
              !isInBounds(worldPos, min, max) || (isNonCuboid && !sourceRegion.contains(worldPos))
          ) {
            return@sampleHugeShell null
          }
          val blockData = world.getBlockAt(worldPos.x(), worldPos.y(), worldPos.z()).blockData
          if (GreedyMesher.isInvisibleForPreview(blockData.material)) return@sampleHugeShell null
          if (!transform.isIdentity) {
            val transformed =
                BlockTransformExtent.transform(
                        BukkitAdapter.adapt(blockData).toBaseBlock(),
                        transform,
                    )
                    .toImmutableState()
            return@sampleHugeShell BukkitAdapter.adapt(transformed)
          }
          blockData
        }

    val snapshot =
        BlockSnapshot.hugeSampled(
            origin.x() + bounds.minX,
            origin.y() + bounds.minY,
            origin.z() + bounds.minZ,
            bounds.sizeX,
            bounds.sizeY,
            bounds.sizeZ,
            0,
        )
    return WhiskPreviewBuild(snapshot, mesh)
  }

  private fun computeTransformedBounds(
      min: BlockVector3,
      max: BlockVector3,
      origin: BlockVector3,
      transform: Transform,
  ): TransformedBounds {
    if (transform.isIdentity) {
      return TransformedBounds(
          minX = min.x() - origin.x(),
          minY = min.y() - origin.y(),
          minZ = min.z() - origin.z(),
          maxX = max.x() - origin.x(),
          maxY = max.y() - origin.y(),
          maxZ = max.z() - origin.z(),
      )
    }
    var minX = Int.MAX_VALUE
    var minY = Int.MAX_VALUE
    var minZ = Int.MAX_VALUE
    var maxX = Int.MIN_VALUE
    var maxY = Int.MIN_VALUE
    var maxZ = Int.MIN_VALUE

    for (cx in intArrayOf(min.x() - origin.x(), max.x() - origin.x())) {
      for (cy in intArrayOf(min.y() - origin.y(), max.y() - origin.y())) {
        for (cz in intArrayOf(min.z() - origin.z(), max.z() - origin.z())) {
          val transformed = transform.apply(Vector3.at(cx.toDouble(), cy.toDouble(), cz.toDouble()))
          val rx = transformed.x().roundToInt()
          val ry = transformed.y().roundToInt()
          val rz = transformed.z().roundToInt()
          minX = minOf(minX, rx)
          minY = minOf(minY, ry)
          minZ = minOf(minZ, rz)
          maxX = maxOf(maxX, rx)
          maxY = maxOf(maxY, ry)
          maxZ = maxOf(maxZ, rz)
        }
      }
    }
    return TransformedBounds(minX, minY, minZ, maxX, maxY, maxZ)
  }

  private fun inverseToSource(
      relX: Int,
      relY: Int,
      relZ: Int,
      origin: BlockVector3,
      inverseTransform: Transform?,
  ): BlockVector3 {
    if (inverseTransform == null) {
      return BlockVector3.at(relX + origin.x(), relY + origin.y(), relZ + origin.z())
    }
    val source =
        inverseTransform.apply(Vector3.at(relX.toDouble(), relY.toDouble(), relZ.toDouble()))
    return BlockVector3.at(
        source.x().roundToInt() + origin.x(),
        source.y().roundToInt() + origin.y(),
        source.z().roundToInt() + origin.z(),
    )
  }

  private fun isInBounds(pos: BlockVector3, min: BlockVector3, max: BlockVector3): Boolean =
      pos.x() in min.x()..max.x() && pos.y() in min.y()..max.y() && pos.z() in min.z()..max.z()

  private fun countNonPlayerEntities(clipboard: Clipboard): Int {
    var count = 0
    for (entity in clipboard.entities) {
      val state = entity.state
      if (state != null && state.type.id() != "minecraft:player") count++
    }
    return count
  }

  @Suppress("DEPRECATION")
  private fun convertJnbtToNms(jnbtTag: com.sk89q.jnbt.CompoundTag?): CompoundTag? {
    if (jnbtTag == null) return null
    return try {
      val output = ByteArrayOutputStream()
      NBTOutputStream(output).use { it.writeNamedTag("", jnbtTag) }
      DataInputStream(ByteArrayInputStream(output.toByteArray())).use { input ->
        NbtIo.read(input, NbtAccounter.unlimitedHeap())
      }
    } catch (_: Throwable) {
      null
    }
  }
}
