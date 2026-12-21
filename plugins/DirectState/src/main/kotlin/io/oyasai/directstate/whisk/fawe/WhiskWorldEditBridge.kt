package io.oyasai.directstate.whisk.fawe

import com.sk89q.jnbt.CompoundTag
import com.sk89q.jnbt.NBTInputStream
import com.sk89q.jnbt.NBTOutputStream
import com.sk89q.worldedit.EditSession
import com.sk89q.worldedit.EmptyClipboardException
import com.sk89q.worldedit.IncompleteRegionException
import com.sk89q.worldedit.LocalSession
import com.sk89q.worldedit.MaxChangedBlocksException
import com.sk89q.worldedit.WorldEdit
import com.sk89q.worldedit.bukkit.BukkitAdapter
import com.sk89q.worldedit.bukkit.BukkitPlayer
import com.sk89q.worldedit.entity.BaseEntity
import com.sk89q.worldedit.entity.Entity
import com.sk89q.worldedit.entity.metadata.EntityProperties
import com.sk89q.worldedit.extent.Extent
import com.sk89q.worldedit.extent.clipboard.BlockArrayClipboard
import com.sk89q.worldedit.extent.clipboard.Clipboard
import com.sk89q.worldedit.extent.transform.BlockTransformExtent
import com.sk89q.worldedit.function.entity.ExtentEntityCopy
import com.sk89q.worldedit.function.mask.ExistingBlockMask
import com.sk89q.worldedit.function.mask.Mask
import com.sk89q.worldedit.function.mask.MaskIntersection
import com.sk89q.worldedit.function.mask.Masks
import com.sk89q.worldedit.function.operation.ForwardExtentCopy
import com.sk89q.worldedit.function.operation.Operations
import com.sk89q.worldedit.function.visitor.EntityVisitor
import com.sk89q.worldedit.math.BlockVector3
import com.sk89q.worldedit.math.Vector3
import com.sk89q.worldedit.math.transform.Transform
import com.sk89q.worldedit.regions.CuboidRegion
import com.sk89q.worldedit.regions.Region
import com.sk89q.worldedit.regions.RegionOperationException
import com.sk89q.worldedit.regions.selector.CuboidRegionSelector
import com.sk89q.worldedit.session.ClipboardHolder
import com.sk89q.worldedit.util.Location
import io.oyasai.directstate.whisk.WhiskClipboardHandle
import io.oyasai.directstate.whisk.WhiskConfig
import io.oyasai.directstate.whisk.WhiskPreviewBuild
import io.oyasai.directstate.whisk.WhiskSelectionBounds
import io.oyasai.directstate.whisk.WhiskWorldEditBackend
import io.oyasai.directstate.whisk.input.WhiskFeedback
import io.oyasai.directstate.whisk.preview.BlockSnapshot
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.BitSet
import java.util.UUID
import kotlin.math.roundToInt
import net.minecraft.nbt.CompoundTag as NmsCompoundTag
import net.minecraft.nbt.NbtAccounter
import net.minecraft.nbt.NbtIo
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.util.BlockVector

