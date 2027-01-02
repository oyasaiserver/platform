# OyasaiTelemetry

汎用原子テレメトリ基盤。4つの汎用プリミティブ（時空スナップショット・汎用有向イベント・文脈付き公開チャット・粗エリア×素材の日次ブロック集計）およびセッション・マイルストーン情報を MariaDB（`oyasai_telemetry`）へ一元収集する。

- **実装の正本 (`source_of_truth`)**: `plugins/OyasaiTelemetry/`
- **関連パス (`related_paths`)**:
  - `packages/oyasai-minecraft-{main,lobby,axiom,survival}.nix`
  - `packages/oyasai-velocity.nix`
  - `packages/oyasai-cdktf/src/stacks/platform-services.ts`
  - `plugins/OyasaiChat/src/main/kotlin/io/oyasai/chat/api/event/OyasaiPublicChatEvent.kt`
  - 各プラグインの `api/event/*TelemetryEvent.kt`

## 設計原則

1. **既存プラグイン依存ゼロ（イベント発火型）**: 各プラグインは `OyasaiTelemetry` を参照せず、自身の Bukkit / Velocity カスタムイベントを発火する。`OyasaiTelemetry` 側が `softdepend` と Java `Method` リフレクション（`ReflectiveEventSubscriber`）で購読する。Kotlin relocation 済みのプラグインや外部 JAR（`Zombies` 等）とも安全に連携できる。
2. **メインスレッド非ブロッキング**: 辞書ID解決（ワールド・素材・プレイヤー）と MariaDB バッチ書き込み（HikariCP）はすべて専用ワーカースレッド上で実行する。有界キュー（既定 50,000 件）が溢れた場合や DB 障害時はサイレントドロップし、TPS へ影響させない。
3. **CoreProtect 非重複**: 手置きブロックの個別座標履歴・看板・コンテナ・アイテム詳細・全コマンド生ログは CoreProtect に委譲する。
4. **公開チャット物理分離**: `OyasaiChat` は発信元バックエンドかつ非一時チャンネルでのみ `OyasaiPublicChatEvent` を発火し、`OyasaiTelemetry` 側で `privacy.public-chat-channels` ホワイトリスト外のチャンネル（`staff` / PM 等）を物理的に除外して `t_public_chat` に保存する。

## テーブル構成（`SchemaMigration.kt`）

- マスタ・セッション: `t_dict_worlds`, `t_dict_materials`, `t_players`, `t_mcid_history`, `t_sessions`
- Primitive A: `t_presence_samples`（1分毎の座標・方角16分割・16bit `activity_bits`・移動距離・手持素材・視線最頻値）
- Primitive B: `t_events`（有向エッジ `actor_pid -> target_pid` の汎用イベント）
- Primitive C: `t_public_chat`（ホワイトリスト公開chのみ・原文/最終文・`login_elapsed_ms`・`online_cnt`・`nearby_pids`）
- Primitive D: `t_block_region_daily`（256m リージョン × 素材 × 日次 JST）
- 補助: `t_server_milestones`

## 連携イベント一覧

| プラグイン | 方式 | 主な `domain` / `action` |
|---|---|---|
| `OyasaiChat` | `OyasaiPublicChatEvent` | `t_public_chat`（発信元のみ・一時ch除外） |
| `DirectState` | `DirectStateActionEvent`（既存API） | `build_tool` / `ds_<action>` |
| `Zombies` | `ZombiesRunStartEvent` / `ZombiesRunEndEvent` / `ZombiesReviveEvent`（既存API） | `game` / `zombies_run_end`, `zombies_revive` |
| `OyasaiUtilities` | `OyasaiUtilitiesTelemetryEvent` | `guide`, `tp`, `fun_cmd`（`scale`, `fart`） |
| `OyasaiGames` | `OyasaiGamesTelemetryEvent` | `casino`（`slot_spin`, `slot_abort`, `sumo_bet`）, `game`（`match_end`） |
| `OyasaiEconomy` | `OyasaiEconomyTelemetryEvent`（DB確定後） | `economy` / `tx` |
| `SocialLikes3` | `SocialLikesTelemetryEvent` | `sociallikes` / `like_give`, `build_create`, `publicity` |
| `SocialVotes` | `SocialVotesTelemetryEvent`（得票数は非公開厳守） | `socialvotes` / `vote_submit`, `contest_entry` |
| `OyasaiVehicles` | `OyasaiVehiclesTelemetryEvent` | `car` / `drive_end`, `race_finish` |
| `OyasaiPets` | `OyasaiPetsTelemetryEvent` | `pet` / `pet_stroke`, `level_up` |
| `OyasaiMusic` | `OyasaiMusicTelemetryEvent` | `music` / `play` |
| `OyasaiFrames` | `OyasaiFramesTelemetryEvent` | `frames` / `picture_upload` |
| `DynamicProfile` | `DynamicProfileTelemetryEvent` | `lifecycle` / `rank_up`, `rank_down` |
| `OyasaiAdminTools` | `OyasaiAdminToolsTelemetryEvent` | `lifecycle` / `world_expand` |
| `EntityPose` | `EntityPoseTelemetryEvent` | `build_tool` / `ep_edit` |
| `OyasaiBan`（Velocity） | `OyasaiBanTelemetryEvent` | `lifecycle` / `ban`, `unban` |
| DiscordSRV（任意） | `GuildVoiceUpdateEvent`（許可VCの入退室のみ） | `vc` / `join`, `leave` |
| 標準 Bukkit | `StandardEventListener` | `tp`, `social`, `fun_cmd`, `survival`, `pvp` |

## 分析・運用ツール (`plugins/OyasaiTelemetry/tools/`)

- `health_check.sql`: 欠損日・非公開ch混入・未終了セッション・ドメイン別件数推移の月次検査
- `burst_radar.py`: `t_public_chat` JSONL から反応連鎖・近接文脈つきの神回候補スレッドをランキング
- `merge_overrides.py`: 自動生成レポートへ `overrides/*.json` の手動補正を適用し再生成時の先祖返りを防止
