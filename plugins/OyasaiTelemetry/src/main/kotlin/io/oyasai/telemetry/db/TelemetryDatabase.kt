package io.oyasai.telemetry.db

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.oyasai.telemetry.config.TelemetryConfig
import java.sql.Connection
import java.sql.DriverManager
import java.util.logging.Logger

class TelemetryDatabase(
    private val config: TelemetryConfig,
    private val logger: Logger,
) : AutoCloseable {
  @Volatile private var dataSource: HikariDataSource? = null

  val isAvailable: Boolean
    get() = dataSource?.let { !it.isClosed } == true

  fun connect(): Boolean {
    if (!config.hasDatabaseCredentials) {
      logger.warning(
          "OyasaiTelemetry database credentials are not configured; running in no-op mode."
      )
      return false
    }
    return try {
      Class.forName("org.mariadb.jdbc.Driver")
      if (config.autoCreateDatabase) {
        createDatabaseIfNeeded()
      }
      val hikariConfig =
          HikariConfig().apply {
            jdbcUrl = config.dbUrl
            username = config.dbUser
            password = config.dbPassword
            driverClassName = "org.mariadb.jdbc.Driver"
            maximumPoolSize = config.poolSize
            minimumIdle = 1
            connectionTimeout = config.connectionTimeoutMs
            idleTimeout = 600_000L
            maxLifetime = 1_800_000L
            poolName = "OyasaiTelemetry-MariaDB"
            addDataSourceProperty("cachePrepStmts", "true")
            addDataSourceProperty("prepStmtCacheSize", "250")
            addDataSourceProperty("prepStmtCacheSqlLimit", "2048")
          }
      val ds = HikariDataSource(hikariConfig)
      ds.connection.use { conn -> SchemaMigration.apply(conn) }
      dataSource = ds
      logger.info(
          "OyasaiTelemetry connected to MariaDB and verified schema (server_id=${config.serverId})."
      )
      true
    } catch (ex: Throwable) {
      logger.warning(
          "OyasaiTelemetry failed to connect to MariaDB (will keep running without blocking server): ${ex.message}"
      )
      false
    }
  }

  fun <T> useConnection(block: (Connection) -> T): T {
    val ds = dataSource ?: error("Database not initialized")
    return ds.connection.use(block)
  }

  private fun createDatabaseIfNeeded() {
    val parsed = parseMariaDbUrl(config.dbUrl) ?: return
    val (baseUrl, dbName, params) = parsed
    if (!DB_NAME_PATTERN.matches(dbName)) {
      logger.warning("Skipping auto CREATE DATABASE for non-alphanumeric name: $dbName")
      return
    }
    val adminUrl = if (params.isNullOrEmpty()) "$baseUrl/" else "$baseUrl/?$params"
    try {
      DriverManager.getConnection(adminUrl, config.dbUser, config.dbPassword).use { conn ->
        conn.createStatement().use { stmt ->
          stmt.execute(
              "CREATE DATABASE IF NOT EXISTS `$dbName` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"
          )
        }
      }
    } catch (ex: Throwable) {
      // Non-fatal: least-privilege users may not have CREATE DATABASE rights if DB already exists.
      logger.fine("Auto CREATE DATABASE skipped/failed for $dbName: ${ex.message}")
    }
  }

  override fun close() {
    dataSource?.close()
    dataSource = null
  }

  companion object {
    private val DB_NAME_PATTERN = Regex("^[a-zA-Z0-9_]+$")
    private val URL_PATTERN = Regex("^(jdbc:mariadb://[^/?]+)/([^?]+)(?:\\?(.*))?$")

    internal fun parseMariaDbUrl(url: String): Triple<String, String, String?>? {
      val match = URL_PATTERN.matchEntire(url.trim()) ?: return null
      return Triple(
          match.groupValues[1],
          match.groupValues[2],
          match.groupValues[3].ifEmpty { null },
      )
    }
  }
}
