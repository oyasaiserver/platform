package io.oyasai.directstate

import io.oyasai.directstate.api.event.DirectStateAction
import io.oyasai.directstate.command.DirectStateCommand
import io.oyasai.directstate.edit.AirPlace
import io.oyasai.directstate.edit.BlockEdit
import io.oyasai.directstate.edit.BlockEditService
import io.oyasai.directstate.edit.EditHistory
import io.oyasai.directstate.edit.EditInteractionListener
import io.oyasai.directstate.edit.PickBlockCopy
import io.oyasai.directstate.edit.PlacementPreview
import io.oyasai.directstate.edit.SlabHalfBreak
import io.oyasai.directstate.edit.ToolItems
import io.oyasai.directstate.edit.hand.HandEditor
import io.oyasai.directstate.edit.hold.HoldEditor
import io.oyasai.directstate.edit.replace.BlockReplacement
import io.oyasai.directstate.edit.replace.ReplacePlacementGuard
import io.oyasai.directstate.edit.replace.TypeReplacement
import io.oyasai.directstate.edit.shape.ShapeEditor
import io.oyasai.directstate.fastbuild.BlockPlacementHelper
import io.oyasai.directstate.fastbuild.BlockPos as FastBuildBlockPos
import io.oyasai.directstate.fastbuild.FastBuildConfig
import io.oyasai.directstate.fastbuild.FastBuildManager
import io.oyasai.directstate.integration.BlockEntityAccess
import io.oyasai.directstate.integration.CoreProtectLogging
import io.oyasai.directstate.integration.PlacementStateAccess
import io.oyasai.directstate.integration.PrePacketHook
import io.oyasai.directstate.integration.VanillaBlockFamilies
import io.oyasai.directstate.integration.WorldGuardUpdates
import io.oyasai.directstate.phase.PhaseListener
import io.oyasai.directstate.phase.PhaseManager
import io.oyasai.directstate.settings.PlayerSettingsStore
import io.oyasai.directstate.update.PlayerUpdateRule
import io.oyasai.directstate.update.UpdateMode
import io.oyasai.directstate.whisk.WhiskConfig
import io.oyasai.directstate.whisk.WhiskManager
import io.oyasai.directstate.whisk.fawe.WhiskWorldEditBridge
import net.minecraft.world.phys.Vec3
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.block.Block
import org.bukkit.block.data.BlockData
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.java.JavaPlugin

class DirectState : JavaPlugin(), Listener {
  private lateinit var playerSettings: PlayerSettingsStore
  private lateinit var holdEditor: HoldEditor
  private lateinit var edits: BlockEditService
  private lateinit var updateMode: UpdateMode
  private lateinit var prePacketHook: PrePacketHook
  private lateinit var phaseManager: PhaseManager
  private lateinit var fastBuildManager: FastBuildManager
  private lateinit var replacePlacementGuard: ReplacePlacementGuard
  private lateinit var placementPreview: PlacementPreview
  private var whiskManager: WhiskManager? = null
  private var regionUpdateRule: PlayerUpdateRule = PlayerUpdateRule { false }

  /** WorldGuardのフラグはonEnableより前に登録する必要があるらしい */
  override fun onLoad() {
    if (server.pluginManager.getPlugin("WorldGuard") != null) {
      regionUpdateRule = WorldGuardUpdates.register(this) ?: regionUpdateRule
    }
  }

