package io.oyasai.directstate.whisk

import io.oyasai.directstate.api.event.DirectStateAction
import io.oyasai.directstate.fireDirectStateAction
import io.oyasai.directstate.settings.PlayerSettings
import io.oyasai.directstate.settings.PlayerSettingsStore
import io.oyasai.directstate.whisk.input.WhiskActionBar
import io.oyasai.directstate.whisk.input.WhiskFeedback
import io.oyasai.directstate.whisk.preview.BlockDisplayPreview
import io.oyasai.directstate.whisk.preview.BlockSnapshot
import io.oyasai.directstate.whisk.preview.GreedyMesher
import io.oyasai.directstate.whisk.selection.BlockOffset
import io.oyasai.directstate.whisk.selection.MagicSelector
import io.oyasai.directstate.whisk.selection.WhiskGeometry
import io.oyasai.directstate.whisk.selection.WhiskSelection
import io.oyasai.directstate.whisk.tool.Scale
import io.oyasai.directstate.whisk.tool.ScaleAnchor
import io.oyasai.directstate.whisk.tool.ScaleFactors
import io.oyasai.directstate.whisk.tool.Smear
import org.bukkit.Axis
import org.bukkit.FluidCollisionMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.World
import org.bukkit.block.BlockFace
import org.bukkit.entity.Player
import org.bukkit.util.BlockVector

