package io.oyasai.directstate.settings

import io.oyasai.directstate.edit.replace.TypeReplaceMode
import io.oyasai.directstate.phase.PhaseSession
import io.oyasai.directstate.whisk.WhiskPreviewMode
import io.oyasai.directstate.whisk.WhiskToolType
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
            "hand_debounce_ms" to "INTEGER NOT NULL DEFAULT 0",
            "force_placement" to "INTEGER NOT NULL DEFAULT 1",
            "keep_state" to "INTEGER NOT NULL DEFAULT 1",
            "embed_cushion_in_non_full_block" to "INTEGER NOT NULL DEFAULT 0",
            "place_through_self" to "INTEGER NOT NULL DEFAULT 0",
            "connect_adjacent_on_place" to "INTEGER NOT NULL DEFAULT 0",
            "edit_sound" to "INTEGER NOT NULL DEFAULT 1",
            "pick_block_state" to "INTEGER NOT NULL DEFAULT 1",
            "pick_relative_direction" to "INTEGER NOT NULL DEFAULT 0",
            "slab_half_break" to "INTEGER NOT NULL DEFAULT 0",
            "phase_enabled" to "INTEGER NOT NULL DEFAULT 0",
            "phase_scale" to "REAL NOT NULL DEFAULT 1.0",
            "phase_margin" to "REAL NOT NULL DEFAULT 0.25",
            "phase_ghost" to "INTEGER NOT NULL DEFAULT 1",
            "replace_placement_guard" to "INTEGER NOT NULL DEFAULT 1",
            "replace_preview" to "INTEGER NOT NULL DEFAULT 1",
            "replace_place_on_shift" to "INTEGER NOT NULL DEFAULT 1",
            "item_state_preview" to "INTEGER NOT NULL DEFAULT 0",
            "air_place_enabled" to "INTEGER NOT NULL DEFAULT 0",
            "air_place_distance" to "INTEGER NOT NULL DEFAULT 4",
            "fast_place_enabled" to "INTEGER NOT NULL DEFAULT 0",
            "fast_break_enabled" to "INTEGER NOT NULL DEFAULT 0",
            "fast_place_cooldown_ticks" to "INTEGER NOT NULL DEFAULT 4",
            "fast_place_ramp_up_ticks" to "INTEGER NOT NULL DEFAULT 0",
            "fast_break_cooldown_ticks" to "INTEGER NOT NULL DEFAULT 1",
            "fast_break_ramp_up_ticks" to "INTEGER NOT NULL DEFAULT 10",
            "whisk_tool_type" to "TEXT NOT NULL DEFAULT 'MOVE'",
            "whisk_quick_tools" to
                "TEXT NOT NULL DEFAULT '${WhiskToolType.DEFAULT_QUICK_TOOLS_SERIALIZED}'",
            "whisk_preview_mode" to "TEXT NOT NULL DEFAULT 'GREEDY'",
            "whisk_outline_material" to "TEXT NOT NULL DEFAULT 'LIGHT_BLUE_STAINED_GLASS'",
            "whisk_ignore_air" to "INTEGER NOT NULL DEFAULT 1",
            "whisk_copy_entities" to "INTEGER NOT NULL DEFAULT 1",
            "whisk_copy_biomes" to "INTEGER NOT NULL DEFAULT 0",
            "whisk_show_selection_box" to "INTEGER NOT NULL DEFAULT 1",
            "whisk_keep_existing" to "INTEGER NOT NULL DEFAULT 0",
            "whisk_magic_radius" to "INTEGER",
            "whisk_extrude_radius" to "INTEGER",
            "whisk_big_step" to "INTEGER",
            "whisk_explicit_bind" to "INTEGER NOT NULL DEFAULT 0",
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
                "itemless_modes_disabled, inverse_cushion_on_shift, adjustment_divisor, hand_debounce_ms, force_placement, keep_state, embed_cushion_in_non_full_block, place_through_self, connect_adjacent_on_place, edit_sound, pick_block_state, pick_relative_direction, slab_half_break, phase_enabled, phase_scale, phase_margin, phase_ghost, replace_placement_guard, replace_preview, replace_place_on_shift, item_state_preview, air_place_enabled, air_place_distance, fast_place_enabled, fast_break_enabled, fast_place_cooldown_ticks, fast_place_ramp_up_ticks, fast_break_cooldown_ticks, fast_break_ramp_up_ticks, whisk_tool_type, whisk_quick_tools, whisk_preview_mode, whisk_outline_material, whisk_ignore_air, whisk_copy_entities, whisk_copy_biomes, whisk_show_selection_box, whisk_keep_existing, whisk_magic_radius, whisk_extrude_radius, whisk_big_step, whisk_explicit_bind, player_name " +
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
                      handDebounceMs =
                          rows.getInt("hand_debounce_ms").takeIf { it in HAND_DEBOUNCE_OPTIONS }
                              ?: 0,
                      forcePlacement = rows.getInt("force_placement") != 0,
                      keepState = rows.getInt("keep_state") != 0,
                      embedCushionInNonFullBlock =
                          rows.getInt("embed_cushion_in_non_full_block") != 0,
                      placeThroughSelf = rows.getInt("place_through_self") != 0,
                      connectAdjacentOnPlace = rows.getInt("connect_adjacent_on_place") != 0,
                      editSound = rows.getInt("edit_sound") != 0,
                      pickBlockState = rows.getInt("pick_block_state") != 0,
                      pickRelativeDirection = rows.getInt("pick_relative_direction") != 0,
                      slabHalfBreak = rows.getInt("slab_half_break") != 0,
                      phaseEnabled = rows.getInt("phase_enabled") != 0,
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
                      replacePreview = rows.getInt("replace_preview") != 0,
                      replacePlaceOnShift = rows.getInt("replace_place_on_shift") != 0,
                      itemStatePreview = rows.getInt("item_state_preview") != 0,
                      airPlaceEnabled = rows.getInt("air_place_enabled") != 0,
                      airPlaceDistance =
                          rows.getInt("air_place_distance").takeIf {
                            it in AIR_PLACE_DISTANCE_OPTIONS
                          } ?: 4,
                      fastPlaceEnabled = rows.getInt("fast_place_enabled") != 0,
                      fastBreakEnabled = rows.getInt("fast_break_enabled") != 0,
                      fastPlaceCooldownTicks =
                          rows.getInt("fast_place_cooldown_ticks").takeIf {
                            it in FAST_BUILD_COOLDOWN_OPTIONS
                          } ?: 4,
                      fastPlaceRampUpTicks =
                          rows.getInt("fast_place_ramp_up_ticks").takeIf { it in RAMP_UP_OPTIONS }
                              ?: 0,
                      fastBreakCooldownTicks =
                          rows.getInt("fast_break_cooldown_ticks").takeIf {
                            it in FAST_BUILD_COOLDOWN_OPTIONS
                          } ?: 1,
                      fastBreakRampUpTicks =
                          rows.getInt("fast_break_ramp_up_ticks").takeIf { it in RAMP_UP_OPTIONS }
                              ?: 10,
                      whiskToolType =
                          WhiskToolType.parse(rows.getString("whisk_tool_type"))
                              ?: WhiskToolType.MOVE,
                      whiskQuickTools =
                          WhiskToolType.parseQuickTools(rows.getString("whisk_quick_tools")),
                      whiskPreviewMode =
                          WhiskPreviewMode.parse(rows.getString("whisk_preview_mode"))
                              ?: WhiskPreviewMode.GREEDY,
                      whiskOutlineMaterial =
                          rows.getString("whisk_outline_material") ?: "LIGHT_BLUE_STAINED_GLASS",
                      whiskIgnoreAir = rows.getInt("whisk_ignore_air") != 0,
                      whiskCopyEntities = rows.getInt("whisk_copy_entities") != 0,
                      whiskCopyBiomes = rows.getInt("whisk_copy_biomes") != 0,
                      whiskShowSelectionBox = rows.getInt("whisk_show_selection_box") != 0,
                      whiskKeepExisting = rows.getInt("whisk_keep_existing") != 0,
                      whiskMagicRadius =
                          rows.getObject("whisk_magic_radius")?.let { (it as Number).toInt() },
                      whiskExtrudeRadius =
                          rows.getObject("whisk_extrude_radius")?.let { (it as Number).toInt() },
                      whiskBigStep =
                          rows.getObject("whisk_big_step")?.let { (it as Number).toInt() },
                      whiskExplicitBind = rows.getInt("whisk_explicit_bind") != 0,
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
    val before = get(uuid).copy()
    val changed = before.copy()
    change(changed)
    persist(uuid, changed)
    persisted += uuid
    users[uuid] = changed
    logChanges(uuid, before, changed)
  }

  /** 1人分の設定行を残したまま、設定値だけを初期値へ戻す。保存失敗時は現在値を保つ。 */
  fun reset(uuid: UUID) {
    val current = users[uuid]
    val defaults = PlayerSettings(playerName = current?.playerName)
    if (uuid in persisted) {
      persist(uuid, defaults)
    }
    users[uuid] = defaults
    val target = defaults.playerName ?: uuid.toString()
    logger.info("Settings reset for $target")
  }

  /** 変更された設定項目だけを簡潔にコンソールへ出力する。 */
  private fun logChanges(uuid: UUID, before: PlayerSettings, after: PlayerSettings) {
    if (before == after) return
    val target = after.playerName ?: before.playerName ?: uuid.toString()
    fun logToggle(label: String, old: Boolean, new: Boolean) {
      if (old != new) logger.info("$label turned ${if (new) "on" else "off"} for $target")
    }
    fun <T> logValue(label: String, old: T, new: T) {
      if (old != new) logger.info("$label changed from $old to $new for $target")
    }
    logToggle("DSH", before.handEnabled, after.handEnabled)
    logToggle("DSU", before.updateEnabled, after.updateEnabled)
    logToggle("DSR", before.replacementEnabled, after.replacementEnabled)
    logValue("Type replacement", before.typeReplacementMode, after.typeReplacementMode)
    if (before.itemlessModesDisabled != after.itemlessModesDisabled) {
      logger.info("DS ${if (after.itemlessModesDisabled) "disabled" else "enabled"} for $target")
    }
    logToggle("Inverse rotate on shift", before.inverseRotateOnShift, after.inverseRotateOnShift)
    logValue("Adjustment unit", "1/${before.adjustmentDivisor}", "1/${after.adjustmentDivisor}")
    logValue("Hand debounce", "${before.handDebounceMs}ms", "${after.handDebounceMs}ms")
    logToggle("Force placement", before.forcePlacement, after.forcePlacement)
    logToggle("Keep state", before.keepState, after.keepState)
    logToggle(
        "Embed cushion in non-full block",
        before.embedCushionInNonFullBlock,
        after.embedCushionInNonFullBlock,
    )
    logToggle("Place through self", before.placeThroughSelf, after.placeThroughSelf)
    logToggle(
        "Connect adjacent on place",
        before.connectAdjacentOnPlace,
        after.connectAdjacentOnPlace,
    )
    logToggle("Edit sound", before.editSound, after.editSound)
    logToggle("Pick block state", before.pickBlockState, after.pickBlockState)
    logToggle("Pick relative direction", before.pickRelativeDirection, after.pickRelativeDirection)
    logToggle("Slab half break", before.slabHalfBreak, after.slabHalfBreak)
    logToggle("DSP", before.phaseEnabled, after.phaseEnabled)
    logValue("Phase scale", before.phaseScale, after.phaseScale)
    logValue("Phase margin", before.phaseMargin, after.phaseMargin)
    logToggle("Phase ghost", before.phaseGhost, after.phaseGhost)
    logToggle("Replace placement guard", before.replacePlacementGuard, after.replacePlacementGuard)
    logToggle("Replace preview", before.replacePreview, after.replacePreview)
    logToggle("Replace place on shift", before.replacePlaceOnShift, after.replacePlaceOnShift)
    logToggle("Item state preview", before.itemStatePreview, after.itemStatePreview)
    logToggle("AirPlace", before.airPlaceEnabled, after.airPlaceEnabled)
    logValue("AirPlace distance", before.airPlaceDistance, after.airPlaceDistance)
    logToggle("FastPlace", before.fastPlaceEnabled, after.fastPlaceEnabled)
    logToggle("FastBreak", before.fastBreakEnabled, after.fastBreakEnabled)
    logValue(
        "FastPlace cooldown",
        "${before.fastPlaceCooldownTicks}t",
        "${after.fastPlaceCooldownTicks}t",
    )
    logValue(
        "FastPlace ramp-up",
        "${before.fastPlaceRampUpTicks}t",
        "${after.fastPlaceRampUpTicks}t",
    )
    logValue(
        "FastBreak cooldown",
        "${before.fastBreakCooldownTicks}t",
        "${after.fastBreakCooldownTicks}t",
    )
    logValue(
        "FastBreak ramp-up",
        "${before.fastBreakRampUpTicks}t",
        "${after.fastBreakRampUpTicks}t",
    )
    logValue("Whisk tool", before.whiskToolType, after.whiskToolType)
    logValue(
        "Whisk quick tools",
        WhiskToolType.serializeQuickTools(before.whiskQuickTools),
        WhiskToolType.serializeQuickTools(after.whiskQuickTools),
    )
    logValue("Whisk preview", before.whiskPreviewMode, after.whiskPreviewMode)
    logValue("Whisk outline material", before.whiskOutlineMaterial, after.whiskOutlineMaterial)
    logToggle("Whisk ignore air", before.whiskIgnoreAir, after.whiskIgnoreAir)
    logToggle("Whisk copy entities", before.whiskCopyEntities, after.whiskCopyEntities)
    logToggle("Whisk copy biomes", before.whiskCopyBiomes, after.whiskCopyBiomes)
    logToggle("Whisk selection box", before.whiskShowSelectionBox, after.whiskShowSelectionBox)
    logToggle("Whisk keep existing", before.whiskKeepExisting, after.whiskKeepExisting)
    logValue(
        "Whisk magic radius",
        before.whiskMagicRadius ?: "default",
        after.whiskMagicRadius ?: "default",
    )
    logValue(
        "Whisk extrude radius",
        before.whiskExtrudeRadius ?: "default",
        after.whiskExtrudeRadius ?: "default",
    )
    logValue("Whisk big step", before.whiskBigStep ?: "default", after.whiskBigStep ?: "default")
    logToggle("Whisk explicit bind", before.whiskExplicitBind, after.whiskExplicitBind)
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
                (uuid, hand_enabled, update_enabled, replacement_enabled, type_replacement_mode, itemless_modes_disabled, inverse_cushion_on_shift, adjustment_divisor, hand_debounce_ms, force_placement, keep_state, embed_cushion_in_non_full_block, place_through_self, connect_adjacent_on_place, edit_sound, pick_block_state, pick_relative_direction, slab_half_break, phase_enabled, phase_scale, phase_margin, phase_ghost, replace_placement_guard, replace_preview, replace_place_on_shift, item_state_preview, air_place_enabled, air_place_distance, fast_place_enabled, fast_break_enabled, fast_place_cooldown_ticks, fast_place_ramp_up_ticks, fast_break_cooldown_ticks, fast_break_ramp_up_ticks, whisk_tool_type, whisk_quick_tools, whisk_preview_mode, whisk_outline_material, whisk_ignore_air, whisk_copy_entities, whisk_copy_biomes, whisk_show_selection_box, whisk_keep_existing, whisk_magic_radius, whisk_extrude_radius, whisk_big_step, whisk_explicit_bind, player_name)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(uuid) DO UPDATE SET
                hand_enabled = excluded.hand_enabled,
                update_enabled = excluded.update_enabled,
                replacement_enabled = excluded.replacement_enabled,
                type_replacement_mode = excluded.type_replacement_mode,
                itemless_modes_disabled = excluded.itemless_modes_disabled,
                inverse_cushion_on_shift = excluded.inverse_cushion_on_shift,
                adjustment_divisor = excluded.adjustment_divisor,
                hand_debounce_ms = excluded.hand_debounce_ms,
                force_placement = excluded.force_placement,
                keep_state = excluded.keep_state,
                embed_cushion_in_non_full_block = excluded.embed_cushion_in_non_full_block,
                place_through_self = excluded.place_through_self,
                connect_adjacent_on_place = excluded.connect_adjacent_on_place,
                edit_sound = excluded.edit_sound,
                pick_block_state = excluded.pick_block_state,
                pick_relative_direction = excluded.pick_relative_direction,
                slab_half_break = excluded.slab_half_break,
                phase_enabled = excluded.phase_enabled,
                phase_scale = excluded.phase_scale,
                phase_margin = excluded.phase_margin,
                phase_ghost = excluded.phase_ghost,
                replace_placement_guard = excluded.replace_placement_guard,
                replace_preview = excluded.replace_preview,
                replace_place_on_shift = excluded.replace_place_on_shift,
                item_state_preview = excluded.item_state_preview,
                air_place_enabled = excluded.air_place_enabled,
                air_place_distance = excluded.air_place_distance,
                fast_place_enabled = excluded.fast_place_enabled,
                fast_break_enabled = excluded.fast_break_enabled,
                fast_place_cooldown_ticks = excluded.fast_place_cooldown_ticks,
                fast_place_ramp_up_ticks = excluded.fast_place_ramp_up_ticks,
                fast_break_cooldown_ticks = excluded.fast_break_cooldown_ticks,
                fast_break_ramp_up_ticks = excluded.fast_break_ramp_up_ticks,
                whisk_tool_type = excluded.whisk_tool_type,
                whisk_quick_tools = excluded.whisk_quick_tools,
                whisk_preview_mode = excluded.whisk_preview_mode,
                whisk_outline_material = excluded.whisk_outline_material,
                whisk_ignore_air = excluded.whisk_ignore_air,
                whisk_copy_entities = excluded.whisk_copy_entities,
                whisk_copy_biomes = excluded.whisk_copy_biomes,
                whisk_show_selection_box = excluded.whisk_show_selection_box,
                whisk_keep_existing = excluded.whisk_keep_existing,
                whisk_magic_radius = excluded.whisk_magic_radius,
                whisk_extrude_radius = excluded.whisk_extrude_radius,
                whisk_big_step = excluded.whisk_big_step,
                whisk_explicit_bind = excluded.whisk_explicit_bind,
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
          statement.setInt(9, settings.handDebounceMs)
          statement.setInt(10, if (settings.forcePlacement) 1 else 0)
          statement.setInt(11, if (settings.keepState) 1 else 0)
          statement.setInt(12, if (settings.embedCushionInNonFullBlock) 1 else 0)
          statement.setInt(13, if (settings.placeThroughSelf) 1 else 0)
          statement.setInt(14, if (settings.connectAdjacentOnPlace) 1 else 0)
          statement.setInt(15, if (settings.editSound) 1 else 0)
          statement.setInt(16, if (settings.pickBlockState) 1 else 0)
          statement.setInt(17, if (settings.pickRelativeDirection) 1 else 0)
          statement.setInt(18, if (settings.slabHalfBreak) 1 else 0)
          statement.setInt(19, if (settings.phaseEnabled) 1 else 0)
          statement.setDouble(20, settings.phaseScale)
          statement.setDouble(21, settings.phaseMargin)
          statement.setInt(22, if (settings.phaseGhost) 1 else 0)
          statement.setInt(23, if (settings.replacePlacementGuard) 1 else 0)
          statement.setInt(24, if (settings.replacePreview) 1 else 0)
          statement.setInt(25, if (settings.replacePlaceOnShift) 1 else 0)
          statement.setInt(26, if (settings.itemStatePreview) 1 else 0)
          statement.setInt(27, if (settings.airPlaceEnabled) 1 else 0)
          statement.setInt(28, settings.airPlaceDistance)
          statement.setInt(29, if (settings.fastPlaceEnabled) 1 else 0)
          statement.setInt(30, if (settings.fastBreakEnabled) 1 else 0)
          statement.setInt(31, settings.fastPlaceCooldownTicks)
          statement.setInt(32, settings.fastPlaceRampUpTicks)
          statement.setInt(33, settings.fastBreakCooldownTicks)
          statement.setInt(34, settings.fastBreakRampUpTicks)
          statement.setString(35, settings.whiskToolType.name)
          statement.setString(36, WhiskToolType.serializeQuickTools(settings.whiskQuickTools))
          statement.setString(37, settings.whiskPreviewMode.name)
          statement.setString(38, settings.whiskOutlineMaterial)
          statement.setInt(39, if (settings.whiskIgnoreAir) 1 else 0)
          statement.setInt(40, if (settings.whiskCopyEntities) 1 else 0)
          statement.setInt(41, if (settings.whiskCopyBiomes) 1 else 0)
          statement.setInt(42, if (settings.whiskShowSelectionBox) 1 else 0)
          statement.setInt(43, if (settings.whiskKeepExisting) 1 else 0)
          statement.setObject(44, settings.whiskMagicRadius)
          statement.setObject(45, settings.whiskExtrudeRadius)
          statement.setObject(46, settings.whiskBigStep)
          statement.setInt(47, if (settings.whiskExplicitBind) 1 else 0)
          statement.setString(48, settings.playerName)
          statement.executeUpdate()
        }
  }

  companion object {
    val HAND_DEBOUNCE_OPTIONS = setOf(0, 50, 100, 150, 200)
    val AIR_PLACE_DISTANCE_OPTIONS = listOf(3, 4, 5, 6, 8)
    val FAST_BUILD_COOLDOWN_OPTIONS = listOf(1, 2, 3, 4, 5)
    val RAMP_UP_OPTIONS = listOf(0, 3, 5, 10, 20)
    val WHISK_MAGIC_RADIUS_OPTIONS = listOf(3, 5, 10, 20, 50)
    val WHISK_EXTRUDE_RADIUS_OPTIONS = listOf(4, 8, 16, 32, 64)
    val WHISK_BIG_STEP_OPTIONS = listOf(1, 5, 10, 16, 0)
  }
}
