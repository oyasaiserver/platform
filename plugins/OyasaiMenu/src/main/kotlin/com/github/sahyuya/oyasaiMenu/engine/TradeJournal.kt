package com.github.sahyuya.oyasaiMenu.engine

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.*
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor

/** One exclusive marker per account. Never replay an interrupted operation on startup. */
internal class TradeJournal(private val directory: Path, private val io: Executor) {
  fun record(player: UUID, entry: String, begin: Boolean = false, resolved: Boolean = false) =
      CompletableFuture.runAsync(
          {
            val path = directory.resolve("$player.log")
            if (begin) Files.createDirectories(directory)
            Files.writeString(
                path,
                "${Instant.now()} ${entry.replace('\n', ' ').replace('\r', ' ')}\n",
                if (begin) CREATE_NEW else APPEND,
                WRITE,
                SYNC,
            )
            if (resolved) Files.delete(path)
          },
          io,
      )
}
