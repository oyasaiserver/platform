package io.oyasai.directstate.whisk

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
import org.bukkit.Axis
import org.bukkit.FluidCollisionMode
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
  )

  private val previewDisplay = BlockDisplayPreview(config)
  private val selection = WhiskSelection()
  private var isBound: Boolean = false
  private var activePreview: ActivePreview? = null
  private var isApplyingEdit: Boolean = false
  private var isCapturingPreview: Boolean = false
  private var previewCaptureGeneration: Long = 0L
  private var pendingScrollDelta: BlockOffset = BlockOffset.ZERO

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
    return if (isExplicitBindEnabled(player)) {
      hasBoundSelection
    } else {
      hasSelection || backend.getSelection(player) != null
    }
  }

  fun resolveMagicRadius(settings: PlayerSettings): Int =
      (settings.whiskMagicRadius ?: config.magicDefaultRadius).coerceIn(1, config.magicMaxRadius)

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
    sendActionBar(player)
  }

  fun cycleTool(player: Player): WhiskToolType {
    val nextTool = currentTool(player).next()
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

  fun leftClick(player: Player, clicked: BlockVector?) {
    if (isApplyingEdit || isCapturingPreview) return
    if (isPreviewing) {
      confirm(player)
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
    } else {
      extendSelection(player, clicked)
    }
  }

  fun rightClick(player: Player, clicked: BlockVector?, face: BlockFace?) {
    if (isApplyingEdit || isCapturingPreview) return
    if (isPreviewing) {
      if (player.isSneaking) rotatePreview(player) else flipPreview(player)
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
    if (isPreviewing) {
      if (includeData) {
        rotatePreview(player)
      } else if (clicked != null) {
        val ray = player.rayTraceBlocks(config.maxRaycastRange, FluidCollisionMode.NEVER)
        snapToTarget(player, clicked, ray?.hitBlockFace)
      }
      return
    }
    if (clicked == null) return

    if (includeData || sneaking) {
      runMagicSelect(player, clicked)
    } else {
      extendSelection(player, clicked)
    }
  }

  fun scroll(player: Player, delta: Int) {
    if (delta == 0 || isApplyingEdit) return
    if (!isPreviewing && !isCapturingPreview) {
      reconcileWithWorldEdit(player)
      val ready = if (isExplicitBindEnabled(player)) hasBoundSelection else hasSelection
      if (!ready) return
    }

    val currentWorld = selection.world ?: activePreview?.world
    if (currentWorld != null && player.world != currentWorld) {
      clearAll(player, false)
      return
    }

    val settings = playerSettings.get(player.uniqueId)
    val lookDirection = WhiskGeometry.dominantLookDirection(player.location.direction)
    val preview = activePreview
    if (preview == null) {
      val stepSize = computeInitialScrollStep(player, settings, lookDirection)
      pendingScrollDelta += lookDirection * (delta * stepSize)
      if (!isCapturingPreview) {
        beginPreviewAsync(player)
      }
      return
    }

    val stepSize = computeScrollStep(player, settings, preview, lookDirection)
    val moveDelta = lookDirection * (delta * stepSize)

    if (!preview.isPasteMode && settings.whiskToolType == WhiskToolType.STACK) {
      preview.stackCount += moveDelta
      rebuildPreview(player)
    } else {
      preview.moveOffset += moveDelta
      previewDisplay.moveSinglePreview(
          player,
          preview.moveOffset.x,
          preview.moveOffset.y,
          preview.moveOffset.z,
      )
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
        }
        return@captureSelectionAsync
      }

      isCapturingPreview = false
      val accumulated = pendingScrollDelta
      pendingScrollDelta = BlockOffset.ZERO
      if (clipboard == null) return@captureSelectionAsync

      val built = backend.buildPreview(targetWorld, clipboard)
      val settings = playerSettings.get(player.uniqueId)
      val preview =
          ActivePreview(
              world = targetWorld,
              clipboard = clipboard,
              snapshot = built.snapshot,
              mesh = built.mesh,
              isPasteMode = false,
          )
      if (settings.whiskToolType == WhiskToolType.STACK) {
        preview.stackCount = accumulated
      } else {
        preview.moveOffset = accumulated
      }
      activePreview = preview
      snapshotSettingsCache(player)
      rebuildPreview(player)
      val soundPitch = if (accumulated.x + accumulated.y + accumulated.z >= 0) 1.15f else 0.95f
      playClick(player, soundPitch)
      sendActionBar(player)
    }
  }

  private fun cancelPendingCapture() {
    previewCaptureGeneration++
    isCapturingPreview = false
    pendingScrollDelta = BlockOffset.ZERO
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

    if (!preview.isPasteMode && settings.whiskToolType == WhiskToolType.STACK) {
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
    } else {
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

  private fun snapToTarget(player: Player, target: BlockVector, face: BlockFace?) {
    val preview = activePreview ?: return
    if (!preview.isPasteMode && currentTool(player) == WhiskToolType.STACK) {
      preview.stackCount = WhiskGeometry.computeStackSnapCount(preview.snapshot, target)
      rebuildPreview(player)
    } else {
      preview.moveOffset = WhiskGeometry.computeSingleSnapOffset(preview.snapshot, target, face)
      previewDisplay.moveSinglePreview(
          player,
          preview.moveOffset.x,
          preview.moveOffset.y,
          preview.moveOffset.z,
      )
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
    val onDone: () -> Unit = {
      isApplyingEdit = false
      if (player.isOnline) {
        playConfirm(player)
        WhiskFeedback.notifyConfirmed(player)
        sendActionBar(player)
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
    }
  }

  private fun consumePreviewAndApply(player: Player, preview: ActivePreview, apply: () -> Unit) {
    isApplyingEdit = true
    preview.clipboard.retain()
    exitPreview(player)
    try {
      apply()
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
          onDone,
      )
    }
  }

  private fun confirmMove(
      player: Player,
      preview: ActivePreview,
      settings: PlayerSettings,
      onDone: () -> Unit,
  ) {
    val offset = preview.moveOffset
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
          onDone,
      )
    }
  }

  private fun confirmClone(
      player: Player,
      preview: ActivePreview,
      settings: PlayerSettings,
      onDone: () -> Unit,
  ) {
    val offset = preview.moveOffset
    if (settings.whiskShowSelectionBox) {
      updateSelectionAfterTransform(player, preview.clipboard, preview.snapshot, offset)
      refreshSelectionBox(player)
    }
    // 連続で貼れるように CLONE はプレビューを残す
    isApplyingEdit = true
    backend.applyPasteAsync(
        player,
        preview.world,
        preview.clipboard,
        listOf(offset.toIntArray()),
        settings.whiskIgnoreAir,
        settings.whiskKeepExisting,
        settings.whiskCopyEntities,
        settings.whiskCopyBiomes,
        onDone,
    )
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
    if (offsets.isNotEmpty() && settings.whiskShowSelectionBox) {
      val shiftOffset =
          BlockOffset(
              stackCount.x * preview.snapshot.sizeX,
              stackCount.y * preview.snapshot.sizeY,
              stackCount.z * preview.snapshot.sizeZ,
          )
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
          onDone,
      )
    }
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
            unboundFaweSelection = unboundFaweSelection,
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
