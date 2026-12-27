package com.github.sahyuya.oyasaiMusic.db

import com.github.sahyuya.oyasaiMusic.util.MusicText
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.Statement
import org.bukkit.plugin.Plugin

/**
 * SQLite(WALモード)への接続とスキーマ作成を担当するクラス。
 *
 * データ・システム設計書 1章に準拠しつつ、UI/UX設計書に登場する 「プレイリスト（複数）」機能を実現するために `playlists` / `playlist_songs`
 * テーブルを追加している（元のデータ設計書には favorites テーブルのみが 定義されており、複数プレイリストを表現するテーブルが無かったため）。
 * また、`songs.supports_positional`（楽曲にPan指定があるか）と、
 * `playback_preferences`（リスナーごとの再生方式=デフォルト/立体音響の選択）も追加している （追加項目.txt
 * の「立体音響再生は…個々のリスナーが…選べて、その再生方法の選択を保存する」 に対応するため）。
 *
 * GUIフェーズで追加: `songs.published`（公開/非公開の独立フラグ）。
 * サヒュヤ氏の指示により、「公開」を審査ステータス(`status`)とは別概念として扱うことになったため、
 * 既存の`status`(下書き/仮OK/永続OK/却下=審査結果)とは独立したカラムとして追加した （公開はプレイヤーが自由に切替可能、審査は別途OPが行う）。 既存DBに対しては
 * [migrateSchema] で `ALTER TABLE` により後付けする。
 *
 * SQLite JDBCの単一Connectionはスレッドセーフではないため、 全てのアクセスは [transaction] / [query] を介して同期的に行うこと。
 * 呼び出し側は必ず非同期スレッド（BukkitSchedulerのasync等）から呼び出すこと。
 */
