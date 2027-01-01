package icu.oyasai.utilities.sit

import icu.oyasai.utilities.storage.configureSqlite
import icu.oyasai.utilities.storage.transaction
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.util.UUID

internal class SitStore(private val file: File) : AutoCloseable {
  private lateinit var connection: Connection

  fun open() {
    Class.forName("org.sqlite.JDBC")
    connection = DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}")
    connection.configureSqlite()
    val version =
        connection.createStatement().use { statement ->
          statement.executeQuery("PRAGMA user_version").use { rows ->
            check(rows.next())
            rows.getInt(1)
          }
        }
    when (version) {
      0 -> {
        check(!tableExists()) { "click_sit_off exists without a schema version" }
        connection.transaction {
          connection.createStatement().use {
            it.execute("CREATE TABLE click_sit_off (uuid TEXT PRIMARY KEY NOT NULL)")
            it.execute("PRAGMA user_version = 1")
          }
        }
      }
      1,
      2 -> check(tableExists()) { "click_sit_off is missing" }
      else -> error("unsupported sit schema version $version")
    }
    if (version < 2) {
      connection.transaction {
        connection.createStatement().use {
          it.execute(
              "CREATE TABLE sit_settings (key TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL)"
          )
          it.execute("INSERT INTO sit_settings VALUES ('player_mode', 'RANK')")
          it.execute("PRAGMA user_version = 2")
        }
      }
    }
  }

  fun loadPlayerMode(): PlayerSitMode =
      connection.createStatement().use { statement ->
        statement.executeQuery("SELECT value FROM sit_settings WHERE key = 'player_mode'").use {
            rows ->
          check(rows.next()) { "player_mode is missing" }
          PlayerSitMode.parse(rows.getString(1)) ?: error("invalid player_mode")
        }
      }

  fun setPlayerMode(mode: PlayerSitMode) {
    connection.prepareStatement("UPDATE sit_settings SET value = ? WHERE key = 'player_mode'").use {
      it.setString(1, mode.name)
      check(it.executeUpdate() == 1) { "player_mode is missing" }
    }
  }

  fun loadOff(): Set<UUID> =
      connection.createStatement().use { statement ->
        statement.executeQuery("SELECT uuid FROM click_sit_off").use { rows ->
          buildSet { while (rows.next()) add(UUID.fromString(rows.getString(1))) }
        }
      }

  fun setOff(uuid: UUID, off: Boolean) {
    val sql =
        if (off) "INSERT INTO click_sit_off (uuid) VALUES (?)"
        else "DELETE FROM click_sit_off WHERE uuid = ?"
    connection.prepareStatement(sql).use {
      it.setString(1, uuid.toString())
      it.executeUpdate()
    }
  }

  private fun tableExists(): Boolean =
      connection
          .prepareStatement(
              "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'click_sit_off'"
          )
          .use { it.executeQuery().use { rows -> rows.next() } }

  override fun close() {
    if (::connection.isInitialized) connection.close()
  }
}