// FAWE 連携（WorldEdit/FAWE の import は whisk.fawe だけに閉じ込める）
internal class WhiskWorldEditBridge(
    private val plugin: JavaPlugin,
    private val config: WhiskConfig,
) : WhiskWorldEditBackend {
  private val previewBuilder = WhiskPreviewBuilder(config)
  private val weAir by lazy { BukkitAdapter.adapt(Bukkit.createBlockData(Material.AIR)) }

  // --- 選択範囲 ---

  override fun getSelection(player: Player): WhiskSelectionBounds? {
    return try {
      val session = getSession(player)
      val selectionWorld = session.selectionWorld ?: return null
      if (selectionWorld.name != BukkitAdapter.adapt(player.world).name) return null

      val region = session.getSelection(selectionWorld)
      val min = region.minimumPoint
      val max = region.maximumPoint
      val cloned = region.clone()
      val nonCuboidName = if (cloned !is CuboidRegion) shortRegionName(cloned) else null
      WhiskSelectionBounds(
          world = player.world,
          pos1 = BlockVector(min.x(), min.y(), min.z()),
          pos2 = BlockVector(max.x(), max.y(), max.z()),
          nonCuboidRegionName = nonCuboidName,
          nativeRegion = if (nonCuboidName != null) cloned else null,
      )
    } catch (_: IncompleteRegionException) {
      null
    } catch (_: Throwable) {
      null
    }
  }

  override fun setPos1(player: Player, world: World, pos1: BlockVector) {
    updateCuboidSelection(player, world, pos1, null)
  }

  override fun setPos2(player: Player, world: World, pos2: BlockVector) {
    updateCuboidSelection(player, world, null, pos2)
  }

  override fun setSelection(player: Player, world: World, pos1: BlockVector, pos2: BlockVector) {
    updateCuboidSelection(player, world, pos1, pos2)
  }

  override fun clearSelection(player: Player) {
    try {
      val actor = BukkitAdapter.adapt(player)
      val session = WorldEdit.getInstance().sessionManager.get(actor)
      session.getRegionSelector(BukkitAdapter.adapt(player.world)).clear()
      session.dispatchCUISelection(actor)
    } catch (_: Throwable) {}
  }

  override fun shiftNativeRegion(nativeRegion: Any, ox: Int, oy: Int, oz: Int): Any? {
    val region = nativeRegion as? Region ?: return null
    return try {
      region.clone().also { it.shift(BlockVector3.at(ox, oy, oz)) }
    } catch (_: RegionOperationException) {
      null
    }
  }

  private fun updateCuboidSelection(
      player: Player,
      world: World,
      pos1: BlockVector?,
      pos2: BlockVector?,
  ) {
    try {
      val actor = BukkitAdapter.adapt(player)
      val session = WorldEdit.getInstance().sessionManager.get(actor)
      val weWorld = BukkitAdapter.adapt(world)
      var selector = session.getRegionSelector(weWorld)
      if (selector !is CuboidRegionSelector) {
        selector = CuboidRegionSelector(weWorld)
        session.setRegionSelector(weWorld, selector)
      }
      if (pos1 != null) selector.selectPrimary(toBlockVector3(pos1), null)
      if (pos2 != null) selector.selectSecondary(toBlockVector3(pos2), null)
      session.dispatchCUISelection(actor)
    } catch (_: Throwable) {}
  }

  // --- クリップボード・プレビュー ---

  override fun captureSelectionAsync(
      player: Player,
      world: World,
      minX: Int,
      minY: Int,
      minZ: Int,
      maxX: Int,
      maxY: Int,
      maxZ: Int,
      selectedMask: Set<Long>?,
      sourceRegion: Any?,
      onCompleteSync: (WhiskClipboardHandle?) -> Unit,
  ) {
    val volume =
        (maxX - minX + 1).toLong() * (maxY - minY + 1).toLong() * (maxZ - minZ + 1).toLong()
    val weWorld = BukkitAdapter.adapt(world)
    val actor = BukkitAdapter.adapt(player)
    val min = BlockVector3.at(minX, minY, minZ)
    val max = BlockVector3.at(maxX, maxY, maxZ)
    val center = BlockVector3.at((minX + maxX) / 2, (minY + maxY) / 2, (minZ + maxZ) / 2)
    val copyRegion: Region = (sourceRegion as? Region)?.clone() ?: CuboidRegion(weWorld, min, max)

    // 大きい範囲は確定時に読む
    if (volume > config.previewFullCaptureLimit && selectedMask == null) {
      onCompleteSync(
          WhiskClipboardSession(
              baseOrigin = center,
              sourceMin = min,
              sourceMax = max,
              sourceRegion = copyRegion,
              isHugeSelection = true,
          ),
      )
      return
    }

    val maskCopy = selectedMask?.toSet()
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val clipboard = BlockArrayClipboard(copyRegion).apply { origin = center }
              var captured: WhiskClipboardSession? = null
              try {
                buildReadOnlyEditSession(weWorld, actor).use { readSession ->
                  val copy =
                      ForwardExtentCopy(readSession, copyRegion, clipboard, copyRegion.minimumPoint)
                  // ForwardExtentCopy は sourceMask をエンティティに適用しないため、マジック選択時は下で個別に絞る
                  copy.isCopyingEntities = maskCopy == null
                  copy.isCopyingBiomes = true
                  if (maskCopy != null) {
                    copy.sourceMask = createPackedMask(maskCopy)
                  }
                  Operations.complete(copy)
                  if (maskCopy != null) {
                    captureFilteredEntities(readSession, copyRegion, maskCopy, clipboard)
                  }
                }
                WhiskClipboardSession.flushClipboard(clipboard)
                captured =
                    WhiskClipboardSession(
                        holder = ClipboardHolder(clipboard),
                        baseOrigin = center,
                        sourceMin = min,
                        sourceMax = max,
                        sourceMask = maskCopy,
                        sourceRegion = copyRegion,
                    )
              } catch (t: Throwable) {
                WhiskClipboardSession.disposeClipboard(clipboard)
                plugin.logger.warning("Whisk: failed to capture selection: ${t.message}")
              }
              val result = captured
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      Runnable {
                        onCompleteSync(result)
                      },
                  )
            },
        )
  }

  override fun capturePlayerClipboard(player: Player): WhiskClipboardHandle? {
    return try {
      val source = getSession(player).clipboard
      val holderCopy = ClipboardHolder(source.clipboard).apply { transform = source.transform }
      val location = player.location
      val origin = BlockVector3.at(location.blockX, location.blockY, location.blockZ)
      WhiskClipboardSession(
          holder = holderCopy,
          baseOrigin = origin,
          isPlayerClipboard = true,
      )
    } catch (_: EmptyClipboardException) {
      null
    } catch (t: Throwable) {
      plugin.logger.warning("Whisk: failed to capture clipboard: ${t.message}")
      null
    }
  }

  override fun buildPreview(world: World, handle: WhiskClipboardHandle): WhiskPreviewBuild =
      previewBuilder.build(world, handle as WhiskClipboardSession)

  // --- 非同期適用 ---

  override fun applyMoveAsync(
      player: Player,
      world: World,
      handle: WhiskClipboardHandle,
      offsetX: Int,
      offsetY: Int,
      offsetZ: Int,
      ignoreAir: Boolean,
      keepExisting: Boolean,
      copyEntities: Boolean,
      copyBiomes: Boolean,
      onCompleteSync: () -> Unit,
  ) {
    val clipboardSession = handle as WhiskClipboardSession
    val actor = BukkitAdapter.adapt(player)
    val weWorld = BukkitAdapter.adapt(world)
    clipboardSession.retain()

    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val session = WorldEdit.getInstance().sessionManager.get(actor)
              val editSession = session.createEditSession(actor)
              // setMask(null) で ResettableMask が reset() される前に複製しておく
              val moveMask =
                  editSession.mask
                      ?.takeUnless { it === Masks.alwaysTrue() }
                      ?.let(::copyMaskIfSupported)
              var hitLimit = false
              var temporaryClipboard: Clipboard? = null
              var hadNonBlockChanges = false
              try {
                val copyRegion = resolveRegion(clipboardSession, weWorld)
                if (
                    offsetX == 0 &&
                        offsetY == 0 &&
                        offsetZ == 0 &&
                        clipboardSession.isIdentityTransform()
                )
                    return@Runnable

                val resolved =
                    resolveOrCaptureHolder(
                        actor,
                        weWorld,
                        clipboardSession,
                        copyRegion,
                        copyEntities,
                        copyBiomes,
                    )
                temporaryClipboard = resolved.temporaryClipboard
                val targetOrigin = clipboardSession.baseOrigin.add(offsetX, offsetY, offsetZ)

                // フラグ・変形・重なりの有無で経路を分けず、常に同一座標へ二重書き込みしない単一経路で適用する
                // （FAWE の //undo は履歴を先頭から再生するため、消去と貼付で同じ座標を書くと消去結果が残る）
                // 元を消すときは //gmask とかが効かないようにマスクを外す
                editSession.mask = null
                if (
                    copyEntities &&
                        removeSourceEntities(editSession, copyRegion, clipboardSession.sourceMask) >
                            0
                ) {
                  hadNonBlockChanges = true
                }
                if (
                    applyMoveSingleWrite(
                        editSession = editSession,
                        activeHolder = resolved.holder,
                        copyRegion = copyRegion,
                        sourceMask = clipboardSession.sourceMask,
                        targetOrigin = targetOrigin,
                        sessionMask = moveMask,
                        ignoreAir = ignoreAir,
                        keepExisting = keepExisting,
                        copyEntities = copyEntities,
                        copyBiomes = copyBiomes,
                    )
                ) {
                  hadNonBlockChanges = true
                }
              } catch (_: MaxChangedBlocksException) {
                hitLimit = true
              } catch (t: Throwable) {
                plugin.logger.warning("Whisk: move operation failed: ${t.message}")
              } finally {
                editSession.close()
                // エンティティ／バイオームのみ変更されたときに LocalSession.remember が size==0 で弾かないよう補う
                if (hadNonBlockChanges && editSession.size() == 0) {
                  setEditSessionSize(editSession, 1)
                }
                session.remember(editSession)
                temporaryClipboard?.let(WhiskClipboardSession::disposeClipboard)
                clipboardSession.release()
                notifyDone(player, hitLimit, onCompleteSync)
              }
            },
        )
  }

  override fun applyPasteAsync(
      player: Player,
      world: World,
      handle: WhiskClipboardHandle,
      offsets: List<IntArray>,
      ignoreAir: Boolean,
      keepExisting: Boolean,
      copyEntities: Boolean,
      copyBiomes: Boolean,
      onCompleteSync: () -> Unit,
  ) {
    val clipboardSession = handle as WhiskClipboardSession
    val actor = BukkitAdapter.adapt(player)
    val weWorld = BukkitAdapter.adapt(world)
    val offsetsCopy = offsets.toList()
    clipboardSession.retain()

    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val session = WorldEdit.getInstance().sessionManager.get(actor)
              val editSession = session.createEditSession(actor)
              val sessionMask = editSession.mask
              var hitLimit = false
              var temporaryClipboard: Clipboard? = null
              try {
                val copyRegion = resolveRegion(clipboardSession, weWorld)
                val resolved =
                    resolveOrCaptureHolder(
                        actor,
                        weWorld,
                        clipboardSession,
                        copyRegion,
                        copyEntities,
                        copyBiomes,
                    )
                temporaryClipboard = resolved.temporaryClipboard

                applyDestinationMask(editSession, sessionMask, keepExisting)
                for (offset in offsetsCopy) {
                  val pasteOperation =
                      resolved.holder
                          .createPaste(editSession)
                          .to(clipboardSession.baseOrigin.add(offset[0], offset[1], offset[2]))
                          .ignoreAirBlocks(ignoreAir)
                          .copyEntities(copyEntities)
                          .copyBiomes(copyBiomes)
                          .build()
                  Operations.complete(pasteOperation)
                }
              } catch (_: MaxChangedBlocksException) {
                hitLimit = true
              } catch (t: Throwable) {
                plugin.logger.warning("Whisk: paste operation failed: ${t.message}")
              } finally {
                editSession.close()
                if (
                    (copyEntities || copyBiomes) &&
                        offsetsCopy.isNotEmpty() &&
                        editSession.size() == 0
                ) {
                  setEditSessionSize(editSession, 1)
                }
                session.remember(editSession)
                temporaryClipboard?.let(WhiskClipboardSession::disposeClipboard)
                clipboardSession.release()
                notifyDone(player, hitLimit, onCompleteSync)
              }
            },
        )
  }

  private fun applyMoveSingleWrite(
      editSession: EditSession,
      activeHolder: ClipboardHolder,
      copyRegion: Region,
      sourceMask: Set<Long>?,
      targetOrigin: BlockVector3,
      sessionMask: Mask?,
      ignoreAir: Boolean,
      keepExisting: Boolean,
      copyEntities: Boolean,
      copyBiomes: Boolean,
  ): Boolean {
    val clipboard = activeHolder.clipboard
    val clipboardRegion = clipboard.region
    val sourceOrigin = clipboard.origin
    val transform = activeHolder.transform
    val hasTransform = !transform.isIdentity
    val effectiveSessionMask = sessionMask?.takeUnless { it === Masks.alwaysTrue() }
    val writtenSource = SourceWriteTracker(copyRegion, sourceMask)
    var nonBlockChanged = false

    for (srcPos in clipboardRegion) {
      val fullBlock = clipboard.getFullBlock(srcPos)
      if (ignoreAir && fullBlock.blockType.material.isAir) continue

      val destPos = transformDestination(srcPos, sourceOrigin, targetOrigin, transform)
      if (effectiveSessionMask != null && !effectiveSessionMask.test(destPos)) continue

      val insideSource = writtenSource.containsSource(destPos)
      // 移動元の座標は今回空く場所なので -k でも上書きを許可する
      if (keepExisting && !insideSource && !editSession.getBlock(destPos).blockType.material.isAir)
          continue

      val finalBlock =
          if (hasTransform) BlockTransformExtent.transform(fullBlock, transform) else fullBlock
      editSession.setBlock(destPos, finalBlock)
      if (insideSource) writtenSource.markWritten(destPos)
    }

    if (copyBiomes && clipboard.hasBiomes()) {
      val seenDestCells = HashSet<Long>()
      for (srcPos in clipboardRegion) {
        if (
            sourceMask != null &&
                BlockSnapshot.pack(srcPos.x(), srcPos.y(), srcPos.z()) !in sourceMask
        )
            continue
        val destPos = transformDestination(srcPos, sourceOrigin, targetOrigin, transform)
        if (effectiveSessionMask != null && !effectiveSessionMask.test(destPos)) continue
        val cellKey = BlockSnapshot.pack(destPos.x() shr 2, destPos.y() shr 2, destPos.z() shr 2)
        if (!seenDestCells.add(cellKey)) continue
        val biome = clipboard.getBiome(srcPos) ?: continue
        if (editSession.setBiome(destPos, biome)) {
          nonBlockChanged = true
        }
      }
    }

    if (copyEntities) {
      val entities =
          clipboard.getEntities(clipboardRegion).mapNotNull { entity ->
            if (!isCopyableEntity(entity)) return@mapNotNull null
            val loc = entity.location
            if (!matchesSourceEntity(loc.blockX, loc.blockY, loc.blockZ, copyRegion, sourceMask))
                return@mapNotNull null
            rewriteLeashEntity(entity, sourceOrigin, targetOrigin, transform)
          }
      if (entities.isNotEmpty()) {
        val entityCopy =
            ExtentEntityCopy(
                sourceOrigin.toVector3(),
                editSession,
                targetOrigin.toVector3(),
                transform,
            )
        val visitor = EntityVisitor(entities.iterator(), entityCopy)
        Operations.complete(visitor)
        if (visitor.affected > 0) nonBlockChanged = true
      }
    }

    clearRemainingSourceBlocks(editSession, copyRegion, sourceMask, writtenSource)
    return nonBlockChanged
  }

  private fun clearRemainingSourceBlocks(
      editSession: EditSession,
      copyRegion: Region,
      sourceMask: Set<Long>?,
      writtenSource: SourceWriteTracker,
  ) {
    if (sourceMask == null) {
      for (pos in copyRegion) {
        if (!writtenSource.wasWritten(pos.x(), pos.y(), pos.z())) {
          editSession.setBlock(pos, weAir)
        }
      }
      return
    }
    for (key in sourceMask) {
      val x = BlockSnapshot.unpackX(key)
      val y = BlockSnapshot.unpackY(key)
      val z = BlockSnapshot.unpackZ(key)
      if (!writtenSource.wasWritten(x, y, z)) {
        editSession.setBlock(BlockVector3.at(x, y, z), weAir)
      }
    }
  }

  private fun transformDestination(
      pos: BlockVector3,
      sourceOrigin: BlockVector3,
      targetOrigin: BlockVector3,
      transform: Transform,
  ): BlockVector3 {
    val relX = pos.x() - sourceOrigin.x()
    val relY = pos.y() - sourceOrigin.y()
    val relZ = pos.z() - sourceOrigin.z()
    if (transform.isIdentity) {
      return targetOrigin.add(relX, relY, relZ)
    }
    val mapped = transform.apply(Vector3.at(relX.toDouble(), relY.toDouble(), relZ.toDouble()))
    return BlockVector3.at(
        targetOrigin.x() + mapped.x().roundToInt(),
        targetOrigin.y() + mapped.y().roundToInt(),
        targetOrigin.z() + mapped.z().roundToInt(),
    )
  }

  private class SourceWriteTracker(
      private val copyRegion: Region,
      private val sourceMask: Set<Long>?,
  ) {
    private val min = copyRegion.minimumPoint
    private val max = copyRegion.maximumPoint
    private val sizeX = max.x() - min.x() + 1
    private val sizeY = max.y() - min.y() + 1
    private val sizeZ = max.z() - min.z() + 1
    private val volume = sizeX.toLong() * sizeY.toLong() * sizeZ.toLong()
    private val bitSet =
        if (sourceMask == null && volume in 1..MAX_BITSET_VOLUME) BitSet(volume.toInt()) else null
    private val packedSet = if (bitSet == null) HashSet<Long>() else null

    fun containsSource(pos: BlockVector3): Boolean =
        if (sourceMask != null) {
          BlockSnapshot.pack(pos.x(), pos.y(), pos.z()) in sourceMask
        } else {
          copyRegion.contains(pos)
        }

    fun markWritten(pos: BlockVector3) {
      if (bitSet != null) {
        bitSet.set(index(pos.x(), pos.y(), pos.z()))
      } else {
        packedSet!!.add(BlockSnapshot.pack(pos.x(), pos.y(), pos.z()))
      }
    }

    fun wasWritten(x: Int, y: Int, z: Int): Boolean =
        if (bitSet != null) {
          bitSet.get(index(x, y, z))
        } else {
          BlockSnapshot.pack(x, y, z) in packedSet!!
        }

    private fun index(x: Int, y: Int, z: Int): Int =
        ((y - min.y()) * sizeZ + (z - min.z())) * sizeX + (x - min.x())

    companion object {
      private const val MAX_BITSET_VOLUME = 64_000_000L
    }
  }

  private data class ResolvedHolder(
      val holder: ClipboardHolder,
      val temporaryClipboard: Clipboard? = null,
  )

  private fun resolveOrCaptureHolder(
      actor: BukkitPlayer,
      weWorld: com.sk89q.worldedit.world.World,
      clipboardSession: WhiskClipboardSession,
      copyRegion: Region,
      copyEntities: Boolean,
      copyBiomes: Boolean,
  ): ResolvedHolder {
    if (clipboardSession.holder != null) return ResolvedHolder(clipboardSession.holder)
    val clipboard = BlockArrayClipboard(copyRegion).apply { origin = clipboardSession.baseOrigin }
    try {
      buildReadOnlyEditSession(weWorld, actor).use { readSession ->
        val copy = ForwardExtentCopy(readSession, copyRegion, clipboard, copyRegion.minimumPoint)
        copy.isCopyingEntities = copyEntities
        copy.isCopyingBiomes = copyBiomes
        Operations.complete(copy)
      }
      WhiskClipboardSession.flushClipboard(clipboard)
      return ResolvedHolder(
          holder = ClipboardHolder(clipboard).also { it.transform = clipboardSession.transform },
          temporaryClipboard = clipboard,
      )
    } catch (t: Throwable) {
      WhiskClipboardSession.disposeClipboard(clipboard)
      throw t
    }
  }

  private fun buildReadOnlyEditSession(
      weWorld: com.sk89q.worldedit.world.World,
      actor: BukkitPlayer,
  ): EditSession {
    val builder = WorldEdit.getInstance().newEditSessionBuilder().world(weWorld).actor(actor)
    runCatching { builder.javaClass.getMethod("changeSetNull").invoke(builder) }
    runCatching {
      builder.javaClass
          .getMethod("checkMemory", Boolean::class.javaPrimitiveType)
          .invoke(builder, false)
    }
    return builder.build()
  }

  private fun captureFilteredEntities(
      readSession: EditSession,
      copyRegion: Region,
      sourceMask: Set<Long>,
      clipboard: Clipboard,
  ) {
    for (entity in readSession.getEntities(copyRegion)) {
      if (!isCopyableEntity(entity)) continue
      val loc = entity.location
      if (!matchesSourceEntity(loc.blockX, loc.blockY, loc.blockZ, copyRegion, sourceMask)) continue
      val state = entity.state ?: continue
      clipboard.createEntity(loc, state)
    }
  }

  private fun removeSourceEntities(
      editSession: EditSession,
      copyRegion: Region,
      sourceMask: Set<Long>?,
  ): Int {
    var removed = 0
    for (entity in editSession.getEntities(copyRegion)) {
      if (!isCopyableEntity(entity)) continue
      val location = entity.location
      val bx = location.blockX
      val by = location.blockY
      val bz = location.blockZ
      if (!matchesSourceEntity(bx, by, bz, copyRegion, sourceMask)) continue
      val state = entity.state ?: continue
      val uuid = extractEntityUuid(state) ?: continue
      // EditSession.getEntities は生の BukkitEntity を返すため、entity.remove() ではなく
      // EditSession.removeEntity 経由で削除しないと FAWE の //undo に entityRemove が記録されない
      if (!removeEntityThroughEditSession(editSession, bx, by, bz, uuid)) {
        entity.remove()
      }
      removed++
    }
    return removed
  }

  private fun removeEntityThroughEditSession(
      editSession: EditSession,
      x: Int,
      y: Int,
      z: Int,
      uuid: UUID,
  ): Boolean =
      runCatching {
            val method =
                editSession.javaClass.getMethod(
                    "removeEntity",
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    UUID::class.java,
                )
            method.invoke(editSession, x, y, z, uuid)
            true
          }
          .getOrDefault(false)

  private fun isCopyableEntity(entity: Entity): Boolean {
    val state = entity.state ?: return false
    if (state.type.id() == "minecraft:player") return false
    val properties = entity.getFacet(EntityProperties::class.java)
    return properties == null || properties.isPasteable
  }

  private fun matchesSourceEntity(
      bx: Int,
      by: Int,
      bz: Int,
      copyRegion: Region,
      sourceMask: Set<Long>?,
  ): Boolean {
    if (copyRegion !is CuboidRegion && !copyRegion.contains(BlockVector3.at(bx, by, bz)))
        return false
    if (
        sourceMask != null &&
            BlockSnapshot.pack(bx, by, bz) !in sourceMask &&
            BlockSnapshot.pack(bx, by - 1, bz) !in sourceMask
    ) {
      return false
    }
    return true
  }

  @Suppress("DEPRECATION")
  private fun extractEntityUuid(state: BaseEntity): UUID? {
    val tag = toNmsCompound(state.nbtData) ?: return null
    val uuidInts = tag.getIntArray("UUID").orElse(null)
    if (uuidInts != null && uuidInts.size == 4) {
      val msb = (uuidInts[0].toLong() shl 32) or (uuidInts[1].toLong() and 0xFFFFFFFFL)
      val lsb = (uuidInts[2].toLong() shl 32) or (uuidInts[3].toLong() and 0xFFFFFFFFL)
      return UUID(msb, lsb)
    }
    val most = tag.getLong("UUIDMost").orElse(null)
    val least = tag.getLong("UUIDLeast").orElse(null)
    if (most != null && least != null) {
      return UUID(most, least)
    }
    return null
  }

  // リードの固定座標（旧形式 Leash.{X,Y,Z} および新形式 leash int[3]）を移動・回転に合わせて自前で変換する
  @Suppress("DEPRECATION")
  private fun rewriteLeashEntity(
      entity: Entity,
      sourceOrigin: BlockVector3,
      targetOrigin: BlockVector3,
      transform: Transform,
  ): Entity {
    val state = entity.state ?: return entity
    val rootTag = toNmsCompound(state.nbtData) ?: return entity
    var modified = false

    val legacyLeash = rootTag.getCompound("Leash").orElse(null)
    if (legacyLeash != null) {
      val lx = legacyLeash.getInt("X").orElse(null)
      val ly = legacyLeash.getInt("Y").orElse(null)
      val lz = legacyLeash.getInt("Z").orElse(null)
      if (lx != null && ly != null && lz != null) {
        val newPos =
            transformDestination(BlockVector3.at(lx, ly, lz), sourceOrigin, targetOrigin, transform)
        legacyLeash.putInt("X", newPos.x())
        legacyLeash.putInt("Y", newPos.y())
        legacyLeash.putInt("Z", newPos.z())
        rootTag.put("Leash", legacyLeash)
        modified = true
      }
    }

    val modernLeash = rootTag.getIntArray("leash").orElse(null)
    if (modernLeash != null && modernLeash.size == 3) {
      val oldPos = BlockVector3.at(modernLeash[0], modernLeash[1], modernLeash[2])
      val newPos = transformDestination(oldPos, sourceOrigin, targetOrigin, transform)
      rootTag.putIntArray("leash", intArrayOf(newPos.x(), newPos.y(), newPos.z()))
      modified = true
    }

    if (!modified) return entity
    val updatedJnbt = toJnbtCompound(rootTag) ?: return entity
    val updatedState = BaseEntity(state.type, updatedJnbt)
    return object : Entity {
      override fun getState(): BaseEntity = updatedState

      override fun getLocation(): Location = entity.location

      override fun setLocation(location: Location): Boolean = entity.setLocation(location)

      override fun getExtent(): Extent = entity.extent

      override fun remove(): Boolean = entity.remove()

      override fun <T> getFacet(cls: Class<out T>): T? = entity.getFacet(cls)
    }
  }

  @Suppress("DEPRECATION")
  private fun toNmsCompound(jnbtTag: CompoundTag?): NmsCompoundTag? {
    if (jnbtTag == null) return null
    return runCatching {
          val out = ByteArrayOutputStream()
          NBTOutputStream(out).use { it.writeNamedTag("", jnbtTag) }
          DataInputStream(ByteArrayInputStream(out.toByteArray())).use {
            NbtIo.read(it, NbtAccounter.unlimitedHeap())
          }
        }
        .getOrNull()
  }

  @Suppress("DEPRECATION")
  private fun toJnbtCompound(nmsTag: NmsCompoundTag): CompoundTag? =
      runCatching {
            val out = ByteArrayOutputStream()
            DataOutputStream(out).use { NbtIo.write(nmsTag, it) }
            NBTInputStream(ByteArrayInputStream(out.toByteArray())).use {
              it.readNamedTag().tag as? CompoundTag
            }
          }
          .getOrNull()

  private fun copyMaskIfSupported(mask: Mask): Mask =
      runCatching {
            mask.javaClass.getMethod("copy").invoke(mask) as? Mask
          }
          .getOrNull() ?: mask

  private fun setEditSessionSize(editSession: EditSession, size: Int) {
    runCatching {
      editSession.javaClass
          .getMethod("setSize", Int::class.javaPrimitiveType)
          .invoke(editSession, size)
    }
  }

  private fun createPackedMask(maskCopy: Set<Long>): Mask =
      java.lang.reflect.Proxy.newProxyInstance(
          Mask::class.java.classLoader,
          arrayOf(Mask::class.java),
      ) { proxy, method, args ->
        when (method.name) {
          "test" -> {
            val v = args?.firstOrNull() as? BlockVector3 ?: return@newProxyInstance false
            BlockSnapshot.pack(v.x(), v.y(), v.z()) in maskCopy
          }
          "copy" -> proxy
          "toMask2D" -> null
          "toString" -> "WhiskPackedMask(size=${maskCopy.size})"
          "hashCode" -> System.identityHashCode(proxy)
          "equals" -> proxy === args?.firstOrNull()
          else ->
              if (method.isDefault) {
                java.lang.reflect.InvocationHandler.invokeDefault(
                    proxy,
                    method,
                    *(args ?: emptyArray()),
                )
              } else {
                null
              }
        }
      } as Mask

  private fun applyDestinationMask(
      editSession: EditSession,
      sessionMask: Mask?,
      keepExisting: Boolean,
  ) {
    val keepMask = if (keepExisting) Masks.negate(ExistingBlockMask(editSession)) else null
    editSession.mask =
        when {
          sessionMask != null && keepMask != null -> MaskIntersection(sessionMask, keepMask)
          keepMask != null -> keepMask
          else -> sessionMask
        }
  }

  private fun resolveRegion(
      clipboardSession: WhiskClipboardSession,
      weWorld: com.sk89q.worldedit.world.World,
  ): Region =
      clipboardSession.sourceRegion?.clone()
          ?: CuboidRegion(weWorld, clipboardSession.sourceMin, clipboardSession.sourceMax)

  private fun getSession(player: Player): LocalSession =
      WorldEdit.getInstance().sessionManager.get(BukkitAdapter.adapt(player))

  private fun toBlockVector3(vector: BlockVector): BlockVector3 =
      BlockVector3.at(vector.blockX, vector.blockY, vector.blockZ)

  private fun shortRegionName(region: Region): String {
    val name = region.javaClass.simpleName
    return if (name.endsWith("Region")) name.substring(0, name.length - 6) else name
  }

  private fun notifyDone(player: Player, hitLimit: Boolean, onCompleteSync: () -> Unit) {
    Bukkit.getScheduler()
        .runTask(
            plugin,
            Runnable {
              onCompleteSync()
              if (hitLimit && player.isOnline) {
                WhiskFeedback.notifyError(player, "FAWE上限到達")
                WhiskFeedback.sendChatError(player, "FAWEのブロック変更上限に達しました。")
              }
            },
        )
  }
}
