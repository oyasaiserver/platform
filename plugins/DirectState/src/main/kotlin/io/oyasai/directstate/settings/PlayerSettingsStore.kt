package io.oyasai.directstate.settings

import io.oyasai.directstate.edit.replace.TypeReplaceMode
import io.oyasai.directstate.phase.PhaseSession
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import java.util.UUID
import java.util.logging.Logger

// AI生成
/** プレイヤー設定をメモリで保持し、変更のたびにSQLiteへ保存する。 */
internal class PlayerSettingsStore(private val dataFolder: File, private val logger: Logger) {
  private val file = File(dataFolder, "users.db")
  private val users = mutableMapOf<UUID, PlayerSettings>()
  private val persisted = mutableSetOf<UUID>()
  private lateinit var connection: Connection

  /** データベースを開き、現行形式の表を用意して全プレイヤー設定をメモリへ読む。 */
  fun load() {
    if (!dataFolder.exists() && !dataFolder.mkdirs()) {
      error("Could not create plugin data folder: $dataFolder")
    }
    connection = DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}")
    connection.createStatement().use { statement ->
      statement.execute("PRAGMA busy_timeout = 5000")
      statement.execute(
          """
          CREATE TABLE IF NOT EXISTS player_settings (
              uuid TEXT PRIMARY KEY NOT NULL,
              hand_enabled INTEGER NOT NULL DEFAULT 0,
              update_enabled INTEGER NOT NULL DEFAULT 0,
              replacement_enabled INTEGER NOT NULL DEFAULT 0,
              type_replacement_mode TEXT NOT NULL DEFAULT 'OFF',
              itemless_modes_disabled INTEGER NOT NULL DEFAULT 0
          )
          """
              .trimIndent()
      )
    }
    val additions =
        mapOf(
            "inverse_cushion_on_shift" to "INTEGER NOT NULL DEFAULT 1",
            "adjustment_divisor" to "INTEGER NOT NULL DEFAULT 8",
            "force_placement" to "INTEGER NOT NULL DEFAULT 1",
            "keep_state" to "INTEGER NOT NULL DEFAULT 1",
            "embed_cushion_in_non_full_block" to "INTEGER NOT NULL DEFAULT 0",
            "place_through_self" to "INTEGER NOT NULL DEFAULT 0",
            "edit_sound" to "INTEGER NOT NULL DEFAULT 1",
            "pick_block_state" to "INTEGER NOT NULL DEFAULT 1",
            "pick_relative_direction" to "INTEGER NOT NULL DEFAULT 0",
            "phase_scale" to "REAL NOT NULL DEFAULT 0.4",
            "phase_margin" to "REAL NOT NULL DEFAULT 0.25",
            "phase_ghost" to "INTEGER NOT NULL DEFAULT 1",
            "replace_placement_guard" to "INTEGER NOT NULL DEFAULT 1",
            "player_name" to "TEXT",
        )
    connection.createStatement().use { statement ->
      val columns =
          statement.executeQuery("PRAGMA table_info(player_settings)").use { rows ->
            buildSet { while (rows.next()) add(rows.getString("name")) }
          }
      additions
          .filterKeys { it !in columns }
          .forEach { (name, type) ->
            statement.execute("ALTER TABLE player_settings ADD COLUMN $name $type")
          }
    }
    users.clear()
    persisted.clear()
    connection
        .prepareStatement(
            "SELECT uuid, hand_enabled, update_enabled, replacement_enabled, type_replacement_mode, " +
                "itemless_modes_disabled, inverse_cushion_on_shift, adjustment_divisor, force_placement, keep_state, embed_cushion_in_non_full_block, place_through_self, edit_sound, pick_block_state, pick_relative_direction, phase_scale, phase_margin, phase_ghost, replace_placement_guard, player_name " +
                "FROM player_settings"
        )
        .use { statement ->
          statement.executeQuery().use { rows ->
            while (rows.next()) {
              val uuid =
                  runCatching { UUID.fromString(rows.getString("uuid")) }.getOrNull() ?: continue
              persisted += uuid
              users[uuid] =
                  PlayerSettings(
                      handEnabled = rows.getInt("hand_enabled") != 0,
                      updateEnabled = rows.getInt("update_enabled") != 0,
                      replacementEnabled = rows.getInt("replacement_enabled") != 0,
                      typeReplacementMode =
                          TypeReplaceMode.parse(rows.getString("type_replacement_mode"))
                              ?: TypeReplaceMode.OFF,
                      itemlessModesDisabled = rows.getInt("itemless_modes_disabled") != 0,
                      // DB列名は既存ユーザーのusers.db互換のためinverse_cushion_on_shiftを維持する。
                      inverseRotateOnShift = rows.getInt("inverse_cushion_on_shift") != 0,
                      adjustmentDivisor =
                          rows.getInt("adjustment_divisor").takeIf { it in setOf(64, 32, 16, 8, 4) }
                              ?: 8,
                      forcePlacement = rows.getInt("force_placement") != 0,
                      keepState = rows.getInt("keep_state") != 0,
                      embedCushionInNonFullBlock =
                          rows.getInt("embed_cushion_in_non_full_block") != 0,
                      placeThroughSelf = rows.getInt("place_through_self") != 0,
                      editSound = rows.getInt("edit_sound") != 0,
                      pickBlockState = rows.getInt("pick_block_state") != 0,
                      pickRelativeDirection = rows.getInt("pick_relative_direction") != 0,
                      phaseScale =
                          rows
                              .getDouble("phase_scale")
                              .coerceIn(PhaseSession.MIN_SCALE, PhaseSession.MAX_SCALE),
                      phaseMargin =
                          rows
                              .getDouble("phase_margin")
                              .coerceIn(PhaseSession.MIN_MARGIN, PhaseSession.MAX_MARGIN),
                      phaseGhost = rows.getInt("phase_ghost") != 0,
                      replacePlacementGuard = rows.getInt("replace_placement_guard") != 0,
                      playerName = rows.getString("player_name"),
                  )
            }
          }
        }
  }

  /** 設定を返す。初回のプレイヤーには既定値を作る。 */
  fun get(uuid: UUID): PlayerSettings = users.getOrPut(uuid) { PlayerSettings() }

  fun recordName(uuid: UUID, name: String) {
    if (uuid in persisted && users[uuid]?.playerName != name) {
      update(uuid) { it.playerName = name }
    }
  }

  /** 設定のコピーを保存してからメモリへ反映する。保存失敗時は現在値を保つ。 */
  fun update(uuid: UUID, change: (PlayerSettings) -> Unit) {
    val changed = get(uuid).copy()
    change(changed)
    persist(uuid, changed)
    persisted += uuid
    users[uuid] = changed
  }

  /** 1人分の設定をDBとメモリから削除し、全項目を初期値へ戻す。削除失敗時は現在値を保つ。 */
  fun reset(uuid: UUID) {
    connection.prepareStatement("DELETE FROM player_settings WHERE uuid = ?").use { statement ->
      statement.setString(1, uuid.toString())
      statement.executeUpdate()
    }
    persisted.remove(uuid)
    users.remove(uuid)
  }

  /** 開いているSQLite接続を安全に閉じる。未初期化なら何もしない。 */
  fun close() {
    if (::connection.isInitialized) {
      try {
        connection.close()
      } catch (error: SQLException) {
        logger.warning("Could not close player settings database: ${error.message}")
      }
    }
  }

  /** 一人分の現在設定をINSERTまたはUPDATEで保存する。 */
  private fun persist(uuid: UUID, settings: PlayerSettings) {
    connection
        .prepareStatement(
            """
            INSERT INTO player_settings
                (uuid, hand_enabled, update_enabled, replacement_enabled, type_replacement_mode, itemless_modes_disabled, inverse_cushion_on_shift, adjustment_divisor, force_placement, keep_state, embed_cushion_in_non_full_block, place_through_self, edit_sound, pick_block_state, pick_relative_direction, phase_scale, phase_margin, phase_ghost, replace_placement_guard, player_name)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(uuid) DO UPDATE SET
                hand_enabled = excluded.hand_enabled,
                update_enabled = excluded.update_enabled,
                replacement_enabled = excluded.replacement_enabled,
                type_replacement_mode = excluded.type_replacement_mode,
                itemless_modes_disabled = excluded.itemless_modes_disabled,
                inverse_cushion_on_shift = excluded.inverse_cushion_on_shift,
                adjustment_divisor = excluded.adjustment_divisor,
                force_placement = excluded.force_placement,
                keep_state = excluded.keep_state,
                embed_cushion_in_non_full_block = excluded.embed_cushion_in_non_full_block,
                place_through_self = excluded.place_through_self,
                edit_sound = excluded.edit_sound,
                pick_block_state = excluded.pick_block_state,
                pick_relative_direction = excluded.pick_relative_direction,
                phase_scale = excluded.phase_scale,
                phase_margin = excluded.phase_margin,
                phase_ghost = excluded.phase_ghost,
                replace_placement_guard = excluded.replace_placement_guard,
                player_name = excluded.player_name
            """
                .trimIndent()
        )
        .use { statement ->
          statement.setString(1, uuid.toString())
          statement.setInt(2, if (settings.handEnabled) 1 else 0)
          statement.setInt(3, if (settings.updateEnabled) 1 else 0)
          statement.setInt(4, if (settings.replacementEnabled) 1 else 0)
          statement.setString(5, settings.typeReplacementMode.name)
          statement.setInt(6, if (settings.itemlessModesDisabled) 1 else 0)
          statement.setInt(7, if (settings.inverseRotateOnShift) 1 else 0)
          statement.setInt(8, settings.adjustmentDivisor)
          statement.setInt(9, if (settings.forcePlacement) 1 else 0)
          statement.setInt(10, if (settings.keepState) 1 else 0)
          statement.setInt(11, if (settings.embedCushionInNonFullBlock) 1 else 0)
          statement.setInt(12, if (settings.placeThroughSelf) 1 else 0)
          statement.setInt(13, if (settings.editSound) 1 else 0)
          statement.setInt(14, if (settings.pickBlockState) 1 else 0)
          statement.setInt(15, if (settings.pickRelativeDirection) 1 else 0)
          statement.setDouble(16, settings.phaseScale)
          statement.setDouble(17, settings.phaseMargin)
          statement.setInt(18, if (settings.phaseGhost) 1 else 0)
          statement.setInt(19, if (settings.replacePlacementGuard) 1 else 0)
          statement.setString(20, settings.playerName)
          statement.executeUpdate()
        }
  }
}
