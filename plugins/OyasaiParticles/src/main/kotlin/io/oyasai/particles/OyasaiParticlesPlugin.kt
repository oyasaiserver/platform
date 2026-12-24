package io.oyasai.particles

import io.oyasai.particles.command.OpartCommand
import io.oyasai.particles.engine.AreaVisualizer
import io.oyasai.particles.engine.ParticleRenderEngine
import io.oyasai.particles.gui.AreaGuiManager
import io.oyasai.particles.integration.WorldGuardHook
import io.oyasai.particles.item.ParticleItemFactory
import io.oyasai.particles.listener.GuiListener
import io.oyasai.particles.listener.ItemProtectionListener
import io.oyasai.particles.listener.PlayerStateListener
import io.oyasai.particles.listener.WandAndItemUseListener
import io.oyasai.particles.selection.AreaLimitValidator
import io.oyasai.particles.selection.AreaLimitsConfig
import io.oyasai.particles.selection.SelectionManager
import io.oyasai.particles.service.AreaService
import io.oyasai.particles.storage.YamlAreaRepository
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask

class OyasaiParticlesPlugin : JavaPlugin() {
  private lateinit var worldGuardHook: WorldGuardHook
  private lateinit var areaService: AreaService
  private lateinit var renderEngine: ParticleRenderEngine
  private var renderTask: BukkitTask? = null
  private var visualizeTask: BukkitTask? = null
  private var saveDebounceTask: BukkitTask? = null
  private var ioExecutor: ExecutorService? = null

  override fun onLoad() {
    worldGuardHook = WorldGuardHook(this)
    worldGuardHook.registerFlag()
  }

  override fun onEnable() {
    saveDefaultConfig()

    val maxHistory = config.getInt("history.max-entries", 500).coerceAtLeast(1)
    ioExecutor = Executors.newSingleThreadExecutor { r ->
      Thread(r, "OyasaiParticles-IO").apply { isDaemon = true }
    }
    val repository = YamlAreaRepository(dataFolder, logger)
    areaService = AreaService(repository, maxHistory, onDirty = ::scheduleDebouncedSave)
    areaService.load()

    val limits = AreaLimitsConfig.fromConfig(config)
    val selectionManager = SelectionManager()
    val limitValidator = AreaLimitValidator(limits, areaService, worldGuardHook)
    val itemFactory = ParticleItemFactory(this)

    renderEngine = ParticleRenderEngine(areaService, worldGuardHook, config)
    val visualizer = AreaVisualizer(areaService, selectionManager, itemFactory, config)
    val guiManager = AreaGuiManager(areaService, itemFactory, selectionManager, limitValidator)

    val pm = server.pluginManager
    pm.registerEvents(ItemProtectionListener(itemFactory), this)
    pm.registerEvents(
        WandAndItemUseListener(
            itemFactory,
            selectionManager,
            areaService,
            limitValidator,
            visualizer,
            guiManager,
        ),
        this,
    )
    pm.registerEvents(PlayerStateListener(renderEngine, visualizer, selectionManager), this)
    pm.registerEvents(GuiListener(guiManager), this)

    val command =
        OpartCommand(
            areaService = areaService,
            selectionManager = selectionManager,
            limitValidator = limitValidator,
            itemFactory = itemFactory,
            renderEngine = renderEngine,
            visualizer = visualizer,
            guiManager = guiManager,
        )
    getCommand("oyasaiparticles")?.let { cmd ->
      cmd.setExecutor(command)
      cmd.tabCompleter = command
    }

    renderTask =
        server.scheduler.runTaskTimer(
            this,
            Runnable { renderEngine.tick() },
            renderEngine.tickInterval,
            renderEngine.tickInterval,
        )
    visualizeTask =
        server.scheduler.runTaskTimer(
            this,
            Runnable { visualizer.tick() },
            visualizer.tickInterval,
            visualizer.tickInterval,
        )

    logger.info("OyasaiParticles を有効化しました (登録エリア数: ${areaService.allAreas().size})")
  }

  override fun onDisable() {
    renderTask?.cancel()
    visualizeTask?.cancel()
    saveDebounceTask?.cancel()
    saveDebounceTask = null
    if (::renderEngine.isInitialized) {
      renderEngine.resetAllOnlinePlayers()
    }
    ioExecutor?.let { exec ->
      exec.shutdown()
      runCatching { exec.awaitTermination(5, TimeUnit.SECONDS) }
    }
    ioExecutor = null
    if (::areaService.isInitialized) {
      areaService.saveAll()
    }
  }

  private fun scheduleDebouncedSave() {
    if (saveDebounceTask != null) return
    saveDebounceTask =
        server.scheduler.runTaskLater(
            this,
            Runnable {
              saveDebounceTask = null
              val snapshot = areaService.takePendingSnapshot() ?: return@Runnable
              ioExecutor?.execute { areaService.writeSnapshot(snapshot) }
            },
            40L,
        )
  }
}
