package io.oyasai.telemetry.config

import org.bukkit.configuration.file.FileConfiguration

object BukkitTelemetryConfigLoader {
  fun load(config: FileConfiguration, env: (String) -> String? = System::getenv): TelemetryConfig {
    fun envOrCfg(envKey: String, cfgPath: String, default: String = ""): String {
      val envVal = env(envKey)?.trim()
      if (!envVal.isNullOrEmpty()) return envVal
      return config.getString(cfgPath)?.trim() ?: default
    }

    return TelemetryConfig(
        serverId = envOrCfg("OYASAI_TELEMETRY_SERVER_ID", "server-id", "main").take(24),
        dbEnabled = config.getBoolean("database.enabled", true),
        dbUrl = envOrCfg("OYASAI_TELEMETRY_DB_URL", "database.url"),
        dbUser = envOrCfg("OYASAI_TELEMETRY_DB_USER", "database.user"),
        dbPassword = envOrCfg("OYASAI_TELEMETRY_DB_PASSWORD", "database.password"),
        autoCreateDatabase = config.getBoolean("database.auto-create-database", true),
        poolSize = config.getInt("database.pool-size", 4).coerceIn(1, 16),
        connectionTimeoutMs =
            config.getLong("database.connection-timeout-ms", 5000L).coerceAtLeast(1000L),
        queueCapacity = config.getInt("writer.queue-capacity", 50_000).coerceIn(1000, 500_000),
        flushIntervalSeconds =
            config.getLong("writer.flush-interval-seconds", 5L).coerceIn(1L, 60L),
        batchSize = config.getInt("writer.batch-size", 500).coerceIn(50, 5000),
        shutdownDrainSeconds =
            config.getLong("writer.shutdown-drain-seconds", 5L).coerceIn(1L, 30L),
        ipHashSalt = envOrCfg("OYASAI_TELEMETRY_IP_HASH_SALT", "privacy.ip-hash-salt"),
        publicChatChannels =
            config
                .getStringList("privacy.public-chat-channels")
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
                .toSet(),
        publicVcChannelIds =
            config
                .getStringList("privacy.public-vc-channel-ids")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet(),
        pingIntervalSeconds =
            config.getLong("sampling.ping-interval-seconds", 30L).coerceIn(5L, 120L),
        lookSampleIntervalSeconds =
            config.getLong("sampling.look-sample-interval-seconds", 5L).coerceIn(2L, 30L),
        lookMaxDistance = config.getDouble("sampling.look-max-distance", 20.0).coerceIn(3.0, 64.0),
        lookMaxAngleDeg = config.getDouble("sampling.look-max-angle-deg", 15.0).coerceIn(2.0, 45.0),
        nearbyChatRadius =
            config.getDouble("sampling.nearby-chat-radius", 40.0).coerceIn(5.0, 128.0),
        tpMinDistance = config.getDouble("sampling.tp-min-distance", 8.0).coerceAtLeast(1.0),
        miningWorlds =
            config
                .getStringList("sampling.mining-worlds")
                .map { it.trim().lowercase() }
                .filter { it.isNotEmpty() }
                .toSet(),
        funCommands =
            config
                .getStringList("fun-commands")
                .map { it.trim().lowercase().removePrefix("/") }
                .filter { it.isNotEmpty() }
                .toSet(),
    )
  }
}
