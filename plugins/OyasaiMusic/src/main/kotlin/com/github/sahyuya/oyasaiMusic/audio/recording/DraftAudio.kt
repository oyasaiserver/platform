package com.github.sahyuya.oyasaiMusic.audio

import com.github.sahyuya.oyasaiMusic.db.DatabaseManager
import com.github.sahyuya.oyasaiMusic.model.NoteEvent
import java.io.File
import java.nio.file.Files

/** 登録処理が例外を返しても、コミット済みの音源は削除しない。 */
internal fun DatabaseManager.isAudioRegistered(fileName: String): Boolean =
    transaction { connection ->
      connection.prepareStatement("SELECT 1 FROM songs WHERE file_name = ? LIMIT 1").use { statement
        ->
        statement.setString(1, fileName)
        statement.executeQuery().use { it.next() }
      }
    }

/** 新規に確保した下書き音源だけを、未登録と確認できた場合に削除する。 */
internal fun saveDraftAudio(
    file: File,
    notes: List<NoteEvent>,
    isRegistered: () -> Boolean,
    write: (File, List<NoteEvent>) -> Unit = SongAudioFile::write,
    persist: (() -> Long) -> Long = { it() },
    insert: () -> Long,
): Long {
  val path = file.toPath()
  path.parent?.let { Files.createDirectories(it) }
  Files.createFile(path)
  var insertAttempted = false
  try {
    write(file, notes)
    return persist {
      insertAttempted = true
      insert()
    }
  } catch (error: Throwable) {
    // 書き込み失敗や登録前の取消なら照会不要。登録結果を確認できないときは音源を残す。
    try {
      if (!insertAttempted || !isRegistered()) Files.deleteIfExists(path)
    } catch (cleanup: Throwable) {
      if (cleanup !== error) error.addSuppressed(cleanup)
    }
    throw error
  }
}
