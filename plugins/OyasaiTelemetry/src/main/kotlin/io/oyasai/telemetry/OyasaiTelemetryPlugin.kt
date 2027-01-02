package io.oyasai.telemetry

import io.oyasai.telemetry.collector.BlockRegionCollector
import io.oyasai.telemetry.collector.CustomPluginBridge
import io.oyasai.telemetry.collector.PresenceCollector
import io.oyasai.telemetry.collector.SessionTracker
import io.oyasai.telemetry.collector.StandardEventListener
import io.oyasai.telemetry.command.AnalyticsCommand
import io.oyasai.telemetry.command.MilestoneCommand
import io.oyasai.telemetry.command.TelemetryAdminCommand
import io.oyasai.telemetry.config.BukkitTelemetryConfigLoader
import io.oyasai.telemetry.config.TelemetryConfig
import io.oyasai.telemetry.db.DictionaryCache
import io.oyasai.telemetry.db.TelemetryDatabase
import io.oyasai.telemetry.db.TelemetryWriter
import org.bukkit.plugin.java.JavaPlugin

class OyasaiTelemetryPlugin : JavaPlugin() {
  private lateinit var telemetryConfig: TelemetryConfig
  private lateinit var database: TelemetryDatabase
  private lateinit var cache: DictionaryCache
  private lateinit var writer: TelemetryWriter
  private lateinit var sessions: SessionTracker
  private lateinit var presence: PresenceCollector
  private lateinit var blocks: BlockRegionCollector
  private var discordVc: AutoCloseable? = null

  override fun onEnable() {
    saveDefaultConfig()
    telemetryConfig = BukkitTelemetryConfigLoader.load(config)
    database = TelemetryDatabase(telemetryConfig, logger)
    cache = DictionaryCache()
    writer = TelemetryWriter(telemetryConfig, database, cache, logger)

    val connected = database.connect()
    if (connected) {
      writer.start()
    }

    sessions = SessionTracker(this, telemetryConfig, writer)
    presence = PresenceCollector(this, telemetryConfig, writer)
    blocks = BlockRegionCollector(this, telemetryConfig, writer, presence)
    val standardEvents = StandardEventListener(telemetryConfig, writer, presence)

    val pm = server.pluginManager
    pm.registerEvents(sessions, this)
    pm.registerEvents(presence, this)
    pm.registerEvents(blocks, this)
    pm.registerEvents(standardEvents, this)

    val bridge = CustomPluginBridge(this, telemetryConfig, writer, sessions, presence, logger)
    bridge.registerAll()

    if (connected) {
      sessions.onEnableSeedOnline()
      sessions.startPingSampler()
      presence.start()
      blocks.start()

      if (telemetryConfig.publicVcChannelIds.isNotEmpty() && pm.getPlugin("DiscordSRV") != null) {
        discordVc =
            try {
              val cls = Class.forName("io.oyasai.telemetry.collector.DiscordVcListener")
              val companion = cls.getField("Companion").get(null)
              val method =
                  companion.javaClass.getMethod(
                      "attachIfAvailable",
                      org.bukkit.plugin.Plugin::class.java,
                      TelemetryConfig::class.java,
                      TelemetryWriter::class.java,
                      java.util.logging.Logger::class.java,
                  )
              method.invoke(companion, this, telemetryConfig, writer, logger) as? AutoCloseable
            } catch (ex: Throwable) {
              logger.warning("OyasaiTelemetry DiscordSRV VC hook skipped: ${ex.message}")
              null
            }
      }
    }

    getCommand("analytics")?.let { cmd ->
      val exec = AnalyticsCommand(this, database, cache)
      cmd.setExecutor(exec)
      cmd.tabCompleter = exec
    }
    getCommand("milestone")?.let { cmd ->
      val exec = MilestoneCommand(this, database, writer)
      cmd.setExecutor(exec)
      cmd.tabCompleter = exec
    }
    getCommand("telemetry")?.let { cmd ->
      val exec =
          TelemetryAdminCommand(telemetryConfig, database, writer) {
            blocks.flush()
            presence.flushAllNow()
            writer.triggerFlushAsync()
          }
      cmd.setExecutor(exec)
      cmd.tabCompleter = exec
    }

    logger.info(
        "OyasaiTelemetry enabled (server_id=${telemetryConfig.serverId}, dbConnected=$connected)."
    )
  }

  override fun onDisable() {
    discordVc?.close()
    discordVc = null
    if (::blocks.isInitialized) blocks.flush()
    if (::presence.isInitialized) presence.flushAllNow()
    if (::sessions.isInitialized) sessions.onDisableFlushAll()
    if (::writer.isInitialized) writer.close()
    if (::database.isInitialized) database.close()
  }
}