  override fun onEnable() {
    saveDefaultConfig()
    val ignoredBlockPdcKeys =
        config
            .getStringList("ignored-block-pdc-keys")
            .mapNotNull { value ->
              NamespacedKey.fromString(value)?.takeIf { ':' in value }
                  ?: run {
                    logger.warning(
                        "Invalid ignored-block-pdc-keys entry: $value (expected namespace:key)"
                    )
                    null
                  }
            }
            .toSet()
    playerSettings = PlayerSettingsStore(dataFolder, logger)
    playerSettings.load()
    server.pluginManager.registerEvents(this, this)
    server.onlinePlayers.forEach { playerSettings.recordName(it.uniqueId, it.name) }

    val tools = ToolItems(this)
    val shapeEditor = ShapeEditor()
    val handEditor = HandEditor(shapeEditor)
    val pickBlockCopy =
        PickBlockCopy(
            this,
            copyEnabled = {
              val configured = playerSettings.get(it.uniqueId)
              configured.pickBlockState &&
                  !configured.itemlessModesDisabled &&
                  !tools.isWhiskTool(it.inventory.itemInMainHand)
            },
            relativeDirection = { playerSettings.get(it.uniqueId).pickRelativeDirection },
            placeThroughSelf = {
              ::updateMode.isInitialized && updateMode.isPlaceThroughSelfEnabled(it)
            },
        )
    val typeReplacement =
        TypeReplacement(
            Material.entries.filter { it.isBlock }.map { it.name }.toSet(),
            VanillaBlockFamilies.collect(),
        )
    val itemStateApplier: (BlockData, org.bukkit.inventory.ItemStack, Player) -> BlockData =
        { data, item, player ->
          val withVanilla = PlacementStateAccess.applyItemBlockState(data, item)
          val copied = pickBlockCopy.resolveCopiedData(item, player)
          if (
              copied != null &&
                  PickBlockCopy.samePlacementFamily(copied.material, withVanilla.material)
          )
              copied
          else withVanilla
        }
    val blockReplacement =
        BlockReplacement(
            typeReplacement,
            placementStateProvider = { player, block, hitFace, hitPos, target, item ->
              PlacementStateAccess.stateForPlacement(
                  player,
                  block,
                  hitFace,
                  Vec3(hitPos.x, hitPos.y, hitPos.z),
                  target,
                  item,
              )
            },
            itemStateApplier = itemStateApplier,
            copiedStateProvider = pickBlockCopy::resolveCopiedData,
            copiedBodyPresentProvider = pickBlockCopy::resolveCopiedBodyPresent,
        )
    phaseManager =
        PhaseManager(
            settings = { playerSettings.get(it) },
            writePhaseEnabled = { player, enabled ->
              playerSettings.update(player.uniqueId) {
                it.phaseEnabled = enabled
                it.playerName = player.name
              }
            },
        )
    holdEditor = HoldEditor(server, tools::isHoldTool, ::applyHoldEdit)

    updateMode =
        UpdateMode(
            this,
            tools::isTool,
            regionUpdateRule,
            ::personalUpdateEnabled,
            ::writeUpdateMode,
            ::applySilentEdit,
            writeBatch = ::applyUpdateSuppressEdit,
            forcePlacementSetting = { playerSettings.get(it.uniqueId).forcePlacement },
            keepStateSetting = { playerSettings.get(it.uniqueId).keepState },
            adjustmentDivisor = { playerSettings.get(it.uniqueId).adjustmentDivisor },
            embedCushionInNonFullBlock = {
              playerSettings.get(it.uniqueId).embedCushionInNonFullBlock
            },
            placeThroughSelfSetting = { playerSettings.get(it.uniqueId).placeThroughSelf },
            connectAdjacentOnPlaceSetting = {
              playerSettings.get(it.uniqueId).connectAdjacentOnPlace
            },
            resolveCopiedData = pickBlockCopy::resolveCopiedData,
            resolveCopiedBodyPresent = pickBlockCopy::resolveCopiedBodyPresent,
        )
    val airPlace =
        AirPlace(
            plugin = this,
            playerSettings = playerSettings,
            tools = tools,
            pickBlockCopy = pickBlockCopy,
            rayTraceBlock = phaseManager::rayTraceBlock,
            isUpdateSuppressed = updateMode::isUpdateSuppressed,
            isForcePlacementEnabled = updateMode::isForcePlacementEnabled,
            canIgnoreSelf = { player, block, data ->
              updateMode.isPlaceThroughSelfEnabled(player) ||
                  phaseManager.canBuildThroughSelf(player, block, data)
            },
            protectPlacement = updateMode::protectExternalPlacement,
            onHiddenBodyPlaced = updateMode::retainHiddenBodyAfterPlace,
        )
    placementPreview =
        PlacementPreview(
            server,
            playerSettings,
            tools,
            blockReplacement,
            pickBlockCopy,
            airPlace,
            phaseManager::rayTraceBlock,
        )
    replacePlacementGuard =
        ReplacePlacementGuard(
            server,
            playerSettings,
            tools,
            ReplacePlacementGuard.Config.fromSection(
                config.getConfigurationSection("replace-placement-guard")
            ),
            phaseManager::rayTraceBlock,
        )
    val blockChangeLog =
        if (server.pluginManager.isPluginEnabled("CoreProtect")) {
          CoreProtectLogging.connect(this)
        } else {
          logger.info("CoreProtect is not installed or enabled; block change logging is disabled.")
          null
        }
    val history =
        EditHistory(
            server,
            restoreBlocks = { player, snapshots -> edits.restore(player, snapshots) },
        )
    edits =
        BlockEditService(this, updateMode, blockChangeLog, history) {
          playerSettings.get(it.uniqueId).editSound
        }

    val interactions =
        EditInteractionListener(
            playerSettings,
            tools,
            holdEditor,
            edits,
            shapeEditor,
            handEditor,
            blockReplacement,
            ignoredBlockPdcKeys,
            canEditEntity = { player, location ->
              !server.pluginManager.isPluginEnabled("WorldGuard") ||
                  WorldGuardUpdates.canBuild(player, location)
            },
            history = history,
            afterEntityEdit = updateMode::afterEntityEdit,
            applyReplacedItem = BlockEntityAccess::applyItem,
        )
    fastBuildManager =
        FastBuildManager(
            plugin = this,
            config =
                FastBuildConfig.fromSections(
                    config.getConfigurationSection("fast-place"),
                    config.getConfigurationSection("fast-break"),
                ),
            playerSettings = playerSettings,
            isExcludedTool = tools::isTool,
            rayTraceBlock = phaseManager::rayTraceBlock,
            itemStateApplier = itemStateApplier,
            canIgnoreSelf = { player, block, data ->
              updateMode.isPlaceThroughSelfEnabled(player) ||
                  phaseManager.canBuildThroughSelf(player, block, data)
            },
            isDirectReplacementActive = { player, item ->
              val configured = playerSettings.get(player.uniqueId)
              configured.replacementEnabled &&
                  !configured.itemlessModesDisabled &&
                  !(configured.replacePlaceOnShift && player.isSneaking) &&
                  item != null &&
                  !tools.isTool(item) &&
                  item.type.isBlock &&
                  !item.type.isAir &&
                  Permissions.has(player, Permissions.REPLACE)
            },
            canReplaceBlock = { player, block ->
              !BlockPlacementHelper.isInsideSpawnProtection(
                  player,
                  block.x,
                  block.z,
                  block.world,
              ) &&
                  (!server.pluginManager.isPluginEnabled("WorldGuard") ||
                      WorldGuardUpdates.canBuild(player, block.location))
            },
            replaceBlock = interactions::replaceBlock,
            shouldDeferToForcePlacement = { event ->
              updateMode.shouldDeferFastPlace(event) ||
                  event.item?.let { pickBlockCopy.resolveCopiedData(it, event.player) } != null
            },
            tryAirPlace = { player, hand, playSound ->
              airPlace
                  .tryPlace(player, preferredHand = hand, playSound = playSound)
                  ?.let(FastBuildBlockPos::of)
            },
        )
    whiskManager =
        if (server.pluginManager.isPluginEnabled("FastAsyncWorldEdit")) {
          val whiskConfig = WhiskConfig.fromSection(config.getConfigurationSection("whisk"))
          val whiskBackend = WhiskWorldEditBridge(this, whiskConfig)
          WhiskManager(this, whiskConfig, playerSettings, tools, whiskBackend).also {
            server.pluginManager.registerEvents(it.listener, this)
            server.pluginManager.registerEvents(it.toolMenu, this)
          }
        } else {
          logger.info("FastAsyncWorldEdit is not installed or enabled; Whisk is disabled.")
          null
        }
    // 同じ優先度のUpdate Modeより先に、通常の編集イベントを処理する。
    // PickBlockCopyの単体直接設置はForcePlacementで処理されなかった場合のみ動作するよう後に登録する。
    server.pluginManager.registerEvents(interactions, this)
    updateMode.registerListeners()
    server.pluginManager.registerEvents(pickBlockCopy, this)
    server.pluginManager.registerEvents(airPlace, this)
    server.pluginManager.registerEvents(
        SlabHalfBreak(
            playerSettings = playerSettings,
            tools = tools,
            rayTraceBlock = phaseManager::rayTraceBlock,
            applyEdit = { player, block, data ->
              edits
                  .apply(
                      player,
                      listOf(BlockEdit(block, data)),
                      playDefaultFeedback = false,
                      action = DirectStateAction.SLAB_HALF_BREAK,
                  )
                  .also { applied ->
                    if (applied && ::phaseManager.isInitialized) {
                      phaseManager.onBlockModified(block.location)
                    }
                  }
            },
        ),
        this,
    )
    server.pluginManager.registerEvents(PhaseListener(phaseManager), this)
    prePacketHook =
        PrePacketHook(
            this,
            updateMode::retainHiddenBody,
            updateMode::beforeEditSingle,
            phaseManager,
            fastBuildManager,
            whiskManager?.packetHandler?.let { it::handleInboundPacket },
            pickBlockCopy::preparePickBlock,
        )
    // ログイン直後の初回ホットバー同期より前にパイプライン注入を済ませる
    server.pluginManager.registerEvents(prePacketHook, this)
    server.pluginManager.registerEvents(fastBuildManager, this)
    prePacketHook.injectAll()
    server.onlinePlayers.forEach {
      phaseManager.syncPlayer(it)
      fastBuildManager.syncPlayer(it)
    }
    DirectStateCommand(
            this,
            playerSettings,
            updateMode,
            tools::create,
            tools::mark,
            history,
            phaseManager,
            fastBuildManager,
            whiskManager,
        )
        .register()

    server.scheduler.runTaskTimer(
        this,
        Runnable {
          edits.tick()
          holdEditor.tick()
          replacePlacementGuard.tick()
          placementPreview.tick()
          fastBuildManager.tick()
        },
        1L,
        1L,
    )
  }

