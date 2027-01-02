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
import com.sk89q.worldedit.world.block.BaseBlock
import com.sk89q.worldedit.world.block.BlockState
import io.oyasai.directstate.whisk.WhiskApplyResult
import io.oyasai.directstate.whisk.WhiskClipboardHandle
import io.oyasai.directstate.whisk.WhiskConfig
import io.oyasai.directstate.whisk.WhiskPreviewBuild
import io.oyasai.directstate.whisk.WhiskSelectionBounds
import io.oyasai.directstate.whisk.WhiskWorldEditBackend
import io.oyasai.directstate.whisk.input.WhiskFeedback
import io.oyasai.directstate.whisk.preview.BlockSnapshot
import io.oyasai.directstate.whisk.tool.Extrude
import io.oyasai.directstate.whisk.tool.Scale
import io.oyasai.directstate.whisk.tool.ScaleAnchor
import io.oyasai.directstate.whisk.tool.ScaleFactors
import io.oyasai.directstate.whisk.tool.Smear
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.BitSet
import java.util.UUID
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import net.minecraft.nbt.CompoundTag as NmsCompoundTag
import net.minecraft.nbt.NbtAccounter
import net.minecraft.nbt.NbtIo
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.BlockFace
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
    runAsyncForActor(actor) {
      var clipboard: Clipboard? = null
      var captured: WhiskClipboardSession? = null
      try {
        val created = BlockArrayClipboard(copyRegion).apply { origin = center }
        clipboard = created
        buildReadOnlyEditSession(weWorld, actor).use { readSession ->
          val copy = ForwardExtentCopy(readSession, copyRegion, created, copyRegion.minimumPoint)
          // ForwardExtentCopy は sourceMask をエンティティに適用しないため、マジック選択時は下で個別に絞る
          copy.isCopyingEntities = maskCopy == null
          copy.isCopyingBiomes = true
          if (maskCopy != null) {
            copy.sourceMask = createPackedMask(maskCopy)
          }
          Operations.complete(copy)
          if (maskCopy != null) {
            captureFilteredEntities(readSession, copyRegion, maskCopy, created)
          }
        }
        WhiskClipboardSession.flushClipboard(created)
        captured =
            WhiskClipboardSession(
                holder = ClipboardHolder(created),
                baseOrigin = center,
                sourceMin = min,
                sourceMax = max,
                sourceMask = maskCopy,
                sourceRegion = copyRegion,
            )
      } catch (t: Throwable) {
        clipboard?.let(WhiskClipboardSession::disposeClipboard)
        plugin.logger.warning(
            "Whisk: failed to capture selection (${t.javaClass.simpleName}): ${t.message}"
        )
      } finally {
        val result = captured
        Bukkit.getScheduler()
            .runTask(
                plugin,
                Runnable {
                  onCompleteSync(result)
                },
            )
      }
    }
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
      onCompleteSync: (WhiskApplyResult) -> Unit,
  ) {
    val clipboardSession = handle as WhiskClipboardSession
    val actor = BukkitAdapter.adapt(player)
    val weWorld = BukkitAdapter.adapt(world)
    clipboardSession.retain()

    runAsyncForActor(actor) {
      var hitLimit = false
      var failed = false
      var blocksChanged = 0
      var temporaryClipboard: Clipboard? = null
      try {
        if (offsetX == 0 && offsetY == 0 && offsetZ == 0 && clipboardSession.isIdentityTransform())
            return@runAsyncForActor

        val copyRegion = resolveRegion(clipboardSession, weWorld)
        // 巨大範囲の読み取り用 EditSession を書き込み用 EditSession とネストさせないよう先に完了させる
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

        val session = WorldEdit.getInstance().sessionManager.get(actor)
        val editSession = session.createEditSession(actor)
        // setMask(null) で ResettableMask が reset() される前に複製しておく
        val moveMask =
            editSession.mask?.takeUnless { it === Masks.alwaysTrue() }?.let(::copyMaskIfSupported)
        var hadNonBlockChanges = false
        try {
          val targetOrigin = clipboardSession.baseOrigin.add(offsetX, offsetY, offsetZ)

          // フラグ・変形・重なりの有無で経路を分けず、常に同一座標へ二重書き込みしない単一経路で適用する
          // （FAWE の //undo は履歴を先頭から再生するため、消去と貼付で同じ座標を書くと消去結果が残る）
          // 元を消すときは //gmask とかが効かないようにマスクを外す
          editSession.mask = null
          if (
              copyEntities &&
                  removeSourceEntities(editSession, copyRegion, clipboardSession.sourceMask) > 0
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
        } finally {
          editSession.close()
          // エンティティ／バイオームのみ変更されたときに LocalSession.remember が size==0 で弾かないよう補う
          if (hadNonBlockChanges && editSession.size() == 0) {
            setEditSessionSize(editSession, 1)
          }
          blocksChanged = editSession.size()
          session.remember(editSession)
        }
      } catch (_: MaxChangedBlocksException) {
        hitLimit = true
      } catch (t: Throwable) {
        failed = true
        plugin.logger.warning(
            "Whisk: move operation failed (${t.javaClass.simpleName}): ${t.message}"
        )
      } finally {
        temporaryClipboard?.let(WhiskClipboardSession::disposeClipboard)
        clipboardSession.release()
        val result =
            WhiskApplyResult(
                applied = !failed && blocksChanged > 0,
                blocksChanged = blocksChanged,
                hitLimit = hitLimit,
            )
        notifyDone(player, hitLimit, failed) { onCompleteSync(result) }
      }
    }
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
      onCompleteSync: (WhiskApplyResult) -> Unit,
  ) {
    val clipboardSession = handle as WhiskClipboardSession
    val actor = BukkitAdapter.adapt(player)
    val weWorld = BukkitAdapter.adapt(world)
    val offsetsCopy = offsets.toList()
    clipboardSession.retain()

    runAsyncForActor(actor) {
      var hitLimit = false
      var failed = false
      var blocksChanged = 0
      var temporaryClipboard: Clipboard? = null
      try {
        if (offsetsCopy.isEmpty()) return@runAsyncForActor

        val copyRegion = resolveRegion(clipboardSession, weWorld)
        // 巨大範囲の読み取り用 EditSession を書き込み用 EditSession とネストさせないよう先に完了させる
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
        val clipboard = resolved.holder.clipboard
        val mayHaveNonBlockChanges =
            (copyEntities && hasCopyableEntities(clipboard)) ||
                (copyBiomes && clipboard.hasBiomes())

        val session = WorldEdit.getInstance().sessionManager.get(actor)
        val editSession = session.createEditSession(actor)
        try {
          if (keepExisting) {
            applyDestinationMask(editSession, editSession.mask, keepExisting = true)
          }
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
        } finally {
          editSession.close()
          if (mayHaveNonBlockChanges && editSession.size() == 0) {
            setEditSessionSize(editSession, 1)
          }
          blocksChanged = editSession.size()
          session.remember(editSession)
        }
      } catch (_: MaxChangedBlocksException) {
        hitLimit = true
      } catch (t: Throwable) {
        failed = true
        plugin.logger.warning(
            "Whisk: paste operation failed (${t.javaClass.simpleName}): ${t.message}"
        )
      } finally {
        temporaryClipboard?.let(WhiskClipboardSession::disposeClipboard)
        clipboardSession.release()
        val result =
            WhiskApplyResult(
                applied = !failed && blocksChanged > 0,
                blocksChanged = blocksChanged,
                hitLimit = hitLimit,
            )
        notifyDone(player, hitLimit, failed) { onCompleteSync(result) }
      }
    }
  }

  override fun applySmearAsync(
      player: Player,
      world: World,
      handle: WhiskClipboardHandle,
      offsetX: Int,
      offsetY: Int,
      offsetZ: Int,
      ignoreAir: Boolean,
      keepExisting: Boolean,
      onCompleteSync: (WhiskApplyResult) -> Unit,
  ) {
    val clipboardSession = handle as WhiskClipboardSession
    val actor = BukkitAdapter.adapt(player)
    val weWorld = BukkitAdapter.adapt(world)
    clipboardSession.retain()

    runAsyncForActor(actor) {
      var hitLimit = false
      var failed = false
      var blocksChanged = 0
      var temporaryClipboard: Clipboard? = null
      try {
        val steps = maxOf(abs(offsetX), abs(offsetY), abs(offsetZ))
        if (steps == 0) return@runAsyncForActor

        val copyRegion = resolveRegion(clipboardSession, weWorld)
        val resolved =
            resolveOrCaptureHolder(
                actor,
                weWorld,
                clipboardSession,
                copyRegion,
                copyEntities = false,
                copyBiomes = false,
            )
        temporaryClipboard = resolved.temporaryClipboard
        val clipboard = resolved.holder.clipboard
        val clipboardRegion = clipboard.region
        val sourceMask = clipboardSession.sourceMask
        val isNonCuboid = copyRegion !is CuboidRegion

        val session = WorldEdit.getInstance().sessionManager.get(actor)
        val editSession = session.createEditSession(actor)
        val sessionMask =
            editSession.mask?.takeUnless { it === Masks.alwaysTrue() }?.let(::copyMaskIfSupported)
        try {
          val planned = HashMap<Long, Pair<Int, BaseBlock>>()
          for (srcPos in clipboardRegion) {
            val sx = srcPos.x()
            val sy = srcPos.y()
            val sz = srcPos.z()
            if (sourceMask != null && BlockSnapshot.pack(sx, sy, sz) !in sourceMask) continue
            if (isNonCuboid && !copyRegion.contains(srcPos)) continue

            val fullBlock = clipboard.getFullBlock(srcPos)
            val isSrcAir = fullBlock.blockType.material.isAir
            if (ignoreAir && isSrcAir) continue

            for (step in 1..steps) {
              val tx = sx + Smear.symmetricRound(step.toDouble() * offsetX / steps)
              val ty = sy + Smear.symmetricRound(step.toDouble() * offsetY / steps)
              val tz = sz + Smear.symmetricRound(step.toDouble() * offsetZ / steps)
              val targetPos = BlockVector3.at(tx, ty, tz)

              val insideSource =
                  if (sourceMask != null) {
                    BlockSnapshot.pack(tx, ty, tz) in sourceMask
                  } else {
                    copyRegion.contains(targetPos)
                  }
              if (insideSource) continue

              val existingMat = editSession.getBlock(targetPos).blockType.material
              val isObstacle = !existingMat.isAir && existingMat.isMovementBlocker
              if ((!isSrcAir || ignoreAir) && isObstacle) break

              val dx = tx - sx
              val dy = ty - sy
              val dz = tz - sz
              val d2 = dx * dx + dy * dy + dz * dz
              val packed = BlockSnapshot.pack(tx, ty, tz)
              val prev = planned[packed]
              if (prev == null || d2 < prev.first) {
                planned[packed] = d2 to fullBlock
              }
            }
          }

          for ((packed, entry) in planned) {
            val destPos =
                BlockVector3.at(
                    BlockSnapshot.unpackX(packed),
                    BlockSnapshot.unpackY(packed),
                    BlockSnapshot.unpackZ(packed),
                )
            if (sessionMask != null && !sessionMask.test(destPos)) continue
            if (keepExisting && !editSession.getBlock(destPos).blockType.material.isAir) continue
            editSession.setBlock(destPos, entry.second)
          }
        } finally {
          editSession.close()
          blocksChanged = editSession.size()
          session.remember(editSession)
        }
      } catch (_: MaxChangedBlocksException) {
        hitLimit = true
      } catch (t: Throwable) {
        failed = true
        plugin.logger.warning(
            "Whisk: smear operation failed (${t.javaClass.simpleName}): ${t.message}"
        )
      } finally {
        temporaryClipboard?.let(WhiskClipboardSession::disposeClipboard)
        clipboardSession.release()
        val result =
            WhiskApplyResult(
                applied = !failed && blocksChanged > 0,
                blocksChanged = blocksChanged,
                hitLimit = hitLimit,
            )
        notifyDone(player, hitLimit, failed) { onCompleteSync(result) }
      }
    }
  }

  override fun applyExtrudeAsync(
      player: Player,
      world: World,
      origin: BlockVector,
      face: BlockFace,
      isExpand: Boolean,
      keepExisting: Boolean,
      radius: Int,
      onCompleteSync: (WhiskApplyResult) -> Unit,
  ) {
    val actor = BukkitAdapter.adapt(player)
    val minY = world.minHeight
    val maxY = world.maxHeight - 1
    val startX = origin.blockX
    val startY = origin.blockY
    val startZ = origin.blockZ

    runAsyncForActor(actor) {
      var hitLimit = false
      var failed = false
      var changedCount = 0
      var primaryMaterial: Material? = null
      try {
        val session = WorldEdit.getInstance().sessionManager.get(actor)
        val editSession = session.createEditSession(actor)
        val sessionMask =
            editSession.mask?.takeUnless { it === Masks.alwaysTrue() }?.let(::copyMaskIfSupported)
        try {
          val startPos = BlockVector3.at(startX, startY, startZ)
          val initialState = editSession.getBlock(startPos)
          val initialType = initialState.blockType
          if (initialType.material.isAir) return@runAsyncForActor
          primaryMaterial = Material.matchMaterial(initialType.id())

          val targets =
              Extrude.collectSurface(
                  startX = startX,
                  startY = startY,
                  startZ = startZ,
                  face = face,
                  minY = minY,
                  maxY = maxY,
                  radius = radius,
                  matchesInitial = { x, y, z ->
                    editSession.getBlock(BlockVector3.at(x, y, z)).blockType == initialType
                  },
                  isFrontExposed = { fx, fy, fz ->
                    if (fy !in minY..maxY) {
                      false
                    } else {
                      val mat = editSession.getBlock(BlockVector3.at(fx, fy, fz)).blockType.material
                      if (isExpand && keepExisting) mat.isAir
                      else (mat.isAir || !mat.isMovementBlocker)
                    }
                  },
              )
          if (targets.isEmpty()) return@runAsyncForActor

          if (isExpand) {
            val sourceBlocks = targets.map { pos ->
              pos to editSession.getFullBlock(BlockVector3.at(pos.blockX, pos.blockY, pos.blockZ))
            }
            for ((pos, fullBlock) in sourceBlocks) {
              val destPos =
                  BlockVector3.at(
                      pos.blockX + face.modX,
                      pos.blockY + face.modY,
                      pos.blockZ + face.modZ,
                  )
              if (destPos.y() !in minY..maxY) continue
              if (sessionMask != null && !sessionMask.test(destPos)) continue
              if (keepExisting && !editSession.getBlock(destPos).blockType.material.isAir) continue
              editSession.setBlock(destPos, fullBlock)
              changedCount++
            }
          } else {
            for (pos in targets) {
              val targetPos = BlockVector3.at(pos.blockX, pos.blockY, pos.blockZ)
              if (sessionMask != null && !sessionMask.test(targetPos)) continue
              editSession.setBlock(targetPos, weAir)
              changedCount++
            }
          }
        } finally {
          editSession.close()
          if (changedCount > 0) {
            session.remember(editSession)
          }
        }
      } catch (_: MaxChangedBlocksException) {
        hitLimit = true
      } catch (t: Throwable) {
        failed = true
        plugin.logger.warning(
            "Whisk: extrude operation failed (${t.javaClass.simpleName}): ${t.message}"
        )
      } finally {
        val result =
            WhiskApplyResult(
                applied = !failed && changedCount > 0,
                blocksChanged = changedCount,
                primaryMaterial = primaryMaterial,
                hitLimit = hitLimit,
            )
        notifyDone(player, hitLimit, failed) { onCompleteSync(result) }
      }
    }
  }

  override fun applyScaleAsync(
      player: Player,
      world: World,
      handle: WhiskClipboardHandle,
      scale: ScaleFactors,
      anchor: ScaleAnchor,
      ignoreAir: Boolean,
      keepExisting: Boolean,
      maxVolume: Long,
      onCompleteSync: (WhiskApplyResult) -> Unit,
  ) {
    val clipboardSession = handle as WhiskClipboardSession
    val actor = BukkitAdapter.adapt(player)
    val weWorld = BukkitAdapter.adapt(world)
    val minY = world.minHeight
    val maxY = world.maxHeight - 1
    clipboardSession.retain()

    runAsyncForActor(actor) {
      var hitLimit = false
      var failed = false
      var applied = false
      var blocksChanged = 0
      var temporaryClipboard: Clipboard? = null
      try {
        if (scale.isIdentity) {
          applied = true
          return@runAsyncForActor
        }

        val copyRegion = resolveRegion(clipboardSession, weWorld)
        val resolved =
            resolveOrCaptureHolder(
                actor,
                weWorld,
                clipboardSession,
                copyRegion,
                copyEntities = false,
                copyBiomes = false,
            )
        temporaryClipboard = resolved.temporaryClipboard
        val clipboard = resolved.holder.clipboard
        val clipboardRegion = clipboard.region
        val min = clipboardRegion.minimumPoint
        val max = clipboardRegion.maximumPoint
        val srcX = max.x() - min.x() + 1
        val srcY = max.y() - min.y() + 1
        val srcZ = max.z() - min.z() + 1

        val bounds = Scale.computeBounds(min.x(), min.y(), min.z(), srcX, srcY, srcZ, scale, anchor)
        if (bounds.volume <= 0 || bounds.volume > maxVolume) {
          return@runAsyncForActor
        }

        val sourceMask = clipboardSession.sourceMask
        val isNonCuboid = copyRegion !is CuboidRegion
        val session = WorldEdit.getInstance().sessionManager.get(actor)
        val editSession = session.createEditSession(actor)
        val sessionMask =
            editSession.mask?.takeUnless { it === Masks.alwaysTrue() }?.let(::copyMaskIfSupported)
        try {
          editSession.mask = null
          val writtenSource = SourceWriteTracker(copyRegion, sourceMask)
          val isUpscaleOnly = bounds.sizeX >= srcX && bounds.sizeY >= srcY && bounds.sizeZ >= srcZ
          val airState: BlockState = weAir

          for (dy in 0 until bounds.sizeY) {
            val worldY = bounds.originY + dy
            if (worldY !in minY..maxY) continue
            for (dz in 0 until bounds.sizeZ) {
              val worldZ = bounds.originZ + dz
              for (dx in 0 until bounds.sizeX) {
                val worldX = bounds.originX + dx
                val destPos = BlockVector3.at(worldX, worldY, worldZ)
                if (sessionMask != null && !sessionMask.test(destPos)) continue

                val insideSource = writtenSource.containsSource(destPos)
                if (
                    keepExisting &&
                        !insideSource &&
                        !editSession.getBlock(destPos).blockType.material.isAir
                ) {
                  continue
                }

                if (isUpscaleOnly) {
                  val sx = floor((dx + 0.5) * srcX / bounds.sizeX).toInt().coerceIn(0, srcX - 1)
                  val sy = floor((dy + 0.5) * srcY / bounds.sizeY).toInt().coerceIn(0, srcY - 1)
                  val sz = floor((dz + 0.5) * srcZ / bounds.sizeZ).toInt().coerceIn(0, srcZ - 1)
                  val srcPos = BlockVector3.at(min.x() + sx, min.y() + sy, min.z() + sz)
                  val validSource =
                      (sourceMask == null ||
                          BlockSnapshot.pack(srcPos.x(), srcPos.y(), srcPos.z()) in sourceMask) &&
                          (!isNonCuboid || copyRegion.contains(srcPos))
                  val fullBlock =
                      if (validSource) clipboard.getFullBlock(srcPos) else airState.toBaseBlock()
                  if (ignoreAir && fullBlock.blockType.material.isAir) continue
                  editSession.setBlock(destPos, fullBlock)
                  if (insideSource) writtenSource.markWritten(destPos)
                } else {
                  val sampledState =
                      Scale.sampleDownscaledVoxel(
                          dx,
                          dy,
                          dz,
                          bounds.sizeX,
                          bounds.sizeY,
                          bounds.sizeZ,
                          srcX,
                          srcY,
                          srcZ,
                          getSource = { sx, sy, sz ->
                            val srcPos = BlockVector3.at(min.x() + sx, min.y() + sy, min.z() + sz)
                            val validSource =
                                (sourceMask == null ||
                                    BlockSnapshot.pack(srcPos.x(), srcPos.y(), srcPos.z()) in
                                        sourceMask) && (!isNonCuboid || copyRegion.contains(srcPos))
                            if (validSource) clipboard.getBlock(srcPos) else airState
                          },
                          isAir = { it.blockType.material.isAir },
                          airValue = airState,
                      )
                  if (ignoreAir && sampledState.blockType.material.isAir) continue
                  editSession.setBlock(destPos, sampledState)
                  if (insideSource) writtenSource.markWritten(destPos)
                }
              }
            }
          }

          clearRemainingSourceBlocks(editSession, copyRegion, sourceMask, writtenSource)
          applied = true
        } finally {
          editSession.close()
          blocksChanged = editSession.size()
          session.remember(editSession)
        }
      } catch (_: MaxChangedBlocksException) {
        hitLimit = true
      } catch (t: Throwable) {
        failed = true
        plugin.logger.warning(
            "Whisk: scale operation failed (${t.javaClass.simpleName}): ${t.message}"
        )
      } finally {
        temporaryClipboard?.let(WhiskClipboardSession::disposeClipboard)
        clipboardSession.release()
        val succeeded = (applied || (hitLimit && blocksChanged > 0)) && !failed
        val result =
            WhiskApplyResult(
                applied = succeeded,
                blocksChanged = blocksChanged,
                hitLimit = hitLimit,
            )
        notifyDone(player, hitLimit, failed) { onCompleteSync(result) }
      }
    }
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

  private fun runAsyncForActor(actor: BukkitPlayer, task: () -> Unit) {
    val runnable = Runnable { task() }
    val dispatched =
        runCatching {
              val method =
                  actor.javaClass.getMethod(
                      "runAction",
                      Runnable::class.java,
                      Boolean::class.javaPrimitiveType,
                      Boolean::class.javaPrimitiveType,
                  )
              method.invoke(actor, runnable, false, true) as? Boolean == true
            }
            .getOrDefault(false)
    if (!dispatched) {
      Bukkit.getScheduler().runTaskAsynchronously(plugin, runnable)
    }
  }

  private fun hasCopyableEntities(clipboard: Clipboard): Boolean =
      clipboard.entities.any(::isCopyableEntity)

  private fun notifyDone(
      player: Player,
      hitLimit: Boolean,
      failed: Boolean,
      onCompleteSync: () -> Unit,
  ) {
    Bukkit.getScheduler()
        .runTask(
            plugin,
            Runnable {
              onCompleteSync()
              if (hitLimit && player.isOnline) {
                WhiskFeedback.notifyError(player, "FAWE上限到達")
                WhiskFeedback.sendChatError(player, "FAWEのブロック変更上限に達しました。")
              } else if (failed && player.isOnline) {
                WhiskFeedback.notifyError(player, "編集失敗")
                WhiskFeedback.sendChatError(player, "Whisk の編集適用中にエラーが発生しました。")
              }
            },
        )
  }
}