class DatabaseManager
internal constructor(
    private val dbFile: File,
    private val logger: java.util.logging.Logger =
        java.util.logging.Logger.getLogger(DatabaseManager::class.java.name),
) {

  constructor(
      plugin: Plugin,
      databaseFileName: String,
  ) : this(File(plugin.dataFolder, databaseFileName), plugin.logger)

  private lateinit var connection: Connection
  private val lock = Any()

  fun connect() {
    dbFile.absoluteFile.parentFile.mkdirs()
    Class.forName("org.sqlite.JDBC")
    connection = DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")
    connection.createStatement().use { st: Statement ->
      st.execute("PRAGMA journal_mode=WAL;")
      st.execute("PRAGMA synchronous=NORMAL;")
      st.execute("PRAGMA foreign_keys=ON;")
    }
    createSchema()
    // VACUUM INTO includes committed WAL data; never copy a live SQLite file alone.
    if (!columnExists(connection, "songs", "record_identity")) {
      val backup =
          File(dbFile.absoluteFile.parentFile, databaseFileNameForBackup())
              .absolutePath
              .replace("'", "''")
      connection.createStatement().use { it.execute("VACUUM INTO '$backup'") }
    }
    migrateSchema()
  }

  fun close() {
    // commit 後の autoCommit 復元まで含めて取引が終わるのを待つ。
    synchronized(lock) {
      if (::connection.isInitialized && !connection.isClosed) {
        connection.close()
      }
    }
  }

  /** Run before installing a feature, outside a transaction so VACUUM includes the WAL. */
  fun backupBeforeFeature(feature: String, supportedVersion: Int) =
      synchronized(lock) {
        val version =
            connection
                .prepareStatement("SELECT version FROM music_feature_schema WHERE feature=?")
                .use { p ->
                  p.setString(1, feature)
                  p.executeQuery().use { r -> if (r.next()) r.getInt(1) else null }
                }
        check(version == null || version == supportedVersion) {
          "Unsupported $feature schema: $version"
        }
        if (version == null) {
          val backup =
              File(
                  dbFile.absoluteFile.parentFile,
                  "${dbFile.name}.before-$feature-v$supportedVersion-${java.util.UUID.randomUUID()}.bak",
              )
          connection.createStatement().use {
            it.execute("VACUUM INTO '${backup.absolutePath.replace("'", "''")}'")
          }
        }
      }

  /**
   * DB操作を同期化し、成功時はcommit・例外時はrollbackする。
   *
   * 単一Connectionを共有しているため、呼び出しは直列化する。ネストした呼び出しでは
   * 最も外側だけがcommit/rollbackを担当するため、リポジトリ内の複数SQLも一貫して扱える。 呼び出し元は非同期スレッドであることを前提とする。
   */
  fun <T> transaction(block: (Connection) -> T): T {
    synchronized(lock) {
      check(::connection.isInitialized && !connection.isClosed) { "データベース接続が利用できません" }
      val outermost = connection.autoCommit
      if (outermost) connection.autoCommit = false
      try {
        val result = block(connection)
        if (outermost) connection.commit()
        return result
      } catch (error: Throwable) {
        if (outermost) runCatching { connection.rollback() }
        throw error
      } finally {
        if (outermost) connection.autoCommit = true
      }
    }
  }

  private fun createSchema() {
    transaction { conn ->
      conn.createStatement().use { st ->
        st.executeUpdate(
            """
            CREATE TABLE IF NOT EXISTS songs (
                id              INTEGER PRIMARY KEY,
                author_uuid     BLOB(16) NOT NULL,
                title           TEXT NOT NULL,
                created_at      INTEGER NOT NULL,
                bpm             INTEGER NOT NULL,
                record_material TEXT NOT NULL,
                price           INTEGER NOT NULL DEFAULT 1000,
                reference_url   TEXT,
                status          INTEGER NOT NULL DEFAULT 0,
                likes           INTEGER NOT NULL DEFAULT 0,
                views           INTEGER NOT NULL DEFAULT 0,
                file_name       TEXT NOT NULL,
                supports_positional INTEGER NOT NULL DEFAULT 0,
                published       INTEGER NOT NULL DEFAULT 0,
                first_published_at INTEGER,
                review_requested_at INTEGER
            );
            """
                .trimIndent()
        )
        st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_songs_author ON songs(author_uuid);")
        st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_songs_status ON songs(status);")
        st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_songs_created_at ON songs(created_at);")

        st.executeUpdate(
            """
            CREATE TABLE IF NOT EXISTS users (
                uuid            BLOB(16) PRIMARY KEY,
                pending_money   INTEGER NOT NULL DEFAULT 0,
                pending_points  INTEGER NOT NULL DEFAULT 0,
                total_money     INTEGER NOT NULL DEFAULT 0,
                total_points    INTEGER NOT NULL DEFAULT 0
            );
            """
                .trimIndent()
        )

        st.executeUpdate(
            """
            CREATE TABLE IF NOT EXISTS song_likes (
                id          INTEGER PRIMARY KEY AUTOINCREMENT,
                user_uuid   BLOB(16) NOT NULL,
                song_id     INTEGER NOT NULL REFERENCES songs(id) ON DELETE CASCADE,
                created_at  INTEGER NOT NULL,
                UNIQUE(user_uuid, song_id)
            );
            """
                .trimIndent()
        )
        st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_song_likes_song ON song_likes(song_id);")
        st.executeUpdate(
            "CREATE INDEX IF NOT EXISTS idx_song_likes_song_time ON song_likes(song_id, created_at);"
        )

        st.executeUpdate(
            """
            CREATE TABLE IF NOT EXISTS favorites (
                id          INTEGER PRIMARY KEY AUTOINCREMENT,
                user_uuid   BLOB(16) NOT NULL,
                song_id     INTEGER NOT NULL REFERENCES songs(id) ON DELETE CASCADE,
                created_at  INTEGER NOT NULL,
                UNIQUE(user_uuid, song_id)
            );
            """
                .trimIndent()
        )
        st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_favorites_song ON favorites(song_id);")
        st.executeUpdate(
            "CREATE INDEX IF NOT EXISTS idx_favorites_song_time ON favorites(song_id, created_at);"
        )

        st.executeUpdate(
            """
            CREATE TABLE IF NOT EXISTS follows (
                id              INTEGER PRIMARY KEY AUTOINCREMENT,
                follower_uuid   BLOB(16) NOT NULL,
                target_uuid     BLOB(16) NOT NULL,
                created_at      INTEGER NOT NULL,
                UNIQUE(follower_uuid, target_uuid)
            );
            """
                .trimIndent()
        )
        st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_follows_target ON follows(target_uuid);")
        st.executeUpdate(
            "CREATE INDEX IF NOT EXISTS idx_follows_follower ON follows(follower_uuid);"
        )

        st.executeUpdate(
            """
            CREATE TABLE IF NOT EXISTS view_history (
                id          INTEGER PRIMARY KEY AUTOINCREMENT,
                user_uuid   BLOB(16) NOT NULL,
                song_id     INTEGER NOT NULL REFERENCES songs(id) ON DELETE CASCADE,
                timestamp   INTEGER NOT NULL
            );
            """
                .trimIndent()
        )
        st.executeUpdate(
            "CREATE INDEX IF NOT EXISTS idx_view_history_lookup ON view_history(user_uuid, song_id, timestamp);"
        )
        st.executeUpdate(
            "CREATE INDEX IF NOT EXISTS idx_view_history_song_time ON view_history(song_id, timestamp);"
        )

        // レコード購入額を作者単位・期間単位で集計するための販売履歴。
        st.executeUpdate(
            """
            CREATE TABLE IF NOT EXISTS record_sales (
                id              INTEGER PRIMARY KEY AUTOINCREMENT,
                song_id         INTEGER NOT NULL REFERENCES songs(id) ON DELETE CASCADE,
                buyer_uuid      BLOB(16) NOT NULL,
                author_uuid     BLOB(16) NOT NULL,
                gross_amount    INTEGER NOT NULL,
                author_share    INTEGER NOT NULL,
                created_at      INTEGER NOT NULL
            );
            """
                .trimIndent()
        )
        st.executeUpdate(
            "CREATE INDEX IF NOT EXISTS idx_record_sales_author_time " +
                "ON record_sales(author_uuid, created_at);"
        )
        st.executeUpdate(
            "CREATE INDEX IF NOT EXISTS idx_record_sales_song ON record_sales(song_id);"
        )

        // --- ここから: UI/UX設計書のプレイリスト機能のために追加したテーブル ---
        st.executeUpdate(
            """
            CREATE TABLE IF NOT EXISTS playlists (
                id          INTEGER PRIMARY KEY AUTOINCREMENT,
                owner_uuid  BLOB(16) NOT NULL,
                name        TEXT NOT NULL,
                created_at  INTEGER NOT NULL
            );
            """
                .trimIndent()
        )
        st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_playlists_owner ON playlists(owner_uuid);")

        st.executeUpdate(
            """
            CREATE TABLE IF NOT EXISTS playlist_songs (
                id          INTEGER PRIMARY KEY AUTOINCREMENT,
                playlist_id INTEGER NOT NULL REFERENCES playlists(id) ON DELETE CASCADE,
                song_id     INTEGER NOT NULL REFERENCES songs(id) ON DELETE CASCADE,
                position    INTEGER NOT NULL,
                added_at    INTEGER NOT NULL,
                UNIQUE(playlist_id, song_id)
            );
            """
                .trimIndent()
        )
        st.executeUpdate(
            "CREATE INDEX IF NOT EXISTS idx_playlist_songs_playlist ON playlist_songs(playlist_id, position);"
        )

        // --- ここから: 追加項目.txt の「リスナーごとの再生方式選択」機能のために追加したテーブル ---
        st.executeUpdate(
            """
            CREATE TABLE IF NOT EXISTS playback_preferences (
                user_uuid   BLOB(16) NOT NULL,
                song_id     INTEGER NOT NULL REFERENCES songs(id) ON DELETE CASCADE,
                mode        INTEGER NOT NULL,
                PRIMARY KEY (user_uuid, song_id)
            );
            """
                .trimIndent()
        )
        st.executeUpdate(
            """
            CREATE TABLE IF NOT EXISTS resource_pack_preferences (
                player_uuid BLOB(16) PRIMARY KEY,
                allowed INTEGER NOT NULL CHECK (allowed IN (0, 1)),
                updated_at INTEGER NOT NULL
            );
            """
                .trimIndent()
        )
      }
    }
  }

  /**
   * `CREATE TABLE IF NOT EXISTS` だけでは既存DBに新しいカラムは追加されないため、 GUIフェーズで新設したカラムをここで後付けする。`PRAGMA
   * table_info` で存在確認してから `ALTER TABLE ... ADD COLUMN` を実行することで、複数回の起動でも安全に実行できる。
   */
  private fun databaseFileNameForBackup() =
      dbFile.name + ".before-record-v1-" + java.util.UUID.randomUUID() + ".bak"

  private fun migrateSchema() {
    transaction { conn ->
      conn.createStatement().use { st ->
        if (!columnExists(conn, "songs", "search_title")) {
          st.executeUpdate("ALTER TABLE songs ADD COLUMN search_title TEXT")
          val titles =
              st.executeQuery("SELECT id, title FROM songs").use { rows ->
                buildList { while (rows.next()) add(rows.getLong(1) to rows.getString(2)) }
              }
          conn.prepareStatement("UPDATE songs SET search_title = ? WHERE id = ?").use { update ->
            for ((id, title) in titles) {
              update.setString(1, MusicText.searchable(title))
              update.setLong(2, id)
              update.executeUpdate()
            }
          }
        }
        if (!columnExists(conn, "songs", "limited_publication"))
            st.executeUpdate(
                "ALTER TABLE songs ADD COLUMN limited_publication INTEGER NOT NULL DEFAULT 0"
            )
        if (!columnExists(conn, "songs", "collectible"))
            st.executeUpdate("ALTER TABLE songs ADD COLUMN collectible INTEGER NOT NULL DEFAULT 0")
        if (!columnExists(conn, "songs", "record_identity"))
            st.executeUpdate("ALTER TABLE songs ADD COLUMN record_identity TEXT")
        st.executeUpdate(
            "CREATE TABLE IF NOT EXISTS music_feature_schema (feature TEXT PRIMARY KEY, version INTEGER NOT NULL)"
        )
      }
      conn.createStatement().use { st ->
        st.executeQuery(
                "SELECT version FROM music_feature_schema WHERE feature = 'limited-records'"
            )
            .use { rs ->
              check(!rs.next() || rs.getInt(1) == 1) {
                "Unsupported limited-records schema version"
              }
            }
      }
      val missing =
          conn.createStatement().use { st ->
            st.executeQuery("SELECT id FROM songs WHERE record_identity IS NULL").use { rs ->
              buildList { while (rs.next()) add(rs.getLong(1)) }
            }
          }
      conn.prepareStatement("UPDATE songs SET record_identity = ? WHERE id = ?").use { ps ->
        missing.forEach {
          ps.setString(1, java.util.UUID.randomUUID().toString())
          ps.setLong(2, it)
          ps.addBatch()
        }
        ps.executeBatch()
      }
      conn.createStatement().use {
        it.executeUpdate("INSERT OR IGNORE INTO music_feature_schema VALUES ('limited-records',1)")
      }
      // 【修正】supports_positional は published / review_requested_at と同時期に
      // 追加されたカラムだが、このマイグレーション処理には含まれていなかった。
      // それより前に作成されたDBでは INSERT/SELECT が
      // 「no such column: supports_positional」で失敗し得るため追加した。
      if (!columnExists(conn, "songs", "supports_positional")) {
        conn.createStatement().use { st ->
          st.executeUpdate(
              "ALTER TABLE songs ADD COLUMN supports_positional INTEGER NOT NULL DEFAULT 0;"
          )
        }
        logger.info("DBマイグレーション: songs.supports_positional カラムを追加しました。")
      }
      if (!columnExists(conn, "songs", "published")) {
        conn.createStatement().use { st ->
          st.executeUpdate("ALTER TABLE songs ADD COLUMN published INTEGER NOT NULL DEFAULT 0;")
        }
        logger.info("DBマイグレーション: songs.published カラムを追加しました。")
      }
      if (!columnExists(conn, "songs", "review_requested_at")) {
        conn.createStatement().use { st ->
          st.executeUpdate("ALTER TABLE songs ADD COLUMN review_requested_at INTEGER;")
        }
        logger.info("DBマイグレーション: songs.review_requested_at カラムを追加しました。")
      }
      if (!columnExists(conn, "songs", "first_published_at")) {
        conn.createStatement().use {
          it.executeUpdate("ALTER TABLE songs ADD COLUMN first_published_at INTEGER;")
        }
      }
      if (!columnExists(conn, "users", "total_money")) {
        conn.createStatement().use {
          it.executeUpdate("ALTER TABLE users ADD COLUMN total_money INTEGER NOT NULL DEFAULT 0;")
        }
      }
      if (!columnExists(conn, "users", "total_points")) {
        conn.createStatement().use {
          it.executeUpdate("ALTER TABLE users ADD COLUMN total_points INTEGER NOT NULL DEFAULT 0;")
        }
      }
      conn.createStatement().use { st ->
        st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_songs_published ON songs(published);")
        st.executeUpdate(
            "CREATE INDEX IF NOT EXISTS idx_songs_review_requested ON songs(review_requested_at);"
        )
      }
    }
  }

  private fun columnExists(conn: Connection, table: String, column: String): Boolean {
    conn.prepareStatement("PRAGMA table_info($table)").use { ps ->
      ps.executeQuery().use { rs ->
        while (rs.next()) {
          if (rs.getString("name").equals(column, ignoreCase = true)) return true
        }
      }
    }
    return false
  }
}
