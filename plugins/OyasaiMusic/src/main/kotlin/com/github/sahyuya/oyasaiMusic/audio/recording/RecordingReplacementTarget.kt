package com.github.sahyuya.oyasaiMusic.audio

import com.github.sahyuya.oyasaiMusic.OyasaiMusic
import com.github.sahyuya.oyasaiMusic.db.DatabaseManager
import com.github.sahyuya.oyasaiMusic.db.SongRepository
import com.github.sahyuya.oyasaiMusic.model.NoteEvent
import com.github.sahyuya.oyasaiMusic.model.Song
import java.io.File
import java.util.UUID
import java.util.logging.Logger

/** `/record stop` 時に新規下書きではなく既存楽曲の音源を差し替える録音先。 */
data class RecordingReplacementTarget(
    val songId: Long,
    val fileName: String,
    val recordIdentity: String,
) {
  internal fun matches(song: Song?): Boolean =
      song != null &&
          song.id == songId &&
          song.recordIdentity == recordIdentity &&
          song.fileName == fileName

  /** 保存後の通知待ちに別の音源や設定が反映されたとき、古い画面の値を上書きしない。 */
  internal fun committedUpdate(selected: Song, current: Song?, updated: Song): Song? {
    if (current == null || !matches(current)) return null
    if (current == selected) return updated
    return current.copy(
        fileName = updated.fileName,
        supportsPositional = updated.supportsPositional,
    )
  }
}

/** Writes a new file before switching the database reference. Call off the game thread. */
internal fun OyasaiMusic.replaceRecordingAudio(
    target: RecordingReplacementTarget,
    notes: List<NoteEvent>,
    bpm: Int? = null,
    ticket: CircuitJobs.Ticket? = null,
): Song =
    target.replaceAudio(audioDirectory, databaseManager, songRepository, notes, bpm, logger) {
        replace ->
      if (ticket == null) replace() else ticket.persist(databaseManager, replace)
    }

internal fun RecordingReplacementTarget.replaceAudio(
    audioDirectory: File,
    db: DatabaseManager,
    songs: SongRepository,
    notes: List<NoteEvent>,
    bpm: Int?,
    logger: Logger,
    persist: (() -> Song) -> Song = { it() },
): Song {
  val replacement = File(File(fileName).parent, "${UUID.randomUUID()}.bin")
  val supportsPositional = notes.any { it.pan != 0 }
  val updated =
      saveRecordingAudio(
          File(audioDirectory, replacement.path),
          notes,
          isRegistered = { db.isAudioRegistered(replacement.path) },
          persist = persist,
          onDeleteFailure = { logger.warning("差し替え用の一時音源を削除できませんでした: ${it.name}") },
      ) {
        songs.replaceAudio(
            songId,
            recordIdentity,
            fileName,
            replacement.path,
            supportsPositional,
            bpm,
        )
      }
  val previous = File(audioDirectory, fileName)
  if (previous.exists() && !previous.delete())
      logger.warning("差し替え済みの旧音源を削除できませんでした: ${previous.name}")
  return updated
}

/** 変換時に Int の上限に丸められた音源を保存しない。 */
internal fun rescaleTime(timeMs: Int, fromBpm: Int, toBpm: Int): Int {
  require(timeMs >= 0 && fromBpm > 0 && toBpm in 1..60_000)
  return Math.toIntExact(timeMs.toLong() * fromBpm / toBpm)
}
