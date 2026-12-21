package com.github.srain3.sociallikes.datas

import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals

class SLDatabaseSchemaTest {
  @Test
  fun createsBaseTablesIdempotently() = withDatabase { connection ->
    SLDatabase.createBaseTables(connection)
    SLDatabase.createBaseTables(connection)

    assertEquals(
        listOf(
            "builds",
            "guidebook_completions",
            "guidebook_entries",
            "guidebook_extra_slots",
            "guidebook_publicity",
            "guidebooks",
            "id_migration_map",
            "migration_state",
            "publicity_history",
            "sl_event_log",
        ),
        names(connection, "table").filterNot { it.startsWith("sqlite_") },
    )
    assertEquals(
        listOf("id_migration_map_new_id"),
        names(connection, "index").filterNot {
          it.startsWith("sqlite_")
        },
    )
  }

  @Test
  fun keepsIndexesOfExistingTablesUntouched() = withDatabase { connection ->
    connection.createStatement().use {
      it.execute(
          "CREATE TABLE id_migration_map (old_id INT NOT NULL PRIMARY KEY, new_id INT NOT NULL)"
      )
    }

    SLDatabase.createBaseTables(connection)

    assertEquals(emptyList(), names(connection, "index").filterNot { it.startsWith("sqlite_") })
  }

  @Test
  fun deletingBuildCascadesToGuidebookEntries() = withDatabase { connection ->
    SLDatabase.createBaseTables(connection)
    connection.createStatement().use { statement ->
      statement.execute(
          "INSERT INTO builds (id, world_name, loc_x, loc_y, loc_z, chunk_x, chunk_z, created_at, owner_uuid, title, \"checked\", comment, discord_text_id) VALUES (1, 'w', 0, 0, 0, 0, 0, '0', 'u', 't', 1, 'c', 0)"
      )
      statement.execute(
          "INSERT INTO guidebooks (\"type\", creator_uuid, title, published, created_at) VALUES ('T', 'u', 't', 0, 0)"
      )
      statement.execute("INSERT INTO guidebook_entries VALUES (1, 1, 0)")
      statement.execute("DELETE FROM builds WHERE id = 1")
      statement.executeQuery("SELECT COUNT(*) FROM guidebook_entries").use { rows ->
        rows.next()
        assertEquals(0, rows.getInt(1))
      }
    }
  }

  private fun names(connection: Connection, type: String): List<String> =
      connection
          .prepareStatement("SELECT name FROM sqlite_master WHERE type = ? ORDER BY name")
          .use { statement ->
            statement.setString(1, type)
            statement.executeQuery().use { rows ->
              buildList { while (rows.next()) add(rows.getString("name")) }
            }
          }

  private fun withDatabase(block: (Connection) -> Unit) {
    val path = Files.createTempFile("sl3-schema-", ".db")
    try {
      DriverManager.getConnection("jdbc:sqlite:$path?foreign_keys=ON").use(block)
    } finally {
      Files.deleteIfExists(path)
    }
  }
}