// プレイヤーごとの Whisk 状態（選択 → プレビュー → 移動/回転/反転 → 適用）
internal class WhiskSession(
    private val config: WhiskConfig,
    private val backend: WhiskWorldEditBackend,
    private val playerSettings: PlayerSettingsStore,
) {
  // プレビュー中だけ使うデータ
  private class ActivePreview(
      val world: World,
      val clipboard: WhiskClipboardHandle,
      var snapshot: BlockSnapshot,
      var mesh: GreedyMesher.MeshResult,
      val isPasteMode: Boolean,
      var moveOffset: BlockOffset = BlockOffset.ZERO,
      var stackCount: BlockOffset = BlockOffset.ZERO,
      var smearOffset: BlockOffset = BlockOffset.ZERO,
      var scaleFactors: ScaleFactors = ScaleFactors.ONE,
      var scaleAxisMode: Boolean = false,
      var scaleAnchor: ScaleAnchor = ScaleAnchor.BOTTOM_CENTER,
  )

  private val previewDisplay = BlockDisplayPreview(config)
  private val selection = WhiskSelection()
  @Volatile private var isBound: Boolean = false
  @Volatile private var activePreview: ActivePreview? = null
  @Volatile private var isApplyingEdit: Boolean = false
  @Volatile private var isCapturingPreview: Boolean = false
  private var previewCaptureGeneration: Long = 0L
  private var applyGeneration: Long = 0L
  private var pendingScrollDelta: BlockOffset = BlockOffset.ZERO
  private var pendingScaleFactors: ScaleFactors = ScaleFactors.ONE

  private var lastToolType: WhiskToolType? = null
  private var lastPreviewMode: WhiskPreviewMode? = null
  private var lastOutlineMaterial: String? = null

  val isPreviewing: Boolean
    get() = activePreview != null

  val hasSelection: Boolean
    get() = selection.isComplete

  val hasBoundSelection: Boolean
    get() = isBound && selection.isComplete

  // --- 設定・モード切替 ---

  fun currentTool(player: Player): WhiskToolType = playerSettings.get(player.uniqueId).whiskToolType

  fun isExplicitBindEnabled(player: Player): Boolean =
      playerSettings.get(player.uniqueId).whiskExplicitBind

  fun isScrollLocked(player: Player): Boolean {
    if (isPreviewing || isCapturingPreview) return true
    if (currentTool(player) == WhiskToolType.EXTRUDE) return player.isSneaking
    return if (isExplicitBindEnabled(player)) {
      hasBoundSelection
    } else {
      hasSelection || backend.getSelection(player) != null
    }
  }

  fun resolveMagicRadius(settings: PlayerSettings): Int =
      (settings.whiskMagicRadius ?: config.magicDefaultRadius).coerceIn(1, config.magicMaxRadius)

  fun resolveExtrudeRadius(settings: PlayerSettings): Int =
      (settings.whiskExtrudeRadius ?: config.extrudeDefaultRadius).coerceIn(
          1,
          config.extrudeMaxRadius,
      )

  fun resolveBigStep(settings: PlayerSettings): Int =
      (settings.whiskBigStep ?: config.defaultBigStep).let {
        if (it <= 0) 0 else it.coerceAtMost(config.maxBigStep)
      }

  fun resolveOutlineMaterial(settings: PlayerSettings): Material =
      Material.matchMaterial(settings.whiskOutlineMaterial)?.takeIf { it.isBlock && !it.isAir }
          ?: Material.LIGHT_BLUE_STAINED_GLASS

  fun setTool(player: Player, newTool: WhiskToolType) {
    val current = currentTool(player)
    if (current == newTool && !isPreviewing) {
      sendActionBar(player)
      return
    }
    if (current != newTool) {
      if (isPreviewing || isCapturingPreview) exitPreview(player)
      playerSettings.update(player.uniqueId) {
        it.whiskToolType = newTool
        it.playerName = player.name
      }
      WhiskFeedback.notifyModeChange(player, newTool)
    }
    lastToolType = newTool
    if (!isPreviewing && !isCapturingPreview) {
      reconcileWithWorldEdit(player)
      refreshSelectionBox(player)
    }
    sendActionBar(player)
  }

  fun cycleTool(player: Player): WhiskToolType {
    val settings = playerSettings.get(player.uniqueId)
    val current = settings.whiskToolType
    val nextTool = current.nextQuick(settings.whiskQuickTools)
    if (nextTool == null) {
      WhiskFeedback.notifyQuickToolsEmpty(player)
      playClick(player, 0.7f)
      sendActionBar(player)
      return current
    }
    setTool(player, nextTool)
    playClick(player, 1.2f)
    return nextTool
  }

  fun setPreviewMode(player: Player, mode: WhiskPreviewMode) {
    playerSettings.update(player.uniqueId) {
      it.whiskPreviewMode = mode
      it.playerName = player.name
    }
    lastPreviewMode = mode
    if (isPreviewing) rebuildPreview(player)
    WhiskFeedback.notifyPreviewMode(player, mode)
    sendActionBar(player)
  }

  fun togglePreviewMode(player: Player): WhiskPreviewMode {
    val nextMode = playerSettings.get(player.uniqueId).whiskPreviewMode.toggle()
    setPreviewMode(player, nextMode)
    playClick(player, 1.35f)
    return nextMode
  }

  fun setOutlineMaterial(player: Player, material: Material) {
    playerSettings.update(player.uniqueId) {
      it.whiskOutlineMaterial = material.name
      it.playerName = player.name
    }
    lastOutlineMaterial = material.name
    if (
        isPreviewing &&
            playerSettings.get(player.uniqueId).whiskPreviewMode == WhiskPreviewMode.OUTLINE
    ) {
      rebuildPreview(player)
    }
    sendActionBar(player)
  }

  fun onSettingsUpdated(player: Player) {
    val settings = playerSettings.get(player.uniqueId)
    val toolChanged = lastToolType != null && lastToolType != settings.whiskToolType
    val previewChanged = lastPreviewMode != null && lastPreviewMode != settings.whiskPreviewMode
    val outlineChanged =
        lastOutlineMaterial != null && lastOutlineMaterial != settings.whiskOutlineMaterial
    lastToolType = settings.whiskToolType
    lastPreviewMode = settings.whiskPreviewMode
    lastOutlineMaterial = settings.whiskOutlineMaterial

    if (isPreviewing || isCapturingPreview) {
      if (toolChanged) {
        exitPreview(player)
      } else if (
          isPreviewing &&
              (previewChanged ||
                  (outlineChanged && settings.whiskPreviewMode == WhiskPreviewMode.OUTLINE))
      ) {
        rebuildPreview(player)
      }
    }
    if (!isPreviewing && !isCapturingPreview) {
      reconcileWithWorldEdit(player)
    }
    refreshSelectionBox(player)
    sendActionBar(player)
  }

  fun onWandEquipped(player: Player) {
    if (!isPreviewing && !isCapturingPreview) {
      reconcileWithWorldEdit(player)
      refreshSelectionBox(player)
    }
    sendActionBar(player)
  }

  // --- 入力 ---

  fun leftClick(player: Player, clicked: BlockVector?, face: BlockFace? = null) {
    if (isApplyingEdit || isCapturingPreview) return
    if (isPreviewing) {
      confirm(player)
      return
    }
    val tool = currentTool(player)
    if (tool == WhiskToolType.EXTRUDE) {
      if (clicked != null && face != null) {
        runExtrude(player, clicked, face, isExpand = false)
      }
      return
    }
    if (isExplicitBindEnabled(player) && !isBound && !selection.hasAnyPoint) {
      val faweBounds = backend.getSelection(player)
      if (faweBounds != null) {
        bindSelection(player, faweBounds)
        return
      }
    }
    if (clicked == null) return

    reconcileWithWorldEdit(player)
    ensureSameWorld(player)
    selection.setPos1(player.world, clicked)
    backend.setPos1(player, selection.world!!, selection.pos1!!)
    if (selection.isComplete) isBound = true
    refreshSelectionBox(player)
    playClick(player, 1.0f)
    sendActionBar(player)
  }

  fun shiftLeftClick(player: Player, clicked: BlockVector?, face: BlockFace?) {
    if (isApplyingEdit || isCapturingPreview || clicked == null) return
    if (isPreviewing) {
      snapToTarget(player, clicked, face)
      return
    }
    if (currentTool(player) == WhiskToolType.EXTRUDE) {
      if (face != null) {
        runExtrude(player, clicked, face, isExpand = false)
      }
      return
    }
    extendSelection(player, clicked)
  }

  fun rightClick(player: Player, clicked: BlockVector?, face: BlockFace?) {
    if (isApplyingEdit || isCapturingPreview) return
    val preview = activePreview
    if (preview != null) {
      val tool = currentTool(player)
      when {
        !preview.isPasteMode && tool == WhiskToolType.SCALE -> {
          if (player.isSneaking) {
            preview.scaleAnchor = preview.scaleAnchor.next()
            rebuildPreview(player)
            playClick(player, 1.4f)
            WhiskFeedback.notifyScaleAnchor(player, preview.scaleAnchor)
          } else {
            preview.scaleAxisMode = !preview.scaleAxisMode
            playClick(player, 1.3f)
            WhiskFeedback.notifyScaleMode(player, preview.scaleAxisMode)
          }
          sendActionBar(player)
        }
        !preview.isPasteMode && tool == WhiskToolType.SMEAR -> return
        player.isSneaking -> rotatePreview(player)
        else -> flipPreview(player)
      }
      return
    }
    val tool = currentTool(player)
    if (tool == WhiskToolType.EXTRUDE) {
      if (clicked != null && face != null) {
        runExtrude(player, clicked, face, isExpand = true)
      }
      return
    }
    if (clicked == null) return

    syncFromWorldEditIfComplete(player)
    ensureSameWorld(player)
    selection.setPos2(player.world, clicked)
    backend.setPos2(player, selection.world!!, selection.pos2!!)
    if (selection.isComplete) isBound = true
    refreshSelectionBox(player)
    playClick(player, 1.15f)
    sendActionBar(player)
  }

  fun middleClick(player: Player, clicked: BlockVector?, includeData: Boolean, sneaking: Boolean) {
    if (isApplyingEdit || isCapturingPreview) return
    val preview = activePreview
    if (preview != null) {
      val tool = currentTool(player)
      when {
        !preview.isPasteMode && tool == WhiskToolType.SCALE -> {
          if (includeData) {
            preview.scaleFactors = ScaleFactors.ONE
            rebuildPreview(player)
            playClick(player, 1.0f)
            sendActionBar(player)
          } else if (clicked != null) {
            snapToTarget(player, clicked, null)
          }
        }
        !preview.isPasteMode && tool == WhiskToolType.SMEAR -> {
          if (clicked != null) {
            val ray = player.rayTraceBlocks(config.maxRaycastRange, FluidCollisionMode.NEVER)
            snapToTarget(player, clicked, ray?.hitBlockFace)
          }
        }
        includeData -> rotatePreview(player)
        clicked != null -> {
          val ray = player.rayTraceBlocks(config.maxRaycastRange, FluidCollisionMode.NEVER)
          snapToTarget(player, clicked, ray?.hitBlockFace)
        }
      }
      return
    }
    if (currentTool(player) == WhiskToolType.EXTRUDE) return
    if (clicked == null) return

    if (includeData || sneaking) {
      runMagicSelect(player, clicked)
    } else {
      extendSelection(player, clicked)
    }
  }

  fun scroll(player: Player, delta: Int) {
    if (delta == 0 || isApplyingEdit) return
    val settings = playerSettings.get(player.uniqueId)
    val tool = settings.whiskToolType
    if (!isPreviewing && !isCapturingPreview) {
      if (tool == WhiskToolType.EXTRUDE) {
        if (player.isSneaking) {
          adjustExtrudeRadius(player, settings, delta)
        }
        return
      }
      reconcileWithWorldEdit(player)
      val ready = if (isExplicitBindEnabled(player)) hasBoundSelection else hasSelection
      if (!ready) return
    }

    val currentWorld = selection.world ?: activePreview?.world
    if (currentWorld != null && player.world != currentWorld) {
      clearAll(player, false)
      return
    }

    val lookDirection = WhiskGeometry.dominantLookDirection(player.location.direction)
    val preview = activePreview
    if (preview == null) {
      if (tool == WhiskToolType.SCALE) {
        val scaleStep =
            (if (player.isSneaking) ScaleFactors.BIG_STEP else ScaleFactors.SMALL_STEP) * delta
        pendingScaleFactors =
            pendingScaleFactors.adjusted(scaleStep, axisMode = false, lookDirection)
      } else {
        val stepSize = computeInitialScrollStep(player, settings, lookDirection)
        pendingScrollDelta += lookDirection * (delta * stepSize)
      }
      if (!isCapturingPreview) {
        beginPreviewAsync(player)
      }
      return
    }

    if (!preview.isPasteMode && tool == WhiskToolType.SCALE) {
      val scaleStep =
          (if (player.isSneaking) ScaleFactors.BIG_STEP else ScaleFactors.SMALL_STEP) * delta
      val nextFactors =
          preview.scaleFactors.adjusted(scaleStep, preview.scaleAxisMode, lookDirection)
      val candidateBounds =
          Scale.computeBounds(
              preview.snapshot.originX,
              preview.snapshot.originY,
              preview.snapshot.originZ,
              preview.snapshot.sizeX,
              preview.snapshot.sizeY,
              preview.snapshot.sizeZ,
              nextFactors,
              preview.scaleAnchor,
          )
      if (candidateBounds.volume > config.scaleMaxVolume) {
        WhiskFeedback.notifyError(player, "スケール上限超過")
        playClick(player, 0.6f)
        return
      }
      preview.scaleFactors = nextFactors
      rebuildPreview(player)
      playClick(player, if (delta > 0) 1.15f else 0.95f)
      sendActionBar(player)
      return
    }

    val stepSize = computeScrollStep(player, settings, preview, lookDirection)
    val moveDelta = lookDirection * (delta * stepSize)

    when {
      !preview.isPasteMode && tool == WhiskToolType.STACK -> {
        preview.stackCount += moveDelta
        rebuildPreview(player)
      }
      !preview.isPasteMode && tool == WhiskToolType.SMEAR -> {
        preview.smearOffset += moveDelta
        rebuildPreview(player)
      }
      else -> {
        preview.moveOffset += moveDelta
        previewDisplay.moveSinglePreview(
            player,
            preview.moveOffset.x,
            preview.moveOffset.y,
            preview.moveOffset.z,
        )
      }
    }
    playClick(player, if (delta > 0) 1.15f else 0.95f)
    sendActionBar(player)
  }

  fun cancel(player: Player) {
    if (isPreviewing || isCapturingPreview) {
      exitPreview(player)
      playClick(player, 0.7f)
      WhiskFeedback.notifyPreviewEnded(player)
      sendActionBar(player)
      return
    }
    if (hasBoundSelection) {
      if (
          isExplicitBindEnabled(player) &&
              !selection.isMagicSelection &&
              backend.getSelection(player) != null
      ) {
        unbindSelection(player)
        playClick(player, 0.65f)
        WhiskFeedback.notifyUnbound(player)
        sendActionBar(player)
      } else {
        clearAll(player, true)
        playClick(player, 0.6f)
        WhiskFeedback.notifySelectionCleared(player)
        sendActionBar(player)
      }
      return
    }
    if (selection.hasAnyPoint || backend.getSelection(player) != null) {
      clearAll(player, true)
      playClick(player, 0.6f)
      WhiskFeedback.notifySelectionCleared(player)
      sendActionBar(player)
    }
  }

  fun clearAll(player: Player, clearWorldEdit: Boolean) {
    cancelPendingCapture()
    applyGeneration++
    isApplyingEdit = false
    previewDisplay.clearAll(player)
    activePreview?.clipboard?.release()
    activePreview = null
    selection.clear()
    isBound = false
    if (clearWorldEdit) backend.clearSelection(player)
  }

  fun startClipboardPaste(player: Player): Boolean {
    if (isApplyingEdit) return false
    val clipboard = backend.capturePlayerClipboard(player)
    if (clipboard == null) {
      WhiskFeedback.notifyError(player, "クリップボードが空")
      return false
    }
    if (isPreviewing || isCapturingPreview) exitPreview(player)
    val targetWorld = player.world
    val built = backend.buildPreview(targetWorld, clipboard)
    activePreview =
        ActivePreview(
            world = targetWorld,
            clipboard = clipboard,
            snapshot = built.snapshot,
            mesh = built.mesh,
            isPasteMode = true,
        )
    snapshotSettingsCache(player)
    rebuildPreview(player)
    playClick(player, 1.25f)
    sendActionBar(player)
    return true
  }

  // --- プレビュー ---

  private fun beginPreviewAsync(player: Player) {
    val targetWorld =
        selection.world
            ?: run {
              pendingScrollDelta = BlockOffset.ZERO
              return
            }
    isCapturingPreview = true
    val generation = ++previewCaptureGeneration
    try {
      backend.captureSelectionAsync(
          player,
          targetWorld,
          selection.minX,
          selection.minY,
          selection.minZ,
          selection.maxX,
          selection.maxY,
          selection.maxZ,
          selection.magicMask,
          selection.nativeRegion,
      ) { clipboard ->
        if (
            generation != previewCaptureGeneration ||
                !player.isOnline ||
                player.world != targetWorld ||
                isApplyingEdit ||
                isPreviewing
        ) {
          clipboard?.release()
          if (generation == previewCaptureGeneration) {
            isCapturingPreview = false
            pendingScrollDelta = BlockOffset.ZERO
            pendingScaleFactors = ScaleFactors.ONE
          }
          return@captureSelectionAsync
        }

        isCapturingPreview = false
        val accumulated = pendingScrollDelta
        val accumulatedScale = pendingScaleFactors
        pendingScrollDelta = BlockOffset.ZERO
        pendingScaleFactors = ScaleFactors.ONE
        if (clipboard == null) {
          WhiskFeedback.notifyError(player, "プレビュー生成失敗")
          sendActionBar(player)
          return@captureSelectionAsync
        }

        val built =
            try {
              backend.buildPreview(targetWorld, clipboard)
            } catch (t: Throwable) {
              clipboard.release()
              WhiskFeedback.notifyError(player, "プレビュー生成失敗")
              sendActionBar(player)
              return@captureSelectionAsync
            }
        val settings = playerSettings.get(player.uniqueId)
        val preview =
            ActivePreview(
                world = targetWorld,
                clipboard = clipboard,
                snapshot = built.snapshot,
                mesh = built.mesh,
                isPasteMode = false,
            )
        when (settings.whiskToolType) {
          WhiskToolType.STACK -> preview.stackCount = accumulated
          WhiskToolType.SMEAR -> preview.smearOffset = accumulated
          WhiskToolType.SCALE -> {
            val candidateBounds =
                Scale.computeBounds(
                    built.snapshot.originX,
                    built.snapshot.originY,
                    built.snapshot.originZ,
                    built.snapshot.sizeX,
                    built.snapshot.sizeY,
                    built.snapshot.sizeZ,
                    accumulatedScale,
                    preview.scaleAnchor,
                )
            preview.scaleFactors =
                if (candidateBounds.volume <= config.scaleMaxVolume) accumulatedScale
                else ScaleFactors.ONE
          }
          else -> preview.moveOffset = accumulated
        }
        activePreview = preview
        snapshotSettingsCache(player)
        rebuildPreview(player)
        val soundPitch = if (accumulated.x + accumulated.y + accumulated.z >= 0) 1.15f else 0.95f
        playClick(player, soundPitch)
        sendActionBar(player)
      }
    } catch (t: Throwable) {
      if (generation == previewCaptureGeneration) {
        isCapturingPreview = false
        pendingScrollDelta = BlockOffset.ZERO
        pendingScaleFactors = ScaleFactors.ONE
      }
      WhiskFeedback.notifyError(player, "プレビュー生成失敗")
      throw t
    }
  }

  private fun cancelPendingCapture() {
    previewCaptureGeneration++
    isCapturingPreview = false
    pendingScrollDelta = BlockOffset.ZERO
    pendingScaleFactors = ScaleFactors.ONE
  }

  private fun rotatePreview(player: Player) {
    val preview = activePreview ?: return
    preview.clipboard.rotateCW()
    refreshTransformedPreview(player, preview, 1.5f)
    WhiskFeedback.notifyRotate(player)
  }

  private fun flipPreview(player: Player) {
    val preview = activePreview ?: return
    val lookDirection = WhiskGeometry.dominantLookDirection(player.location.direction)
    val axis =
        when {
          lookDirection.y != 0 -> Axis.Y
          lookDirection.x != 0 -> Axis.X
          else -> Axis.Z
        }
    preview.clipboard.flip(axis)
    refreshTransformedPreview(player, preview, 1.35f)
    WhiskFeedback.notifyFlip(player, axis)
  }

  private fun refreshTransformedPreview(player: Player, preview: ActivePreview, pitch: Float) {
    val built = backend.buildPreview(preview.world, preview.clipboard)
    preview.snapshot = built.snapshot
    preview.mesh = built.mesh
    rebuildPreview(player)
    playClick(player, pitch)
    sendActionBar(player)
  }

  private fun rebuildPreview(player: Player) {
    val preview = activePreview ?: return
    val settings = playerSettings.get(player.uniqueId)
    val previewMode = settings.whiskPreviewMode
    val outlineMaterial = resolveOutlineMaterial(settings)

    when {
      !preview.isPasteMode && settings.whiskToolType == WhiskToolType.STACK -> {
        val offsets =
            WhiskGeometry.computeStackOffsets(
                    preview.stackCount,
                    preview.snapshot.sizeX,
                    preview.snapshot.sizeY,
                    preview.snapshot.sizeZ,
                )
                .map { it.toIntArray() }
        previewDisplay.showStackPreview(
            player,
            preview.world,
            preview.snapshot,
            preview.mesh,
            previewMode,
            outlineMaterial,
            preview.stackCount.x,
            preview.stackCount.y,
            preview.stackCount.z,
            offsets,
        )
      }
      !preview.isPasteMode && settings.whiskToolType == WhiskToolType.SMEAR -> {
        if (preview.smearOffset == BlockOffset.ZERO) {
          previewDisplay.clearPreview(player)
          return
        }
        val smearBounds =
            Smear.computeBounds(
                preview.snapshot.originX,
                preview.snapshot.originY,
                preview.snapshot.originZ,
                preview.snapshot.sizeX,
                preview.snapshot.sizeY,
                preview.snapshot.sizeZ,
                preview.smearOffset,
            )
        if (previewMode == WhiskPreviewMode.OUTLINE) {
          previewDisplay.showOutlineBox(
              player,
              preview.world,
              smearBounds.originX,
              smearBounds.originY,
              smearBounds.originZ,
              smearBounds.sizeX,
              smearBounds.sizeY,
              smearBounds.sizeZ,
              outlineMaterial,
          )
          return
        }
        val smearedSnapshot =
            Smear.buildPreviewSnapshot(
                snapshot = preview.snapshot,
                offset = preview.smearOffset,
                ignoreAir = settings.whiskIgnoreAir,
                sourceMask = selection.magicMask,
                isObstacle = { x, y, z -> !preview.world.getBlockAt(x, y, z).isPassable },
                maxVolume = config.previewFullCaptureLimit,
            )
        if (smearedSnapshot != null) {
          val smearMesh =
              GreedyMesher.mesh(
                  smearedSnapshot,
                  config.previewMaxEntities,
                  config.previewMaxRawBoxes,
              )
          previewDisplay.showSinglePreview(
              player,
              preview.world,
              smearedSnapshot,
              smearMesh,
              WhiskPreviewMode.GREEDY,
              outlineMaterial,
              0,
              0,
              0,
          )
        } else {
          previewDisplay.showOutlineBox(
              player,
              preview.world,
              smearBounds.originX,
              smearBounds.originY,
              smearBounds.originZ,
              smearBounds.sizeX,
              smearBounds.sizeY,
              smearBounds.sizeZ,
              outlineMaterial,
          )
        }
      }
      !preview.isPasteMode && settings.whiskToolType == WhiskToolType.SCALE -> {
        val scaleBounds =
            Scale.computeBounds(
                preview.snapshot.originX,
                preview.snapshot.originY,
                preview.snapshot.originZ,
                preview.snapshot.sizeX,
                preview.snapshot.sizeY,
                preview.snapshot.sizeZ,
                preview.scaleFactors,
                preview.scaleAnchor,
            )
        if (previewMode == WhiskPreviewMode.OUTLINE) {
          previewDisplay.showOutlineBox(
              player,
              preview.world,
              scaleBounds.originX,
              scaleBounds.originY,
              scaleBounds.originZ,
              scaleBounds.sizeX,
              scaleBounds.sizeY,
              scaleBounds.sizeZ,
              outlineMaterial,
          )
          return
        }
        val scaledSnapshot =
            Scale.buildPreviewSnapshot(
                snapshot = preview.snapshot,
                scale = preview.scaleFactors,
                anchor = preview.scaleAnchor,
                maxVolume = config.previewFullCaptureLimit,
            )
        if (scaledSnapshot != null) {
          val scaledMesh =
              GreedyMesher.mesh(
                  scaledSnapshot,
                  config.previewMaxEntities,
                  config.previewMaxRawBoxes,
              )
          previewDisplay.showSinglePreview(
              player,
              preview.world,
              scaledSnapshot,
              scaledMesh,
              WhiskPreviewMode.GREEDY,
              outlineMaterial,
              0,
              0,
              0,
          )
        } else {
          previewDisplay.showOutlineBox(
              player,
              preview.world,
              scaleBounds.originX,
              scaleBounds.originY,
              scaleBounds.originZ,
              scaleBounds.sizeX,
              scaleBounds.sizeY,
              scaleBounds.sizeZ,
              outlineMaterial,
          )
        }
      }
      else -> {
        previewDisplay.showSinglePreview(
            player,
            preview.world,
            preview.snapshot,
            preview.mesh,
            previewMode,
            outlineMaterial,
            preview.moveOffset.x,
            preview.moveOffset.y,
            preview.moveOffset.z,
        )
      }
    }
  }

  private fun snapToTarget(player: Player, target: BlockVector, face: BlockFace?) {
    val preview = activePreview ?: return
    val tool = currentTool(player)
    when {
      !preview.isPasteMode && tool == WhiskToolType.STACK -> {
        preview.stackCount = WhiskGeometry.computeStackSnapCount(preview.snapshot, target)
        rebuildPreview(player)
      }
      !preview.isPasteMode && tool == WhiskToolType.SMEAR -> {
        preview.smearOffset = Smear.computeSnapOffset(preview.snapshot, target, face)
        rebuildPreview(player)
      }
      !preview.isPasteMode && tool == WhiskToolType.SCALE -> {
        val lookDir = WhiskGeometry.dominantLookDirection(player.location.direction)
        val nextFactors =
            Scale.computeSnapFactors(
                preview.snapshot,
                target,
                preview.scaleAnchor,
                preview.scaleAxisMode,
                lookDir,
                preview.scaleFactors,
            )
        val bounds =
            Scale.computeBounds(
                preview.snapshot.originX,
                preview.snapshot.originY,
                preview.snapshot.originZ,
                preview.snapshot.sizeX,
                preview.snapshot.sizeY,
                preview.snapshot.sizeZ,
                nextFactors,
                preview.scaleAnchor,
            )
        if (bounds.volume > config.scaleMaxVolume) {
          WhiskFeedback.notifyError(player, "スケール上限超過")
          playClick(player, 0.6f)
          return
        }
        preview.scaleFactors = nextFactors
        rebuildPreview(player)
      }
      else -> {
        preview.moveOffset = WhiskGeometry.computeSingleSnapOffset(preview.snapshot, target, face)
        previewDisplay.moveSinglePreview(
            player,
            preview.moveOffset.x,
            preview.moveOffset.y,
            preview.moveOffset.z,
        )
      }
    }
    playClick(player, 1.3f)
    WhiskFeedback.notifySnap(player)
    sendActionBar(player)
  }

  private fun exitPreview(player: Player) {
    cancelPendingCapture()
    previewDisplay.clearPreview(player)
    activePreview?.clipboard?.release()
    activePreview = null
  }

  private fun snapshotSettingsCache(player: Player) {
    val settings = playerSettings.get(player.uniqueId)
    lastToolType = settings.whiskToolType
    lastPreviewMode = settings.whiskPreviewMode
    lastOutlineMaterial = settings.whiskOutlineMaterial
  }

  private fun computeInitialScrollStep(
      player: Player,
      settings: PlayerSettings,
      lookDirection: BlockOffset,
  ): Int {
    if (!player.isSneaking) return 1
    val bigStep = resolveBigStep(settings)
    return when {
      settings.whiskToolType == WhiskToolType.STACK -> if (bigStep > 0) bigStep else 5
      bigStep > 0 -> bigStep
      lookDirection.x != 0 -> maxOf(1, selection.sizeX)
      lookDirection.y != 0 -> maxOf(1, selection.sizeY)
      else -> maxOf(1, selection.sizeZ)
    }
  }

  private fun computeScrollStep(
      player: Player,
      settings: PlayerSettings,
      preview: ActivePreview,
      lookDirection: BlockOffset,
  ): Int {
    if (!player.isSneaking) return 1
    val bigStep = resolveBigStep(settings)
    return when {
      !preview.isPasteMode && settings.whiskToolType == WhiskToolType.STACK ->
          if (bigStep > 0) bigStep else 5
      bigStep > 0 -> bigStep
      lookDirection.x != 0 -> preview.snapshot.sizeX
      lookDirection.y != 0 -> preview.snapshot.sizeY
      else -> preview.snapshot.sizeZ
    }
  }

  // --- 確定 ---

  private fun confirm(player: Player) {
    val preview = activePreview ?: return
    val settings = playerSettings.get(player.uniqueId)
    val generation = ++applyGeneration
    val onDone: () -> Unit = {
      if (generation == applyGeneration) {
        isApplyingEdit = false
        if (player.isOnline) {
          playConfirm(player)
          WhiskFeedback.notifyConfirmed(player)
          sendActionBar(player)
        }
      }
    }

    if (preview.isPasteMode) {
      confirmPaste(player, preview, settings, onDone)
      return
    }
    when (settings.whiskToolType) {
      WhiskToolType.MOVE -> confirmMove(player, preview, settings, onDone)
      WhiskToolType.CLONE -> confirmClone(player, preview, settings, onDone)
      WhiskToolType.STACK -> confirmStack(player, preview, settings, onDone)
      WhiskToolType.SMEAR -> confirmSmear(player, preview, settings, onDone)
      WhiskToolType.SCALE -> confirmScale(player, preview, settings, onDone)
      WhiskToolType.EXTRUDE -> {
        exitPreview(player)
        onDone()
      }
    }
  }

  private fun consumePreviewAndApply(player: Player, preview: ActivePreview, apply: () -> Unit) {
    isApplyingEdit = true
    preview.clipboard.retain()
    exitPreview(player)
    try {
      apply()
    } catch (t: Throwable) {
      isApplyingEdit = false
      throw t
    } finally {
      preview.clipboard.release()
    }
  }

  private fun confirmPaste(
      player: Player,
      preview: ActivePreview,
      settings: PlayerSettings,
      onDone: () -> Unit,
  ) {
    val offset = preview.moveOffset
    val targetLocation = previewTargetLocation(preview, offset)
    val detail =
        mapOf(
            "offset_x" to offset.x,
            "offset_y" to offset.y,
            "offset_z" to offset.z,
            "ignore_air" to settings.whiskIgnoreAir,
            "keep_existing" to settings.whiskKeepExisting,
            "copy_entities" to settings.whiskCopyEntities,
            "copy_biomes" to settings.whiskCopyBiomes,
        )
    if (settings.whiskShowSelectionBox) {
      moveSelectionBoundsTo(preview.world, preview.snapshot, offset)
      isBound = true
      syncToWorldEdit(player)
      refreshSelectionBox(player)
    }
    consumePreviewAndApply(player, preview) {
      backend.applyPasteAsync(
          player,
          preview.world,
          preview.clipboard,
          listOf(offset.toIntArray()),
          settings.whiskIgnoreAir,
          settings.whiskKeepExisting,
          settings.whiskCopyEntities,
          settings.whiskCopyBiomes,
      ) { result ->
        emitWhiskAction(player, DirectStateAction.WHISK_PASTE, targetLocation, result, detail)
        onDone()
      }
    }
  }

  private fun confirmMove(
      player: Player,
      preview: ActivePreview,
      settings: PlayerSettings,
      onDone: () -> Unit,
  ) {
    val offset = preview.moveOffset
    val targetLocation = previewTargetLocation(preview, offset)
    val detail =
        mapOf(
            "offset_x" to offset.x,
            "offset_y" to offset.y,
            "offset_z" to offset.z,
            "ignore_air" to settings.whiskIgnoreAir,
            "keep_existing" to settings.whiskKeepExisting,
            "copy_entities" to settings.whiskCopyEntities,
            "copy_biomes" to settings.whiskCopyBiomes,
        )
    if (settings.whiskShowSelectionBox) {
      updateSelectionAfterTransform(player, preview.clipboard, preview.snapshot, offset)
    }
    consumePreviewAndApply(player, preview) {
      refreshSelectionBox(player)
      backend.applyMoveAsync(
          player,
          preview.world,
          preview.clipboard,
          offset.x,
          offset.y,
          offset.z,
          settings.whiskIgnoreAir,
          settings.whiskKeepExisting,
          settings.whiskCopyEntities,
          settings.whiskCopyBiomes,
      ) { result ->
        emitWhiskAction(player, DirectStateAction.WHISK_MOVE, targetLocation, result, detail)
        onDone()
      }
    }
  }

  private fun confirmClone(
      player: Player,
      preview: ActivePreview,
      settings: PlayerSettings,
      onDone: () -> Unit,
  ) {
    val offset = preview.moveOffset
    val targetLocation = previewTargetLocation(preview, offset)
    val detail =
        mapOf(
            "offset_x" to offset.x,
            "offset_y" to offset.y,
            "offset_z" to offset.z,
            "ignore_air" to settings.whiskIgnoreAir,
            "keep_existing" to settings.whiskKeepExisting,
            "copy_entities" to settings.whiskCopyEntities,
            "copy_biomes" to settings.whiskCopyBiomes,
        )
    if (settings.whiskShowSelectionBox) {
      updateSelectionAfterTransform(player, preview.clipboard, preview.snapshot, offset)
      refreshSelectionBox(player)
    }
    // 連続で貼れるように CLONE はプレビューを残す
    isApplyingEdit = true
    try {
      backend.applyPasteAsync(
          player,
          preview.world,
          preview.clipboard,
          listOf(offset.toIntArray()),
          settings.whiskIgnoreAir,
          settings.whiskKeepExisting,
          settings.whiskCopyEntities,
          settings.whiskCopyBiomes,
      ) { result ->
        emitWhiskAction(player, DirectStateAction.WHISK_CLONE, targetLocation, result, detail)
        onDone()
      }
    } catch (t: Throwable) {
      isApplyingEdit = false
      throw t
    }
  }

  private fun confirmStack(
      player: Player,
      preview: ActivePreview,
      settings: PlayerSettings,
      onDone: () -> Unit,
  ) {
    val stackCount = preview.stackCount
    val offsets =
        WhiskGeometry.computeStackOffsets(
                stackCount,
                preview.snapshot.sizeX,
                preview.snapshot.sizeY,
                preview.snapshot.sizeZ,
            )
            .map { it.toIntArray() }
    val shiftOffset =
        BlockOffset(
            stackCount.x * preview.snapshot.sizeX,
            stackCount.y * preview.snapshot.sizeY,
            stackCount.z * preview.snapshot.sizeZ,
        )
    val targetLocation = previewTargetLocation(preview, shiftOffset)
    val detail =
        mapOf(
            "count_x" to stackCount.x,
            "count_y" to stackCount.y,
            "count_z" to stackCount.z,
            "copies" to offsets.size,
            "ignore_air" to settings.whiskIgnoreAir,
            "keep_existing" to settings.whiskKeepExisting,
            "copy_entities" to settings.whiskCopyEntities,
            "copy_biomes" to settings.whiskCopyBiomes,
        )
    if (offsets.isNotEmpty() && settings.whiskShowSelectionBox) {
      updateSelectionAfterTransform(player, preview.clipboard, preview.snapshot, shiftOffset)
      refreshSelectionBox(player)
    }
    if (offsets.isEmpty()) {
      exitPreview(player)
      onDone()
      return
    }
    consumePreviewAndApply(player, preview) {
      backend.applyPasteAsync(
          player,
          preview.world,
          preview.clipboard,
          offsets,
          settings.whiskIgnoreAir,
          settings.whiskKeepExisting,
          settings.whiskCopyEntities,
          settings.whiskCopyBiomes,
      ) { result ->
        emitWhiskAction(player, DirectStateAction.WHISK_STACK, targetLocation, result, detail)
        onDone()
      }
    }
  }

  private fun confirmSmear(
      player: Player,
      preview: ActivePreview,
      settings: PlayerSettings,
      onDone: () -> Unit,
  ) {
    val smearOffset = preview.smearOffset
    if (smearOffset == BlockOffset.ZERO) {
      exitPreview(player)
      onDone()
      return
    }
    val bounds =
        Smear.computeBounds(
            preview.snapshot.originX,
            preview.snapshot.originY,
            preview.snapshot.originZ,
            preview.snapshot.sizeX,
            preview.snapshot.sizeY,
            preview.snapshot.sizeZ,
            smearOffset,
        )
    val targetLocation =
        Location(
            preview.world,
            bounds.originX.toDouble(),
            bounds.originY.toDouble(),
            bounds.originZ.toDouble(),
        )
    val detail =
        mapOf(
            "offset_x" to smearOffset.x,
            "offset_y" to smearOffset.y,
            "offset_z" to smearOffset.z,
            "ignore_air" to settings.whiskIgnoreAir,
            "keep_existing" to settings.whiskKeepExisting,
        )
    if (settings.whiskShowSelectionBox) {
      selection.setCuboidBounds(
          preview.world,
          BlockVector(bounds.originX, bounds.originY, bounds.originZ),
          BlockVector(
              bounds.originX + bounds.sizeX - 1,
              bounds.originY + bounds.sizeY - 1,
              bounds.originZ + bounds.sizeZ - 1,
          ),
      )
      isBound = true
      syncToWorldEdit(player)
      refreshSelectionBox(player)
    }
    consumePreviewAndApply(player, preview) {
      backend.applySmearAsync(
          player,
          preview.world,
          preview.clipboard,
          smearOffset.x,
          smearOffset.y,
          smearOffset.z,
          settings.whiskIgnoreAir,
          settings.whiskKeepExisting,
      ) { result ->
        emitWhiskAction(player, DirectStateAction.WHISK_SMEAR, targetLocation, result, detail)
        onDone()
      }
    }
  }

  private fun confirmScale(
      player: Player,
      preview: ActivePreview,
      settings: PlayerSettings,
      onDone: () -> Unit,
  ) {
    val scaleFactors = preview.scaleFactors
    val anchor = preview.scaleAnchor
    if (scaleFactors.isIdentity) {
      exitPreview(player)
      onDone()
      return
    }
    val bounds =
        Scale.computeBounds(
            preview.snapshot.originX,
            preview.snapshot.originY,
            preview.snapshot.originZ,
            preview.snapshot.sizeX,
            preview.snapshot.sizeY,
            preview.snapshot.sizeZ,
            scaleFactors,
            anchor,
        )
    if (bounds.volume > config.scaleMaxVolume) {
      WhiskFeedback.notifyError(player, "スケール上限超過")
      playClick(player, 0.6f)
      return
    }
    val targetLocation =
        Location(
            preview.world,
            bounds.originX.toDouble(),
            bounds.originY.toDouble(),
            bounds.originZ.toDouble(),
        )
    val detail =
        mapOf(
            "scale_x" to scaleFactors.x,
            "scale_y" to scaleFactors.y,
            "scale_z" to scaleFactors.z,
            "anchor" to anchor.name.lowercase(),
            "ignore_air" to settings.whiskIgnoreAir,
            "keep_existing" to settings.whiskKeepExisting,
        )
    if (settings.whiskShowSelectionBox) {
      selection.setCuboidBounds(
          preview.world,
          BlockVector(bounds.originX, bounds.originY, bounds.originZ),
          BlockVector(
              bounds.originX + bounds.sizeX - 1,
              bounds.originY + bounds.sizeY - 1,
              bounds.originZ + bounds.sizeZ - 1,
          ),
      )
      isBound = true
      syncToWorldEdit(player)
      refreshSelectionBox(player)
    }
    consumePreviewAndApply(player, preview) {
      backend.applyScaleAsync(
          player,
          preview.world,
          preview.clipboard,
          scaleFactors,
          anchor,
          settings.whiskIgnoreAir,
          settings.whiskKeepExisting,
          config.scaleMaxVolume,
      ) { result ->
        if (!result.applied && !result.hitLimit && player.isOnline) {
          WhiskFeedback.notifyError(player, "スケール上限超過")
        }
        emitWhiskAction(player, DirectStateAction.WHISK_SCALE, targetLocation, result, detail)
        onDone()
      }
    }
  }

  private fun adjustExtrudeRadius(player: Player, settings: PlayerSettings, delta: Int) {
    val current = resolveExtrudeRadius(settings)
    val next = (current + delta).coerceIn(1, config.extrudeMaxRadius)
    if (next == current) {
      playClick(player, 0.7f)
      return
    }
    playerSettings.update(player.uniqueId) {
      it.whiskExtrudeRadius = next
      it.playerName = player.name
    }
    playClick(player, if (delta > 0) 1.15f else 0.95f)
    sendActionBar(player)
  }

  private fun runExtrude(
      player: Player,
      clicked: BlockVector,
      face: BlockFace,
      isExpand: Boolean,
  ) {
    val settings = playerSettings.get(player.uniqueId)
    val radius = resolveExtrudeRadius(settings)
    val targetWorld = player.world
    val targetLocation = Location(targetWorld, clicked.x, clicked.y, clicked.z)
    val detail =
        mapOf(
            "expand" to isExpand,
            "face" to face.name.lowercase(),
            "radius" to radius,
            "keep_existing" to settings.whiskKeepExisting,
        )
    val generation = ++applyGeneration
    isApplyingEdit = true
    try {
      backend.applyExtrudeAsync(
          player = player,
          world = targetWorld,
          origin = clicked,
          face = face,
          isExpand = isExpand,
          keepExisting = settings.whiskKeepExisting,
          radius = radius,
      ) { result ->
        if (generation == applyGeneration) {
          isApplyingEdit = false
          val changedCount = result.blocksChanged
          if (player.isOnline) {
            if (changedCount > 0) {
              playConfirm(player)
              WhiskFeedback.notifyExtrude(player, isExpand, changedCount)
            } else {
              playClick(player, 0.7f)
            }
            sendActionBar(player)
          }
          emitWhiskAction(player, DirectStateAction.WHISK_EXTRUDE, targetLocation, result, detail)
        }
      }
    } catch (t: Throwable) {
      isApplyingEdit = false
      throw t
    }
  }

  private fun previewTargetLocation(preview: ActivePreview, offset: BlockOffset): Location =
      Location(
          preview.world,
          (preview.snapshot.originX + offset.x).toDouble(),
          (preview.snapshot.originY + offset.y).toDouble(),
          (preview.snapshot.originZ + offset.z).toDouble(),
      )

  private fun emitWhiskAction(
      player: Player,
      action: DirectStateAction,
      location: Location,
      result: WhiskApplyResult,
      baseDetail: Map<String, Any>,
  ) {
    if (!result.applied || result.blocksChanged <= 0) return
    val detail = if (result.hitLimit) baseDetail + ("hit_limit" to true) else baseDetail
    fireDirectStateAction(
        player = player,
        action = action,
        location = location,
        blocksAffected = result.blocksChanged,
        primaryMaterial = result.primaryMaterial,
        detail = detail,
    )
  }

  private fun moveSelectionBoundsTo(
      targetWorld: World,
      snapshot: BlockSnapshot,
      offset: BlockOffset,
  ) {
    val minCorner =
        BlockVector(
            snapshot.originX + offset.x,
            snapshot.originY + offset.y,
            snapshot.originZ + offset.z,
        )
    val maxCorner =
        BlockVector(
            minCorner.blockX + snapshot.sizeX - 1,
            minCorner.blockY + snapshot.sizeY - 1,
            minCorner.blockZ + snapshot.sizeZ - 1,
        )
    selection.setCuboidBounds(targetWorld, minCorner, maxCorner)
  }

  private fun updateSelectionAfterTransform(
      player: Player,
      clipboard: WhiskClipboardHandle,
      snapshot: BlockSnapshot,
      offset: BlockOffset,
  ) {
    val hadMagicMask = selection.magicMask != null
    val previousNativeRegion = selection.nativeRegion
    val targetWorld = selection.world ?: player.world
    moveSelectionBoundsTo(targetWorld, snapshot, offset)
    isBound = true

    when {
      hadMagicMask -> {
        selection.updateMagicMask(snapshot.collectNonAirWorldCoords(offset.x, offset.y, offset.z))
        backend.clearSelection(player)
      }
      previousNativeRegion != null && clipboard.isIdentityTransform() -> {
        val shifted = backend.shiftNativeRegion(previousNativeRegion, offset.x, offset.y, offset.z)
        if (shifted != null) {
          selection.updateNativeRegion(shifted)
        } else {
          syncToWorldEdit(player)
        }
      }
      else -> syncToWorldEdit(player)
    }
  }

  // --- 選択・表示 ---

  private fun bindSelection(player: Player, bounds: WhiskSelectionBounds) {
    selection.syncFromWorldEdit(bounds)
    isBound = true
    refreshSelectionBox(player)
    playClick(player, 1.25f)
    WhiskFeedback.notifyBound(player)
    sendActionBar(player)
  }

  private fun unbindSelection(player: Player) {
    previewDisplay.clearSelection(player)
    selection.clear()
    isBound = false
  }

  private fun runMagicSelect(player: Player, clicked: BlockVector) {
    reconcileWithWorldEdit(player)
    ensureSameWorld(player)
    val targetWorld = player.world
    val radius = resolveMagicRadius(playerSettings.get(player.uniqueId))
    val existingMin =
        if (hasSelection) BlockVector(selection.minX, selection.minY, selection.minZ) else null
    val existingMax =
        if (hasSelection) BlockVector(selection.maxX, selection.maxY, selection.maxZ) else null

    val result =
        MagicSelector.expand(
            world = targetWorld,
            start = clicked,
            radius = radius,
            maxBlocks = config.magicMaxBlocks,
            existingMask = selection.magicMask,
            existingMin = existingMin,
            existingMax = existingMax,
        ) ?: return

    selection.applyMagicResult(targetWorld, result)
    isBound = true
    backend.clearSelection(player)
    refreshSelectionBox(player)
    playClick(player, 1.4f)
    sendActionBar(player)
  }

  private fun extendSelection(player: Player, clicked: BlockVector) {
    syncFromWorldEditIfComplete(player)
    ensureSameWorld(player)
    val hasBothPoints = selection.extendTo(player.world, clicked)
    if (hasBothPoints) {
      isBound = true
      syncToWorldEdit(player)
    } else {
      backend.setPos1(player, selection.world!!, selection.pos1!!)
    }
    refreshSelectionBox(player)
    playClick(player, 1.4f)
    sendActionBar(player)
  }

  private fun reconcileWithWorldEdit(player: Player) {
    if (selection.isMagicSelection) return
    val bounds = backend.getSelection(player)
    if (isBound) {
      if (bounds == null) {
        selection.clear()
        isBound = false
      } else {
        selection.syncFromWorldEdit(bounds)
      }
    } else if (!isExplicitBindEnabled(player) && bounds != null) {
      selection.syncFromWorldEdit(bounds)
      isBound = true
    }
  }

  private fun syncFromWorldEditIfComplete(player: Player) {
    val bounds = backend.getSelection(player) ?: return
    selection.syncFromWorldEdit(bounds)
  }

  private fun syncToWorldEdit(player: Player) {
    val targetWorld = selection.world ?: return
    val pos1 = selection.pos1 ?: return
    val pos2 = selection.pos2 ?: return
    backend.setSelection(player, targetWorld, pos1, pos2)
  }

  private fun refreshSelectionBox(player: Player) {
    val targetWorld = selection.world
    if (!selection.isComplete || targetWorld == null) {
      previewDisplay.clearSelection(player)
      return
    }
    val mask = selection.magicMask
    if (!mask.isNullOrEmpty()) {
      previewDisplay.showMagicSelection(
          player,
          targetWorld,
          mask,
          selection.minX,
          selection.minY,
          selection.minZ,
          selection.maxX,
          selection.maxY,
          selection.maxZ,
      )
    } else {
      previewDisplay.clearSelection(player)
    }
  }

  private fun ensureSameWorld(player: Player) {
    if (!selection.matchesWorld(player.world)) {
      clearAll(player, false)
    }
  }

  fun sendActionBar(player: Player) {
    val settings = playerSettings.get(player.uniqueId)
    val preview = activePreview
    val unboundFaweSelection =
        if (preview == null && !isBound && !selection.hasAnyPoint && settings.whiskExplicitBind) {
          backend.getSelection(player)
        } else {
          null
        }
    val scaleBounds =
        if (
            preview != null && !preview.isPasteMode && settings.whiskToolType == WhiskToolType.SCALE
        ) {
          Scale.computeBounds(
              preview.snapshot.originX,
              preview.snapshot.originY,
              preview.snapshot.originZ,
              preview.snapshot.sizeX,
              preview.snapshot.sizeY,
              preview.snapshot.sizeZ,
              preview.scaleFactors,
              preview.scaleAnchor,
          )
        } else {
          null
        }
    val message =
        WhiskActionBar.format(
            settings = settings,
            selection = selection,
            isPreviewing = preview != null,
            isPasteMode = preview?.isPasteMode == true,
            snapshot = preview?.snapshot,
            moveOffset = preview?.moveOffset ?: BlockOffset.ZERO,
            stackCount = preview?.stackCount ?: BlockOffset.ZERO,
            isDecimatedPreview = previewDisplay.isDecimatedPreview,
            magicRadius = resolveMagicRadius(settings),
            extrudeRadius = resolveExtrudeRadius(settings),
            unboundFaweSelection = unboundFaweSelection,
            smearOffset = preview?.smearOffset ?: BlockOffset.ZERO,
            scaleFactors = preview?.scaleFactors ?: ScaleFactors.ONE,
            scaleBounds = scaleBounds,
            scaleAxisMode = preview?.scaleAxisMode == true,
            scaleAnchor = preview?.scaleAnchor ?: ScaleAnchor.BOTTOM_CENTER,
        )
    player.sendActionBar(message)
  }

  private fun playClick(player: Player, pitch: Float) {
    player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.25f, pitch)
  }

  private fun playConfirm(player: Player) {
    player.playSound(player.location, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.35f, 1.3f)
  }
}