  @EventHandler
  fun playerJoined(event: PlayerJoinEvent) {
    playerSettings.recordName(event.player.uniqueId, event.player.name)
  }

  @EventHandler
  fun playerQuit(event: PlayerQuitEvent) {
    if (::replacePlacementGuard.isInitialized) replacePlacementGuard.remove(event.player)
    if (::placementPreview.isInitialized) placementPreview.remove(event.player)
  }

  override fun onDisable() {
    if (::fastBuildManager.isInitialized) fastBuildManager.clear()
    if (::placementPreview.isInitialized) placementPreview.clear()
    if (::replacePlacementGuard.isInitialized) replacePlacementGuard.clear()
    if (::phaseManager.isInitialized) phaseManager.disableAll()
    if (::edits.isInitialized) edits.flush()
    BlockEntityAccess.flush()
    if (::holdEditor.isInitialized) holdEditor.clear()
    whiskManager?.clear()
    if (::prePacketHook.isInitialized) prePacketHook.close()
    if (::updateMode.isInitialized) updateMode.close()
    if (::playerSettings.isInitialized) playerSettings.close()
  }

  /** 個人設定がONで、一括停止されていない場合だけ更新抑制を有効にする。 */
  private fun personalUpdateEnabled(player: Player): Boolean {
    val settings = playerSettings.get(player.uniqueId)
    return settings.updateEnabled && !settings.itemlessModesDisabled
  }

