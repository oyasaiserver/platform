---
title: "OyasaiMusic — 録音・楽曲共有・環境BGM"
status: active
source: plugins/OyasaiMusic/（3.0.6のローカル実装・自動テスト・隔離接続試験。本番導入は未確認）
source_of_truth: "plugins/OyasaiMusic/"
related_paths:
  - packages/oyasai-plugins.nix
  - plugins/OyasaiEconomy/
  - gradle/libs.versions.toml
project_kind: plugin
runtime_kind: paper-plugin
minecraft_related: true
last_validated: "2026-11-11"
---

# OyasaiMusic

ノートブロック録音、楽曲の公開・限定公開、ソーシャル操作、レコード販売、環境BGMを提供するプラグイン。同一JARにPaperの本体とVelocityの通信・統合版パック連携を含む。

- 使い方: [プレイヤー向け](player.md) / [運営向け](https://github.com/oyasaiserver/docs/blob/main/Projects/oyasai-music/operator.md)

## AI 作業入口

| 項目 | 内容 |
|---|---|
| 実装の正本 | `plugins/OyasaiMusic/`。以下のKotlinパスは `src/main/kotlin/com/github/sahyuya/oyasaiMusic/` からの相対パス |
| 主要コード | `OyasaiMusic.kt`（初期化・reload）、`command/`、`gui/core/`・`gui/screen/`（アクセス・操作・再生制御）、`audio/recording/`・`audio/playback/`、`db/`、`item/` |
| 連携 | `importing/`（OYMI変換）、`interop/`（OMMT通信）、`resourcepack/`（Paperパック）、`velocity/`（中継・Geyser）、`economy/EconomyService.kt` |
| 定義・既定値 | `src/main/resources/plugin.yml`・`velocity-plugin.json`・`config.yml`・`sound-catalog.json`・`soundeffect/`。`paper-plugin.yml` はない |
| テスト | `src/test/` に経済API、SQLite取引復旧、購入・宣伝の支払後に曲が変わった場合の返金と売上保存失敗時の処理、音源準備、OYPBの共通fixture、切り替え位置の境界を確認する自動テストがある。クライアント実接続での試験は別途必要 |
| ビルド | `nix develop --command gradle :plugins:OyasaiMusic:build`。ルート設定により `shadowJar` を実行し `plugins/OyasaiMusic/build/libs/OyasaiMusic.jar` を出力 |
| Nix package | `packages/oyasai-plugins.nix` がプラグインディレクトリを検出し `oyasaimusic` を公開する |
| 既存説明 | [実装側README](../../../plugins/OyasaiMusic/README.md)。現行仕様と食い違う箇所があるため、この資料とコードを優先 |

## 技術仕様

### 3.0.6 の連携と取引

対象はPurpur 26.3 build2655。OMMT 3.0.6の対応クライアントはMinecraft 26.3のFabric版。ローカル再生の転送はOYPB v2を使用する。OMMT 3.0.5と3.0.6が対応する。v2能力を確認できない接続はサーバー再生へ切り替える。既存の通信番号、アップロード形式、保存音源の旧版読み込みは維持する。接続ごとに対応能力を確認し、双方が複数セッションに対応する場合だけ環境BGMのローカル再生を使う。サーバーが楽曲アクセス、パック許可、再生位置を決定し、MODの応答は転送・発音の状態確認に使う。

ジュークボックスの途中参加はサーバーで再生を始め、準備完了後に指定位置でMODに切り替える。個人用1枠と環境用最大7枠を独立管理する。旧版、MODなし、Bedrock、上限超過や準備失敗では環境BGMのサーバー再生を続ける。配信上限はプレイヤーごとに2チャンク/tick、全体で32チャンク/tick。既存の音源カタログは看板の番号と固定パターンの対応を保持する。

同梱カタログは26.3の定義を収録する。新規23イベントには `10.*.*` の追加番号を割り当て、従来の自動採番から外す。既存のパターン順と重みを保持し、硫黄キューブの1イベントは26.3のサンプル参照先へ更新した。既存の拡張バンクに収録されていない新規イベントは、Paperで通常音域へ折り畳む。旧カタログは既存採番の回帰試験に使用する。

購入、受取、いいね報酬、宣伝はSQLiteの取引台帳に記録し、経済APIの完了応答に従って進める。結果不明の取引は台帳に保持し、取引IDと原因をコンソールに記録する。経済DBの確定とMinecraftのアイテム保存は個別に行われる。

### 構成と依存

- Paperの入口は `OyasaiMusic`、Velocityは `OyasaiMusicVelocity`。plugin.ymlはFAWEをdepend、OyasaiEconomy・OyasaiUtilities・Floodgateをsoftdependとする。Geyser APIはVelocity側で使う。
- `build.gradle.kts` はPurpur開発バンドルを使い、Kotlin stdlib と SQLite JDBC を同梱する。Kotlin の relocate はルートの `build.gradle.kts`、SQLite の relocate と minimize の除外はモジュール側で設定する。OyasaiEconomy、FAWE、Velocity、GeyserはcompileOnly。Gsonはサーバー環境のものを使う。
- 依存カタログはPurpur `26.3.build.2655-stable`、FAWE `2.16.1`、Velocity `4.3.0`、Geyser `2.11.2-SNAPSHOT`、SQLite JDBC `3.53.4.0`、OyasaiEconomy API。隔離Purpur 26.3 build2655とFAWE 2.16.1、OyasaiEconomyで起動・停止・購入・受取・宣伝を確認した。Velocity・Geyserの実行試験は未実施。
- ディレクトリ名とKotlin packageが一致しない部分がある。`audio/playback/` と `audio/recording/` はpackage `audio`、`gui/core/` と `gui/screen/` はpackage `gui`。

### 起動・停止・再読み込み

`onEnable` はFAWE確認 → 既定設定・音源ディレクトリ・カタログ → DBとRepository → Plugin Message登録 → サービス・ランキング・GUI → 録音・コマンド・再生 → 環境BGM復元・タイマーの順。DB接続・移行・カタログ初期化に対する全体の例外回復処理はない。

再生中のクライアントへの停止通知は、自分の `PluginDisableEvent` で送る。サーバーは `onDisable` の前にプラグインを無効にし、それ以降の `sendPluginMessage` は例外になるため、`PlaybackEngine` は無効化後の停止通知を送らない。

`onDisable` はコントローラー停止、OMMT保存処理の排出待ち（最大10秒）、環境BGM・再生停止、能力・パック状態の破棄、通信解除、DB終了。各段階の失敗はログに出して次へ進む。OMMTか取引が排出できない、またはその停止処理が失敗したときはDBを閉じない。取引DBワーカーには最大1秒の排出猶予を設け、外部経済APIのFutureはメインスレッドで待たない。未確定の取引は台帳から照合する。他の非同期作業の一括排出はしない。

reloadは設定・パック・カタログ・通知するサーバー能力・報酬サービス・再生エンジンを更新し、旧エンジンを停止する。DB・音源保存先・録音コマンド・録音セッション・コントローラー全体は再作成しない。詳細な適用範囲は [operator.md](https://github.com/oyasaiserver/docs/blob/main/Projects/oyasai-music/operator.md#reload-の範囲)。

### 録音とインポートの流れ

1. `RecordCommand` がプレイヤーと録音権限を確認。grid/default/inspectはFAWEクリップボードを同期で読み、看板は現在ワールドの同座標の実ブロックから取得する。
2. `GridRecorder` は水平Yawを4方位に丸め、1列を `60000 / BPM` msとして記録。負の看板遅延で先頭が負になる場合は全体を後ろへずらす。
3. `CircuitRecorder` は電源（ボタン・レバー・レッドストーンブロック・トーチ）からダスト・導体・リピーターを時刻順キューで追跡。リピーターはdelay×100ms。信号時刻の上限は10分。同座標・同時刻の発音を重複させない。通常経路が空またはノートブロック総数の半分未満なら構造フォールバックと比較し、音数が多い方を採用する。フォールバックは最大100,000信号で打ち切る。バニラ回路の全要素を再現する実装ではない。
4. live/startは `RecordingSessionManager` にメモリ上のセッションを登録。`NotePlayListener` がMONITOR・ignoreCancelledで発音を集める。liveは同ワールド・録音者現在地の半径48、startは固定ワールドUUID・コピー元の範囲で指定単位へ丸める。音量100・Pan0、看板は3・4行目だけ適用。退出で未保存のセッションを削除する。
5. stopで先頭の無音を除去し、非同期でOYMBを書き、DBへ下書き登録後に同期で設定GUIを開く。通常録音のファイル／DBは一括トランザクションではなく、例外時のcleanupもない。設定画面の再録音は `RecordingReplacementTarget` に指定した既存ファイルを上書きする。

`SignOverrideProcessor` の表側1・2行目は数値を音量0〜100／Pan−100〜100へ補正。3行目は分数（分子・分母各10,000以下、分母正）を四分音符長に対して乗算する。4行目はカタログのIDと固定パターンをseedへ解決。入力エラーはその項目を無視する。

`OyasaiImportService` は受け取ったOYMIをruntime楽器IDへ変換し、下書き・音源を保存。例外時は登録した行と音源を消す処理がある。ファイル取込APIは `import/` 直下の `.oyasai` のみをcanonical pathで検証し、同時取込を抑止、保存後にprocessedへ移動（移動失敗では下書きを戻さない）。現行 `RecordCommand` にファイル取込サブコマンドはなく、ユーザー入口はPlugin Messageだけ。

### 公開・アクセス・審査・報酬

- `Song` は `published`・`limitedPublication`・`collectible` と審査 `status` を独立に持つ。releasedは通常公開または限定公開。個人再生は作者・通常公開・限定公開かつ限定品の所持者。管理権限は通常の `canListen` には入らず、審査試聴だけ別経路で迂回する。
- `SongAccess` は同期で持ち物＋専用ストレージのID／識別UUIDをsnapshotにし、RepositoryはそれをSQL条件へ使う。自作一覧は全状態、一般一覧は通常公開とアクセス可能な限定公開。レコード所持の継続チェックは再生中には行わない。
- 限定品の旧アイテムは現在の曲の識別UUIDを後付けする。空identityを持つsnapshotは旧アイテム互換として同IDへのアクセスを認める。1秒ごとに未識別アイテムのID集合が変わったプレイヤーを走査し、非同期の一括DB読取後に同期でupgradeする。
- `SongRepository` は削除された最小の正の欠番IDを同トランザクションで再利用。新しい `record_identity` はUUIDで別曲への参照を防ぐ。旧identityなしのアイテム・装填データはこの保証の対象外。
- 公開切替は通常／限定のどちらでもreleasedから下書きへ戻る。初回の通常公開時刻をDBに記録し、初回だけ `oyasaimusic.notify` 所持者へ新曲通知する。リポストは通常公開のみ・10PのAPI消費成功後に通知する。
- 審査申請はreleased・未申請の行だけを仮OKへ更新。取消は仮OK・申請ありだけを下書きへ戻し申請時刻を消す。運営の判定変更はstatusだけを変える。収益化条件は `referenceUrl != null` または仮OK／永続OKで、URL内容の妥当性は検証しない。
- いいねはUNIQUE(user, song)を使い、初回だけ統計・作者ポイント・送信者への報酬取引を同トランザクションで保存する。送信者への入金は経済APIのcompletion成功で確定する。結果不明は台帳に残し、自動再送しない。
- 個人再生の80%到達通知は1セッション1回。環境BGM・審査は除外。`ViewCountService` はAFK metadataを同期で確認し、直近1時間／24時間の上限・履歴・視聴数・収益化対象のポイントをDBトランザクションで処理する。自分の曲・非公開曲の視聴を排除する条件はない。
- 購入は非同期で最新の曲・identity・公開状態・価格を再取得し、取引意図を保存してから経済APIへ引落を依頼する。completion成功後に販売履歴・作者還元を同じDBトランザクションで確定し、メインスレッドでレコードを付与する。余りは地面へ落とす。受取は利用可能残高と処理中の予約を分け、送金成功とDB保存後に受取累計を確定する。明確な失敗では予約を戻し、不明結果は要照合とする。外部経済DB・SQLite・Minecraftアイテム保存は一括確定できず、結果不明時に課金や返金を再送したり、再配布したりする処理は行わない。

### 曲IDの再利用と公開状態

再生、再生数、いいね、お気に入り、再生モード、プレイリスト追加、編集・削除では、操作時に選んだ曲の `recordIdentity` を照合する。パック適用待ちの再生も元の識別子を保持する。録音・FAWE再読み込み・BPM変更では新規音源に書き出し、旧音源参照と識別子が一致した場合に参照を切り替える。更新で返った行を設定・詳細画面と再生表示へ通知する。GUIからの録音も `oyasaimusic.record` を確認し、FAWEの複数範囲は先頭を選んで通知する。グリッド録音とBPM変更は1〜60000に限定し、ミリ秒の整数範囲を超える音源は保存しない。

### 曲名の表示と検索

`MusicText` が表示と検索の装飾規則を共有する。金床の原文を保持し、装飾は曲名・プレイリスト名だけに適用する。`GuiItemBuilder` は指定されたLoreを書き込んでから素材の追加表示を隠す。SQLiteの `songs.search_title` は初回に既存の題名から作り、挿入・改名と同時に更新する。検索結果と再生リストは同じ列で絞り込み、題名順は同名ならID順とする。

購入・宣伝は決済成功後にも取引台帳の曲識別子を照合する。宣伝は通常公開状態も確認する。配布・通知の開始前に対象変更を確認した支払済み取引は、元の通貨と金額を自動返金する。返金要求前に台帳を REFUNDING にし、経済APIの成功応答で完了を記録する。結果不明時はコンソールへ記録し、再送しない。楽曲ランキングは通常公開曲のみを対象とし、公開状態変更や削除は表示中のメニューにも反映する。

### 再生とGUI

`PlaybackController` が再生方式のDB取得と音源準備を非同期で行い、能力交渉で必要と判定した経路のOYPBだけを生成する。MODなしの経路ではOYPBを生成しない。曲identity・アクセスを再確認して同期で開始し、プレイヤーごとの要求世代で古い読取結果・曲間タイマーを無視する。直前の曲の停止は新しい開始時に行う。`PlaybackPreparation` は2ワーカー・待機32件で同じ準備要求を共有し、キャッシュを推定128MiBかつ最大256項目に制限する。編集・削除・reloadで無効化し、曲identity・音源改訂・再生方式・カタログ世代・バンク識別子を区別する。

`PlaybackEngine` は1セッション1個の毎tickカーソルと単調時計を使う。1tick最大4096音を検査して、経過時刻までの音を送る。音量0は送信しない。最後の発音時刻＋50ms以降、全音処理後に完了通知。一時停止は時計とタスクを止め、再開に500msの猶予。コントローラーは接続中の400tickの停止放置で終了扱いにする。`PlaybackController.onPlayerQuit` でこのタイマーを取り消し、joinでは再登録しないため、一時停止中の退出・再参加ではこの自動終了は働かない。個人再生のセッションは切断だけでは破棄せず、再接続時に残りの再生とボスバーを復元し得るが、再生リスト・保留要求・能力世代は消す。

`SoundDispatcher` は通常再生なら自分に追従する音源、立体音響なら視線基準の半径1の仮想座標を使う。統合版はPan0固定。同時刻・同runtime楽器の和音間引きは旧 `pitch` 値で最低／最高を選ぶため、拡張セント音高そのものの大小を使わない。パックがなければ音高をオクターブ単位で通常域へ折り畳み、微分音の残差を再生倍率に残す。

`ListPlaybackOrder` はIDを重複排除し、通常順・直前曲除外シャッフル・一巡ごとに補充するシャッフルbagを扱う。1曲ループとシャッフルは排他的。通常一覧は自動順送りなし、プレイリストは順送りあり。自動曲間は15tick。再生方式だけは曲×プレイヤーでDBへ保存し、履歴・ループ・シャッフル・画面状態はメモリ。

`MenuManager` は54枠のholderでクリック・ドラッグを既定で止め、200msのクリック間隔を適用。金床入力は結果枠だけ確定し経験値コスト0。統合版のサバイバルでレベル0なら一時的に1を貸し、終了時に回収する。本入力は一意トークンで識別し、新しい要求・退出・無効化で古い入力を破棄する。URL形式の検証はない。

### データ形式と永続化

| 形式 | 内容 |
|---|---|
| SQLite | 単一Connection、WAL・synchronous=NORMAL・foreign_keys=ON。`DatabaseManager.transaction` のロックで直列化し、最外トランザクションでcommit／rollback。UUIDは16バイトBLOB、通常時刻はUNIX秒、パック設定updated_atはms |
| OYMB | big endian。16バイトヘッダー：magic・u16 version・u16予約・i32音数・i32最終発音ms。v1は8バイト/音、v2はUTF-8 customSound長と文字列、v3はseed i64、v4はpitchをi16セントへ変更 |
| OYMI | big endian、20バイトヘッダー＋JSON metadata＋音符。v1〜v4、安定楽器IDをruntime IDへ明示変換。v2はcustomSounds文字列をパターン1扱い、v3/v4はevent・pattern。v4はi16セント |
| OYMC | OYMIの差分時刻・varuintと圧縮向け音符表現。zlib展開後、OYMIへ再構成して検証 |
| OYPB | OMMT再生バッファ。v1は通常整数音高だけ、v2はセント・定位・カスタム固定パターン・bank policy／manifest hash。zlib圧縮、圧縮データのSHA-256 |
| レコードPDC | `record_song_id`、`record_identity_v1`、`record_range`（整数、worldは−1、旧文字列も読取）、`record_trigger`、`record_loop` |
| ストレージPDC | プレイヤーの `record_storage_v1_0`〜`19`。各40枠のItemStackバイト列、1ページ最大1MiB。メインスレッドで保存後に持ち物を変更。閉じる際は全ページをencodeしてから空ページを除去 |
| ジュークボックスPDC | `ambient_record_v1`。セミコロン区切りv1はID・範囲・トリガー・ループ・GameMode、v2はidentity追加。最大160文字。再生位置は保存しない |
| キャッシュ | `ranking_cache.json`、VelocityのXUID行テキスト・UUID/XUID TSV。個別ファイルで一括確定しない |

OYMIの安定楽器IDは `0→0、1→4、2→1、3→2、4→3、5〜19→同値` のruntime IDへ変換する。`importing/OyasaiMidiImportFile.kt` の `readCustomSounds` はv1の `customSounds` を禁止し、v2/v3では非空必須、v4では省略可だが空オブジェクトは拒否する。ノート番号キーは範囲内・数値として昇順で、v2の値はサウンドID文字列、v3/v4の値は `event`・`pattern` の2項目だけを許可する。

OYMB読取は最大1,000,000音、余分な末尾を拒否。v4は時刻順・duration内・runtime楽器0〜19・音量・Pan・通常音のseedを厳密検査し、v1〜v3は音量・Panを補正する。書込は直接上書きで一時ファイル置換ではない。
DBの構成・移行・バックアップ対象は [operator.md](https://github.com/oyasaiserver/docs/blob/main/Projects/oyasai-music/operator.md#データと移行) を参照。プレイリスト・favorites等は曲削除でCASCADEする。ストレージ・実アイテム・ジュークボックスはSQLiteと別の保存単位。

### 環境BGMとイベント

`PhysicalRecordListener` は主手での右クリックを処理し、存在・identity・範囲上限を検査してジュークボックスPDCを更新後、ゲームモードを問わず1枚消費する。交換は旧盤を返却し、空き不足・装填時GameMode不一致なら中止。回収も同様だが破壊によるdropにはGameMode制限がない。

バニラ枠、OyasaiMusicの登録、復元待ちを照合し、異種の盤への直接交換を拒否する。混在済みの台はOyasaiMusic盤を先に回収できる。ストレージは破損ページを保持して圧縮を止め、正常ページの閲覧と所持判定を継続する。

`AmbientPlaybackRegistry` は起動時のloadedChunksと `ChunkLoadEvent` でPDCを復元し、キャンセルされていない `ChunkUnloadEvent`（MONITOR）でセッション停止・メモリ登録を除く。2tickごとに範囲・通電を検査し、RSの立上がりで開始／停止をトグル。接近は人がいなくなったら停止。範囲は球形、worldなら同ワールド全員。途中入場は現在位置から受信。reloadは停止済みセッションへの参照を消さず、開始判定が `session == null` のためループONでも自動再開しない。復旧操作は [operator.md](https://github.com/oyasaiserver/docs/blob/main/Projects/oyasai-music/operator.md#reload-の範囲) を参照。音源読取は非同期、再生は同期。設置後の公開状態・権限は再判定しない。

`BlockRedstoneEvent` は翌tickで近隣ジュークボックスを再確認。破壊時はHIGHESTで復元待ちをキャンセル、MONITOR・ignoreCancelledでレコードをdrop。`PlayerInteractEvent` の携帯プレイヤー・レコード操作はignoreCancelledではない。通常のブロック保護・爆発保護を提供する実装ではない。
その他のイベントはGUIのclick／drag／close、金床prepare、book edit、join／quit、plugin disable、Plugin Message、Velocity初期化／終了／backend接続、Geyserのパック読込・切断。パーティクルは20tick周期で個人の頭上／再生中のジュークボックスだけに出す。

### 外部API・通信境界

- `oyasaimusic:upload_v1`: 24KiB以下のpacket、20KiBチャンク、最大64チャンク、圧縮・展開・再構成後各1MiB、最大100,000音。REQUESTで権限確認し10秒の認可、別要求は500ms間隔、プレイヤーごと1転送・全体32転送・検証保存は同時2件。
- BEGIN／CHUNK／FINISHで権限・順序・長さ・SHA-256を検査。直前の同内容チャンクは再送を許可。同要求IDと同metadataの完了応答は10分保持して重複保存を抑止。転送は10分で期限切れを15秒周期で掃除。保存開始前のquit／reload／abortは取消、保存境界後は完了まで継続する。DONEのdetailは採番IDの36進文字列。状態は永続化せず、再起動跨ぎの重複抑止はない。
- uploadエラーは `NO_PERMISSION`、`BUSY`、`RATE_LIMITED`、`OVERSIZED`、`MALFORMED`、`NOT_READY`、`TIMEOUT`、`ORDER`、`HASH`、`IMPORT`。不正packetをdecodeできない場合は応答せず破棄する。
- `interop/OmmtPlaybackClientRegistry.kt` の `supportsV2` は、現在世代のMOD接続に加えOYPB v2・開始ACK・固定カスタムパターン・定位の4能力ビットすべてを要求する。v2ビットだけでは対応と判定しない。
- `oyasaimusic:playback_v1`: nonce・接続世代つきの3秒PROBE。無応答は通常再生へ。OYPBは最大100,000音・圧縮4MiB・256チャンク、1tick2チャンクを送る。READYのhash、STARTED_ACKのhash／最初の可聴音時刻を照合してからクライアント再生を確定し、能力不足・期限切れ・失敗はサーバー位置からPaperの将来の音へ戻す。クライアント申告の失敗位置は信用しない。
- `bedrock_transfer`／`bedrock_pack_status`／`pack_control` はproxyとの専用経路。現在のプレイヤー・対象ID・pack IDを照合し、クライアントからのproxy操作／status偽装を受け付けない。Velocityの通常OMMT中継は現在の `main` 接続に限定し、曲の解析・保存を行わない。
- Java版のALLOWは保存値と現在接続のSUCCESSを分離。未知の設定はDENY。`OmmtPlaybackClientRegistry.matchesBank` はmanifest報告がある場合に現在世代・OYPB v2対応・期待hashの非ゼロ・SHA-256一致を検査する。報告がない場合はOYPB v2の4能力とbank対応能力ビットだけで受け入れる。`OyasaiResourcePackService.requestIfNeeded` はこのtrueでSUCCESSにしJava版パック要求を省略するため、SUCCESSは常にhash照合済みとは限らない。パック要求経路は読込callbackで適用を判断し、任意パック要求はrequired=false。600tickで待機終了。拡張bankの範囲は−4800〜7200セント、通常域0〜2400以外にF#アンカー−36／−12／36／60を使用する。モデルの許容域−5400〜7300の全域がbankで再生されるわけではない。
- Geyserの登録状態は端末受諾完了を観測しない。最終確認はGeyser側classloaderのCumulusを反射で生成。XUID許可保存・再接続・旧設定移行は [operator.md](https://github.com/oyasaiserver/docs/blob/main/Projects/oyasai-music/operator.md) の該当節を参照。
- 経済はOyasaiEconomyとOyasaiEconomyApi、AFKはOyasaiUtilities metadata、ヘッドはPaperキャッシュ→PlayerDB。Toastは26.2のCraftBukkit／NMS進捗packetを直接送り、サーバー進捗データへ保存しない。バージョン変更時はこの依存も確認する。

### 他のプラグイン向けの公開サービス

`api/OyasaiMusicApi.kt` の `OyasaiMusicApi` を ServicesManager へ登録する。観客を指定して1曲を同期再生する。利用側は `plugin.yml` の softdepend に `OyasaiMusic` を足し、未導入なら取得結果が null になる前提で扱う。

| 呼び出し | 動作 |
|---|---|
| `startGroupPlayback(songId, initialListeners, loop = false)` | DBと音源を非同期で読み、準備でき次第その時点の観客へ先頭から流す。ID が1未満、または停止処理後は null |
| `startGroupPlayback(oyasaiBytes, initialListeners, loop = false)` | `.oyasai`（OYMI v1〜v4）のバイト列を楽曲登録せずに流す。空の配列（警告あり）、または停止処理後は null |
| `isActive` | 準備中・再生中は true。停止、曲の終了、読込失敗の後は false |
| `addListener` / `removeListener` | 現在位置からの合流／退場。準備中に呼んだ場合は開始時の観客へ反映する |
| `stop` | 停止して解放する。繰り返し呼んでもよい |

- すべてメインスレッドから呼ぶ。別スレッドからの呼び出しは `IllegalStateException`。
- 曲の有無は読込後に分かるため、存在しない曲でも戻り値はセッションになる。読込失敗はコンソールへ警告し、`isActive` を false にする。準備の待ち行列が満杯のときは1秒間隔で、最初の試行を含め5回まで試す。
- バイト列は呼び出し時に複製し、別スレッドで変換する。形式が不正な場合も例外は投げず、警告して `isActive` を false にする。`songs` テーブルや音源フォルダには書かず、変換結果は内容の SHA-256 をキーにした `PlaybackPreparation` の上限付きキャッシュにだけ置く。仮の曲IDは負の値で、登録済みの曲とは重ならない。音の変換と再生経路は曲ID版と同じ。
- 観客が0人でも曲は進む。`loop` は観客がいなくなっても続くので、利用側が必ず `stop` を呼ぶ。
- 発音は環境BGMと同じ経路と枠を使う。OMMTの複数セッション対応クライアントはローカル再生、それ以外と上限超過はサーバー再生。個人再生は止めないため、聴いている人には両方が重なる。再生数・報酬には数えない。定位（Pan）のある曲は全員へ立体音響、ない曲は通常再生で流し、個人の再生方式の設定は見ない。
- サーバーからの退出で観客から外れる。再参加した人は利用側が `addListener` し直す。`/oyasaimusic reload` と無効化では全セッションを停止し、自動再開しない。
- 曲の公開状態とレコードの所持は検査しない。曲IDは削除後に再利用されるため、流す曲の確認は利用側で行う。
- 配布jarは `kotlin.*` を再配置するので、公開シグネチャに `kotlin.*` の型（関数型など）を加えない。

### テストが保証する範囲・既知の制限

3.0.6では25件の自動テストで、カタログの既存採番・パターン、能力通知、通信エンベロープの境界に加え、経済completion、SQLite移行・取引復旧、音源準備の共有・保持上限・キュー飽和、OYPB共通fixture、切り替え位置・終了境界、セッション枠と転送割り当てを確認した。OMMT 26.3の実デコーダーでも共通fixtureを確認した。隔離したWindows 26.3の開発クライアント接続では個人＋複数環境再生、枠超過、ACK喪失、MODなしへの代替、購入・報酬・宣伝と購入中断後の手動照合を確認した。これは通信・発音要求・保存結果の試験で、聴取による品質確認ではない。旧OMMT 3.0.5＋新Pluginは個人ローカル再生と環境サーバー再生の両立を確認した。配布JARは隔離modsへ配置し、開発クラスを除外したLoom/Fabricランタイムで26.3の実読込元と音声エンジン初期化を確認した。26.3では全枠使用中の個人曲切り替え・reload後の環境再生復帰も確認した。購入では外部応答返却前、支払成功保存後、アイテム保存後の停止からの照合・確定を確認した。Mac実機、Bedrock、50人の実接続負荷比較は未実施。新MOD＋旧Pluginの試験はPlugin先行更新の方針により今回の対象外。録音時刻・回路解析・全GUI・全移行世代を包括的に保証するテストではない。

- GUIの `editPrice` は `price < 0` を拒否するため、表示される「-1で非売化」と実装が不一致。
- 古い音源上書き・通常録音・購入・報酬受取はファイル／外部API／DBを一括確定せず、失敗や停止時に部分更新が残り得る。
- 旧identityなしのアイテム・装填情報には曲ID再利用を防ぐ元曲の証拠がない。
- プレイリスト管理と曲の追加先選択はページ送りに対応する。1人あたりの作成上限は198件（管理画面5ページ分の200枠からストレージ・お気に入りの2枠を除く）。通常作成・曲追加時の新規作成・共有先へのコピーは、保存時に同じ上限を適用する。既存データは上限を超えていてもページ送りで表示する。共有は複数の独立トランザクションでコピーするため途中失敗で部分リストが残り得る。
- `canListen` は個人再生の開始時に判定し、環境BGM・再生中の権限変更へ連続適用しない。GUI詳細へのID直指定は再生可否の判定前に画面を開くので、表示内容まで非公開にする境界ではない。
- 回路シミュレーションはバニラ全回路の同等実装ではない。コメントの「0音時だけフォールバック」より実際の条件が広い。

## 判断の記録

- 2026-10-13: レビューの挙動に関する10指摘を各該当コードで再照合し、すべて反映した。manifest未報告時の能力判定、折り畳み音高による和音選択、公開範囲・管理一覧の表示制限、reload／退出時の状態残存、OMMT互換条件・受付エラー、再生方式の適用時期を利用者別に補足。静的確認のみで、ゲーム内・通信・復旧操作は未検証。
- 2026-10-12: 全Kotlinソース・登録定義・既定設定・ビルド・READMEを照合。カタログ全1968イベントと同梱5効果音のバイナリも解析した。ゲーム内確認は未実施。利用者別の説明はこの3文書を入口とする。
- 2026-10-12: READMEの旧通知名 `oyasaimusic.newsong.notify`、ポイントのコマンド送信、設定可能な視聴完了率、reloadで再生を再構築しない旨を、現行の権限・API・80%固定・エンジン停止へ訂正した。README自体は今回の変更対象外。
- 2026-10-12: このフォルダには既存資料・付属仕様はなかった。READMEが参照する `docs/OMMT_PLUGIN_MESSAGE_PROTOCOL_V1.md` とpack builderは、このチェックアウトで実体が見つからないため有効なリンクとして転載しない。旧設計書名へのソースコメントだけでは仕様確定の根拠にしない。

## 2026-10-25 経済APIの統合

経済連携は `io.oyasai.economy.api.OyasaiEconomyApi` を ServicesManager から取得する。金額はLongで、通貨IDを引数に渡す。円とトークンに別のAPIサービスは使わない。参照は既存口座だけを扱い、APIによる口座の自動作成はない。詳細は [OyasaiEconomy](../oyasai-economy/PROJECT.md) を参照。
