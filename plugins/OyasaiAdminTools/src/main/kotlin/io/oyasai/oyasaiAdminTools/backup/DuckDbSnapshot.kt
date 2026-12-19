package io.oyasai.oyasaiAdminTools.backup

import com.google.gson.Gson
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.sql.Connection
import java.time.Instant
import java.util.UUID

internal object DuckDbSnapshot {
  private val gson = Gson()

  private data class Manifest(
      val jobId: UUID,
      val startedAt: String,
      val finishedAt: String,
      val size: Long,
      val coreProtectVersion: String,
  )

  fun create(connection: Connection, base: Path, id: UUID, version: String) {
    val started = Instant.now()
    val (source, temp) =
        connection.createStatement().use { statement ->
          statement
              .executeQuery("SELECT current_database(), current_setting('temp_directory')")
              .use {
                check(it.next())
                it.getString(1) to Path.of(it.getString(2))
              }
        }
    // CoreProtect disables external access. DuckDB checks the resolved path against this directory.
    val root = Files.createDirectories(temp).toRealPath()
    val work = Files.createDirectory(root.resolve("cpbackup-$id"))
    try {
      val snapshot = work.resolve("snapshot.duckdb")
      val alias = "cpbackup_" + id.toString().replace("-", "")
      check(connection.autoCommit)
      connection.createStatement().use { statement ->
        try {
          statement.execute("ATTACH '${snapshot.toString().replace("'", "''")}' AS $alias")
          // One autocommit transaction keeps sequence values and rowids in the same snapshot.
          // Separate SCHEMA and DATA copies can reuse rowids after restore.
          statement.execute("COPY FROM DATABASE \"${source.replace("\"", "\"\"")}\" TO $alias")
          statement.execute("CHECKPOINT $alias")
        } finally {
          statement.execute("DETACH DATABASE IF EXISTS $alias")
        }
      }
      check(Files.notExists(work.resolve("snapshot.duckdb.wal")))
      val manifest =
          Manifest(id, started.toString(), Instant.now().toString(), Files.size(snapshot), version)
      Files.writeString(work.resolve("manifest.json"), gson.toJson(manifest))

      // Publish both files together. A failed or interrupted restic run may have left a prior pair.
      val ready = base.resolve("backup-ready")
      if (Files.exists(ready, NOFOLLOW_LINKS)) retire(ready)
      Files.move(work, ready, ATOMIC_MOVE)
    } finally {
      if (Files.exists(work, NOFOLLOW_LINKS)) removeFiles(work)
    }
  }

  fun release(base: Path, id: UUID) {
    retire(base.resolve("backup-ready"), id)
  }

  private fun retire(ready: Path, expected: UUID? = null) {
    check(Files.isDirectory(ready, NOFOLLOW_LINKS))
    val previous =
        gson.fromJson(Files.readString(ready.resolve("manifest.json")), Manifest::class.java)
    check(expected == null || previous.jobId == expected)
    // Move out of restic's view before deleting either file.
    val retired = ready.resolveSibling("cpbackup-${previous.jobId}.tmp")
    Files.move(ready, retired, ATOMIC_MOVE)
    removeFiles(retired)
  }

  private fun removeFiles(directory: Path) {
    Files.deleteIfExists(directory.resolve("snapshot.duckdb.wal"))
    Files.deleteIfExists(directory.resolve("snapshot.duckdb"))
    Files.deleteIfExists(directory.resolve("manifest.json"))
    Files.delete(directory)
  }
}