  /** UpdateModeから通知された設定変更を永続化する。 */
  private fun writeUpdateMode(player: Player, enabled: Boolean) {
    playerSettings.update(player.uniqueId) {
      it.updateEnabled = enabled
      it.playerName = player.name
    }
  }

  /** ホールド棒による単一ブロック編集を適用し、アクションイベントを発火する。 */
  private fun applyHoldEdit(player: Player, block: Block, data: BlockData) {
    edits.apply(
        player,
        listOf(BlockEdit(block, data)),
        action = DirectStateAction.HAND_EDIT,
        detail = mapOf("source" to "hold_stick"),
    )
    if (::phaseManager.isInitialized) {
      phaseManager.onBlockModified(block.location)
    }
  }

  /** 自動復元などプレイヤー操作を伴わない単一ブロック編集を適用する。 */
  private fun applySilentEdit(player: Player, block: Block, data: BlockData) {
    edits.apply(player, listOf(BlockEdit(block, data)))
    if (::phaseManager.isInitialized) {
      phaseManager.onBlockModified(block.location)
    }
  }

  /** 更新抑制中の直接操作（ドア・ボタン・日照センサー等）を1操作として適用する。 */
  private fun applyUpdateSuppressEdit(player: Player, changes: List<Pair<Block, BlockData>>) {
    edits.apply(
        player,
        changes.map { (block, data) -> BlockEdit(block, data) },
        action = DirectStateAction.UPDATE_SUPPRESS,
        detail = mapOf("source" to "toggle"),
    )
    if (::phaseManager.isInitialized) {
      changes.forEach { (block, _) -> phaseManager.onBlockModified(block.location) }
    }
  }
}
