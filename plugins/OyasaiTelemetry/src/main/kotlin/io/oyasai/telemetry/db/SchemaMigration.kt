package io.oyasai.telemetry.db

import java.sql.Connection

object SchemaMigration {
  val STATEMENTS: List<String> =
      listOf(
          """
          CREATE TABLE IF NOT EXISTS t_dict_worlds (
            world_id   SMALLINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
            server_id  VARCHAR(24) NOT NULL,
            world_name VARCHAR(64) NOT NULL,
            UNIQUE KEY uq_sw (server_id, world_name)
          ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
          """
              .trimIndent(),
          """
          CREATE TABLE IF NOT EXISTS t_dict_materials (
            mat_id  SMALLINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
            mat_key VARCHAR(64) NOT NULL UNIQUE
          ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
          """
              .trimIndent(),
          """
          CREATE TABLE IF NOT EXISTS t_players (
            player_id      INT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
            uuid           CHAR(36) NOT NULL UNIQUE,
            latest_mcid    VARCHAR(32) NOT NULL,
            is_bedrock     TINYINT(1) NOT NULL DEFAULT 0,
            first_seen_ms  BIGINT NOT NULL,
            last_seen_ms   BIGINT NOT NULL,
            opt_out        TINYINT(1) NOT NULL DEFAULT 0,
            main_player_id INT UNSIGNED NULL,
            discord_id     VARCHAR(32) NULL,
            nicknames_json JSON NULL,
            INDEX idx_mcid (latest_mcid)
          ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
          """
              .trimIndent(),
          """
          CREATE TABLE IF NOT EXISTS t_mcid_history (
            id          BIGINT AUTO_INCREMENT PRIMARY KEY,
            player_id   INT UNSIGNED NOT NULL,
            mcid        VARCHAR(32) NOT NULL,
            observed_ms BIGINT NOT NULL,
            INDEX idx_p_time (player_id, observed_ms)
          ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
          """
              .trimIndent(),
          """
          CREATE TABLE IF NOT EXISTS t_sessions (
            session_id     BIGINT AUTO_INCREMENT PRIMARY KEY,
            server_id      VARCHAR(24) NOT NULL,
            player_id      INT UNSIGNED NOT NULL,
            mcid_at_join   VARCHAR(32) NOT NULL,
            client_brand   VARCHAR(64) NULL,
            client_locale  VARCHAR(16) NULL,
            protocol_ver   INT NULL,
            skin_hash      CHAR(16) NULL,
            avg_ping_ms    SMALLINT UNSIGNED NULL,
            max_ping_ms    INT UNSIGNED NULL,
            ip_hash        CHAR(64) NULL,
            joined_ms      BIGINT NOT NULL,
            left_ms        BIGINT NULL,
            disconnect_rsn VARCHAR(32) NULL,
            INDEX idx_p_join (player_id, joined_ms),
            INDEX idx_ip (ip_hash),
            INDEX idx_open (server_id, left_ms)
          ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
          """
              .trimIndent(),
          """
          CREATE TABLE IF NOT EXISTS t_presence_samples (
            ts_min          INT UNSIGNED NOT NULL,
            player_id       INT UNSIGNED NOT NULL,
            world_id        SMALLINT UNSIGNED NOT NULL,
            x               MEDIUMINT NOT NULL,
            y               SMALLINT NOT NULL,
            z               MEDIUMINT NOT NULL,
            yaw_bin         TINYINT UNSIGNED NOT NULL,
            activity_bits   SMALLINT UNSIGNED NOT NULL,
            move_m          SMALLINT UNSIGNED NOT NULL,
            held_mat_id     SMALLINT UNSIGNED NULL,
            look_target_pid INT UNSIGNED NULL,
            PRIMARY KEY (ts_min, player_id),
            INDEX idx_p_ts (player_id, ts_min),
            INDEX idx_world_ts (world_id, ts_min)
          ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
          """
              .trimIndent(),
          """
          CREATE TABLE IF NOT EXISTS t_events (
            id           BIGINT AUTO_INCREMENT PRIMARY KEY,
            ts_ms        BIGINT NOT NULL,
            world_id     SMALLINT UNSIGNED NULL,
            x            MEDIUMINT NULL,
            y            SMALLINT NULL,
            z            MEDIUMINT NULL,
            actor_pid    INT UNSIGNED NOT NULL,
            target_pid   INT UNSIGNED NULL,
            domain       VARCHAR(24) NOT NULL,
            action       VARCHAR(32) NOT NULL,
            entity_key   VARCHAR(64) NULL,
            num_val      DOUBLE NULL,
            payload_json JSON NULL,
            is_debug     TINYINT(1) NOT NULL DEFAULT 0,
            INDEX idx_actor_ts (actor_pid, ts_ms),
            INDEX idx_target_ts (target_pid, ts_ms),
            INDEX idx_domain_action_ts (domain, action, ts_ms),
            INDEX idx_entity (entity_key)
          ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
          """
              .trimIndent(),
          """
          CREATE TABLE IF NOT EXISTS t_public_chat (
            id               BIGINT AUTO_INCREMENT PRIMARY KEY,
            ts_ms            BIGINT NOT NULL,
            world_id         SMALLINT UNSIGNED NULL,
            x                MEDIUMINT NULL,
            z                MEDIUMINT NULL,
            channel          VARCHAR(24) NOT NULL,
            source           VARCHAR(16) NOT NULL,
            player_id        INT UNSIGNED NULL,
            discord_id       VARCHAR(32) NULL,
            orig_lang        VARCHAR(12) NULL,
            raw_text         TEXT NULL,
            final_text       TEXT NOT NULL,
            login_elapsed_ms INT NULL,
            online_cnt       SMALLINT UNSIGNED NULL,
            nearby_pids      JSON NULL,
            INDEX idx_ts (ts_ms),
            INDEX idx_p_ts (player_id, ts_ms)
          ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
          """
              .trimIndent(),
          """
          CREATE TABLE IF NOT EXISTS t_block_region_daily (
            day_jst    DATE NOT NULL,
            player_id  INT UNSIGNED NOT NULL,
            world_id   SMALLINT UNSIGNED NOT NULL,
            region_x   SMALLINT NOT NULL,
            region_z   SMALLINT NOT NULL,
            mat_id     SMALLINT UNSIGNED NOT NULL,
            placed_cnt INT UNSIGNED NOT NULL DEFAULT 0,
            broken_cnt INT UNSIGNED NOT NULL DEFAULT 0,
            PRIMARY KEY (day_jst, player_id, world_id, region_x, region_z, mat_id),
            INDEX idx_mat_day (mat_id, day_jst),
            INDEX idx_p_day (player_id, day_jst)
          ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
          """
              .trimIndent(),
          """
          CREATE TABLE IF NOT EXISTS t_server_milestones (
            id        INT AUTO_INCREMENT PRIMARY KEY,
            day_jst   DATE NOT NULL,
            category  VARCHAR(24) NOT NULL,
            title     VARCHAR(128) NOT NULL,
            summary   TEXT NULL,
            actor_pid INT UNSIGNED NULL,
            INDEX idx_day (day_jst)
          ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
          """
              .trimIndent(),
      )

  fun apply(connection: Connection) {
    connection.createStatement().use { stmt ->
      for (ddl in STATEMENTS) {
        stmt.execute(ddl)
      }
    }
  }
}
