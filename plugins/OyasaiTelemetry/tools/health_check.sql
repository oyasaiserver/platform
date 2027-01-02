-- OyasaiTelemetry monthly health check queries (run on the 1st of every month).

-- 1. Check missing days in previous 30 days (presence samples)
SELECT d.day_jst, COALESCE(p.rows_cnt, 0) AS presence_rows
FROM (
  SELECT CURDATE() - INTERVAL seq DAY AS day_jst
  FROM (
    SELECT 1 AS seq UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5
    UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9 UNION ALL SELECT 10
    UNION ALL SELECT 11 UNION ALL SELECT 12 UNION ALL SELECT 13 UNION ALL SELECT 14 UNION ALL SELECT 15
    UNION ALL SELECT 16 UNION ALL SELECT 17 UNION ALL SELECT 18 UNION ALL SELECT 19 UNION ALL SELECT 20
    UNION ALL SELECT 21 UNION ALL SELECT 22 UNION ALL SELECT 23 UNION ALL SELECT 24 UNION ALL SELECT 25
    UNION ALL SELECT 26 UNION ALL SELECT 27 UNION ALL SELECT 28 UNION ALL SELECT 29 UNION ALL SELECT 30
  ) seqs
) d
LEFT JOIN (
  SELECT DATE(FROM_UNIXTIME(ts_min * 60 + 9 * 3600)) AS day_jst, COUNT(*) AS rows_cnt
  FROM t_presence_samples
  WHERE ts_min >= UNIX_TIMESTAMP(CURDATE() - INTERVAL 31 DAY) / 60
  GROUP BY day_jst
) p ON p.day_jst = d.day_jst
ORDER BY d.day_jst;

-- 2. Verify zero non-whitelisted channels leaked into t_public_chat
SELECT channel, COUNT(*) AS cnt
FROM t_public_chat
WHERE channel NOT IN ('global', '2', '3', 'discord_bridge')
GROUP BY channel;

-- 3. Detect stale open sessions (left_ms IS NULL older than 24h)
SELECT server_id, COUNT(*) AS stale_open_sessions
FROM t_sessions
WHERE left_ms IS NULL
  AND joined_ms < (UNIX_TIMESTAMP() - 86400) * 1000
GROUP BY server_id;

-- 4. Event domain/action volume over last 30 days (catches silent hook breakage)
SELECT domain, action, COUNT(*) AS cnt, SUM(is_debug) AS debug_cnt
FROM t_events
WHERE ts_ms >= (UNIX_TIMESTAMP() - 30 * 86400) * 1000
GROUP BY domain, action
ORDER BY domain, cnt DESC;

-- 5. Cross-server session stitch check (15s reconnect window)
SELECT server_id, COUNT(*) AS sessions_30d, AVG(avg_ping_ms) AS mean_ping, MAX(max_ping_ms) AS peak_ping
FROM t_sessions
WHERE joined_ms >= (UNIX_TIMESTAMP() - 30 * 86400) * 1000
GROUP BY server_id;

-- 6. Privacy summary
SELECT
  COUNT(*) AS total_players,
  SUM(opt_out) AS opted_out,
  SUM(main_player_id IS NOT NULL) AS linked_alts
FROM t_players;
