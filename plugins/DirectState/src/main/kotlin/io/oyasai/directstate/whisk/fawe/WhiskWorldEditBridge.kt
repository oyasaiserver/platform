package io.oyasai.directstate.whisk.fawe

import com.sk89q.worldedit.EditSession
import com.sk89q.worldedit.EmptyClipboardException
import com.sk89q.worldedit.IncompleteRegionException
import com.sk89q.worldedit.LocalSession
import com.sk89q.worldedit.MaxChangedBlocksException
import com.sk89q.worldedit.WorldEdit
import com.sk89q.worldedit.bukkit.BukkitAdapter
import com.sk89q.worldedit.bukkit.BukkitPlayer
import com.sk89q.worldedit.extent.clipboard.BlockArrayClipboard
import com.sk89q.worldedit.function.mask.ExistingBlockMask
import com.sk89q.worldedit.function.mask.Mask
import com.sk89q.worldedit.function.mask.MaskIntersection
import com.sk89q.worldedit.function.mask.Masks
import com.sk89q.worldedit.function.operation.ForwardExtentCopy
import com.sk89q.worldedit.function.operation.Operations
import com.sk89q.worldedit.math.BlockVector3
import com.sk89q.worldedit.regions.CuboidRegion
import com.sk89q.worldedit.regions.Region
import com.sk89q.worldedit.regions.RegionOperationException
import com.sk89q.worldedit.regions.selector.CuboidRegionSelector
import com.sk89q.worldedit.session.ClipboardHolder
import io.oyasai.directstate.whisk.WhiskClipboardHandle
import io.oyasai.directstate.whisk.WhiskConfig
import io.oyasai.directstate.whisk.WhiskPreviewBuild
import io.oyasai.directstate.whisk.WhiskSelectionBounds
import io.oyasai.directstate.whisk.WhiskWorldEditBackend
import io.oyasai.directstate.whisk.input.WhiskFeedback
import io.oyasai.directstate.whisk.preview.BlockSnapshot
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

  override fun captureSelection(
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
  ): WhiskClipboardHandle? {
    val volume =
        (maxX - minX + 1).toLong() * (maxY - minY + 1).toLong() * (maxZ - minZ + 1).toLong()
    val weWorld = BukkitAdapter.adapt(world)
    val min = BlockVector3.at(minX, minY, minZ)
    val max = BlockVector3.at(maxX, maxY, maxZ)
    val center = BlockVector3.at((minX + maxX) / 2, (minY + maxY) / 2, (minZ + maxZ) / 2)
    val copyRegion: Region = (sourceRegion as? Region)?.clone() ?: CuboidRegion(weWorld, min, max)

    // 大きい範囲は確定時に読む
    if (volume > config.previewFullCaptureLimit && selectedMask == null) {
      return WhiskClipboardSession(
          baseOrigin = center,
          sourceMin = min,
          sourceMax = max,
          sourceRegion = copyRegion,
          isHugeSelection = true,
      )
    }

    val clipboard = BlockArrayClipboard(copyRegion).apply { origin = center }
    val maskCopy = selectedMask?.toSet()

    return try {
      WorldEdit.getInstance()
          .newEditSessionBuilder()
          .world(weWorld)
          .actor(BukkitAdapter.adapt(player))
          .build()
          .use { readSession ->
            val copy =
                ForwardExtentCopy(readSession, copyRegion, clipboard, copyRegion.minimumPoint)
            copy.isCopyingEntities = true
            copy.isCopyingBiomes = true
            if (maskCopy != null) {
              copy.sourceMask = createPackedMask(maskCopy)
            }
            Operations.complete(copy)
          }
      WhiskClipboardSession(
          holder = ClipboardHolder(clipboard),
          baseOrigin = center,
          sourceMin = min,
          sourceMax = max,
          sourceMask = maskCopy,
          sourceRegion = copyRegion,
      )
    } catch (t: Throwable) {
      plugin.logger.warning("Whisk: failed to capture selection: ${t.message}")
      null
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
      onCompleteSync: () -> Unit,
  ) {
    val clipboardSession = handle as WhiskClipboardSession
    val actor = BukkitAdapter.adapt(player)
    val weWorld = BukkitAdapter.adapt(world)

    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val session = WorldEdit.getInstance().sessionManager.get(actor)
              val editSession = session.createEditSession(actor)
              val sessionMask = editSession.mask
              var hitLimit = false
              try {
                val copyRegion = resolveRegion(clipboardSession, weWorld)
                val activeHolder =
                    resolveOrCaptureHolder(
                        actor,
                        weWorld,
                        clipboardSession,
                        copyRegion,
                        copyEntities,
                        copyBiomes,
                    )

                // 元を消すときは //gmask とかが効かないようにマスクを外す
                editSession.mask = null
                clearSourceBlocks(editSession, copyRegion, clipboardSession.sourceMask)
                if (copyEntities)
                    removeSourceEntities(editSession, copyRegion, clipboardSession.sourceMask)

                applyDestinationMask(editSession, sessionMask, keepExisting)
                val pasteOperation =
                    activeHolder
                        .createPaste(editSession)
                        .to(clipboardSession.baseOrigin.add(offsetX, offsetY, offsetZ))
                        .ignoreAirBlocks(ignoreAir)
                        .copyEntities(copyEntities)
                        .copyBiomes(copyBiomes)
                        .build()
                Operations.complete(pasteOperation)
              } catch (_: MaxChangedBlocksException) {
                hitLimit = true
              } catch (t: Throwable) {
                plugin.logger.warning("Whisk: move operation failed: ${t.message}")
              } finally {
                editSession.close()
                session.remember(editSession)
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

    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val session = WorldEdit.getInstance().sessionManager.get(actor)
              val editSession = session.createEditSession(actor)
              val sessionMask = editSession.mask
              var hitLimit = false
              try {
                val copyRegion = resolveRegion(clipboardSession, weWorld)
                val activeHolder =
                    resolveOrCaptureHolder(
                        actor,
                        weWorld,
                        clipboardSession,
                        copyRegion,
                        copyEntities,
                        copyBiomes,
                    )
                val effectiveBiomes =
                    if (clipboardSession.isPlayerClipboard) {
                      copyBiomes || activeHolder.clipboard.hasBiomes()
                    } else {
                      copyBiomes
                    }

                applyDestinationMask(editSession, sessionMask, keepExisting)
                for (offset in offsetsCopy) {
                  val pasteOperation =
                      activeHolder
                          .createPaste(editSession)
                          .to(clipboardSession.baseOrigin.add(offset[0], offset[1], offset[2]))
                          .ignoreAirBlocks(ignoreAir)
                          .copyEntities(copyEntities)
                          .copyBiomes(effectiveBiomes)
                          .build()
                  Operations.complete(pasteOperation)
                }
              } catch (_: MaxChangedBlocksException) {
                hitLimit = true
              } catch (t: Throwable) {
                plugin.logger.warning("Whisk: paste operation failed: ${t.message}")
              } finally {
                editSession.close()
                session.remember(editSession)
                notifyDone(player, hitLimit, onCompleteSync)
              }
            },
        )
  }

  private fun clearSourceBlocks(
      editSession: EditSession,
      copyRegion: Region,
      sourceMask: Set<Long>?,
  ) {
    if (sourceMask == null) {
      editSession.setBlocks(copyRegion, weAir)
      return
    }
    for (key in sourceMask) {
      val pos =
          BlockVector3.at(
              BlockSnapshot.unpackX(key),
              BlockSnapshot.unpackY(key),
              BlockSnapshot.unpackZ(key),
          )
      editSession.setBlock(pos, weAir)
    }
  }

  private fun resolveOrCaptureHolder(
      actor: BukkitPlayer,
      weWorld: com.sk89q.worldedit.world.World,
      clipboardSession: WhiskClipboardSession,
      copyRegion: Region,
      copyEntities: Boolean,
      copyBiomes: Boolean,
  ): ClipboardHolder {
    if (clipboardSession.holder != null) return clipboardSession.holder
    val clipboard = BlockArrayClipboard(copyRegion).apply { origin = clipboardSession.baseOrigin }
    WorldEdit.getInstance().newEditSessionBuilder().world(weWorld).actor(actor).build().use {
        readSession ->
      val copy = ForwardExtentCopy(readSession, copyRegion, clipboard, copyRegion.minimumPoint)
      copy.isCopyingEntities = copyEntities
      copy.isCopyingBiomes = copyBiomes
      Operations.complete(copy)
    }
    return ClipboardHolder(clipboard).also { it.transform = clipboardSession.transform }
  }

  private fun removeSourceEntities(
      editSession: EditSession,
      copyRegion: Region,
      sourceMask: Set<Long>?,
  ) {
    val checkRegion = copyRegion !is CuboidRegion
    for (entity in editSession.getEntities(copyRegion)) {
      val state = entity.state
      if (state != null && state.type.id() == "minecraft:player") continue

      val location = entity.location
      val bx = location.blockX
      val by = location.blockY
      val bz = location.blockZ
      if (checkRegion && !copyRegion.contains(BlockVector3.at(bx, by, bz))) continue
      if (
          sourceMask != null &&
              BlockSnapshot.pack(bx, by, bz) !in sourceMask &&
              BlockSnapshot.pack(bx, by - 1, bz) !in sourceMask
      ) {
        continue
      }
      entity.remove()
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
