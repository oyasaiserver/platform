package icu.oyasai.frames

import java.sql.Connection

internal fun Connection.configureStore(enableForeignKeys: Boolean = false) {
  createStatement().use {
    it.execute("PRAGMA journal_mode=WAL")
    it.execute("PRAGMA synchronous=FULL")
    it.execute("PRAGMA busy_timeout=5000")
    if (enableForeignKeys) it.execute("PRAGMA foreign_keys=ON")
  }
}

internal fun Connection.schemaVersion(): Int = queryInt("PRAGMA user_version")

internal fun Connection.isEmptyDatabase(): Boolean =
    queryInt("SELECT COUNT(*) FROM sqlite_master WHERE name NOT LIKE 'sqlite_%'") == 0

private fun Connection.queryInt(sql: String): Int =
    createStatement().use { statement ->
      statement.executeQuery(sql).use { rows ->
        rows.next()
        rows.getInt(1)
      }
    }

internal fun <T> Connection.transaction(block: () -> T): T {
  autoCommit = false
  try {
    val value = block()
    commit()
    return value
  } catch (e: Exception) {
    rollback()
    throw e
  } finally {
    autoCommit = true
  }
}
