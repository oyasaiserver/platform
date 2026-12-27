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

/** 下書き・差し替え用の新しい音源を確保する。登録が不成立（null）または未登録と確認できた場合だけ削除する。 */
internal fun <T : Any> saveRecordingAudio(
    file: File,
    notes: List<NoteEvent>,
    isRegistered: () -> Boolean,
    write: (File, List<NoteEvent>) -> Unit = SongAudioFile::write,
    persist: (() -> T) -> T = { it() },
    onDeleteFailure: (File) -> Unit = {},
    register: () -> T?,
): T {
  val path = file.toPath()
  path.parent?.let { Files.createDirectories(it) }
  Files.createFile(path)
  var mayBeRegistered = false
  try {
    write(file, notes)
    return persist {
      mayBeRegistered = true
      val registered = register()
      // 差し替え先が一致しないときは、接続が閉じても未登録と分かる。
      if (registered == null) {
        mayBeRegistered = false
        error("置換先の楽曲または音源が変更されました。")
      }
      registered
    }
  } catch (error: Throwable) {
    // 書き込み失敗や登録前の取消なら照会不要。登録結果を確認できないときは音源を残す。
    val remove =
        try {
          !mayBeRegistered || !isRegistered()
        } catch (lookup: Throwable) {
          if (lookup !== error) error.addSuppressed(lookup)
          false
        }
    if (remove) {
      try {
        Files.deleteIfExists(path)
      } catch (cleanup: Throwable) {
        if (cleanup !== error) error.addSuppressed(cleanup)
        try {
          onDeleteFailure(file)
        } catch (warning: Throwable) {
          if (warning !== error) error.addSuppressed(warning)
        }
      }
    }
    throw error
  }
}
