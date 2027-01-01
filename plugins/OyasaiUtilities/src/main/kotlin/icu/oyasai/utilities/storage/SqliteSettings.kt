package icu.oyasai.utilities.storage

import java.sql.Connection

internal fun Connection.configureSqlite() {
  createStatement().use {
    it.execute("PRAGMA journal_mode=WAL")
    it.execute("PRAGMA synchronous=FULL")
    it.execute("PRAGMA busy_timeout=5000")
  }
}
