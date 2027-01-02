package io.oyasai.telemetry.config

data class TelemetryConfig(
    val serverId: String,
    val dbEnabled: Boolean,
    val dbUrl: String,
    val dbUser: String,
    val dbPassword: String,
    val autoCreateDatabase: Boolean,
    val poolSize: Int,
    val connectionTimeoutMs: Long,
    val queueCapacity: Int,
    val flushIntervalSeconds: Long,
    val batchSize: Int,
    val shutdownDrainSeconds: Long,
    val ipHashSalt: String,
    val publicChatChannels: Set<String>,
    val publicVcChannelIds: Set<String>,
    val pingIntervalSeconds: Long,
    val lookSampleIntervalSeconds: Long,
    val lookMaxDistance: Double,
    val lookMaxAngleDeg: Double,
    val nearbyChatRadius: Double,
    val tpMinDistance: Double,
    val miningWorlds: Set<String>,
    val funCommands: Set<String>,
) {
  val hasDatabaseCredentials: Boolean
    get() = dbEnabled && dbUrl.isNotBlank() && dbUser.isNotBlank()

  companion object {
    /** Pure-env loader safe for Velocity (no Bukkit classes referenced). */
    fun fromEnv(env: (String) -> String? = System::getenv): TelemetryConfig =
        TelemetryConfig(
            serverId =
                env("OYASAI_TELEMETRY_SERVER_ID")?.trim().orEmpty().ifEmpty { "velocity" }.take(24),
            dbEnabled = true,
            dbUrl = env("OYASAI_TELEMETRY_DB_URL")?.trim().orEmpty(),
            dbUser = env("OYASAI_TELEMETRY_DB_USER")?.trim().orEmpty(),
            dbPassword = env("OYASAI_TELEMETRY_DB_PASSWORD")?.trim().orEmpty(),
            autoCreateDatabase = true,
            poolSize = 2,
            connectionTimeoutMs = 5000L,
            queueCapacity = 10_000,
            flushIntervalSeconds = 5L,
            batchSize = 200,
            shutdownDrainSeconds = 5L,
            ipHashSalt = env("OYASAI_TELEMETRY_IP_HASH_SALT")?.trim().orEmpty(),
            publicChatChannels = emptySet(),
            publicVcChannelIds = emptySet(),
            pingIntervalSeconds = 30L,
            lookSampleIntervalSeconds = 5L,
            lookMaxDistance = 20.0,
            lookMaxAngleDeg = 15.0,
            nearbyChatRadius = 40.0,
            tpMinDistance = 8.0,
            miningWorlds = emptySet(),
            funCommands = emptySet(),
        )
  }
}
