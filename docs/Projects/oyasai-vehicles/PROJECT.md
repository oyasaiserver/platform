---
title: "OyasaiVehicles — 車両ビルダー"
status: active
source: plugins/OyasaiVehicles/（コードから作成。レビュー指摘をコードと照合済み。ゲーム内での確認は未実施）
source_of_truth: "plugins/OyasaiVehicles/"
related_paths:
  - packages/oyasai-plugins.nix
  - packages/oyasai-minecraft-main.nix
project_kind: plugin
runtime_kind: paper-plugin
minecraft_related: true
last_validated: "2026-10-13"
---

# OyasaiVehicles

CarBuilder2 と AircraftBuilder で車両・航空機を作成、試乗、購入する Paper プラグインです。MileagePoint と TimeAttack も同梱します。

- 使い方: [プレイヤー向け](player.md) / [運営向け](https://github.com/oyasaiserver/docs/blob/main/Projects/oyasai-vehicles/operator.md)

## AI 作業入口

| 項目 | 内容 |
|---|---|
| 実装の正本 | `plugins/OyasaiVehicles/` |
| 主要コード | `OyasaiVehicles.kt`（起動・登録）、`VehicleMenuCommand.kt`・`VehicleGarageService.kt`（共通 UI・ガレージ）、`anybuilder/carbuilder2/`・`anybuilder/aircraftbuilder/`（ビルダー、イベント、走行）、`anybuilder/runtime/`（共通エンティティ）、`milepoint/`・`race/TimeAttackCommand.kt` |
| テスト | `src/test/kotlin/io/oyasai/anybuilder/`。schematic の読み書き、保存失敗時の扱い、車両の索引、表示切替、パック生成などを検証します |
| ビルド | `nix develop --command gradle :plugins:OyasaiVehicles:build`（`OyasaiVehicles.jar`） |
| Nix package | `packages/oyasai-plugins.nix` の `passthru` が `oyasaivehicles` を公開します。`packages/oyasai-minecraft-main.nix` は同名プラグインを選択します。 |

## 技術仕様

### 構成

- `plugin.yml` の名前は `OyasaiVehicles`、メインクラスは `io.oyasai.OyasaiVehicles`、API 宣言は `1.21.8`。コマンドは `/realvehicle` (`rvmenu`)、`/carbuilder2` (`cbmenu`)、`/aircraftbuilder` (`acmenu`)、`/milepoint`、`/timeattack` (`ta`) です。
- `onEnable` で標準設定を用意し、`Tools` を初期化して設定・カスタム頭アイテムを読み込みます。共通コマンド、ガレージ、ポイント、GUI listener、各ビルダーのコマンド・イベントを登録し、車両キャッシュ、ポイント、パケット処理を開始します。
- CarBuilder2 と AircraftBuilder は車両ごとの YAML と schematic を読み、物理判定用の不可視 ArmorStand、表示基準の BlockDisplay、座席用 BlockDisplay + Interaction、表示用 Display（BlockDisplay またはリソースパック有効時の ItemDisplay）を組み立てます。表示エンティティは浅い乗客木（1ノード最大12子）で連結します。車両ごとに BossBar と 1 tick 周期の走行タスクを持ちます。
- `EntityRuntime` は運転者の WASD 入力、速度・旋回、座席・表示位置を更新します。`MileageTracker` は乗車中の距離を計測し、車両終了・降車などの精算時にポイントへ加算します。
- `TimeAttackCommand` はコマンドブロックから近くの CarBuilder2 車両と運転者を探し、開始・区間・周回・ゴールを処理します。プレイヤーからは自己ベスト表示を受け付けます。

### 主要な処理の流れ

1. プレイヤーがビルダーメニューで購入すると、`MileagePoint.payment` が 100 ポイントを引き、性能値を item lore に持つ `HOPPER_MINECART` を渡します。購入アイテムは CarBuilder2 が CustomModelData 10831、AircraftBuilder が 20831 で識別します。試乗はアイテム購入を経由せず、標準の試乗アイテムから車両を作ります。
2. 購入アイテムをメインハンドに持ってブロック上面を右クリックすると、ride 権限、アイテム識別、車両データの存在、購入車両数などを確認してスポーンします。成功時だけアイテムを消費します。車両データが見つからない場合はスポーンされず、通常は専用エラーメッセージもありません。
3. 空席の座席を右クリックすると権限確認後に搭乗します。停止に近いときの自動搭乗では権限を確認しません。座席0がなければ運転者を取得できません。運転席に乗ると tick タスクが始まり、走行物理、表示、音、ライト、BossBar を更新します。乗客パケットは NMS の `ClientboundSetPassengersPacket` を用いて追従させます。
4. プレイヤー退出では、その時点で搭乗中の車両の summoner が退出者と一致する場合だけ車両を終了します。降車済みの召喚者・他人の車両の乗客の退出は終了条件になりません。車両 ArmorStand のチャンクアンロード・停止処理などでも終了します。所有者がいる場合、アイテムをオンライン所有者のインベントリへ返し、満杯ならガレージへ送ります。所有者のない試乗車両には購入アイテムを返しません。

### 経路ごとの利用・返却条件

- `VehicleMenuCommand.kt` の `/realvehicle` からビルダー GUI を開く経路には `use` 判定がない。両ビルダー GUI の購入・性能カスタムも判定しない。GUI 試乗は `performCommand` で試乗コマンドへ渡すため乗車権限判定を受ける。直接コマンドと GUI の利用条件を同一視しない。
- `BuilderSpawnCommon.kt` は owner が null の場合だけ召喚者ごとの前回試乗を終了し、次の試乗を記録する。車・飛行機の履歴は別。
- 車の `machineset` は対象省略なら owner=null、召喚者=送信者。対象名・方角指定では対象者を owner と summoner の両方にする。6台制限を確認せず、試乗置換にも入らず、終了時には性能設定済みアイテムを返す（`CarBuilder2CommandAdmin.kt`、`EntityLifecycleCommon.kt`）。
- 飛行機の `machineset` は対象指定でも owner=null。対象省略では spawnPlayer も null のため `AircraftBuilderSpawn.spawn` が false を返すが、コマンドは成功表示を送る（`AirCraftBuilderCommandActions.kt`）。

### モデル変換・表示制御

- `SchematicToData.kt` は同じ BlockData の連続ブロックを直方体へ圧縮する。`cullHidden = true` 時は外気からの 6 近傍到達判定で完全に隠れた直方体を除外し、6 通りの軸拡張順から最小のものを採用する。
- CarBuilder2 の表示には視界外カリング用の `displayWidth` / `displayHeight` と、部品サイズに応じた距離別 `viewRange` を設定する。`optimized` モードの車体旋回は `BlockDisplay` / `ItemDisplay` のエンティティ回転（`setRotation`）と補間（`teleportDuration = 2`、パックなし大型表示は 4 tick 周期・`teleportDuration = 4`）で更新する。
- `config.yml` の `carResourcePack.enabled`（既定 `false`）を有効化すると、CarBuilder2 および AircraftBuilder の各車両を非同期かつ車種単位キャッシュ付きで 26.3 形式（`min_format: [97, 0]`）のリソースパック ZIP へ焼き込み、数個の `ItemDisplay`（CarBuilder2 は通常・ライト・ブレーキ・左右ウインカー層と車輪・格納式ライト、AircraftBuilder は単一モデル）として表示できる。パック未適用プレイヤー・統合版（`bedrockPrefix` 該当）・未対応ブロック・未反映の新規保存車両は自動で `BlockDisplay` へフォールバックし、パック未適用者が離れたらフォールバック表示を破棄する。既存車両もパック読込完了後に自動で `ItemDisplay` へ切り替わる。`/realvehicle admin pack [status|rebuild|send|on|off]` で確認・再構築・配布・切替が可能。
- 車の表示設定は `/realvehicle` の「車の表示設定」または `/realvehicle display [standard|full|pack]` で本人が変更する。`CarDisplaySetting.yml` に UUID ごとに記録し、起動時に読み込み、変更ごとに別スレッドで一時ファイルを書いて原子的に差し替える。保存失敗時は次の変更で全員分の最新設定を書き直し、停止時にも未保存分を再試行する。停止時の待機は最大5秒で、保存先の障害が続く場合や時間切れでは最新の変更が失われ得る。未設定・不明な値は標準。
- パックの配布は手動の `admin pack send`、参加時の `autoSendOnJoin`、再構築時の `autoPushOnRebuild` とも、リソースパックを選択した Java 版だけが対象。パック機能が無効、配布 URL が未設定、生成待ち、統合版の場合は選択不可。読み込み成功と車両モデルの一致を確認するまで標準で表示し、拒否・失敗しても選択内容は保持する。選択を戻すと既存車両の表示も切り替わり、以後配布しない。パックは航空機と共通で、距離判定は車のみ。
- 標準では車ごとに周囲 64 ブロックのプレイヤーを生成時と定期処理（初回 20 tick 後、以降 10 tick ごと）で調べる。設定変更とパックの応答時にも再判定する。表示範囲、詳細度、切替後の再判定はすべて車体の基準位置からの3次元距離を使う。切替先を先に表示し、乗客情報を直後と次の tick に送り、3 tick 後に旧表示を隠す。乗員は全部品。ほかの人は近くでも中くらいで表示し、離れると `fallbackDisplay.far`（既定40）以上で簡略表示、近づくと `near`（既定32）以下で中くらいに戻す。`0 < near < far ≤ 64` 以外では既定値を使う。
- `fallbackDisplay.mode`（既定 `compact`）と `/realvehicle admin fallback [full|medium|compact|lite|status]` で標準の表示を指定する。計測用の `medium` は近距離・遠距離も中くらいに固定する（乗員を除く）。`compact` で通常の距離判定に戻す。コマンドの指定は次回の判定から反映し、設定再読込で解除する。
- 中くらいでは上下・左右・前後から見える面積の大きい部品と輪郭、ガラス、灯火を元の位置と素材で残す。幅より低く前後に長い車は側面の開口部上の柱を、高く長い車は中間の床とその下の天井を優先して残す。通常の車輪は最大12個の箱で近似し、中心部に別素材があればスポークを付ける。斜めから見た細部、車内、車輪の模様は省略されることがある。`compact` と `lite` は車体を粗い格子にまとめ、窓と灯火を優先し、複雑な車輪を最大 4 箱で近似する。箱の結合後に、上下・左右・前後の各方向から最初に当たるブロックの投票で外板の素材を選ぶ。窓と灯火は塗り替えず、外から見えない箱は従来の代表素材を使う。細部の色や輪郭は変わる。`full` は簡略化を止める。個人設定の「くっきり」は距離によらず従来の全部品表示。
- 表示ごとに非公開の乗客木を作り、各プレイヤーには必要な木だけを公開する。最後の利用者が離れた表示は部品、姿勢、灯火、通信対象 ID をまとめて除去する。座席、当たり判定、車輪の配置、操作状態は共通で維持する。
- `CarBuilder2Schematic.kt` の車体保存では、スケルトン頭から Wheel、ゾンビ頭から Wheel2、クリーパー頭から HeadLight の offset を生成する（壁付きも対象）。マーカーが存在する種類の offset を全置換し、不在の種類は残す。`CarBuilder2BaseData.kt` の車体読込ではこれらの頭を表示データから除外する。
- 車の `save [size]` は車体マーカーの offset 計算に使い、設定の Size を変更しない。`vehicleSizeLimit` は両ビルダーの `size` コマンドの上側だけを制限し、0・負数を拒否せず、スポーン時にもサイズを検証しない。飛行機の保存時 size は未使用。
- `CarBuilder2SpawnGeometry.kt` は offset のXが負のパーツを左右反転する。位置を `-x - scale.x` とし、Directional・Rotatable の東西と MultipleFacing の東西面を入れ替える。Wheel・Wheel2・HeadLight に使う。
- `CarBuilder2EntityDataParticles.kt` は素材で表示用途を判定する。ライトは3種の FROGLIGHT、LANTERN、SOUL_LANTERN、SEA_LANTERN、END_ROD。車体だけで判定するブレーキは REDSTONE_BLOCK、RED_NETHER_BRICKS とその SLAB/STAIRS、CHISELED_NETHER_BRICKS。ウインカーは ORANGE/YELLOW の TERRACOTTA・SHULKER_BOX で、ローカルXが0以上なら左、それ以外は右。
- イベントモードは通常の明るさ更新、車輪アニメーション、前方 LIGHT ブロック更新を抑止する。走行・音・煙・ライト素材・ブレーキ・ウインカーなどの処理は続く（各 controller / presentation）。
- 管理者は `/realvehicle admin rotation [optimized|legacy|smooth|reset]` で表示更新を比較できる。既定の `optimized` は車体の向きと傾き、車輪の回転と操舵、格納式ライトの角度などが変わったときだけ該当部品を更新する。操舵だけなら前輪のみ更新する。灯火の明るさと前方の光源ブロックも差分を反映し、障害物は毎 tick 調べる。飛行機の変換は legacy と同じ。
- `legacy` は毎 tick 変換を書き込む。どちらも角度の精度と更新周期は同じで、変換が同じなら通常はメタデータが送信されない。`smooth` は変換が変わった表示に `interpolationDelay = 0` も送り、2 tick で補間する。方式は全車両共通で再起動時に既定へ戻る。車体・座席の UUID は車両の登録時に索引へ追加し、撤去時に削除する。
- 方式の変更と `reset` で計測を開始し直し、引数なしで走行ループの平均時間と表示メタデータの送信数・概算 KB/秒・間引き数を確認できる。送信量は受信者全員の合計で、変換や明るさの値、項目とパケットのヘッダーを圧縮前のサイズで概算する。初期表示の名前など可変長の値は簡略化しており、移動・乗客・音などは含まない。
- `NmsMetadataFilterService.kt` は登録済み displayEntityIds のメタデータだけを対象とする。4 tick 周期の packetTick（0〜3）に対し、Ultra は間引きなし、High は3、Medium は偶数、Low は0以外で間引く。空の更新と先頭の属性 ID が2の更新は通す。Bundle 内も同じ条件で判定し、除外がなければ元の Bundle を送る。

### 走行・計測条件

- 飛行機の coastFriction・turnFriction・brakeMultiplier は `VehicleBalanceSettings.kt` で読み込むだけで飛行処理から未参照。`AirCraftVehicle.kt`・`AirVehicle.kt` は固定値・固定式を使う。車の carTurnFriction は `CarVariants.kt` の Normal / Normal_Race だけが参照する。
- MT車の停止中のS入力は後退しない。RへシフトダウンしてWで後退する。クルーズ切替は前進速度0.05以上で、S系の入力で解除する（`CarVehicle.kt`）。飛行機のホットバー5は `(speed.z + 0.5) * -0.005` に速度依存の下降処理も加わるため高度固定ではない（`AircraftBuilderPhysics.kt`）。
- `MileageTracker` の乗車分の精算は運転者 `floor(距離 / 250 × 2)`、同乗者 `floor(距離 / 250)`。両ビルダーが係数1.0で開始する。端数ポイントは持ち越さず、累計距離は別に加算する。ワールド変更と1tickで16m超の移動は距離に加算しない。
- `TimeAttackCommand.kt` の `start N` は開始時刻を1個記録し、`sector 1`〜`sector N` と最後のゴールでN+1区間を計測する。finish は開始時のNを使用し、goal引数は完走判定に使わない。lap は finish の失敗後も再開始を試み、時刻が1個だけの場合は再開始不可。性能コスト変更で TimeData を作り直す。
- コスト区分は0〜50が CP:50、51〜100が CP:100、101〜9999が `(cost / 100 + 1) * 100`（200なら CP:300）。範囲外は CP:Minus。保存できても CP:Minus と自己ベスト表示一覧外の区分は表示されない。コース設置手順は [運営向け](https://github.com/oyasaiserver/docs/blob/main/Projects/oyasai-vehicles/operator.md#タイムアタック計測) を参照。

### データ形式と永続化

- 永続データはプラグインのデータフォルダにある YAML と Sponge v3 schematic です。SQLite、外部経済 DB、データ版番号、専用移行処理はありません。
- ビルダーの設定・schematic:
  - `CarBuilder2/<name>/<name>.yml` と `<name>_body.schem` / `<name>_wheel.schem` / `<name>_wheel2.schem` / `<name>_headlight.schem`
  - `AircraftBuilder/<name>/<name>.yml` と `<name>.schem`
  - YAML は owner UUID、サイズ、offset、座席、CarBuilder2 の音・ばね値などを保持します。各既定値は [運営向け資料](https://github.com/oyasaiserver/docs/blob/main/Projects/oyasai-vehicles/operator.md#車両ごとの設定) を参照。
- `VehicleGarage/<UUID>.yml` は `ItemSize` と 1 始まりのスロット番号に Bukkit の ItemStack を保存します。初期サイズは 54。
- `MileagePoint/<UUID>.yml` は `NowPoint`、`Mileage`、`FirstBonus` を保持します。未設定の `FirstBonus` は false として扱い、ログイン時に初回 1,000 ポイントを付与して true にします。同ファイルに `CarSmoke` の色も保存します。
- `NetworkModeSetting.yml` は UUID ごとの表示更新モード番号を保持し、初期値は 0 (`Ultra`) です。`TimeAttackData/<circuit>/<UUID>.yml` は `CP:<区分>.BEST.Time` と `BEST.Day` を保存します。
- 車両アイテムの種類・性能は CustomModelData と lore で識別されます。表示名に持ち主の名前が入る場合がありますが、スポーン処理はその名前を所有権確認に使いません。購入品の所有者は、スポーン時に使ったプレイヤーになります。
- 通常のポイント増減・購入・カスタム支払いは即時保存せず、退出・停止時に残高と累計距離を保存する。初回ボーナスは参加時に即時保存。ガレージは GUI 終了・退出・停止で保存し、オンライン所有者への自動返却はメモリのみ、オフライン返却は即時保存。ネットワーク設定は停止時だけ保存する。強制停止では未保存の支払い・距離・返却品・モード変更が失われ得る（`MileagePoint.kt`、`VehicleGarageService.kt`、`VehicleMenuCommand.kt`）。
- `CustomYaml.save()` は `IOException` をログに出しますが失敗結果を返しません。呼び出し側で成功メッセージやメモリ更新が続く場合があります。

### 同期・非同期

- GUI、Bukkit イベント、走行タスク、距離計測、パケット tick カウンターは Bukkit scheduler の同期タスクで動きます。走行・距離計測の主な周期は 1 tick、座席への自動搭乗確認は 10 tick ごとです。
- 車両キャッシュ再読込は専用 `Thread` でフォルダと schematic を読み、完了時に scheduler 経由でメインスレッド上のキャッシュを差し替えます。管理コマンドの戻り値は「開始しました」で、完了を待ちません。既存車両の `val baseData` は交換せず、表示エンティティも再生成しません。変更を反映するには車両を終了し、再読込完了後に出し直します（`BaseVehicleEntityList.kt`、両 EntityData）。
- ビルダーの保存コマンドは WorldEdit clipboard を `.schem` へ同期的に書いた後、schematic 読み直しを非同期タスクで行います。完了時にメインスレッドで owner/config を保存し、プレイヤーへ結果を返します。`.schem` は一時ファイルに書き終えてから置き換えます。書込・読み直し・完了処理の例外はログに出し、本人へ失敗を伝えて busy を解除します。clipboard が空のときは保存も読み直しもしません。
- プレイヤー接続のパケット channel への handler 追加・削除は Netty event loop 上で実行します。送信済み `ClientboundSetEntityDataPacket` と Bundle 内の同 packet をモード別にフィルタします。

### イベント

- `PlayerJoinEvent` / `PlayerQuitEvent`: ガレージ・ポイント・煙色の読み書き、搭乗中車両の退出、パケット handler の追加・削除。
- `PlayerInteractEvent` / `PlayerInteractAtEntityEvent`: 購入アイテムからのスポーン、車両の座席への搭乗。
- `EntityDamageEvent`: 車両 ArmorStand への攻撃をキャンセルします。CarBuilder2 / AircraftBuilder とも空の運転席への `ENTITY_ATTACK` は車両終了の契機になります。搭乗者の落下・窒息ダメージも共通 listener でキャンセルします。
- `EntitiesUnloadEvent`: 対象車両 ArmorStand のチャンク unload を車両終了として扱います。
- `InventoryClickEvent` / `InventoryDragEvent`: OyasaiVehicles のメニューとガレージの操作を制御します。
- TimeAttack はイベント listener ではなく、コマンドブロックから呼ばれる CommandExecutor として動作します。

### 外部 API・依存

- ビルドは Paperweight Userdev の Purpur development bundle、Kotlin stdlib、FAWE Bukkit API (`compileOnly`) を使います。配備用 JAR の Kotlin はルートの `build.gradle.kts` の設定で relocate します。plugin.yml は `FastAsyncWorldEdit` を `softdepend` として宣言します。
- schematic の保存・読込で WorldEdit API を使います。`WorldEdit.getInstance()` が null の場合にロードの警告・保存の `WorldEdit読み込み失敗` を表示します。WorldEdit クラス自体がない場合のクラス解決エラーは捕捉しておらず、未導入時の警告到達は保証されません。
- CraftBukkit/NMS の `CraftPlayer`、`CraftWorld`、Netty、Minecraft packet を直接使用します。車両の搭乗者同期、ArmorStand の bounding box、表示 packet 制御が対象です。
- OyasaiEconomy などの経済 API や公開 Java API は使いません。ポイント処理は同梱の `MileagePoint` に閉じています。

### テストが保証する範囲

表示関連のテストでは、車体と座席の索引、乗客木の構造、姿勢の更新判定、距離と乗車状態による表示選択、簡略化、パック用モデル生成、配布対象の判定を確認します。実際のクライアントでの見え方やパックの受信は対象外です。

`SchematicToDataTest` は schematic からのエンティティ除去、`BuilderSchematicTest` は書込失敗時に前の `.schem` を残すこと、`BuilderCommandBaseTest` は保存失敗後も次の保存を受け付けることを確認します。コマンド権限、購入、WorldEdit からの実際の保存、YAML の失敗、車両物理、イベント、チャンク unload、NMS packet の動作はいずれもテストで保証されていません。ビルドが通ることと実ゲームでの動作確認は別です。

### 既知の制限

- `totalEntityLimit` は設定キー名をそのまま権限名として `hasPermission` で調べます。同梱 `default: 1000` は既定上限として特別扱いされず、どの設定キーにも権限一致しない場合は 0 を返します。スポーン対象プレイヤーが OP の場合はこの上限判定を迂回します。
- `Body.Rotate` は AircraftBuilder の情報表示・設定 getter/setter に存在しますが、現行コードでは車体スポーン処理から参照されません。
- `/realvehicle admin reload vehicles` は非同期でキャッシュを差し替えます。読み込み失敗、同時編集・削除との競合を示す利用者向け完了状態はありません。
- YAML 保存失敗はログのみで、ゲーム内処理を巻き戻しません。ビルダーの busy はプレイヤー UUID 単位で、保存中は別の車両名でも保存できません。
- `/cbmenu <name>` / `/acmenu <name>` の試乗 helper はスポーン関数の成否にかかわらず成功文言を送るため、設計上限メッセージと成功文言が同時に見える場合があります。
- 総合メニューには「統合版は非対応」と表示します。実機での互換性確認は未実施です。
- 本資料と他の既存付属資料の調査時点で、車両プロジェクトの別仕様書は見つかっていません。個人用の試作・退避・未整理ログを公開資料へ混在させないでください。

## 判断の記録

- 2026-10-13: 外部レビューの修正・追記要求を該当コードと呼び出し元で照合し、権限の経路差、返却・保存条件、未参照設定、制作・計測条件を3文書へ反映した。静的確認であり、ゲーム内操作、強制停止による復旧、WorldEdit未導入時の実際の例外、NMSのバージョン互換性は未確認。
