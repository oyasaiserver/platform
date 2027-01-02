---
title: "OyasaiGames — ゲーム・武器統合プラグイン"
category: platform
status: active
source: plugins/OyasaiGames/（コードから作成。ゲーム内での確認は未実施）
source_of_truth: "plugins/OyasaiGames/"
related_paths:
  - plugins/OyasaiGames/README.md
  - plugins/OyasaiGames/src/main/resources/plugin.yml
  - plugins/OyasaiGames/build.gradle.kts
  - plugins/OyasaiGames/LICENSE-TNTRUN.txt
  - packages/oyasai-plugins.nix
project_kind: plugin
runtime_kind: paper-plugin
minecraft_related: true
last_validated: "2026-10-13"
agent_task: null
---

# OyasaiGames

OyasaiGames は、ミニゲーム・武器・生活アイテムをまとめた Bukkit/Paper 系プラグインです。ユーザー向けの手順は [player.md](player.md)、権限・設定・運用時の復旧は [operator.md](https://github.com/oyasaiserver/docs/blob/main/Projects/oyasai-games/operator.md) を参照してください。

## AI 作業入口

| 項目 | 内容 |
|---|---|
| 実装の正本 | `plugins/OyasaiGames/`。プラグイン記述子は `src/main/resources/plugin.yml`（`paper-plugin.yml` はありません） |
| 主要コード | 起動・再読み込み: `src/main/java/icu/oyasai/games/OyasaiGamesPlugin.java`。各機能: `src/main/kotlin/icu/oyasai/games/`。ルーレット: `src/main/java/icu/oyasai/games/roulette/` |
| Dice | 入口: `dice/DiceModule.kt`。操作の受付: `DiceListener.kt`、投擲と通知の設定: `DiceManager.kt`、まとめて投げた分の結果・回収: `DiceGroup.kt`、1個の状態と出目: `DiceInstance.kt`、転がり方と接地: `DicePhysics.kt`、頭上の表示とクリック判定: `DiceDisplays.kt`、設定画面の配置: `DiceMenuGui.kt`、設定画面の項目: `DiceMenuItems.kt` |
| PvP | 入口・登録・設定読込・試合管理: `pvp/PvpModule.kt`。コマンド: `PvpCommands.kt`、参加・装備: `PvpJoin.kt`、進行: `PvpMatchFlow.kt` / `PvpMatchState.kt`、参加者イベント: `PvpParticipantEvents.kt`、地形イベント: `PvpTerrainEvents.kt`、退出・精算・復旧: `PvpSettlement.kt`、設定キー: `PvpConfigKeys.kt` |
| TNTRun | 入口・登録・設定読込・試合管理: `tntrun/TntrunModule.kt`。参加・退出: `TntrunParticipation.kt`、進行: `TntrunMatchFlow.kt` / `TntrunState.kt`、イベント: `TntrunEvents.kt`、表示: `TntrunDisplay.kt`、ショップ: `TntrunShop.kt`、設定キー: `TntrunConfigKeys.kt` |
| Weapons | 入口・登録・再読込: `weapons/WeaponsModule.kt`。戦闘の共通処理: `WeaponCombat.kt` / `WeaponCombatRules.kt`、射撃: `WeaponFiring.kt`、弾道: `WeaponProjectiles.kt`、再装填: `WeaponReload.kt`。効果の状態とイベント: `WeaponEffects.kt`、命中と追加効果: `WeaponHits.kt`、爆発・空爆・分裂弾: `WeaponExplosions.kt`、音・粒子・ポーション・花火・文: `WeaponFeedback.kt`、効果の設定値の読み取り: `WeaponEffectValues.kt`。設置物の状態とイベント: `WeaponDevices.kt`、設定値の読み取り: `WeaponDeviceInfo.kt`、保存と復元: `WeaponDeviceJournal.kt`、遠隔爆弾: `WeaponRemotes.kt`、投げる爆弾: `WeaponItemBombs.kt`、地雷: `WeaponMines.kt`、罠: `WeaponTraps.kt`、盾: `WeaponShield.kt`、看板の店: `WeaponShops.kt` |
| テスト | `src/test/`。設定、ルール、データ形式・復旧補助、武器定義などの単体テスト。実行: `gradle :plugins:OyasaiGames:test` |
| ビルド | `nix develop --command gradle :plugins:OyasaiGames:build`。ルートの `build` は `shadowJar` を含む |
| Nix package | `packages/oyasai-plugins.nix` がプラグイン JAR を集約し、派生属性 `oyasaigames` を公開する。出力名は `OyasaiGames.jar` |

## 技術仕様

### 構成と起動

- Java はプラグイン本体、共通メニュー、ルーレットを実装します。Kotlin は BedWars、Dice、HeadHunt、肝試し、PvP、Slot、Planetarium、Tank、Timer、TNTRun、Toys、Weapons の機能を実装します。
- 起動時に `config.yml` を保存・読み込み、機能を初期化します。`games.headhunt.enabled`・`games.slot.enabled`・`games.weapons.enabled`・`games.pvp.enabled`・`games.tntrun.enabled`・`games.roulette.enabled`・`games.timer.enabled`・`games.planetarium.enabled` は同梱既定で有効、`games.bedwars.enabled` と `games.tank.enabled` は無効です。肝試しは `games.kimodameshi.enabled` が未設定でも有効です。
- 初期化順は `OyasaiGamesPlugin.onEnable` が正本です。各機能は外部プラグインとの競合や依存を個別に確認します。肝試しの初期化で SQLite の読み込みなどに失敗すると、肝試しを停止して例外を記録し、後続の初期化を続けます。読み込み途中で停止しても、不完全な進行状態を保存しません。
- `/games reload` はルート設定を読み直します。Slot と Weapons を再設定し、PvP・BedWars・TNTRun を停止して再初期化し、ルーレット設定と候補を再読込します。HeadHunt・Dice・肝試し・Toys・プラネタリウムは再初期化しません。起動時に無効だったルーレットを再有効化する用途にも使えません。Timer は動いているカウントダウンを止めずに `timer:` の設定だけ読み直します。

### 主要処理の流れ

- **ルーレット:** GUI で抽選条件を選択し、材料候補を分類してランダム抽選します。結果は Bukkit スケジューラーで順次表示します。選択内容、実行中タスク、完了後の待ち時間はメモリ上にあります。
- **Dice:** アイテムに種類・個数と公開/非公開の真偽値を保持します。公開チャットの通知範囲は同ワールドの周囲30ブロック固定です。チャージ操作後に表示エンティティを動かし、停止・回収・時間切れで所有者へ返却します。結果は物理的な出目からではなく、停止時に乱数で決めます。
- **HeadHunt:** 宝HEADの配置を登録・検証し、ブロックの TileState に宝UUIDを保存します。開始時に宝と参加チームを検証し、ゲーム中の発見状況をメモリで管理します。
- **Tank（試作）:** `tank/`。実車 36 種（第二次大戦の `light` M24 チャーフィー、`sherman` M4A3(75)W シャーマン、`t34` T-34-85、`medium` パンターG型、`heavy` ティーガーI、`pz3` III号戦車 N型、`hago` 九五式軽戦車 ハ号、`chiha` 九七式中戦車 チハ（新砲塔）、戦後の `type90` 90式戦車、`type10` 10式戦車。ほかに下の「追加の 13 車種」「追加の 12 車種」「四式中戦車 チト」と、`heavy` と同じ諸元で見た目だけ違う `tiger`）を、1 ブロック = 1 m・1 秒 = 20 tick で再現する。諸元は `TankSpecs.kt` の車種表（参照は `TankRules.SPECS`）。見た目は、サーバーの `plugins/OyasaiGames/tank-models/<車種>.json` があればそれ（`TankModels.load`）、なければ組み込みの簡易モデル（`TankModels.create`、40 枚以内）。どちらも表示 1 枚ごとに「グループ（車体・砲塔・砲身）＋グループの原点からの変換行列」を持つ。透明な ItemDisplay を土台にして、運転手と全表示をその乗客にし、毎 tick は土台だけを動かす（BDEngine と同じ作り。乗客はクライアント側で付いてくる）。向きは各表示の変換行列（`setTransformationMatrix`）にし、変わった tick だけ送る。モデルファイルは `plugins/OyasaiGames/tools/bdengine_tank.py` で BDEngine の書き出し（datapack の `create.mcfunction`）から作る。部品を形から車体・砲塔・砲身に分け、実車の車体長へ等倍で合わせる。`--spin` で指定した部品（転輪）には `spin` が付き、箱の中心を通る横向きの軸まわりに、すべて同じ角度で回る（最高速で `tank.wheel-rpm`、既定 280 rpm、速さに比例。`/tank rpm <数>` で変えて config に残す）。回る部品はブロックのアイテムの ItemDisplay で出す。BlockDisplay は箱の角が原点なので、中心まわりに回すと平行移動が円を描き、クライアントの補間（平行移動は直線、回転は球面）で軸から外れて揺れる。ItemDisplay は中心が原点なので平行移動が変わらない。1 tick に 180 度を超えると補間が逆向きに回って見える（最高速で約 590 rpm）。分け方は推定なので `--preview` の色分け図で確かめる。砲塔の回転中心は上のほうの部品の広がりから推定するので、対空機銃などが片側に付く車種では `--pivot`（砲塔の中心、y は車体の上面）と `--gun-root`（砲身の付け根）を元のファイルの座標で渡す。渡したときは車体の長さ・砲口・座席の高さも番号で指定した分類から測る。`--gun-tilt` は上を向いた砲身を水平へ戻し、`--coax` は同軸機銃の銃口を指定する。モデルの著作物はリポジトリに入れない。毎 tick `Tank.tick` が運転手の `currentInput`（WASD）から速度（最高速・出力重量比の加速）と車体の向きを更新し、砲塔は視線へ実車の旋回速度で向かい、砲身は俯仰の範囲で視線に追従する。表示の補間は `teleportDuration`・`interpolationDuration`（2 tick）。左クリックで主砲（実車の装填時間・搭載弾数）。運転手の目は砲より上にあるので、主砲・機銃とも、目から砲の向きに見た先（400 m まで、ブロック・生き物・戦車の最も近い所）へ砲口から向けて撃つ（砲塔が視線に追いついていればクロスヘアの先）。砲弾は実際の弾速で飛び、弧が見えるよう実物の 10 倍の重力（98.1 m/s²、ゲーム上の値）で落ち、1 tick ごとに `rayTraceBlocks`・`rayTraceEntities`（生き物。戦車の運転手は除く）と、戦車ごとの 4 つの箱（`TankRules.hitBoxes`：車体・左右の履帯は車体の向き、砲塔は砲塔の向きに回す）で当たりを判定し、最も近い箱を採る（`Tank.hitTest`）。箱ごとに装甲厚（砲塔は `turretArmor`、履帯は車体の側面と同じ）を持ち、前・後・横・上の面で判定する。車体は上面（砲塔の回転中心の高さ）まで、履帯はその 7 割の高さまで。壁・地形の衝突は、車体と履帯の箱を車体の向きに回し、ブロックの当たり判定（`collisionShape`）と分離軸判定で調べる（`TankRules.overlapsXZ`）。回るとめり込むときは回らない。段差の乗り越え（1 ブロック）は以前のまま。表示（ブロックディスプレイ）ごとの判定は、重く、小さな飾りが引っかかるのでしない。生き物に直撃すると、戦車の貫通と同じダメージを与える。地形・生き物への着弾ではブロックを壊さない爆発（`createExplosion`、強さは口径に比例し 75mm で 2、TNT は 4）で周りにもダメージを与える。戦車への命中では爆発させず、装甲の計算だけにする。当たった面（正面・側面・背面・上面）の装甲を、正面の傾斜と入射角で実質の厚さにし、距離で減る貫通力と比べて貫通・非貫通・跳弾（法線から 70 度超）を決める。貫通したときだけ耐久（100）が減る。砲弾は毎 tick 飛んだ線分に橙色の光点（1 m ごと）と煙（2 m ごと）を出し、着弾で口径に比例した爆発（地形なら破片、貫通なら火花）を出す。粒子は遠くからも見えるよう強制表示。エンジン音は OyasaiVehicles の CarBuilder2 の標準の音と同じ式で毎 tick 鳴らし、回転数の代わりに最高速に対する速さの割合を使う。右クリック長押しで同軸機銃（実車の毎分発射数、射程 400、即着）。生き物に当たるとダメージ 4、戦車には効かず止まる。右クリックは手に物を持たないとサーバーへ届かないため、乗っている間はホットバーの空き枠に操縦用の棒（PDC `tank_control`）を置いて持たせ、降りると取り除く。持ち替え・落とす・動かすは止め、参加時に残りを取り除く。運転手が座席から外れる（Shift・退出・死亡）と戦車を消す。表示は `isPersistent=false` で、停止時にも消す。`/tank clear` は試合外の戦車が対象。
- **PvP・BedWars・TNTRun・戦車バトル:** 参加前に PlayerStore が持ち物とプレイヤー状態を YAML に退避します。退出・死亡・再接続時に復元します。PvP/BedWars の地形記録と PvPEconomy の決済台帳は各モジュールで共有します。
- **Slot:** 抽選前に料金と受取可能枠を確認し、決済段階をファイルへ保存してから賞品処理を進めます。起動時の再試行対象と、結果不明として止める段階は `SlotPayment.kt` が定義します。
- **Weapons:** `weapons/` の YAML 定義を読み、武器・弾薬・装置状態をアイテム PDC やデータファイルに保持します。射撃、再装填、爆発などはイベントとスケジュール処理で実行します。有効な定義が0件なら起動失敗、再読込失敗後は武器処理が停止したままです。3武器のID別固定上書きは `WeaponObservedOverrides.kt` が定義し、`WeaponCombat.kt`・`WeaponFiring.kt`・`WeaponProjectiles.kt`・`WeaponReload.kt` が適用します。数値と運営上の注意は [operator.md](https://github.com/oyasaiserver/docs/blob/main/Projects/oyasai-games/operator.md) の武器節を参照。
- **肝試し:** 予約・役割・進行を管理し、SQLite にイベントポイント、参加者スナップショット、進行中状態を保存します。旧 Skript CSV から取り込むのは累計ポイントと名前のみです。

### 戦車の自動操縦（試作）

試合中は `TankBattleFleet` が `TankModule.spawnBot(at, spec, difficulty, style, team, id) { tank -> BotMission(destination, allies, enemies, waypoints) }` で 1 両ずつ登録する。戻り値は `Tank`。コールバックから毎 tick、`BotMission` に目的地（地面に接する車体底面の中心）、味方・敵の出撃中の車両、経由点を渡す。交代・試合終了時は車両と飛行中の砲弾を撤去する。`/tank dummy` は静止標的のまま。

車両ごとに任意の `waypoints: List<BotPoint>` を渡すと、指定順に道を分けられる。たとえば先発車には北の路地の交差点、別の車両には南の農道の入口を渡し、中央の車両では省略すると目的地へ直行する。同じ座標列を渡す間は進捗を保ち、列を変えると先頭からたどる。経由点の 4 ブロック以内に入るか、400 tick にわたって 0.5 ブロック以上近づけなければ次へ移る。戦闘時の退避・回り込みの間はこの時間を数えない。

- `TankPilot` は同期 tick で車両・地形・射線を調べ、`TankBot` の結果を人と同じ操作入力、砲塔の追従、装填・発射処理に渡す。他ワールドや未登録の車両を除き、敵味方の両方に含まれる場合は味方を優先する。経路探索と視界判定では未読込チャンクを遮蔽として扱う。
- `TankRoute` は進行方向を区別した 4 方向の重み付き A*。車幅の左右に 0.2 ブロックずつ、旋回時の外接円に 0.32 ブロックの余裕を取る。高さは実際の履帯の範囲で決め、1 ブロックまでの段差を越える。列の判定は探索ごとに再利用する。通れないブロックは 1 マス全体を占める近似なので、半ブロックなどの細部は実際の衝突判定と異なる。
- `TankNavigator` は 1 両あたり初回は 1 tick に最大 16 候補を 56 tick まで、以後は最大 10 候補を 104 tick まで調べる。探索器自体の上限は 2,048 候補。目的地が建物内にある場合や時間切れのときは、通れると確認した経路で近くまで進む。遠い目的地が前方にあるときは初手に直進を優先する。まだ先が長いときは旋回できる場所を優先して探し直す。
- 味方の向きと制動距離を見て減速し、旋回時は車体の四隅が通る範囲を空ける。対向時は車両 ID で譲る順を決める。進路を塞がれたら味方の現在位置を反映して迂回し、目的地まで 32 ブロック以内ならその場で空きを待てる。24 tick 動けない場合は後方の支えと味方を確認して下がる。同じ所で詰まるたびに後退時間を延ばし、最大 96 tick で打ち切る。
- `CAUTIOUS` は発砲後、後方や左右で射線が切れる場所を探し、見つからなければ短く後退する。`FLANKER` は視認した相手の横へ回り込む。どちらも目的地への移動に戻る。
- `TankGunner` は車体底面中心間の 3 次元距離で 256 ブロック以内、車体中央への視界が通る敵だけを捕捉する。見失うか敵が変わると反応待ちをやり直す。発射できるのは 150 ブロック以内。移動後にも砲塔・射程・砲身・射線と味方を確認し、自動操縦の外れ弾も砲口から 150 ブロックで打ち切る。

強さは登録時に `config.yml` の `tank.bot.<強さ>` から読む。未指定・範囲外なら項目ごとに下表の既定値を使う。

| 強さ | 発見後の待ち `reaction-ticks`（1〜1200） | 各軸のずれの上限 `error-degrees`（0.01〜45 度） | 弱点を狙う確率 `weak-spot-chance`（0〜1） |
|---|---:|---:|---:|
| `easy` | 36 | 3.0 | 0 |
| `normal` | 20 | 1.5 | 0.35 |
| `hard` | 10 | 0.6 | 0.8 |

`TankCityTest` は建物・通行止め・1 段の瓦礫を置いた 53×53 の街で、3 車種各 10 経路を独立に走らせる。1,800 tick 以内に目的地から 1.5 ブロック以内へ入れば到達とする。テスト結果の標準出力に、到達数と 10 両分の判断時間を記録する。走行中の計時には地形参照と経路探索を含め、車体の移動計算は含めない。別に 5 対 5 の固定配置で視界を常に通し、標的選択を含む判断を測る。どちらもサーバーの地形取得・レイ判定・描画・通信を含まず、実際の試合の負荷や混雑時の到達率は未確認。

### データ形式と永続化

データパスはプラグインのデータフォルダーからの相対パスです。以下のファイルは YAML、SQLite、またはワールド内 PDC を使います。

| 機能 | 永続データ | メモリのみ、または注意点 |
|---|---|---|
| ルーレット | `config.yml` | GUI 選択、抽選タスク、クールダウンは再起動で失われる |
| Timer | `timer-data.yml`（メンバーが2人以上か、設定が初期値と違うグループの、メンバー・目盛りの向き・点滅）。一時ファイルに書いてから置き換える。読めない場合は `timer-data.yml.broken-日時` に退避して無視する | カウントダウン、全体表示、各自の非表示設定は再起動で失われる。自分1人で初期設定のままのグループは保存しない |
| Dice | なし | モードはアイテムに保持。投擲・回収途中の台帳はなく、再起動をまたぐ投擲復旧はしない |
| HeadHunt | `treasures.yml` と `.bak`、宝ブロックの `headhunt:treasure_id` | チーム、参加者、発見状況、ゲーム状態はメモリのみ |
| Slot | `slot/config.yml`、`slot/machines/`、`slot/players/`、`slot/payments/` | 台定義・利用回数・クールダウン・支払い状態。支払いファイルは段階を持つ |
| Weapons | `weapons/`、`weapons-devices.yml`、アイテム・エンティティ PDC | 銃撃・再装填・地雷・アイテム爆弾など一部の実行状態はメモリのみ |
| PvP | `pvp/arenas/`、`pvp/players/`、`pvp/terrain/`、`pvp/matches/`、`pvp/payments.yml`、`pvp/stats.yml` | 持ち物スナップショット、ブロック復元記録、決済台帳、累計統計。試合進行そのものは永続化しない |
| BedWars | `bedwars/arenas/`、ショップ YAML、`bedwars/players/`、`bedwars/terrain/`、`bedwars/payments.yml`、`bedwars/statistics.yml`、`bedwars/SBA/` | チーム・試合・パーティーはメモリのみ。マッチ所有エンティティは PDC で識別し、再起動時に掃除する |
| TNTRun | `tntrun/arenas/`、各設定 YAML、`tntrun/records.yml`、`players/`、`terrain/`、`payments.yml`、`purchases/`、`results/` | ジャンプ・統計、状態復旧、床復元、購入・結果処理記録。パーティー・試合進行はメモリのみ |
| 肝試し | `kimodameshi.db`（SQLite） | `kimodameshi_players`, `kimodameshi_recovery`, `kimodameshi_metadata`, `kimodameshi_runtime` の各テーブルを使う。進行 YAML は文字列として格納 |
| プラネタリウム | `planetarium/theaters.yml`（登録したドーム）、`planetarium/courses/`（足したコース）、`planetarium/music/`（足した曲）、`planetarium/originals/`（建てる前と後のブロック）、`planetarium/visitors.yml`（ドームに来た人の名前と日時）、`planetarium/constellations.yml`（プレイヤーが描いた星座） | 上映の進行はメモリのみ。星の表示エンティティは保存しない |
| Toys | なし | 着火中の線香花火はメモリ上の残tickだけを持つ |

共通 PlayerStore のスナップショットは PvP・BedWars・TNTRun 間の重複を拒否します。他プラグインや肝試しとの包括的な排他制御ではありません。スナップショット復元はファイルを残した状態で Bukkit のプレイヤーデータ保存を行い、その後に復旧ファイルを削除します。

### 肝試しの保存と再起動

- `KimodameshiMatchFlow.tick` は待機・準備中に変更がなければ、進行状態の YAML 化と SQLite 書き込みを省きます。予約変更や探索者の途中退出はその場で、準備の残り人数・失敗の変化は次の tick で保存します。試合中は従来どおり 20 tick ごとに残り時間を更新して保存します。
- 開始時は各自の元の持ち物を退避してからゲーム用に入れ替えます。全員のプレイヤーデータを保存してから `inventory-checkpointed` を立て、開始を通知する前に進行を保存します。再開するのはこの印のある `grace` と `playing` だけです。準備中や開始の保存が未完了の試合は持ち物の復元に回し、今回分の点数を次へ持ち越しません。
- `KimodameshiStore.finishRound` は累計への加算、各自の復元待ち、待機への移行を同じトランザクションで確定します。失敗してロールバックした場合はメモリも終了前のままです。復元をやり直す際に累計を加算する処理はありません。プレイヤーデータの保存と持ち物保護の解除は SQLite の外で行い、両方が済んでから退避を削除します。
- 進行の保存に失敗した場合は、次の保存時にその時点の状態から YAML を作り直します。停止時は初期化を完了したセッションを最後に同期保存し、例外時も接続を閉じます。停止中に確定できなかった変更は再起動後に復元できない場合があります。

### 同期・非同期

- Bukkit のコマンド、イベント、ワールド・インベントリ操作はサーバーのメインスレッドで実行します。ゲームの時間進行、Dice の物理更新、肝試しのスタミナ、線香花火、TNTRun の床更新などは Bukkit スケジューラーを使います。
- ファイル・YAML・SQLite の読み書きに専用の非同期実行基盤はありません。特に肝試しの SQLite 操作、PvP の hard terrain snapshot（最大50万ブロック）、設定移行は呼び出し元スレッドで動きます。
- PvP・BedWars・TNTRun の入金は経済 API の保存完了を待たずに戻り、遅れて届く結果をメインスレッドで台帳に反映します。台帳の同期書き込みと、参加費・賭け金・購入の引き落とし時の最大5秒の待ちは残ります。
- BedWars のチャットは `AsyncChatEvent` からプレーンテキストを取り出し、プレイヤー・試合状態の処理をメインスレッドへ送ります。

### イベントと外部 API

- `plugin.yml` は Bukkit/Paper のプラグイン記述子です。`api-version` は `1.21` です。
- `build.gradle.kts` のコンパイル時依存は Purpur API、FAWE Bukkit API、Floodgate API。Kotlin 標準ライブラリと SQLite JDBC を同梱します。配備用 JAR の Kotlin はルートの `build.gradle.kts` の設定で relocate します。テストには Purpur API と OyasaiEconomy API を使います。
- `plugin.yml` の softdepend は OyasaiEconomy、SlotMachine、CrackShot、pvparena、WorldEdit、FastAsyncWorldEdit、BedWars、ScreamingBedWars、SBA、TNTRun_reloaded、Multiverse-Core、floodgate です。
- OyasaiEconomy は Slot の経済決済、PvP/BedWars/TNTRun の有効化された支払い・報酬で使います。WorldEdit/FAWE は PvP schematic の貼り戻し、Floodgate は Dice の Bedrock クライアント判定に使います。
- SlotMachine、CrackShot、BedWars/ScreamingBedWars、TNTRun_reloaded は同名機能との競合時に内蔵機能を停止します。PvP は起動時に有効な PvPArena を検出して停止します。後から有効になったプラグインを監視するかどうかは機能ごとに異なります。
- 肝試しは Bukkit のコマンドディスパッチで vanilla の team・scoreboard・attribute・effect と外部コマンドを実行します。必要な外部コマンドの提供元・成功はコードから確認できません。
- `LICENSE-TNTRUN.txt` は GNU GPL v3 のライセンス文書です。Shadow JAR の `META-INF/licenses/` に同梱されます。これは TNTRun_reloaded 由来の挙動を含む配布物向けのライセンス同梱を示し、ここではプラグイン全体のライセンス範囲を断定しません。

### テストが保証する範囲

`src/test/` には、設定読み込み、ルール判定、境界値、移行・保存処理、決済台帳、武器データ解析、ルーレットのブロック分類などを扱うテストがあります。例として、PvP/BedWars/TNTRun の復旧ファイル保持、BedWars のショップ支払い計画とイベント重複防止、HeadHunt の宝ファイル保存、Slot の景品配置・決済状態、肝試し CSV デコードとスタミナ、Weapons の装填・効果判定を検証します。

これらは主に純粋関数・一時ファイル・モックを使ったテストです。実サーバー上のイベント順序、導入プラグインとの共存、ゲーム画面、実ワールドでの座標や演出、データ移行後の実運用は保証しません。この作業ではテスト・ビルドを実行していません。

### 既知の制限

- ゲーム内動作は未確認です。会場 YAML、店舗・景品・武器定義、ワールド、権限プラグインなどの実運用設定もこのコード確認の対象外です。
- `/games reload` は全モジュールを同じ方法で再初期化しません。設定を変更した後は、機能ごとの再読込範囲を確認してください。
- HeadHunt のゲーム進行はメモリだけです。宝登録の保存に失敗しても、先に行ったメモリ・ブロック変更を完全には戻しません。
- Dice の投擲中状態は永続化されません。停止・クラッシュと投擲が重なる場合の返却は保証されません。
- Slot は料金・賞品・コマンド実行の段階を記録しますが、外部コマンドの副作用を巻き戻せません。結果が不明な決済段階を自動で再実行しない場合があります。
- PvP/BedWars/TNTRun のプレイヤー復元・経済・地形処理は複数ファイルと外部 API をまたぎ、OyasaiEconomy とローカルファイルを単一トランザクションにはできません。結果不明の経済処理は自動再送しない設計です。
- PvP/BedWars の地形復元は記録した BlockData と対象設定の容器内容が中心です。TileState の任意データや他プラグインが直接加えた変更を含む完全なワールド巻き戻しではありません。
- TNTRun の床復元は記録したブロック状態を戻す方式で、TileState の復元を含みません。勝利時コマンド・通知は復旧時に再実行しない経路があります。
- 肝試しは固定されたワールド・座標・チェスト構成に依存します。元の位置・状態効果・各属性の完全なスナップショットは保存しません。SQLite 操作は同期です。
- Weapons は CrackShot 形式の設定を読みますが、すべての外部プラグイン機能・設定キーの互換を保証しません。武器効果の一部は YAML のコマンド設定から実行できます。
- 機能の許可判定はコマンド入口・各操作に分かれており、コマンド受付権限だけで全 GUI・アイテム操作を閉じる統一ゲートではありません。必要な範囲は [operator.md](https://github.com/oyasaiserver/docs/blob/main/Projects/oyasai-games/operator.md) に記載します。

- Tank は試作です。報酬はありません。耐久（100）と貫通時の減り（75mm 34、88mm 50）、機銃のダメージ、加速の係数、後退速度（前進の 1/4）、車体の旋回速度はゲーム上の値または推定です。形は少数のブロックで実車を近似したもので、細部や曲面は再現していません。被弾と衝突の判定は、車体・左右の履帯・砲塔の 4 つの箱で近似します。防盾や細部、坂での傾きは区別しません。砲塔の大きさと装甲の一部は推定です。統合版の操作と、何台まで同時に動かせるかは未確認です。`/games reload` では切り替わらず、有効化は再起動が必要です。

#### 戦車の表示と任意パック

- `TankBattleMatch.preview()` は参加枠を変えずに人と自動操縦車の出撃予定を求めます。`TankStaging` は予告中に全車合計で最大48部品ずつ毎 tick 生成し、1両分がそろってから土台に載せます。予定から消えた車両は撤去します。開始時の編成を正として、直前の変更や未完成の分は出撃時に同期生成します。予告中に当たり判定や操縦者を登録しません。
- 再出撃では人も自動操縦車も、待ち時間に同じ車種の表示を参加枠ごとに分けて作ります。1両につき残り部品数を残り tick 数（同期用の5 tick を除く）で割り、端数を切り上げて最大48部品ずつ生成します。陣営共通の位置で描画距離をゼロにしておき、出撃地点が決まって全てを載せた後に表示します。退出・交代・終了で不要な表示を撤去します。車種変更やチャンクの再読込、短い残り時間での交代などで不足した分は出撃時にそろえます。
- `TankVisuals` は通常表示と軽量表示の部品を別々の土台に載せ、座席とチーム表示を共用します。`TankPose` は両方式に同じ車体・砲塔・砲身・転輪の変換を適用します。両方式があるときはサーバーに両方を保持し、追跡開始前に各プレイヤーに送る側を選びます。
- `/tank pack on` で任意の追加パックを要求します。選択はプレイヤーの永続データに、要求 ID と応答状態は接続中だけ保存します。サーバー接続時には送信せず、前回 on の人が `/tank join` で参加と移動に成功すると要求します。同じ接続で確認中・適用済み・拒否や読み込み失敗の応答済みなら自動再送しません。`SUCCESSFULLY_LOADED` で切り替え、拒否・破棄・失敗・`off` は通常表示に戻します。ほかのパックの応答は無視し、解除時は自分の要求 ID だけを指定します。統合版は `tank.pack.bedrock-prefix`（既定 `.`）または Floodgate 形式の UUID で除外します。
- `tools/tank_pack.py` は `tank-models/*.json`、`--client` の Java 版 26.3 JAR、`--credits` の UTF-8 作者・出典・ライセンス・変更内容の一覧を読みます。`--output` に ZIP（`CREDITS.txt` を含む）、`--manifest` に対応表を出力します。入力モデル、対応表、ZIP はリポジトリ外で扱います。JAR からはブロックのテクスチャ参照名だけを使います。
- 起動時に `tank.pack.url` と ZIP の `tank.pack.sha1`（40桁）を読み、データフォルダ直下の `tank-pack.json` と照合します。既定は未設定です。車種ごとに JSON の SHA-256 も照合し、古い対応表や組み込みモデルには通常表示を使います。
- 車体・砲塔・砲身と、横軸の高さ・前後位置が同じ転輪をまとめます。全面が同じ絵の `cube_all` と、標準の `axis=x|y|z` 回転を持つ `cube_column`・`cube_column_horizontal` の箱が対象です。柱の端面・側面を分け、ブロックの向きに合わせて模様も回します。転輪は通常表示と同じアイテム側のモデルを参照します。せん断した面は細い箱で近似します。特殊なブロック状態・アイテムなどは個別表示のまま残すため、軸数や部品によっては25個を超えます。生成時の表示数には座席・チーム表示・表示用の土台を含みません。

#### 戦車バトルのチーム戦

- `tank/TankBattle.kt` が1ワールドで1試合を管理します。参加者または管理者が `/tank start` で15秒（300 tick）の開始予告を出せます。`/tank stop` による予告・試合の中止は管理者専用です。予告の重複は受け付けず、参加・退出・車種変更を反映して予告終了時に人数・重戦車上限を判定します。条件を満たさないときは待機に戻り、全員の退出で予告は消えます。参加時に共通の `pvp/PlayerStore` で持ち物と現在地などを退避し、待機中と試合中は `TankBattlePlayers` が操作を制限します。退出・試合終了・停止時に車両を撤去して復元します。切断や死亡などで復元が残れば、再接続時や復活時に再試行します。ほかのゲームと同時に退避はできません。
- `TankBattleMatch` が参加枠を管理します。`tank.battle.fill-bots` は既定で有効です。1人以上参加した状態で開始すると、人数の多い側に合わせて両軍の空きを自動操縦車で埋めます。既定は各3〜5両で、設定により1対1から遊べます。無効にすると同数の人がそろうまで開始できず、途中交代はなく、片方の全員が退出すると相手の勝ちです。
- `/tank join` は人の少ない側を優先し、試合中は自動操縦車と交代します。退出・切断時には自動操縦車が補充されます。撃破済みの枠は残りの待ち時間を引き継ぎ、出撃中の人が退出した枠にはその車種の待ち時間がかかります。最後の人が抜けると試合を終了します。人も自動操縦車も `TankBattleRules` で撃破、出直し、占領、得点を判定します。
- `tank.battle.difficulty` で `easy`・`normal`（既定）・`hard` を選べます。既定の編成では軽戦車とシャーマンを組み合わせ、重戦車はチームの空き上限内で自動操縦車を各軍最大1両にします。慎重型と回り込み型を混ぜ、中央の記念碑を避けて別々の地点へ向かわせます。自動操縦車が2両以上いる軍は、出撃前に1〜2両を拠点外の見張りに割り当てます。見張りが各軍1両なら赤は北の廃墟、青は南の農地を経由し、2両なら同じ軍で両方の道を使います。`TankBattleChunks` は出撃地点と経路のチャンクを保持し、試合終了時や自動操縦車がいなくなったときに取得したチケットを解放します。
- `TankBattleConfig` は起動時に `tank.battle` を読みます。`world` が空のままでは参加できません。車体中心の X・Z を使い、`bounds` の外への移動を止めます。`base` は既定で X・Z とも −14〜14 の正方形で、長方形か円を指定できます。両軍に最大人数分の出撃地点が必要です。既定は各5地点とも足元が Y=64 です。管理者が開始を予告するときは全地点を調べ、埋まっている場合や浮いている場合はその管理者に地点番号と座標を知らせます。ワールドの高さの範囲外では開始できません。再出撃は地点番号で選べます。車体中心から水平距離6ブロック未満に別の試合車両がいる地点は使えません。
- 拠点は毎 tick、出撃中の車両だけで判定します。状態が変わると `TankCaptureChangeEvent` を発行します。`world` と変更前後の `previous`・`current` を参照でき、状態は `EMPTY`（無人）、`CONTESTED`（競合）、`RED`、`BLUE` です。終了時は無人に戻します。試合終了時のログに両軍の得点、競合・無人それぞれの累計秒数（20 tick で1秒）を記録します。
- 試合開始から20 tick ごとに片方だけが占領していれば、そのチームに既定で2点を加えます。撃破・被撃破の点はともに既定0点です。各得点は負の値も設定できます。先に `tank.battle.target` に達するか、8分後に得点が多いチームが勝ちます。同点なら引き分けです。
- `vehicles` に車種・待ち秒数・重戦車扱いを指定します。重戦車の同時出撃上限は開始時の人数で決めます。試合専用の `TankSpec` で最高速と車体・砲塔の側面・背面の装甲を上書きできます。既定の `heavy` は38 km/h、各60 mmです。下の諸元表と試乗の値はそのままです。
- 試合の主砲は敵の戦車にだけダメージを与えます。味方の車体で弾は止まります。試乗用の戦車・標的とは相互に命中せず、試合の弾は生き物や地形に爆発ダメージを与えません。戦車の表示は共通で `viewRange = 4.0` に設定しています。実際に見える距離はサーバーとクライアントの設定にもよります。
- 試合の音と粒子は参加者にだけ送ります。占領状態の変化は両軍に知らせ、取得・喪失で鐘の高さを変えます。撃破時は撃破者に達成音と被撃破車の `waitSeconds`、全員に両者の名前と側面・背面貫通の別を伝えます。撃破地点では10 tick ごとに計6回、黒煙と火花を出します。追加の表示エンティティやブロック変更はありません。
- `TankBattleStats` は試合ごとに参加者IDで戦績を集計します。直前200 tick 以内に同じ敵の耐久を削った味方を撃破者以外、各1回アシスト扱いにします。降車・撃破で被害車両への履歴を消し、退出・交代でその参加者の加害履歴も消します。
- 試合終了時に最多撃破・最多跳弾（防御側）、最多占領時間（自軍占領中に拠点内で出撃していた tick 数）、側面・背面それぞれの最多撃破を3行で表彰します。自動操縦車も対象で、チームと通し番号で区別します。同数なら登録順の先頭とほかの同数者の人数を表示し、0件は「なし」とします。中止時は表彰しません。

#### 戦車の諸元と出典（2026-10-28 調査）

| | M24 チャーフィー（light） | パンターG型（medium） | ティーガーI（heavy） |
|---|---|---|---|
| 全長（車体）・全幅・全高 | 5.03・3.0・2.77 m | 6.88・3.27・2.99 m | 6.316・3.56・3.00 m |
| 重量・出力・最高速 | 18.37 t・220 hp・56 km/h | 44.8 t・690 hp・46 km/h | 57 t・690 hp・45.4 km/h |
| 主砲 | 75mm M6（L/39、2.92 m） | 7.5cm KwK 42（L/70、5.25 m） | 8.8cm KwK 36（L/56） |
| 弾速・貫通（100 m / 1000 m、垂直） | 618 m/s・88 / 73 mm | 925 m/s・159 / 128 mm（30 度板の 138 / 111 を換算） | 773 m/s・152 / 114 mm（30 度板の 132 / 99 を換算） |
| 装填・搭載弾数 | 3 秒・48 発 | 6 秒（推定）・79 発 | 6 秒・92 発 |
| 装甲（正面・側面・背面・上面） | 25（60 度、推定）・25・19・13（推定） | 80（55 度）・50・40・16 | 100・80・80・25 |
| 砲塔旋回・俯仰 | 24 度/秒（推定）・+15/-10（推定） | 24 度/秒（推定）・+20/-8（推定） | 19 度/秒（2000 rpm）・+15/-8（推定） |
| 機銃 | M1919A4 450 発/分 | MG 34 850 発/分 | MG 34 850 発/分 |

パンターG型（`medium`）: 7.5cm KwK 42 L/70 は 30 度傾斜板に対する値（100 m 138 mm、1000 m 111 mm）を cos30 で垂直板へ換算。装甲は上部前面 80 mm・傾斜 55 度、側面 50 mm、後面 40 mm、上面 16 mm。車体と砲塔の旋回、装填 6 秒、俯仰、損害（40）はゲーム上の値または推定。見た目は自作の BDEngine 由来で、砲塔が簡素。

III号戦車 N型（`pz3`）: 5.56×2.90×2.5 m、23 t、300 PS、40 km/h。7.5cm KwK 37 L/24（砲身 1.76 m、385 m/s、Pzgr. 39/1 の垂直板への計算値 100 m 54 mm・1000 m 46 mm、毎分 12〜15 発→装填 4.5 秒）、MG 34。装甲は N 型の値が資料になく、同じ車体の J〜M 型（正面 50 mm ＋ 20 mm の増加装甲）を使う。正面の傾斜・上面・砲塔旋回・俯仰・搭載弾数は推定。出典: [Panzer III](https://en.wikipedia.org/wiki/Panzer_III)、[7.5 cm KwK 37](https://en.wikipedia.org/wiki/7.5_cm_KwK_37)。

九七式中戦車 チハ 新砲塔（`chiha`）: 5.52×2.33×2.38 m、15.8 t、170 hp、38 km/h。一式四十七粍戦車砲（810 m/s）、搭載 104 発、九七式車載重機関銃。装甲は車体 25 mm、砲塔正面 33 mm。貫通力・装填・旋回・俯仰・履帯幅・砲塔寸法は推定。出典: [Type 97 Chi-Ha](https://en.wikipedia.org/wiki/Type_97_Chi-Ha)。

九五式軽戦車 ハ号（`hago`）: 4.38×2.06×2.13 m、7.4 t、120 hp、40 km/h。九四式三十七粍戦車砲（575 m/s）、搭載 119 発、九七式車載重機関銃。装甲 6〜12 mm。貫通力・装填・旋回・俯仰・履帯幅・砲塔寸法は推定。出典: [Type 95 Ha-Go](https://en.wikipedia.org/wiki/Type_95_Ha-Go)。

M4A3(75)W シャーマン（`sherman`）: 以前の `medium` の諸元のまま（上の表の出典）。砲塔の装甲・寸法は推定。

T-34-85（`t34`）: 6.1×3.0×2.72 m、32 t、500 hp、54 km/h。85mm ZiS-S-53（792 m/s、毎分 7〜8 発→装填 8 秒）、搭載 56 発、DT 機銃。装甲は車体正面 45 mm・傾斜 60 度、側面・背面 45 mm、砲塔正面 90 mm。貫通力・旋回の速さ・砲塔寸法は推定。出典: [T-34](https://en.wikipedia.org/wiki/T-34)、[85 mm air defense gun M1939 (52-K)](https://en.wikipedia.org/wiki/85_mm_air_defense_gun_M1939_(52-K))。

90式戦車（`type90`）・10式戦車（`type10`）: 90式は全長 9.76 m（砲を含む）×3.33×2.34 m、50.2 t、1500 hp、70 km/h、120mm L44（1650 m/s）、搭載 40 発。10式は全長 9.42 m（砲を含む）×3.24×2.30 m、44 t、1200 hp、70 km/h、120mm L44。どちらも 74式車載7.62mm機関銃。車体長・複合装甲の換算厚・貫通力・装填・旋回・俯仰・10式の弾速と搭載数は公開値がなく推定（2026-10-31、試作の見た目を試すために足した）。出典: [Type 90](https://en.wikipedia.org/wiki/Type_90_(tank))、[Type 10](https://en.wikipedia.org/wiki/Type_10_(tank))。

足回りの参考: [The Tank Museum: Tiger Wheels](https://tankmuseum.org/article/tiger-wheels/)（ティーガーの挟み込み式転輪）、[AFV Weapons Profile: M4 Medium Sherman](https://ciar.org/ttk/mbt/afv_weapons_profile_pack/afv_weapons_profile_29__m4_medium_sherman.pdf)（シャーマンのサスペンション）。

出典: Wikipedia の [M24 Chaffee](https://en.wikipedia.org/wiki/M24_Chaffee)、[M4 Sherman](https://en.wikipedia.org/wiki/M4_Sherman)、[Tiger I](https://en.wikipedia.org/wiki/Tiger_I)、[75 mm gun M2–M6](https://en.wikipedia.org/wiki/75_mm_gun_M2%E2%80%93M6)（M61 APC の 90 度・RHA の推定値、毎分 20 発）、[8.8 cm KwK 36](https://en.wikipedia.org/wiki/8.8_cm_KwK_36)（PzGr. 39、毎分 10 発）、[M1919](https://en.wikipedia.org/wiki/M1919_Browning_machine_gun)。シャーマンの装甲と砲塔旋回は [armedconflicts.com](https://www.armedconflicts.com/-t6347)・[AFV Database](https://afvdatabase.com/usa/m4sherman.html)。MG 34 の発射速度は [War Thunder Wiki](https://wiki.warthunder.com/MG34_(7.92_mm)) の幅（400〜900）の上寄りで、ゲームの資料。ティーガーの最高速は初期型の値（後に約 38 km/h に制限）。

#### 追加の 13 車種の諸元と出典（2026-12-29 調査）

寸法は車体長（砲身を除く）×全幅×全高。装甲は「車体の正面（傾斜）・側面・背面・上面 / 砲塔の正面（傾斜）・側面・背面・上面」（mm）。貫通は徹甲弾が垂直の均質圧延鋼板を抜ける厚さ（100 m / 1000 m）。

| key・型 | 寸法 m | t・hp・km/h | 主砲（砲身 m・m/s） | 貫通 | 装填・弾数 | 装甲 | 旋回 度/秒・俯仰 |
|---|---|---|---|---|---|---|---|
| `m3` M3（後期型） | 4.53×2.24×2.40 | 12.7・250・58 | 37mm M6（2.1・884） | 67 / 52 | 2.5 秒（推定）・103 | 38(17)・25・25・13 / 38(10)・32・32・13 | 20（推定）・+20/-10 |
| `comet` コメット | 6.40×3.00×2.68 | 33.5・600・51 | 77mm HV（4.2・785） | 147 / 126 | 5 秒（推定）・61 | 76(0)・32・32・14（正面以外は推定） / 102(0)・63.5・57・20 | 24（推定）・+20/-14 |
| `kv1` KV-1（F-34、1941） | 6.675×3.32×2.71 | 47.5・600・34 | 76.2mm F-34（3.16・655） | 75 / 61 | 7 秒（推定）・114 | 75(30)・75・60・30 / 75(20)・75・75・40 | 14（推定）・+25/-7 |
| `kv2` KV-2（1940） | 6.67×3.35×3.25 | 52・600・28 | 152mm M-10T（3.7・457） | 75 / 65（推定） | 20 秒（推定）・36 | 75(30)・75・60・30 / 75(0)・75・75・30 | 8（推定）・+12/-3（推定） |
| `m15` M15/42 | 5.09×2.28×2.37 | 15.5・192・38 | 47mm L/40（1.88・755） | 70 / 38 | 6.5 秒・111 | 42(12)・25・25・15 / 45(13)・25・25・15 | 20（推定）・+20/-10 |
| `m4a2` M4A2（75mm、初期） | 5.93×2.62×2.74 | 29.7・375・40 | 75mm M3（3.0・618） | 88 / 73 | 3 秒・97 | 51(56)・38・38・19 / 76(0)・51・51・25 | 24・+25/-12 |
| `firefly` シャーマン ファイアフライ | 5.89×2.64×2.74 | 35.3・425・40 | 17 ポンド（4.2・884） | 174 / 150 | 6 秒・77 | 51(56)・38・38・19 / 89(0)・51・65・25 | 24（推定）・+20/-5 |
| `pantherd` パンター D型 | 6.87×3.27×2.99 | 44.8・690・55 | 7.5cm KwK 42（5.25・935） | 159 / 129 | 6 秒（ゲーム上）・79 | 80(55)・40・40・17 / 110(10)・45・45・16（上面は推定） | 6・+18/-8 |
| `pz2` II号 F型 | 4.81×2.28×2.02 | 9.5・138・40 | 2cm KwK 30（1.1・780） | 27 / 9（1000 m は推定） | 0.5 秒（ゲーム上）・180 | 35(0)・15・15・10 / 30(0)・15・15・10 | 20（推定）・+20/-9.5 |
| `pz4` IV号 H型 | 5.92×2.88×2.68 | 25・296・38 | 7.5cm KwK 40 L/48（3.6・750） | 122 / 98 | 5 秒・87 | 80(10)・30・20・12（傾斜と上面は推定） / 50(0)・30・30・18 | 14（推定）・+20/-10 |
| `t3476` T-34-76（F-34、1942） | 5.92×3.00×2.405 | 30.9・500・53 | 76.2mm F-34（3.16・655） | 75 / 61 | 8 秒（推定）・100 | 45(60)・45・40・20 / 52(0)・45・45・15 | 24（推定）・+25/-5 |
| `tiger2` ティーガーII | 7.38×3.75×3.09 | 69.8・690・41.5 | 8.8cm KwK 43（6.25・1000） | 233 / 191 | 8 秒・86 | 150(50)・80・80・40 / 185(10)・80・80・44 | 19・+15/-8 |
| `vickers` ヴィッカース中戦車 Mk.I | 5.33×2.78×2.82 | 11.9・90・29 | 3 ポンド（1.5・500、弾速は推定） | 40 / 22（推定） | 4 秒（推定）・90（推定） | 6.25 均一 / 6.25 均一 | 20（推定）・+20/-10（推定） |

全車種で、車体の旋回の速さ・砲塔の外形・損害はゲーム上の値または推定。KV-1・KV-2・T-34-76 の履帯幅（0.7・0.7・0.5 m）と Vickers の履帯幅（0.3 m）も推定。機銃の毎分発射数は M1919A4 450、ベサ 750（高速設定 750〜850 の下限）、DT 600、ブレダ M38 550（理論値）、MG 34 850、ホチキス 500（400〜600 の中間）。

型の決め方と、値の出し方:

- `pantherd` の弾速と貫通は出典の現在の値（935 m/s、30 度板の 138 / 112）を使うので、以前からの `medium`（925 m/s、138 / 111）とわずかに違う。
- `pantherd` の装填は 6 秒。7.5cm KwK 42 の資料は毎分 6〜7 発（約 9〜10 秒）だが、同じ砲を積む `medium` とそろえるゲーム上の値にした。
- 型は元モデルの題名と形で決めた。`pz2` は 5 個の板ばね式の転輪と角ばった車体前面から F型、`pantherd` は題名どおり D型（初期の砲塔旋回は 6 度/秒）、`tiger2` は量産型（ヘンシェル）砲塔、`m4a2` は 75mm 砲の M4A2。`m3` は M6 砲と後期型の装甲の表を使う（砲塔側面は資料により 25〜38 mm）。
- 貫通は、垂直板の値がある砲はその値（77mm HV・17 ポンド砲は Bird と Livingston の計算値の APCBC、47mm L/40 は角度の記載がない値、75mm M3 は `sherman` と同じ）。ドイツの砲は既存の車種と同じく 30 度傾斜板の値を cos30 で割る（KwK 40 は 106 / 85、KwK 43 は 202 / 165、2cm は PzGr. 39 の 100 m 23 mm）。これは近似で、米英の垂直板の計算値と厳密には同じ基準ではない。
- `m3` は 30 度の均質鋼板の 53 mm（457 m）・46 mm（914 m）を換算して直線で延長。F-34（BR-350A）は 500 m 69 mm・1000 m 61 mm（角度の記載なし、垂直とみなす）を 100 m へ延長。
- `kv2` の貫通は垂直板の資料がなく推定（大重量で低速の弾として 75mm 級と同程度に置いた）。弾速は対コンクリート弾 G-530 の第 1 装薬の値。榴弾砲の榴弾は再現せず、貫通を判定する砲弾を撃つ。
- `pz2` の 2cm は本来は連射する機関砲（10 発弾倉）。撃ち方の仕組みに合わせて 1 発ずつにし、装填 0.5 秒にした。
- `vickers` の 3 ポンド砲（L/32）は弾速と貫通の資料がなく推定。貫通は 47mm L/32 砲（630 m/s で 100 m 58 mm・1000 m 30 mm）を弾速比の 1.43 乗で縮めて丸めた。
- 出典どうしの食い違い: KV-1 の出力は 600 hp（ロシア語版の表は 500）。KV-2 の車体長・速度は 6.67 m・28 km/h（ロシア語版は 6.95 m・34 km/h。車体長と明記した方を採った）、搭載数は 36 発（英語版は 20）。M15/42 の車体長は 5.09 m（英語版は 4.92）、47/40 の弾速は 755 m/s（900 とする資料もある）。コメットの重量は資料で 32.7〜36 t の幅がある。

出典:

- `m3`: [AFV Database: M3 Stuart](http://afvdb.50megs.com/usa/m3stuart.html)、[37 mm Gun M3](https://en.wikipedia.org/wiki/37_mm_gun_M3)
- `comet`: [Comet (tank)](https://en.wikipedia.org/wiki/Comet_(tank))、[Tank Encyclopedia: Comet](https://tanks-encyclopedia.com/ww2/gb/a34-cruiser-tank-comet-mark-i)、[GlobalSecurity: Comet](https://globalsecurity.org/military/world/europe/history/comet-a34-specs.htm)、[Ordnance QF 17-pounder（77mm HV の節）](https://en.wikipedia.org/wiki/Ordnance_QF_17-pounder)、[Besa machine gun](https://en.wikipedia.org/wiki/Besa_machine_gun)
- `kv1`: [КВ-1](https://ru.wikipedia.org/wiki/%D0%9A%D0%92-1)、[76 mm tank gun M1940 F-34](https://en.wikipedia.org/wiki/76_mm_tank_gun_M1940_F-34)、[KV tank family](https://en.wikipedia.org/wiki/KV_tank_family)
- `kv2`: [KV tank family](https://en.wikipedia.org/wiki/KV_tank_family)、[КВ-2](https://ru.wikipedia.org/wiki/%D0%9A%D0%92-2)、[152 mm howitzer M1938 (M-10)](https://en.wikipedia.org/wiki/152_mm_howitzer_M1938_(M-10))
- `m15`: [M15/42（イタリア語版）](https://it.wikipedia.org/wiki/M15/42)、[M15/42 tank](https://en.wikipedia.org/wiki/M15/42_tank)、[Tank Encyclopedia: M15/42](https://tanks-encyclopedia.com/ww2/italy/carro-armato-medio-m15-42.php)、[Cannone da 47/32](https://en.wikipedia.org/wiki/Cannone_da_47/32)、[Breda 38](https://en.wikipedia.org/wiki/Breda_38)
- `m4a2`: [AFV Database: M4 Sherman](http://afvdb.50megs.com/usa/m4sherman.html)
- `firefly`: [Sherman Firefly](https://en.wikipedia.org/wiki/Sherman_Firefly)、[Sherman Firefly（ロシア語版）](https://ru.wikipedia.org/wiki/Sherman_Firefly)、[Ordnance QF 17-pounder](https://en.wikipedia.org/wiki/Ordnance_QF_17-pounder)
- `pantherd`: [Panther tank](https://en.wikipedia.org/wiki/Panther_tank)、[Пантера](https://ru.wikipedia.org/wiki/%D0%9F%D0%B0%D0%BD%D1%82%D0%B5%D1%80%D0%B0_(%D1%82%D0%B0%D0%BD%D0%BA))、[7.5 cm KwK 42](https://en.wikipedia.org/wiki/7.5_cm_KwK_42)
- `pz2`: [Panzer II](https://en.wikipedia.org/wiki/Panzer_II)、[Pz.Kpfw. II（ロシア語版）](https://ru.wikipedia.org/wiki/Pz.Kpfw._II)、[2 cm KwK 30](https://en.wikipedia.org/wiki/2_cm_KwK_30)
- `pz4`: [Panzer IV](https://en.wikipedia.org/wiki/Panzer_IV)、[Pz.Kpfw. IV（ロシア語版）](https://ru.wikipedia.org/wiki/Pz.Kpfw._IV)、[7.5 cm KwK 40](https://en.wikipedia.org/wiki/7.5_cm_KwK_40)
- `t3476`: [Т-34](https://ru.wikipedia.org/wiki/%D0%A2-34)、[T-34](https://en.wikipedia.org/wiki/T-34)、[76 mm tank gun M1940 F-34](https://en.wikipedia.org/wiki/76_mm_tank_gun_M1940_F-34)
- `tiger2`: [Tiger II](https://en.wikipedia.org/wiki/Tiger_II)、[Тигр II](https://ru.wikipedia.org/wiki/%D0%A2%D0%B8%D0%B3%D1%80_II)、[8.8 cm KwK 43](https://en.wikipedia.org/wiki/8.8_cm_KwK_43)
- `vickers`: [Vickers Medium Mark I](https://en.wikipedia.org/wiki/Vickers_Medium_Mark_I)、[Vickers Medium Mark I（ロシア語版）](https://ru.wikipedia.org/wiki/Vickers_Medium_Mark_I)、[Tank Encyclopedia: Vickers Medium](https://tanks-encyclopedia.com/ww2/gb/Vickers_Medium_MkI-MkII.php)、[OQF 3-pounder gun](https://en.wikipedia.org/wiki/OQF_3-pounder_gun)、[Hotchkiss M1909](https://en.wikipedia.org/wiki/Hotchkiss_M1909_Ben%C3%A9t%E2%80%93Merci%C3%A9_machine_gun)

#### 追加の 12 車種の諸元と出典（2026-12-30 調査）

表の読み方は「追加の 13 車種」と同じ。

| key・型 | 寸法 m | t・hp・km/h | 主砲（砲身 m・m/s） | 貫通 | 装填・弾数 | 装甲 | 旋回 度/秒・俯仰 |
|---|---|---|---|---|---|---|---|
| `9tp` 9TP（7TP 強化型、単砲塔） | 4.56×1.89×1.84（幅・高さはゲーム上。資料は 2.43・2.30） | 10.6・99・29 | 37mm ボフォース wz.37（1.67・810） | 58 / 35（100 m・1000 m は推定） | 6 秒・80 | 40(22)・25・25・13（正面の傾斜・背面・上面は推定） / 40(0)・25・25・10（側面と背面は推定） | 20（推定）・+25/-10 |
| `pz38t` 38(t)戦車 E/F型 | 4.61×2.14×2.25 | 9.85・123・42 | 3.7cm KwK 38(t)（1.77・741） | 42 / 28 | 4 秒・90 | 50(15)・30・15・12 / 50(10)・30・22・12 | 20（推定）・+25/-10 |
| `pz3e` III号戦車 E型 | 5.38×2.91×2.44 | 19.5・296・40 | 3.7cm KwK 36（1.72・745） | 39 / 27 | 4 秒（推定）・131 | 30(9)・30・21・17 / 30(15)・30・30・16 | 15（推定）・+20/-10 |
| `maus` VIII号戦車マウス（V2） | 9.05×3.67×3.66 | 188・1200・20 | 12.8cm KwK 44（7.02・950） | 297 / 266（100 m は推定） | 15 秒（推定）・68 | 200(55)・185・160・55 / 240(0)・210・210・66 | 10（推定）・+23/-7 |
| `matilda1` マチルダI（A11） | 4.85×2.50×2.20（幅・高さはゲーム上。資料は 2.28・1.86） | 11.2・70・12.9 | 0.5 インチ ヴィッカース重機関銃（0.79・774） | 18 / 9（1000 m は推定） | 0.25 秒（ゲーム上）・4000 | 60(0)・60・50・12 / 60(0)・60・60・10（正面・側面・背面・上面は推定） | 20（推定）・+25/-15 |
| `a10` 巡航戦車 Mk.II（A10） | 5.59×2.54×2.64 | 14.3・150・25.7 | 2 ポンド砲（2.08・792） | 61 / 46 | 3 秒・100 | 30(0)・22・12・7（正面の傾斜は推定） / 30(20)・26・30・7 | 20（推定）・+20/-15（推定） |
| `cromwell` クロムウェル Mk.IV | 6.35×2.91×2.49 | 28・600・64 | 75mm QF Mk.V（2.74・619） | 88 / 73 | 3 秒（推定）・64 | 64(0)・32・25・14 / 76(0)・63.7・63.7・20 | 24（推定）・+20/-12.5 |
| `churchill` チャーチル Mk.III | 7.44×3.25×2.49 | 39.6・350・26 | 6 ポンド砲 Mk.V（2.82・831） | 115 / 90 | 5 秒・84 | 102(0)・76・51・16 / 89(0)・76・76・20 | 14・+20/-11 |
| `churchill4` チャーチル Mk.IV（75mm 砲） | 7.44×3.25×2.49 | 39.6・350・26 | 75mm QF Mk.V（2.74・619） | 88 / 73 | 3 秒（推定）・84（推定） | 102(0)・76・51・16 / 89(0)・76・76・20 | 14・+20/-11 |
| `m10` M10 ウルヴァリン | 5.97×3.05×2.57 | 29.6・375・48 | 3 インチ M7（3.81・792） | 125 / 106 | 4 秒（推定）・54 | 38(55)・19・19・10 / 57(45)・25・25・1（上面は推定） | 4.5・+30/-10 |
| `is2` IS-2（1944年型） | 6.77×3.07×2.63 | 46・513・37 | 122mm D-25T（5.86・800） | 164 / 130 | 20 秒・28 | 120(60)・90・60・30 / 100(0)・100・100・30 | 14・+20/-3 |
| `is3` IS-3 | 6.90×3.34×2.45（幅はゲーム上。資料は 3.07） | 45.8・513・37 | 122mm D-25T（5.86・800） | 164 / 130 | 20 秒・28 | 110(66)・90・60・20 / 250(0)・165・110・20（側面と背面は推定） | 14（推定）・+20/-3 |

全車種で、車体の旋回の速さ・砲塔の外形・損害はゲーム上の値または推定。砲塔の外形は、元モデルの形を車体長に合わせて測って丸めた（`9tp`・`matilda1` は下の説明）。履帯の幅（m）は `9tp` 0.32、`pz38t` 0.293、`pz3e` 0.38、`maus` 1.1、`matilda1` 0.292、`a10` 0.28（推定）、`cromwell` 0.356、`churchill` 0.56（推定）、`churchill4` 0.56（推定）、`m10` 0.42、`is2` 0.65（推定）、`is3` 0.65。機銃の毎分発射数は wz.30 600、MG 37(t) 650（500〜800 の中間）、MG 34 850、ヴィッカース .303 500、ベサ 750、M2HB 500、DT・DTM 600。

型の決め方:

- `9tp`: 元モデルは 1 門の砲塔。9TP は後から付いた呼び名で、7TP の強化型（計画）の値を使う。
- `pz38t`: リベット留めで段のない正面装甲から E/F型。`pz3e`: 題名どおり E型で、砲は 3.7cm。`maus`: 砲塔と主砲が付いた試作 2 号車（V2）。
- `matilda1`: 主武装は 0.5 インチ重機関銃の型にした（.303 の型もある）。`a10`: ベサ機関銃を積む Mk.IA。
- `cromwell`: 制退器付きの 75mm 砲とリベット留めの車体から Mk.IV。`churchill`: 角ばった溶接砲塔と長い 6 ポンド砲から Mk.III。ただしモデルの側面の扉は丸く、後期型に近い。`churchill4`: 鋳造砲塔から Mk.IV。モデルの砲に制退器があるので 75mm 砲へ替えた車両とした。
- `m10`: 後期のくさび形の釣合い重りでも性能は変わらないので、M10 の共通の値。`is2`: 正面が段のない一枚板なので 1944年型。`is3`: 量産型。

値の出し方と、推定・食い違い:

- **ドイツの砲**（38(t) の砲を含む）は、これまでと同じく 30 度傾斜板の値を cos30 で割る。3.7cm KwK 36 には米英の基準での計算値（垂直 100 m 64 mm・1000 m 40 mm）もあるが、ほかのドイツ車とそろえて使わない。
- **`9tp` の貫通**は、同じ系統のスウェーデンの弾の値（30 度板で 200 m 45 mm・1000 m 29 mm、垂直板で 200 m 55 mm）から、同じ比で垂直へ直して 100 m へ延長した推定。最高速は設計値の 29 km/h（別の設計案は 34、改造車の試験では 26.6）。装甲は資料が部位別でなく幅（正面 13〜40、側面・背面 13〜25、上面 6〜13、砲塔 10〜40 mm）なので、主な板をその上限とみなした。正面の傾斜は 7TP の値。
- **`9tp` の大きさ**は、見えている所に当たるように、見た目のモデルに合わせたゲーム上の値。元モデルは車体長を資料の 4.56 m に合わせても幅 1.89 m・高さ 1.84 m で、資料の幅 2.43 m・高さ 2.30 m より小さい。砲塔の箱もモデルの幅 1.22 m・長さ 1.7 m（防盾の先と砲は含まない）にした。車体長・履帯の幅・重さ・装甲・砲は資料と推定のまま。
- **`is3`・`matilda1` の大きさ**も、同じ理由でモデルに合わせたゲーム上の値。車体長を資料に合わせると、`is3` の幅は 3.34 m（資料 3.07 m）、`matilda1` は幅 2.50 m・高さ 2.20 m（資料 2.28 m・1.86 m）で、車体のほぼ全長が資料の幅より外へ出る。`matilda1` の砲塔の箱もモデルの 1.34 m 四方にした。`is3` のモデルの高さは 2.88 m あるが、砲塔より上は対空機銃なので高さは資料のまま。`churchill` もモデルの最大の幅は 3.65 m だが、出ているのは左右の吸気口だけで車体の大部分は 3.0〜3.1 m なので、資料の 3.25 m のままにする。
- **`maus` の貫通**は 30 度板の 1000 m 230 mm・2000 m 200 mm を換算し、100 m へ直線で延長した。同じ資料の 500 m 312 mm は前後の値とつながらないので使わない。1000 m を 200 mm とする資料もある。装填は同じ砲の Pak 80 の毎分 6 発（10 秒）より、遅い 15 秒と推定（重い弾を砲塔の中で込めるため）。弾数は 68（61 とする資料もある）、出力は V2 の 1200 hp（V1 は 1080）。砲塔の側面・背面は 210 mm（200 とする資料もある）。
- **`matilda1` の貫通**は、100 ヤードで 18 mm という当時の弾の値を 100 m に使い、1000 m は別の計算値（100 m 21 mm、800 m 12 mm、1200 m 8 mm）の減り方から推定。実際は毎分 500〜600 発で連射する機関銃で、1 発 0.25 秒・損害 3 はゲーム上の値。弾数 4000 と俯仰は .303 の型の値。右クリックの機銃は実車にない。
- **`a10` の貫通**は 30 度での 100 ヤード 53 mm・1000 ヤード 40 mm を cos30 で割った（元の表には、出典と合わないという注記がある）。車体の正面は最大の 30 mm（22 mm とする資料もある）。俯仰は推定。
- **`cromwell`・`churchill4`** の 75mm 砲は M3 と同じ弾・ほぼ同じ弾速なので、貫通は `sherman` と同じ値。装填 3 秒も同じ弾からの推定。砲身は 36.5 口径として計算した。`cromwell` の最高速は初期の減速比の 64 km/h（後に約 51 km/h へ制限）。全幅は 2.91 m（ロシア語版は 3.05 m）。
- **`churchill`** の 6 ポンド砲は長砲身（L/50）の APCBC の垂直の値。`churchill4` の弾数 84 は 6 ポンド砲の数をそのまま使った推定。砲塔の正面は 2 車種とも 89 mm（`churchill4` の中央は 114 mm、127 mm とする資料もある）。
- **`m10`** の貫通は M62 の垂直の均質鋼板の値。砲塔は手回しで、1 周 80 秒から 4.5 度/秒（約 2 分とする資料もある）。**砲塔の上は開いている**ので、仕組み上 0 にできない上面の装甲を 1 mm とした（ゲーム上の値）。資料には砲塔の上 19 mm とあるが、大部分が開いているので使わない。機銃は砲塔の後ろに載る対空用で、ここでは主砲と同じ向きに撃つ。
- **`is2`・`is3`** の貫通は BR-471 の垂直の値（100 m 164 mm・1000 m 130 mm。1000 m を 143 mm とする資料もある）。装填 20 秒は毎分 2〜3 発から。砲塔の旋回は `is2` が毎秒 13〜16 度の間の 14 度で、`is3` は同じと推定。弾数は 28（`is2` は表に 35 とする資料もあるが、本文の 28 を採った）。`is2` の車体正面は 120 mm（100 mm とする資料もある）。`is3` の車体正面は上下と左右の両方に傾くので、2 つを合わせた 66 度の 1 枚として扱う（cos55 × cos43 = 0.42）。`is3` の砲塔の側面・背面は 110〜220 mm の幅からの推定。重さ 45.8 t・全幅 3.07 m（49 t・3.39 m とする資料もある）。
- 出力の PS は約 0.986 を掛けて hp にした。

出典:

- `9tp`: [7TP „wzmocniony”（ポーランド語版）](https://pl.wikipedia.org/wiki/7TP_%E2%80%9Ewzmocniony%E2%80%9D)、[7TP（ロシア語版）](https://ru.wikipedia.org/wiki/7TP)、[7TP](https://en.wikipedia.org/wiki/7TP)、[Bofors 37 mm anti-tank gun](https://en.wikipedia.org/wiki/Bofors_37_mm_anti-tank_gun)、[Ciężki karabin maszynowy wz. 30](https://en.wikipedia.org/wiki/Ci%C4%99%C5%BCki_karabin_maszynowy_wz._30)
- `pz38t`: [Panzer 38(t)](https://en.wikipedia.org/wiki/Panzer_38%28t%29)、[Panzerkampfwagen 38 (t)（ドイツ語版）](https://de.wikipedia.org/wiki/Panzerkampfwagen_38_%28t%29)、[LT vz.38（ロシア語版）](https://ru.wikipedia.org/wiki/LT_vz.38)、[ZB vz. 37](https://en.wikipedia.org/wiki/ZB_vz._37)
- `pz3e`: [Quartermaster Section: Pz III Ausf. E](https://www.quartermastersection.com/german/afvs/438/PzIIIAsufE)、[Panzer III](https://en.wikipedia.org/wiki/Panzer_III)、[Panzerkampfwagen III（ドイツ語版）](https://de.wikipedia.org/wiki/Panzerkampfwagen_III)、[Pz.Kpfw. III（ロシア語版）](https://ru.wikipedia.org/wiki/Pz.Kpfw._III)、[3.7 cm KwK 36](https://en.wikipedia.org/wiki/3.7_cm_KwK_36)
- `maus`: [Panzer VIII Maus](https://en.wikipedia.org/wiki/Panzer_VIII_Maus)、[Panzerkampfwagen VIII Maus（ドイツ語版）](https://de.wikipedia.org/wiki/Panzerkampfwagen_VIII_Maus)、[Маус (танк)（ロシア語版）](https://ru.wikipedia.org/wiki/%D0%9C%D0%B0%D1%83%D1%81_%28%D1%82%D0%B0%D0%BD%D0%BA%29)、[Mike's Research: Panzer VIII Maus](https://mikesresearch.com/2024/05/27/panzer-viii-maus)、[12.8 cm Pak 44](https://en.wikipedia.org/wiki/12.8_cm_Pak_44)
- `matilda1`: [Matilda I (tank)](https://en.wikipedia.org/wiki/Matilda_I_%28tank%29)、[Arcane AFVs: Matilda I](https://arcaneafvs.com/matilda1.html)、[OnWar: Infantry Mk.I](https://mail.onwar.com/wwii/tanks/uk/uk019infmk1.html)、[Vickers .50 machine gun](https://en.wikipedia.org/wiki/Vickers_.50_machine_gun)、[Vickers MG: 12.7×81 V/580](https://vickersmg.blog/the-guns/ammunition/12-7-x-81-v-580/)、[Vickers machine gun](https://en.wikipedia.org/wiki/Vickers_machine_gun)
- `a10`: [Cruiser Mk II](https://en.wikipedia.org/wiki/Cruiser_Mk_II)、[Tank-AFV: A10 Cruiser Mk.II](https://tank-afv.com/ww2/gb/A10_Cruiser_MkII.php)、[WWII Tanks: A10](https://www.wwiitanks.co.uk/FORM-Tank_Data.php?I=301)、[Ordnance QF 2-pounder](https://en.wikipedia.org/wiki/Ordnance_QF_2-pounder)、[Besa machine gun](https://en.wikipedia.org/wiki/Besa_machine_gun)
- `cromwell`: [Cromwell tank](https://en.wikipedia.org/wiki/Cromwell_tank)、[Кромвель (танк)（ロシア語版）](https://ru.wikipedia.org/wiki/%D0%9A%D1%80%D0%BE%D0%BC%D0%B2%D0%B5%D0%BB%D1%8C_%28%D1%82%D0%B0%D0%BD%D0%BA%29)、[Ordnance QF 75 mm](https://en.wikipedia.org/wiki/Ordnance_QF_75_mm)、[Besa machine gun](https://en.wikipedia.org/wiki/Besa_machine_gun)
- `churchill`: [Churchill tank](https://en.wikipedia.org/wiki/Churchill_tank)、[Черчилль (танк)（ロシア語版）](https://ru.wikipedia.org/wiki/%D0%A7%D0%B5%D1%80%D1%87%D0%B8%D0%BB%D0%BB%D1%8C_%28%D1%82%D0%B0%D0%BD%D0%BA%29)、[History of War: Churchill III](https://www.historyofwar.org/articles/weapons_churchill_III.html)、[WWII Tanks: Churchill III](https://wwiitanks.co.uk/FORM-Tank_Data.php?I=25)、[IL-2 Sturmovik: Churchill IV](https://il2sturmovik.com/museum/vehicles/churchill-iv/)、[Ordnance QF 6-pounder](https://en.wikipedia.org/wiki/Ordnance_QF_6-pounder)、[Besa machine gun](https://en.wikipedia.org/wiki/Besa_machine_gun)
- `churchill4`: `churchill` と同じ車体の資料、[History of War: Churchill IV](https://www.historyofwar.org/articles/weapons_churchill_IV.html)、[Ordnance QF 75 mm](https://en.wikipedia.org/wiki/Ordnance_QF_75_mm)
- `m10`: [AFV Database: 3in GMC M10](http://afvdb.50megs.com/usa/3ingmcm10.html)、[M10 tank destroyer](https://en.wikipedia.org/wiki/M10_tank_destroyer)、[M10 Wolverine（ドイツ語版）](https://de.wikipedia.org/wiki/M10_Wolverine)、[M10 (САУ)（ロシア語版）](https://ru.wikipedia.org/wiki/M10_%28%D0%A1%D0%90%D0%A3%29)、[76 mm gun M1](https://en.wikipedia.org/wiki/76_mm_gun_M1)、[M2 Browning](https://en.wikipedia.org/wiki/M2_Browning)
- `is2`: [ИС-2（ロシア語版）](https://ru.wikipedia.org/wiki/%D0%98%D0%A1-2)、[IS-2](https://en.wikipedia.org/wiki/IS-2)、[IS tank family](https://en.wikipedia.org/wiki/IS_tank_family)、[ИС-3（ロシア語版）](https://ru.wikipedia.org/wiki/%D0%98%D0%A1-3)
- `is3`: [ИС-3（ロシア語版）](https://ru.wikipedia.org/wiki/%D0%98%D0%A1-3)、[IS-3](https://en.wikipedia.org/wiki/IS-3)

#### 四式中戦車 チト（`chito`）の諸元と出典（2026-12-30 調査）

表の読み方は「追加の 13 車種」と同じ。

| key・型 | 寸法 m | t・hp・km/h | 主砲（砲身 m・m/s） | 貫通 | 装填・弾数 | 装甲 | 旋回 度/秒・俯仰 |
|---|---|---|---|---|---|---|---|
| `chito` 四式中戦車 チト（量産計画型） | 6.34×2.87×2.77 | 30・412・45 | 五式七糎半戦車砲 II型（4.23・821） | 124 / 100（100 m は推定） | 5 秒（推定）・65 | 75(35)・35・35・20（正面の傾斜は推定） / 75(0)・50・50・20（正面の傾斜は推定） | 15（推定）・+20/-6.5 |

履帯の幅は 0.45 m。車体の旋回の速さ・砲塔の外形・損害はゲーム上の値または推定。機銃は `chiha` と同じ毎分 500 発（600 発とする資料もある）。

- **車種の決め方:** 元モデルの題名は「Chi- Ha」だが、九七式中戦車 チハではない。片側の転輪が 7 個、上部転輪が 3 個で、これは四式中戦車の数と合う。九七式と三式中戦車 チヌの転輪は 6 個、五式中戦車 チリは 8 個で、車体に副砲もある。砲塔・砲の上の筒・傾いた車体前面と機銃・後部の斜めの蓋の形は、四式の量産計画型の図面と合う。試作 2 号車（鋳造砲塔）とは砲塔の形が違う。
- **寸法:** 車体長 6.34 m・全高 2.77 m は量産計画型の図面の値。試作 2 号車の全高は 2.87 m。全長を 6.42 m・6.73 m とする資料もあるが、図面に合う値を採った。
- **装甲:** 量産計画型の値は資料になく、試作 2 号車の値を使う。車体の側面は 25〜35 mm の上限、背面は 35 mm（20〜35 mm とする資料と 50 mm とする資料がある）。砲塔の正面は 75 mm（50 mm とする資料もある）。車体正面の傾斜 35 度は図面の前面の板から読んだ推定。
- **貫通:** 当時の資料の 300 m 118 mm・500 m 112 mm を 100 m へ直線で延長し、1000 m は別の資料の 100 mm を使う。どちらも板の種類と当たる角度の記載がなく、垂直とみなした。鋳鋼板での値（100 m 200 mm・1000 m 140 mm）は板が弱く、ほかの車種と基準が違うので使わない。
- **そのほか:** 出力 412 hp（400・500 とする資料もある）、弾数 65（55 とする資料もある）、弾速は一式徹甲弾の試射の値。装填は同じ級の 75mm 砲（`pz4`）と同じ 5 秒と推定。機銃は実車では車体の前と砲塔の後ろにあり、ここではほかの車種と同じく主砲と同じ向きに撃つ。

出典: [四式中戦車](https://ja.wikipedia.org/wiki/%E5%9B%9B%E5%BC%8F%E4%B8%AD%E6%88%A6%E8%BB%8A)、[量産計画型の図面](https://commons.wikimedia.org/wiki/File:Type_4_medium_tank_Chi-To_planned_production_model_01.jpg)、[Type 4 Chi-To medium tank](https://en.wikipedia.org/wiki/Type_4_Chi-To_medium_tank)、[Чи-То（ロシア語版）](https://ru.wikipedia.org/wiki/%D0%A7%D0%B8-%D0%A2%D0%BE)、[Typ 4 Chi-To（ドイツ語版）](https://de.wikipedia.org/wiki/Typ_4_Chi-To)、[Type 5 75 mm tank gun](https://en.wikipedia.org/wiki/Type_5_75_mm_tank_gun)、[五式七糎半戦車砲](https://ja.wikipedia.org/wiki/%E4%BA%94%E5%BC%8F%E4%B8%83%E7%B3%8E%E5%8D%8A%E6%88%A6%E8%BB%8A%E7%A0%B2)、[Type 97 Chi-Ha medium tank](https://en.wikipedia.org/wiki/Type_97_Chi-Ha_medium_tank)、[三式中戦車](https://ja.wikipedia.org/wiki/%E4%B8%89%E5%BC%8F%E4%B8%AD%E6%88%A6%E8%BB%8A)、[五式中戦車](https://ja.wikipedia.org/wiki/%E4%BA%94%E5%BC%8F%E4%B8%AD%E6%88%A6%E8%BB%8A)、[九七式車載重機関銃](https://ja.wikipedia.org/wiki/%E4%B9%9D%E4%B8%83%E5%BC%8F%E8%BB%8A%E8%BC%89%E9%87%8D%E6%A9%9F%E9%96%A2%E9%8A%83)、[Type 97 heavy tank machine gun](https://en.wikipedia.org/wiki/Type_97_heavy_tank_machine_gun)

## 判断の記録

- 2026-12-30: 自動操縦とワールドの接点を分け、試合ルールと独立に 1 両の判断をテストできるようにした。車幅ぴったりの経路は制動や旋回のわずかなずれで壁に掛かるため、余裕のある車線を優先する。

- BedWars のショップでは、所持判定とツールの段階を配布時の素材名で照合する。例えば `minecraft:wooden_pickaxe` と `WOODEN_PICKAXE` は同じ段階として扱う。段階表にない銅の斧・ツルハシも同じ素材の再購入を拒否する。quickbuy の保存と照合には従来どおり設定上の表記を使う。
- 2026-12-23: BedWars の全ライフサイクル監査に基づき、待機室・開始・進行・終了の既知および潜在バグを修正した。主な修正: (1) 待機室での引き戻し判定をアリーナ境界基準から待機ワールド・奈落基準（`shouldReturnToLobby`）へ変更し、別ワールドやアリーナ外の待機室で動けない不具合を解消。(2) `PlayerInteractEvent` の `ignoreCancelled = true` を外し、空中右クリック（`RIGHT_CLICK_AIR`）でのチーム選択・退出・観戦メニュー操作を有効化するとともに、左クリック誤動作・左クリックでのエンダーチェスト誤開閉・オフハンド二重発火・`BedWarsSpecials` 消費後の誤動作を防止。(3) 参加時の `preferredTeam` が待機中常に空文字の `team` を参照していた不具合を `selectedTeam` 参照・パーティー時のみ付与に修正し、カウントダウン中と `start()` 冒頭の両方で `canStartAssigning` による2チーム以上必須チェックを実施（1チームのみでの即勝利を防止）。(4) ジェネレーターの `startLevel` 二重適用（個数と速度倍率）を解消し、ベッド跡地の設置ブロック破壊不可、水バケツの保護範囲外漏れ、水のベッド破壊、Fireball 打ち返し時の `shooter` 優先問題、オーナー退出・死亡後のゴーレム/シルバーフィッシュ/Bedbug/遅延キル、ショップと強化の最大レベル表示・`&` 色コード・`NamespacedKey` 小文字化、日本語・長名チーム名のスコアボード／一時チャット衝突、`PlayerQuitEvent` でのパーティー全員巻き込み、`PlayerRespawnEvent` での観戦状態喪失、勝利チーム残留味方の勝敗判定、`ENDING` スコアボード表示、スポンジ消去の `match.id` 検証、`rejoin` 掃除などを修正した。
- 2026-12-22: BedWars を本家（Hypixel）準拠の挙動へ修正した。購入した防具・ハサミは死亡後も保持し、ツルハシ・斧は1段階下げて最低1段階目を維持する（`BwPlayerGear`）。エンダーチェストはチーム共有ではなく試合内の個人用コンテナ（`EnderChestHolder`）にし、バニラのエンダーチェスト露出も防ぐ。ジェネレーターは `generatorIntervalTicks` で速度倍率に応じて生成間隔を短縮し、`upgrades.time` 未設定時は既定スケジュール（Diamond-II 6分・Emerald-II 12分・Diamond-III 18分・Emerald-III 24分）を適用する。浮遊表示は `Billboard.FIXED` の回転＋上下動にし、ホログラムをブロックの上に配置する。ツール・防具・ハサミの重複購入を抑止し、上位購入時は同系スロットを置き換える。また爆発ジャンプの上向きベクトル、Fireball/BridgeEgg/PopUpTower、Heal Pool・Haste の継続付与、透明化時の防具非表示、スコアボードのチラつき防止、破壊ブロックの拾得所有権を修正した。
- 2026-12-22: 追加対応として OyasaiChat の一時チャンネル API（`TemporaryChannelSpec` / `TemporaryChannelHandle`）と連携し、BedWars のロビー・チーム・観戦チャンネルをメモリ上に生成して `/ch global` 等への自由移動と制限なし `/shout`（試合内全チャンネル配信）に対応した。ロビーでのチーム選択 GUI（未選択者は開始時にパーティー優先で均等割り当て）、防爆ガラスの爆風遮蔽、死亡中オーナーの TNT/矢/ゴーレム攻撃、Fireball 打ち返し帰属、弓ヒット HP 通知、奈落キル時の資源非奪取、Magic Milk / Bedbug / Sponge、トラップ価格 1→2→4、オフハンド（`SWAP_OFFHAND`）すり抜け防止、上位剣取得時の木剣自動消去、生存敵チームのチェスト保護、全員退出チームのベッド自動撤去と個人エンダーチェスト資源ドロップ、`/bw rejoin` のリスポーン待機、水保護・バケツ消去、ジェネレーターのマージ許可・高速化、試合終了トップキラー表示を実装した。破壊ブロックの拾得と地面の矢の回収は意図して許可したまま維持している。

- 2026-10-31: 旧経済設定は `ArenaConfig.load` で変換し、会場全体の検証成功後に保存する。旧 `Vault` / `Vaultre` は両方 `Economy` にする。統合前の実装は両モジュールを同じ参加費・報酬・賭けの条件で扱い、現行の `EconomyRefund` にも専用の返金分岐はないため、返金機能を追加する意味を持たない標準名を選んだ。
- 2026-10-31: 平らな旧経済キーと構造化キーが混在する場合は、構造化キーの値を優先し、平らなキーは構造化側に無い項目だけを埋める（人の判断）。構造化は旧 PvPArena の新しい形式で、最後に動いていた版が読んでいた可能性が高いため。本番の `l1l1Arena_v2`・`snipe_v2` は参加費・賞金・賭けの範囲などが食い違っていた。旧 `modules.vault` と新 `modules.economy` が併存する場合は、意図が判断できないため保存せず拒否する。

- 2026-10-28: Display の `setInterpolationDelay` は値が同じでも毎回クライアントへ送られ（`SynchedEntityData.set` の force）、クライアントは受け取るたびに補間の開始時刻を戻す。毎 tick 呼ぶと、止まっていても直前の向きとの間で回転方向に揺れ続けた。変換（`setTransformation`）が変わった tick だけ、変換と一緒に呼ぶ（`Tank.render`）。座席の teleport も位置が変わった tick だけにする。実機で揺れが消えたことを確認。
- 2026-10-28: 戦車（`tank/`）を OyasaiGames のモジュールとして試作した。独立プラグインにしなかったのは、後で PvP のアリーナ・退避・決済を使い回すため。入力は NMS のパケットではなく Paper の `Player.getCurrentInput()` を毎 tick 読む。砲弾はエンティティではなく自前のレイで判定する。既定は無効・OP 限定。
- 2026-10-28: BDEngine で作ったモデル（ティーガーI H 型と III 号戦車）を読めるようにし、III 号戦車を 4 つ目の車種にした。表示が 1 台 400 枚前後になるので、全表示を土台の乗客にして土台だけを動かす。分類はサーバーで毎回推定せず、手元のツールで一度だけ行い、色分け図で確かめる。
- 2026-10-30: 弾がクロスヘアより下へ飛んでいたので、目から見た先へ砲口から向けるようにした。座席を下げる・運転手を透明にする案より、見た目を変えずに済む（人の指示は「どうするかはともかくクロスヘアから」）。転輪を進んだ距離に合わせて回すようにした（人の指示）。
- 2026-10-30: 主砲が生き物に当たらず、地面での爆発もダメージがなかったので、直撃と爆発のダメージを足した（人の指示）。実際の弾速では弧がほとんど見えない（500 m で約 1.4 m）ため、重力をゲーム上 10 倍にした。
- 2026-10-28: 戦車を第二次大戦の実車 3 種に置き換えた（人の指示: 大型・中型・小型を選べる、左クリック主砲・右クリック機銃）。現代の主力戦車は軽・中・重の区分が薄いため、区分がはっきりした時代を選んだ。右クリックを受けるため、乗車中だけ操縦用アイテムを持たせる（インベントリを丸ごと預からず、空き枠がなければ乗せない）。

- 2026-10-26: PvP の賭けは有効のまま倍率 1.4 を維持し、配当の端数は四捨五入（HALF_UP）して整数にする。
- 2026-10-13: 文書レビューの指摘を関連コードで照合し、無効時のコマンド登録、TNTRun の設定・パーティー・ジャンプ所持上限、復元失敗時のキック、再読込と武器の固定上書きを訂正した。プレイヤー向けの賭け直しは結果だけを案内する。
- 2026-10-13: 再読込時の返金・復元は成功を保証しない。PvP は charged だけを返金対象とし、開始時に consumed になった参加費は返金しない（`PvpEconomy.settle`）。Slot は抽選中に再設定を延期する。肝試し・Toys の初期化例外と負のルーレット間隔について、プラグイン内の制御は確認したがサーバー側の最終挙動は未確認として残す。

## 2026-10-25 経済APIの統合

経済連携は `io.oyasai.economy.api.OyasaiEconomyApi` を ServicesManager から取得する。金額はLongで、通貨IDを引数に渡す。円とトークンに別のAPIサービスは使わない。参照は既存口座だけを扱い、APIによる口座の自動作成はない。詳細は [OyasaiEconomy](../oyasai-economy/PROJECT.md) を参照。

PvPの倍率設定modules.economy.bet.winFactorだけは有限で0以上の小数を許し、省略時は1とする。それ以外の金額設定と支払い記録は整数型だけを受け付ける。PvPの経済モジュールはEconomy/EconomyRefund、設定はmodules.economy、BedWarsの経済設定はeconomy。比例配当は倍率を掛けてから四捨五入（HALF_UP）してLongにし、Longの範囲を超えた試合は全員へ元金を返す。PvPの保存結果が不明な取引は自動再送しない。

### PvP・BedWars・TNTRun の入金と再試行

各ゲームの `payments.yml` に対し、`pvp/PvpEconomy.kt` が報酬・配当・返金を処理します。PvP の精算は引き落としと同じキー、BedWars はイベントから作ったキー、TNTRun は試合と勝者から作ったキーを使います。PvP の通常報酬は呼び出しごとに新しいキーを発行するため、重複防止は同じキーの範囲に限ります。

1. 未送信の入金を `retryable` として保存します。精算では引き落としの `settled` と入金の作成を同じファイル置換で確定します。
2. 送信前に `uncertain` と試行ごとの `attempt` を同期保存します。保存できなければ送信しません。精算額が0円の場合は送信せずに `paid` とし、0円の通常報酬は記録を作りません。
3. 即時拒否（`accepted=false`）なら `retryable` に戻します。受付後は金額の一致する `Success` だけを `paid` にします。遅延完了時は台帳を読み直し、同じ試行が `uncertain` の場合だけ反映します。コミット後に応答を失うと `Failed` でも入金済みの場合があります。例外・キャンセル・停止・結果の保存失敗を含め、不明な入金は照合まで再送しません。
4. 復旧時は旧版の `credits.*.state: pending` を金額・受取人・キーごと残して `uncertain` に移します。旧版では未送信と時間切れを区別できません。自動再送の対象は `retryable` だけです。経済サービスが利用可能なとき、PvP・BedWars は有効化時、TNTRun は既存データがあればゲーム無効時にも復旧します。外製 TNTRun が稼働中は復旧しません。

`PayoutRecoveryTest` は経済サービスの窓口を模擬し、実際の書き込みキューと SQLite で残高と入金件数を再読込します。`DisabledTntrunPayoutTest` は Bukkit を模擬して無効時の起動処理を通します。

### PvP の旧経済設定の読み込み

`PvpEconomyMigration.kt` が旧 `mods` の `Vault` / `Vaultre`（大文字小文字を区別しない）を `Economy` に置換し、他のモジュールを保持する。`modules.vault` の `bet`・`conditions`・`reward` は同じキーで `modules.economy` へ移す。構造化設定の `conditions.winFeePot`・`reward.score`・`reward.winFactor` も保持するが、現在の試合処理はこれらを使用しない。

平らなキーは、構造化側に同じ項目が無いときだけ次の対応で移す（表中のパスは各モジュールの下）。表にない平らな項目と旧イベント倍率 `reward.playerDeath/playerKill/playerScore/trigger/playerWin` は移さず、破棄したキーをアリーナごとに1行で警告する。`permfactors`・`betpot`・`betWinTeamFactor`・`betWinPlayerFactor`・`winrewardPlayerFactor` には対応する処理がない。

| 旧キー | 新キー |
|---|---|
| `entryfee` | `conditions.entryFee` |
| `winreward` / `killreward` | `reward.win` / `reward.kill` |
| `minbet` / `maxbet` | `bet.minAmount` / `bet.maxAmount` |
| `bettime` / `betWinFactor` | `bet.time` / `bet.winFactor` |
| `vminplayers` / `minplaytime` | `conditions.minPlayers` / `conditions.minPlayTime` |
| `winFactor` | `reward.winFactor`（保持のみ） |

参加費・賭け上下限・`reward` の各値は、数値の小数部が0なら Long に変換する。小数部が0でない金額、非有限値、負の金額、Long 範囲外は項目名付きのエラーで拒否し、元ファイルを変更しない。`bet.winFactor` は従来どおり有限で0以上の小数を許す。新形式だけの設定の金額型検査は従来どおり整数型に限定する。

会場全体の検証後、同じフォルダへ `<名前>.yml.bak-pre-economy` を上書きせず作り、一時ファイルから atomic move で元ファイルを置換する。成功時は「移行した」を1行記録する。旧キーがなくなった2回目以降は、ファイル・バックアップ・移行ログに触れない。旧プラグインからの初回取り込みは staging 上のコピーを変換し、旧プラグイン側の原本を変更しない。

4形態を簡略化した合成 YAML により、構造化設定・平らな設定・混在時の優先順位・不正金額の拒否・バックアップ保持・再実行・旧原本の不変性を単体テストする。実サーバーでの移行と決済は別途確認が必要。

## 持ち物隔離との連携（2026-11-25）

PvP・BedWars・TNTRun の `pvp/PlayerStore.kt` と肝試しの退避・復元境界から、Utilities の `MinigameInventoryProtection` サービスを呼ぶ。コマンドやワールド退出の推測には依存せず、GUI・パーティー一括参加・観戦・再接続にも同じ退避処理を適用する。退避は従来のゲーム側ファイル／SQLite を正本として保持する。

開始前の所有権確認と永続退避が完了してから通常のモード別持ち物処理を保留する。復旧記録があるプレイヤーはモジュール初期化時にも保護を取得する。復元はモードを先に戻し、キャンセルされていないことを確認してから持ち物を適用する。プレイヤーデータとモード別持ち物の保存を完了し、保護を解除してからゲーム側の退避を削除する。復元失敗時は退避を残して切断し、切断イベントからの再入も拒否して復元途中の持ち物を操作させない。退出・再参加で無効になった PvP の遅延リスポーン処理は持ち物を書き換えない。肝試しも現在の全スロットと元の選択枠を復元し、保存後に退避を削除する。試合開始時はゲーム用の持ち物を player data に保存してから、進行記録の `inventory-checkpointed` を有効にする。再起動で grace/playing を再開するのはこの記録がある場合だけとし、旧版など記録のない試合は待機へ戻して元持ち物の復元に回す。復元失敗時は対象者を切断する。

Utilities は softdepend / compileOnly。未導入なら従来のゲーム側退避・復元で動くが、導入済みで無効または保護サービスが取得できない場合は処理を拒否する。両プラグインを対応版へ同時更新し、再起動して反映する。`/minigame join` のラッパーや参加ボタンの差替えは不要。

Zombies は将来このプラグインへ合流させ、同じサービスで明示的に連携する。当面の非公開状態参照とコマンド割り込みは Utilities の `ZombiesCompatibility.kt` のみに置き、統合後に撤去する。

### 検証（2026-11-25）

Purpur 26.3 build 2658 の一時サーバーに自動クライアント3人を接続し、29項目を確認。参加・退出・パーティー一括参加・観戦・切断復帰・通常再起動・プロセス強制終了・意図的な保存失敗と復旧で、各43スロットの直列化データ・元モード・選択枠・他モードの保存内容を比較した。Zombies の勝利後の待機ロビーでは保護を継続し、肝試しの再開では元持ち物をゲーム中へ露出しないことも確認した。全388自動テストも成功。GUI の画面表示や本番設定全体の組み合わせは未確認。

## おやさいタイマー（`timer/`）

- 起動と停止は `TimerModule`。設定は `config.yml` の `timer:`、有効化は `games.timer.enabled`。コマンドは `/timer`、権限は `oyasaigames.timer.use`（全員）と `oyasaigames.timer.admin`（OP。開始などのコマンドと全体表示の切り替え）。GUI からの操作は、グループのメンバーなら権限 `use` だけでできる。
- `TimerGroupManager` がグループごとに `TimerManager` を持つ。名簿（`GroupMembership`）と全体表示の状態（`GlobalDisplay`）は Bukkit に依存せず、単体テストで確認する。
- 表示は ActionBar と、任意で `TextDisplay`（`isPersistent=false`。起動時にタグ付きの残りを消す）。ボスバーは使わない。ActionBar は1行のため、全体表示を見ているだけの人は、自分のグループのタイマーが動いている間はそちらが優先される。
- テストが確認するのは、時間の解釈と表示、ゾーンの判定、ポモドーロの進行、グループ名簿、全体表示の対象。複数人での画面表示は自動テストの対象外。

## プラネタリウム（`planetarium/`）

運営が決めた場所にドームを置き、実際の星・星座・天の川を映して上映する。クライアントの MOD やリソースパックは要らない。統合版には表示されない。

- 主なコード: `Projector.kt`（表示エンティティ）、`Screening.kt`（上映・観客・送る量）、`Course.kt`（コースの設定の読み取り）、`Show.kt`（1回の上映の空・明るさ・字幕）、`Stage.kt`（空を暗くして入れ替える）、`Period.kt`（線と名前をいつ出すか）、`Motion.kt`（星の間を飛ぶ道のり）、`View.kt`（離れた場所から見た星の向きと明るさ）、`Meteors.kt`（流れ星と火球の痕）、`Swarm.kt`（多数の板をまとめて出し、動かす）、`Aurora.kt`・`Cluster.kt`・`Galaxies.kt`（オーロラ・球状星団・遠くの銀河の板）、`Cut.kt`（四角い板をひし形・楕円に見せる変形）、`Trails.kt`（星の光跡）、`Glow.kt`（浮かんで消える線・板・文字と、音）、`Pointing.kt`（全員に見える印と共鳴）、`Resonance.kt`（視線が重なったかの判定）、`Crowd.kt`（途中で増える表示を見せる相手）、`Gathering.kt`・`Community.kt`・`Resident.kt`・`Lights.kt`・`Exhibit.kt`・`Draft.kt`・`Drafts.kt`（下の「おやさいの空」）、`MusicBridge.kt`（OyasaiMusic の呼び出し）、`Sky.kt`（天球計算）、`DomePlan.kt`（ドームの設計図）、`DomeBuilder.kt`（建築・取り壊し・照明）、`Theater.kt`（登録と保存）、`StarCatalog.kt`（星の表と、照準に合う星の選び方）、`StarCard.kt`（星の説明）、`Panel.kt`（チェスト画面）、`Controls.kt`（押すブロックと星のクリック）
- テスト: `SkyTest`・`CourseTest`・`ShowTest`・`StarTest`・`PeriodTest`・`MotionTest`・`CoursesTest`・`ProjectorTest`・`StageTest`・`SwarmTest`・`MeteorsTest`・`TrailsTest`・`CosmosTest`・`CometTailsTest`・`RingOccultationTest`・`GiantsTest`・`MarsAndMoonTest`・`IceGiantsTest`・`ResonanceTest`・`PointingTest`・`ResidentTest`・`DrawingTest`・`GatheringTest`・`MusicBridgeTest`・`DomePlanTest`。表示エンティティの見え方は `FakeClient` で再現する
- 有効化は `games.planetarium.enabled`（既定で有効）。`/games reload` では再初期化しない。ドームを登録するまでは何も表示しない。

### 星の映し方

- 星1つ・線1本・文字1つが、それぞれ `text_display` 1体。星と線は、空白1文字の背景板を色つきの四角として使う。全部で約3,940体（星921、天の川1,600、星座線743、街明かりの霞、88星座の名前など。コースで使う星の名前と図形の数だけ増える）。同時に見えるのは多い場面で約1,950体。光跡・星団・オーロラを出すコースはこれより多い（下の「流星・オーロラ・星団・銀河」と「全員に見える印と共鳴」）。
- エンティティはすべてドームの中心（床に立った目の高さ）に置く。天井での位置・向き・大きさは `Transformation` だけで決め、エンティティ自体は動かさない。
- 位置は赤経・赤緯に、コースの時刻ごとの恒星時と緯度から作った1つの回転を掛けて求める（`Sky.rotation`）。東西南北はワールドの方角と一致する。
- サーバーは2秒ごと（早回しでは約0.65秒ごと）に「次に着く姿」を送り、間はクライアントの補間に任せる。星の間を飛んでいる間と年が進む間は、星ごとに動きが違うので0.5秒ごとに送り、見て分からないほどしか動かない星は省く。空が2秒に4度を超えて回る間は、送る間隔を半分にする（直線の補間と実際の弧のずれを抑えるため）。
- **すぐ脇を通る星は、つながずに置き直す**: 星の間を飛ぶ途中で星の向きが1回の更新で0.9ラジアンを超えて変わると、直線の補間では客席を横切る。その星は一度消し、次の位置に出す（`Projector.swings`）。
- **新しく見えるものは、今の空の位置から出す**: 送る姿は最大2秒先のものなので、出したばかりの線をその姿にすると、まだ着いていない星を待って止まって見える。先に見えないまま今の位置へ置き、2 tick 後にほかの星と同じ時刻に同じ姿へ着くよう動かし始める（`Projector.update`・`draw`）。補間は次の更新より2 tick 長くしてあり、見えている空はその分だけ遅れている（`LAG`）。`ProjectorTest` がクライアントの補間を1 tick ずつ再現し、線の両端と名前が星から離れないことを全コースで確かめる。
- **同じ姿は送り直さない**: 補間を始め直す指示だけが届くと、クライアントは直前の動きを最初から再生する。
- 星座の線と名前は、空と一緒に回りながら1.2秒かけて一斉に浮かび、同じ長さで消える。線は指示を1回送り、クライアントの補間に任せる。文字の濃さは補間に任せると途中で飛ぶので、浮かぶ・消える間は1 tick ずつ送る。
- 天の川は、全天写真を色の変わり目で大小の長方形に分けた板。半透明にすると重なりが筋になるため、不透明のまま色の明るさで濃淡とフェードを付ける。夕焼け・朝焼けの板を隠さないよう、その間は出さない（`Show`）。遠すぎて、星の間を飛んでも動かない背景として扱う。
- 濃さ26未満（0..255）の板はクライアントが描かないため、0として扱う。

### 軽くするための決まり

- **床より下のものは描かせない**: 床の下に隠れて見えない星・線・文字は濃さ0として扱い、`viewRange` を0にして更新も送らない。急に現れないよう、床の2ブロック下から出し始める（`Projector.isBelowFloor`）。位置の計算はもともと全部に必要なので、増えるのは比較だけ。
- **中にいる人にだけ送る**: `isVisibleByDefault = false` で出し、中心から30ブロック以内の人にだけ `showEntity` する。34ブロックより離れたら隠す。
- **一度に送らない**: 出現も、人ごとの表示・非表示も、1 tick に250体まで。
- 誰もいなくなって10秒たつと全部消す。エンティティはワールドに保存しない。
- 統合版の人（表示エンティティがない）には送らない。

### 上映

- 同梱の24コース（操作パネルの並び順。1段に7本）:
  - 冬の空と星座の奥行き（`main`、3分12秒）: 冬の星座を結んだあと、オリオン座を南の高い空に置いたまま280光年先まで飛び、手前の星が視界の外へ流れて星座の形が崩れるのを見せる。帰り道では9光年離れた所から太陽を見る。
  - 春と秋の空（`spring_autumn`、2分30秒）: 春の大曲線としし座・おとめ座の奥に、望遠鏡で見える銀河を重ねる。空を半年ぶん回して夏の天の川を通り抜け、ペガススの大四辺形とアンドロメダ銀河へ。夏と冬は天の川の円盤の中を、春と秋は円盤の外を見ていることを示す。
  - 夏の星空（`summer`、2分36秒）: さそり座と夏の大三角のあと、北緯35度から南緯35度へ下り、天の川の中心をほぼ真上に見る。
  - 星団の真ん中（`star_cluster`、2分36秒）: ヘルクレス座の球状星団 M13 まで2万2200光年を飛び、中心から星に埋まった空を見る。地球の暗い空へ戻り、すき間の奥の銀河を灯して終わる。星の位置と色は実測ではなく、星団の密度の式から作ったもの。
  - 星の光跡と百万年の空（`trails_and_time`、2分42秒）: 前半は、4.5等までの全部の星の通った跡を7時間ぶん残す。後半は自転を止めて年だけを進める。西暦1万4千年ごろにベガが真北へ近づき、地球の軸がひと回りして北極星へ戻ったところで軸も止め、100万年までに星座の形が崩れるのを見せて、今へ巻き戻す。
  - 失われた夜空と光の年齢（`lost_and_light`、2分18秒）: 街明かりの下の20個ほどの星から、明かりを落として天の川が見えるまで。そのあと同じ空をいちど闇に戻し、8.6光年のシリウスから天の川まで、近い順に灯し直す。
  - オーロラの下（`aurora`、2分24秒）: 北緯68度。北の低い空の弧が頭上まで昇り、光の筋が一点へ集まって見えるところを通って、北へ引いていく。
  - ガルガンチュア — 事象の地平線へ（`gargantua`、2分48秒）: 南の空に星のない影が開き、背後の星の光が輪になる。降着円盤が灯り、裏側が影の上下へ曲がって見える。円盤の面を1分48秒に横切り、そこから落ちる。影が足元からせり上がり、外の光は頭上の小さな輪へ集まって、2分42.5秒に消える。
  - 10^100年の空 — 宇宙のはじまりと終わり（`universe_history`、2分54秒）: 始まりの火の玉、晴れ上がり、初代星と超新星、今の星空、アンドロメダ銀河と天の川銀河の合体、赤色矮星だけの夜、ブラックホールの最後の閃光まで。
  - 創造の柱 — 星が生まれる場所（`pillars_of_creation`、2分42秒）: 夏の天の川からわし星雲 M16 まで飛び、高さ約5光年の3本のガスの柱の手前を、左から右へ回りこむ。原始星のジェットと若い星の群れを見て、引いた所から全体を眺め、地球の空へ戻る。
  - コズミック・ウェブ — 10億光年の網の目（`cosmic_web`、2分48秒）: いつもの夜空から天の川銀河の外へ出て、マゼラン雲、アンドロメダ銀河、おとめ座超銀河団へと遠ざかる。1分ごろから銀河をつなぐ網が灯り、1分20秒から2分まで全天の網の中を飛ぶ。最後は1粒の光へ急降下して、地球の夜空に戻る。
  - ベテルギウス最期の日 — 超新星とパルサー星雲（`supernova_pulsar`、2分48秒）: 冬の空でベテルギウスがふくらみ、暗くなり、34秒に爆発する。光条と幾重もの光の輪のあと、赤い糸のかごと青白い霧の星雲が頭上に広がる。1分45秒からは、中心の中性子星の光の束が3秒に1回、正面を横切る。
  - 二重太陽 — 炎の滝がかかる空（`binary_sun`、2分48秒）: 薄明の地平線から、しずく形にゆがんだ赤色巨星が昇る。42秒からとがった先のガスがこぼれ、頭上を渡って、小さな星を囲む円盤へ落ちる。2分4秒にジェットと光の輪が噴き上がり、ふたつの太陽の夜で終わる。
  - 流星嵐の夜（`meteor_storm`、2分24秒）: しし座流星群。1分に15個から始まり、1分たつころには900個、約45秒の山場は1分に4,500〜6,000個（視野の中に常に30本ほど）。字幕は4つだけ。
  - 今夜の空（`tonight`、2分24秒）: 日付に合った空を、星座線を出したまま4時間ぶん回し続ける。
  - 冬の星座（`winter`、5分）: 止めた空に全部の星座線を出し、星を調べながら眺める。
  - おやさいの空（`oyasai_sky`、5分）: プレイヤー1人にひとつずつ星がある空。9時間ぶんをゆっくり回す。詳しくは下の「おやさいの空」。
  - 早回し（`fast`、1分36秒）: `main` の2倍速
  - 彗星のふたつの尾（`comet_tails`、2分24秒）: 南東に灯った彗星が、太陽に見立てた金色の点のまわりを南西へ回る。30秒ごろに尾がふたつに分かれ、青いイオンの尾は太陽の反対へまっすぐ、金色のちりの尾は曲がって広がる。1分12秒に青い尾が天頂を越え、そのあと青が先に西へ振れて、金の扇が後を追う。
  - 氷の環に消える星（`ring_occultation`、2分42秒）: 南の空に、二重の環を持つ架空の惑星が浮かぶ。シリウスは青い外の環でかすみ、すき間で一度輝き、内の環と惑星の裏で消える。反対側では逆の順に戻る。
  - 土星 — 環の影をくぐる旅（`saturn_shadow`、2分48秒）: 金色の星だった土星へ一気に近づき、天井いっぱいの環と縞を見る。1分28秒に環の面をすれすれに抜け、夜の側へ回り込むと、透けて光る環を本体の影が断ち切っている。遠くにタイタンが浮かび、地球の空へ戻る。
  - 木星と4つの月 — ガリレオが見た時計（`jupiter_moons`、2分48秒）: 木星と4つの光の点から始まり、47秒ごろに大赤斑が正面を通る。1分15秒ごろから、月が雲の上に黒い影を落として走る。夜の側で両極のオーロラを見て、イオの噴煙を見上げて終わる。
  - ふたつの夕焼け、青い地球 — 火星と月の空（`mars_and_moon`、2分48秒）: 前半は火星。塵で赤茶けた空に小さな太陽が沈み、そのまわりだけが青く染まる。フォボスは西から昇って東へ抜ける。1分5秒に短く暗転し、後半は月。黒い空の同じ場所に浮かぶ地球が、三日月の形から満ちて欠け、2分15秒ごろ太陽を隠して赤い輪になる。
  - 天王星・海王星 — 横倒しの環とペイル・ブルー・ドット（`ice_giants`、2分48秒）: 南の高い空で天王星の13本の環が正面を向き、4つの衛星が縦に回る。1分12秒から海王星へ移り、暗い嵐と白い巻雲の前をトリトンが横切る。2分すぎに太陽の方へ振り返り、光の帯の中の水色の点（地球）だけを残して終わる。
- 前置きは短くする。日没から始まるコースは約22秒で満天と天の川になり、夜から始まるコースは3秒で星が出そろう。夜明けは約13秒。
- `ShowTest` で同じ字幕の繰り返しと、静止観察用の「冬の星座」を除く5秒超の静止を調べる。`CosmosTest` は宇宙の旅で星が消えた時間も調べる。
- `cosmos` は、専用の板の群れで天球ごと作り替える演目を選ぶ（`gargantua`・`universe_history`・`pillars_of_creation`・`cosmic_web`・`supernova_pulsar`・`binary_sun`・`comet_tails`・`ring_occultation`・`saturn_shadow`・`jupiter_moons`・`mars_and_moon`・`ice_giants`）。時刻は上映内の秒で決めてあり、`speed` を変えても曲は追従しない。板は半径22〜30に置いて透過描画し、文字も同じ描き方に切り替える。`/pla info` で上映開始からの最大表示数と更新の最長時間を確認できる。
  - 透ける板は、置き場所が遠い順に描かれる。遠いものほど外側に置けば、描く順番が前後の順になる。
  - 濃さの下限は11%で、それより薄い板は色のほうが暗くなる。暗い板は奥の光を1枚ごとに弱めるので、ほとんど見えない板は出さない（`null` を返す）。
  - 短い時間で明るさを変える大きな板は、1組にして同じ tick に送る。姿は10 tick おきに送るので、ずれると途中の色の差で1枚ずつの形が見える（火の玉の下地）。
  - 1枚の板に続けて別の役をさせるときは、間に10 tick より長く `null` を返す。続けて出すと、前の場所から次の場所へ滑って見える。
  - `gargantua`（`Gargantua.kt`）: 回転しないブラックホールのまわりを曲がる光の道筋を先に計算し、円盤の1点ごとに、どの向きに見えるかを表から引く。円盤は内側ほど速く回り、近づく側を青白く明るく、遠ざかる側を赤く暗くする。質量・円盤の濃さ・落下中の見え方は演出上の設定。
  - `universe_history`（`History.kt`・`Merger.kt`）: 2つの銀河の中心を重力と摩擦で動かし、その引力の中で星と雲を1つずつ動かす。潮汐の尾はこの計算から出てくる。初めの位置と速さは見えやすい一例で、観測値からの予測ではない。約40億年後の衝突も、起こりうる未来のひとつ。
  - `pillars_of_creation`（`Pillars.kt`）: 柱・星雲・星を光年単位の立体に置き、見る場所からの向きと隔たりを毎回計算して映す。柱の形は写真に似せた創作で、M16 までの約7,000光年は概数。
  - `cosmic_web`（`CosmicWeb.kt`）: 太陽系からの隔たりを対数で縮めて置き、どこまで遠ざかっても次の景色が見えるようにする。網は、散らした点のあいだの空洞の境目（ボロノイ分割の辺）をたどって作った創作で、観測された銀河の配置ではない。
  - `supernova_pulsar`（`Supernova.kt`）: 光の束が正面を横切る時刻は `PULSE` と `PERIOD` で決まり、曲の一打と同じ時刻。実際のベテルギウスがいつ爆発するかは分からない。閃光と光の束の板は、2 tick おきに送る組（`Plan.swift`）に入れて滑らかに動かす。
  - `binary_sun`（`Binary.kt`）: 赤い星の形は、2つの星の重力と遠心力が釣り合う面（ロシュ・ローブ）を、ガスの滝は、釣り合いの点からこぼれた粒の道すじを計算して作る。星の大きさの比と、円盤・新星が同時に見える進み方は演出上の設定。
  - `comet_tails`（`CometTails.kt`）: 南の空に接する平面（`Sheet`）の上で頭の道のりと尾の長さを決め、太陽の目印と反対の向きから2つの尾の形を毎回求める。色・大きさ・向きの変わる速さは演出上の設定で、実在の彗星の位置や軌道ではない。太陽の目印は専用の板で、星表の太陽とは別。尾は、面を作る広く淡い板と、位置・長さ・幅を乱数で散らした細い筋を重ねる。先端は色と幅で空へ溶かす。頭と太陽は、大きさと向きを変えた四角を26段重ねた丸いにじみで、`sparkle` は使わない。
  - `ring_occultation`（`RingOccultation.kt`）: 惑星を球（中心まで22.9ブロック、半径2.4）、環を傾いた円盤（惑星の半径の1.28〜2.5倍）として空間に置くので、どの席でも中心がそろい、手前の環は惑星の前を、奥の環は裏を通る。重なる順は板の真ん中までの遠さで決まるため、惑星の暗い下地は表面の板より奥へ離す。奥の環には惑星の影が落ちる。星を隠す `veil` も同じ球と円盤に視線を当てて求め、星表の全部の星を判定するので、隠れた星は照準でも選べない。計算は中央の席が基準で、端の席では隠れる時刻が少しずれる。星の姿は2秒おきに送るので、消える・戻る瞬間には最大2秒ほどの幅が出る。惑星と環は架空で、日時や軌道の予報ではない。
  - `saturn_shadow`（`Saturn.kt`）・`jupiter_moons`（`Jupiter.kt`）: 宇宙船から見た天体を `Voyage.kt` の `Sight` で、平らな面を通さず向きへ直接移す。天井いっぱいに広がっても輪郭は円のまま。宇宙船の道のりは、距離・緯度・経度・画面の傾きの `Curve` で決める。太陽の向き・環の比率・大赤斑の緯度は本物に合わせ、月の大きさと軌道は見やすく誇張した演出上の値。
    - 本体（`Globe`）は、見かけの円盤に留めた板の色だけを地表に合わせて変える。自転しても継ぎ目や穴ができない。木星の細い雲と大赤斑の渦は、地表と一緒に動く別の板。
    - 環の面は、投影した2辺に合わせた平行四辺形（`tile`）を輪ごとに敷く。手前の環は本体より客席に近く、奥の環は遠くに置く。環に落ちる影の縁は、空と同じ色の帯で切りそろえる。
    - 現れるときと消えるときは、濃さを変えずに色を空の暗さ（`NIGHT`）へ近づけ、溶けきってから板を片付ける。薄くすると、奥の暗い板がひび割れのように見えるため。
  - `mars_and_moon`（`MarsAndMoon.kt`・`Atlas.kt`）: 火星の空は、向きと太陽からの離れ方で色を決めた広い板を重ねて作る。地球は南の高さ54度に固定し、太陽の向きから昼夜の境を求める。大陸は海岸線をあらく写した多角形、雲は乱数の模様で、実際の天気ではない。満ち欠けと食は約80秒に縮めてあり、地球の大きさ（見かけの幅およそ28度）も実際の約2度より大きい。
  - `ice_giants`（`IceGiants.kt`）: 環の半径の比は実際の13本に合わせ、幅と明るさは見えるように強めた。惑星は点の大きさから近づけ、点に戻して遠ざける。大暗斑は1989年に探査機が見た姿で、今は消えている。太陽・地球・光の帯は、1990年の写真をもとにした模式図。
  - `mars_and_moon` と `ice_giants` の惑星は `Sphere.kt` で描く。奥を隠す下地、色むらを作る淡い板、輪郭に沿う細い板の順に重ね、乱数の位置は作るときに一度だけ決める。濃さを下げて消すと下地の継ぎ目が黒いひびに見えるため、色を黒へ落とすか、点まで小さくして消す。前半と後半は `relay` で同じ板を使い回し、間に1秒の空きを挟む。
  - `comet_tails`・`ring_occultation`・`mars_and_moon`・`ice_giants` は、濃さ0.11未満の光を板にしない。`Swarm.argb` は薄い光を「暗い色の板」に変えるので、重ねると奥の光を遮り、灰色の角が見えるため。薄くしたいときは `Swarm.FAINTEST` を境に板を消し、消す時刻を板ごとにずらす。
  - 板の角やぎざぎざを見せないコツ: 四角い板ではなく両端の細いひし形（`Cut.needle`）を使い、長いほうを色の変わらない向き（流れや等高線）に沿わせて重ねる。縁は細く、色を空へ近づける。
- 上映中は始め直せない。止められるのは始めた人と運営で、始めた人が中にいなければ誰でも止められる。
- 上映していない間は、照明をつけて日没前の空で待つ。
- **始まりと終わりは、その場で暗くしてから入れ替える**（`Stage`）: 今の空と照明を動かさずに1.4秒で真っ暗にし、0.4秒置いて次の空を並べ、明るくする（始まりは1.2秒、待機のたそがれは2.2秒）。暗くしている間は空の時刻を止めるので、星が回って見えることはない。途中で止めたときも、終わりまで見たときも同じ。`StageTest` が、暗くなり始めてから待機に戻るまでの星の動きを全コースで確かめる。

### コース

1本が YAML 1ファイル。同梱は `src/main/resources/planetarium/courses/`、サーバーで足すものは `plugins/OyasaiGames/planetarium/courses/<ID>.yml` に置き、`/pla reload` で読み直す。同じ ID なら同梱のものを置き換え、`enabled: false` だけのファイルなら隠す。上映中のドームには、終わってから反映する。

```yaml
title: 夏の星空
description: [さそり座と夏の大三角]
icon: SUNFLOWER # 操作パネルのアイテム
order: 20 # 小さいほど左
minutes: 6
sunset: 292 # 日没の方位（北0、東90）。書かなければ夜から始まる
sunrise: 68 # 日の出の方位。書かなければ夜のまま終わる
sky: # at 分に見せる空。途中では止まらず滑らかに通る
  - { at: 0, hour: 15.5, latitude: 35 }
  - { at: 6, hour: 19, latitude: 35 }
star-names: [ベガ, アルタイル, デネブ] # 名前を出す星
figures: # 線と名前を出す星座
  - { constellations: [さそり座], from: 1.1, to: 3 }
all-figures: { from: 4.5, to: 5 } # 全88星座
guides: # 星座とは別に結ぶ図形
  - { stars: [ベガ, アルタイル, デネブ], from: 2.6, to: 3.4 }
travel: # 太陽系を離れる道のり。途中の点では止まらない
  - { at: 3.4, toward: ベガ, light-years: 0 }
  - { at: 3.8, toward: ベガ, light-years: 20 }
  - { at: 4.4, place: [279.2, 38.8], light-years: 0 }
meteors: # 流れ星。radiant（放射点）から広がる
  - { radiant: [48, 58], per-minute: 5, from: 1, to: 3 }
  - radiant: [154, 22]
    from: 3
    to: 5
    per-minute: [{ at: 3, count: 15 }, { at: 4, count: 1500 }, { at: 5, count: 0 }]
streaks: # 時刻と道筋を決めた流れ星。[方位, 高度]
  - { at: 0.5, from: [84, 60], to: [28, 24] }
aurora: # light は明るさ、rise は0で北の低い空、1で頭上
  - { at: 0, light: 0, rise: 0 }
  - { at: 2, light: 1, rise: 1 }
cluster: { place: [250.4, 36.5], light-years: 22200, stars: 2600 } # 球状星団
galaxies: # 遠くの銀河。level を上げると明るいものから灯る
  - { at: 4, level: 0 }
  - { at: 5, level: 1 }
marks: # 空の1点に付ける印と名前
  - { place: [250.4, 36.5], text: 球状星団 M13, from: 1, to: 2 }
horizon-distance: # 太陽系から limit 光年までの星だけを出す
  - { at: 0, limit: 0 }
  - { at: 1, limit: 15 }
city-light: # 街明かり。1 で2等星まで、0 でなし
  - { at: 0, level: 1 }
  - { at: 2, level: 0 }
trails: { from: 1, to: 4 } # 星の通った跡を残す
players: true # プレイヤーの星と、みんなの星座を出す（既定は false）
music: summer_galaxy # 曲。名前なら <名前>.oyasai、数字なら OyasaiMusic の曲 ID
music-loop: true # 上映が終わるまで繰り返す（既定は false）
captions:
  - { at: 1.1, text: 南の空　さそり座 }
```

- 必須は `title`・`icon`・`minutes`・`sky`。ほかに `milky-way: false`（天の川を出さない）、`speed`（速さ）、`base: <ID>`（別のコースを土台にして、書いた項目だけ置き換える。自分の ID を書けば同梱のコースの一部だけを変える）がある。
- `hour` は恒星時で、真南に来る赤経と同じ。1時間で1、1か月で約2増える。24を超えて書くと、そのまま回り続ける。目安は、東京の20時で1月1日が3、4月1日が9、7月1日が15、10月1日が21。
- `hour` の代わりに `tonight` を書くと、現実の日付から東京の空を計算する。値は、始まりの時刻から何時間後か。始まりは、19時〜翌1時ならその時刻、それ以外は次の20時。この場合だけ、字幕に `{date}`・`{time}` を使える。
- `sky` の途中の時刻では止まらない。止めたいところは、同じ値を続けて2つ書く。`city-light`・`horizon-distance` も同じ。
- 同じ星座の時間が重なるときは、先に出したまま続ける。
- `travel` は、太陽から見た向き（星の名前 `toward` か、`place: [赤経, 赤緯]`）と距離で場所を書く。両端では止まり、同じ場所を続けて書くとそこで止まる。星の向きと明るさは、その場所から見たものになる。両端の星が大きく離れた線は消す。遠くへ行った太陽も星として見える。距離は5万光年まで。
- `per-minute` は数字1つなら一定、`at` と `count` を並べると間を滑らかにつないで増減する。上限は1分に10,000個。火球は、同時に多く出すぎないよう、数が増えるほど割合を下げる。
- `streaks` の `from` と `to` は `[方位, 高度]` で書く（90度まで）。`marks`・`cluster` の `place` は `[赤経, 赤緯]`。
- `cluster` の星は `stars`（既定1,500、上限3,000）個。`travel` で近づいて初めて1つずつに分かれて見える。
- `sky` に `year`（西暦）を書くと、地球の軸の首振りと星の動きを計算に入れる。字幕の `{year}` はその年になり、1万年からは「約1万4千」「約52万」のように丸めるので、「西暦{year}年」と書く。`axis-year` を別に書くと、首振りだけをその年で止められる。`axis-year: 27770.5` は軸がちょうどひと回りした年で、`hour` を24増やしておけば今と同じ空の向きになる。使えるのは前後200万年まで。
- 星の動きは、今の速さと向きのまま直線で延ばしたもの。地球に近づく・遠ざかる分の速さは表になく、明るさも変えない。先の年ほど実際の空からは外れるので、「今の速さで飛び続けた空」として見せる。星座線は、今の長さと向きからのずれが大きいものから順にほどけて消え、今へ戻るとまた現れる。見えなくなるのは、ずれが元の線の長さと同じになったとき（6度より短い線は6度、長い線でも星座線は15度、`guides` の図形は22度まで）。薄れ始めるのはその半分から。星座の名前は4万年から8万年にかけて消える。
- `horizon-distance` の間は距離の対数でつなぐ。境目の星は15%先まで薄く出す。天の川は3,000光年から見え始め、2万6千光年で出そろう。
- `city-light` は、見える等級を下げ、地平線に白橙の霞を出す。霞も天の川も不透明な板なので、天の川は霞がほぼ消えてから出す。
- `trails` は、表にある全部の星（4.5等まで）に付く。3.2等までは太くはっきり、それより暗い星は暗いほど細く淡く描き、折れ線の区切りも粗くして本数を抑える（`Trails.Pen`）。`to` の約3秒前から溶け始め、`to` には消えている。天の川と重なると見づらいので、`milky-way: false` と一緒に使う。
- 字幕の `{stars}` は、そのとき地平線より上に見えている星の数になる。星の表は4.5等まで。
- 字幕は7秒で消える（次の字幕が来ればそこで替わる）。字幕の `{distance}` は、地球からの距離（光年）になる。
- 字幕の `{brightest}` は、そのとき見えているいちばん明るい恒星の名前と方角になる。
- 星座と星は日本語の名前で書く。名前は `names.csv` と `stars.csv` にあるものだけ使える。月と惑星は星の表にない（惑星などを見せる演目は、`cosmos` の板で描く模式図）。
- 書き間違いのあるコースだけを外し、場所と理由をログと `/pla reload` の返事に出す。知らない項目も書き間違いとして扱う。
- コースの本数に上限はない。操作パネルは1ページに21本（7本×3段）まで並べ、超えると下の段に「前のページ」「次のページ」を出す。同梱が24本なので、標準で2ページになる。21本以下ならボタンは出ない。見ているページは画面ごとに覚え、残り時間の書き直しでは変わらない。

### 流星・オーロラ・星団・銀河

- 四角い板のままでは角が見えるので、`Cut` で細長いひし形か、回した板の重ね合わせによる丸に変える。
- **流星**: 青白く速いもの、白い標準、琥珀色の明るいものがあり、約6%が火球になる（多いときは割合を下げる）。火球の通り道には淡い痕が約2.4秒残って溶ける。
- **オーロラ**: 細い縦の板を3枚の幕に並べ、下端の緑から上端の赤紫まで4層を重ねる。約3,000枚。
- **星団**: 中心ほど密な分布（プラマー分布）を固定の種で作るので、毎回同じ並びになる。明るい星だけ板を重ねて丸いにじみと光条を付け、残りは小さな1枚にする。1つの星の板は必ず同じ tick に送る（ずれると、近づくときに星が伸びて見える）。
- **銀河**: 12等までの687個を、長径と短径の割合に合わせた楕円で出す。見やすいよう実際より大きくしてあり、傾きの向きは表にないので実際とは違う。
- オーロラと火球の痕は `isSeeThrough` にする。奥行きの判定があると、交差した板の境目が四角く切れて見えるため。手前の物も透けるので、視界に建物が入らない高い空だけで使う。
- **オーロラの半径（30）は、文字の半径（21）より必ず大きくする**: 透ける表示は、エンティティの置き場所（translation を含む）がカメラから遠い順に描かれる。オーロラを文字の近くに置くと、星の名前が幕に沈んで読めない。オーロラのコースだけ、文字も透ける表示にして同じ順番に並べる。
- 板の形と動きは、コースを読み込むときに計算しておく（`Course.swarms`）。上映中は、1 tick に50体ずつ、使う3秒前から出す。
- 同時に見える数は、観客1人の実測で最大約4,200体（`star_cluster`）。

### 文字の向き

- 文字の上は天頂へ向ける。天頂では向きが決まらないので、高さ77度から87度にかけて南向きへ切り替える（`Sky.level`）。向きは天井での場所だけで決まり、観客がどこを見ていても変わらない。
- 向きが決まらない点は、天井のどこかに必ず1つ残る（この決め方では南の高さ79度あたり）。範囲と方角は、高さ76度までの文字が傾かず、天頂の近くを通る名前が急に回ることも少ない組み合わせを、全コースで測って選んである。
- 頭上で文字が速く回る間は、直線の補間で星から離れないよう、その文字だけ5 tick ごとに送る。

### 星の説明

- 上映中に空を左クリックすると、照準から3度以内でいちばん合う星（明るい星を少し優先）の名前・星座と符号・等級・距離・色と表面温度を、その人にだけ8秒出す。
- 説明はその場に0.5秒かけて浮かび、同じく薄れて消える。出ている間は星と一緒に動く。位置が変わらないときは送り直さない（補間を始め直す指示だけが届くと、クライアントが直前の動きを最初から再生するため）。
- 当たり判定用のエンティティは置かない。目の位置と向きから、サーバーが各星の今の位置との角度を計算する。中心から離れた席でも、その席から見える向きで選ぶ。
- 右クリックにしないのは、素手で空を右クリックしてもクライアントが何も送らないため。
- 距離は測定の確かさに合わせて丸め、誤差が2割を超えるものはそう表示する。

### 宇宙の演目の見どころ

- ブラックホール、宇宙の歴史、創造の柱、コズミック・ウェブ、超新星、二重太陽、彗星、氷の環の8演目では、上映時刻に合わせて解説を出す。カードは本人だけに160 tick 表示し、対象を追って動く。対象が消えるとカードも枠も消える。
- 2027-01-02 の設計判断。演目によって板の奥行きが違うので、`CelestialTarget.kt` の `Hotspot.at` はドーム中心から実際の板までの相対座標にした。目からその点への角度が `radiusDeg` 以内なら照準に最も近い見どころを優先し、範囲外は従来の恒星判定を使う。黒い影は縁の光、環のすき間は両側の帯が見える間だけ選べる。
- 追加するときは演目のファイルで、描画中だけ次のように返す。`visibleHotspots()` の分岐に `Cosmos.COMET -> CometTails.targets(s)` のように登録する。`s` は描画と同じ `scene.t * 60`。未登録なら空のリストになる。ID は演目名と部位名を組み合わせ、移動中も変えない。音の段は `Pointing.SCALE` の 0〜4。解説は1行ずつ渡す。

```kotlin
fun targets(s: Double) = buildList {
  if (s in 4.0..140.0) {
    add(Hotspot("comet.head", head(s).mul(HEAD.toFloat()), 4.0, 0x8CEBD2, 2,
        "彗星の核とコマ", "氷とちりの小さな核", "気体とちりが核を包んでいます"))
  }
}
```

`HotspotCourseTest` は全コースで対象の高さと客席3か所からの照準を毎 tick 検査し、板の更新周期と出現・消滅の境目で投影結果に照らす。`HotspotTest` はカード、枠、音、恒星との重なりを検査する。

### 全員に見える印と共鳴

- 説明が出ている星や見どころをもう一度左クリックすると、そこに細い枠と名前が付き、中にいる全員に約4.5秒見える。操作はこの1通りだけ。『おやさいの空』では左クリックで星座を描くので、使えない。
- 選べるのは、上映中に地平線より上に見えている星と見どころだけ。待機中は何も起きない。
- 枠は1人1つ。次の星を指すと前の枠は消えていく。同じ人は1秒に1回まで。同じ星を何人かで指すと、枠は外側へ、名前は下へずらす。
- 指すたびに、アメジストの音を中にいる人だけに鳴らす。五音音階のどの音を鳴らすかは、恒星なら星の色、見どころなら部位ごとの設定で決める。
- 5秒以内に別の人が同じ星か同じ星座の星を指すと、音が2つ続き、その星座の線と名前が全員の天井に5秒浮かぶ。コースで出していない時間でも出す。浮かんでいる間は重ねて出さない。
- 5秒以内に別の人が同じ見どころを指すと、同じ和音に合わせて金色の外枠が浮かぶ。`Cosmos` では本人のカード2体分を含めて1画面4,800体まで。大勢が一斉に指して収まらないときは古い印から組ごとに消す。
- 印・線・光跡は、使うときだけ出して消す。印は1人5体、星座は最大30体、光跡は `trails_and_time` で最大約4,450体（天の川を出さないので、同時に見えるのは約5,000体）。描き始めに一度に置くと重いので、1 tick に80個の星ずつ始める。

### おやさいの空

`players: true` のコースに、プレイヤーの星と、みんなが描いた星座を出す。

- **プレイヤーの星**: 今サーバーにいる全員と、最近ドームに来た人から、合わせて220人ほど。サーバーにいる人の星は1.3等でにじみをまとって4.6秒周期で息づき、いない人は3.6等で静かに光る。姿を隠している運営（metadata `vanished`）は、いない人として扱う。
- 位置と色は UUID だけから決まり、いつも同じ（`Resident`）。明るい星と重ならず、このコースの間に必ず高さ25度より上へ昇る所を選ぶ。計算方法・候補の範囲・星の表を変えると全員の星が動くので、`ResidentTest` が固定の値を確かめる。
- 自分の星は、高さ12度を超えたときに1度だけ、方角をチャットで伝えて説明を出す。まだなら「このあと昇る」と先に伝える。
- 上映中に誰かがサーバーに入ると、その人の星が大きく広がりながら灯り、小さな音と「○○ さんの星が灯りました」で知らせる。同じ上映の間は1人1回。
- **自分の星座**: 上映中の左クリックが、そのまま星を結ぶ操作になる。道具は渡さない（`Drafts`）。最初の星では説明も出し、次の星から線を引く。線は48本まで、1本は45度まで。直前の線の元の星へ戻ると1本取り消し、同じ星をもう一度選ぶと始点が外れて離れた所から描ける。前に引いた線をたどれば枝分かれできる。プレイヤーの星も結べる。
- しゃがみ+左クリックで完成し、名前の入力へ進む。線がなければ始点を外すだけ。操作パネルの「自分の星座を描く」は、上映していなければこのコースを始め、上映中なら描き方を伝える。
- 描いている途中の線と、選んだときの音（星の色で決まる五音音階）は、本人だけに見える・聞こえる。操作の案内はアクションバーに出し、20秒手が止まると字幕に戻す。
- 名前はチャットで受け取り、全体には流さない。1〜12文字で、「座」がなければ補う。90秒で時間切れ。
- 完成した星座は、和音と一緒に全員の天井へ浮かび、名前と作者が付く。1人1つで、描き直すと置き換わる。消すのは操作パネルから（2回押す）。運営は `/pla erase <描いた人>` で消せる。
- 上映中は、同時に4つまで、15秒ずつ順番に浮かべる。中にいる人、サーバーにいる人のものを先に出す。近くに出ている星座や、誰かが描いている所とは重ねない。
- 描きかけは保存しない。ドームを出る・サーバーを抜ける・ワールドを移る・死ぬと片付ける。上映が終わったときに線があれば、名前だけは付けられる。
- 訪れた人の記録は新しい順に250人まで。1分ごとに、変わったときだけ書く。どちらのファイルも一時ファイルに書いてから置き換える。`constellations.yml` に読めない所があれば `constellations.yml.broken` に控えを残し、読めたものだけを使う。
- 同時に見える数は、220人と星座4つ・観客1人の実測で最大約2,000体。

### 曲

- コースに `music` を書くと、空が映り始めるのに合わせて OyasaiMusic の同期再生（`OyasaiMusicApi`）で流す。観客の出入りに合わせて聞く人をそろえ、上映の終わり・中断・全員の退出・プラグインの停止で止める。
- 直接は依存せず、`ServicesManager` から名前で探して呼ぶ。OyasaiMusic がない・曲がない・例外のときは無音で上映を続け、例外はログに残す。
- 曲は名前で書く。サーバーの `planetarium/music/<名前>.oyasai` を先に探し、なければ同梱の `src/main/resources/planetarium/music/` を使う。ファイルを置き換えて `/pla reload` すれば、次の上映から替わる。読めない曲はログと `/pla reload` の返事で知らせ、そのコースは無音で上映する。
- 数字を書くと、OyasaiMusic に登録した曲の ID とみなす。ID はサーバーごとに違うので、同梱のコースには書かない。
- 同梱の曲は、コースの場面と字幕の時刻に合わせて作ってある。`sky`・`travel`・字幕の時刻を変えたら、曲も作り直す。

  | 曲 | コース | 場面との対応 |
  |---|---|---|
  | `winter_depth` | `main` | 0:22 オリオン座で主題、1:04 出発で主題を引き延ばす、2:36 太陽で単音、2:58 夜明け |
  | `winter_depth_fast` | `fast` | 上の曲の時刻を半分にし、伴奏と飛行中の刻みを間引いたもの |
  | `spring_autumn` | 同名 | 0:55 空が回る間は6拍子、1:39 アンドロメダ銀河、2:17 夜明け |
  | `summer_galaxy` | `summer` | 1:01 南へ下ると伴奏が減って旋律が前へ出る、1:43 音域が広がる、1:55 天の川の中心、2:23 夜明け |
  | `star_cluster` | 同名 | 0:06 低い音域で星団へ近づく、1:05 中心で高音が開く（1:48 まで）、1:54 地球へ |
  | `trails_and_time` | 同名 | 0:03 3拍子の輪、1:01 自転と一緒に止まり無音、1:06 年が進む、2:19 今へ戻る |
  | `lost_and_light` | 同名 | 星が増えるほど音域が開く、0:52〜1:00 無音、1:00 から近い星の順に層が重なる |
  | `aurora` | 同名 | 6秒ひと息の波、1:05〜1:42 頭上、そのあと北へ引く |
  | `gargantua` | 同名・`ice_giants` | 0:28 円盤が灯って低音と和音が重なる、1:48 円盤の面を横切る、1:56 から低音が抜けて高い音へ集まり、2:42.5 から無音。`ice_giants` では、円盤の山場に海王星とトリトン、静かな後半に水色の点が重なる |
  | `universe_history` | 同名 | 0:01 始まりの和音、0:17.6 から初代星と同時にひと粒ずつ、1:05〜1:40 深い低音の持続と和音の膨らみ、1:17 銀河の最接近で山場、1:44 合体、2:25 から8回の閃光と同じ時刻に単音、2:51 から無音 |
  | `pillars_of_creation` | 同名 | 0:16 飛行に合わせた分散和音、0:50 柱が立ち上がる、1:25 柱の手前を回りこむ、1:58 若い星の群れで主題、2:29 はじめの音へ戻る |
  | `cosmic_web` | 同名・`mars_and_moon` | 0:00 ひとりの旋律、0:24 銀河の外へ出るほど和音が広がる、1:01 網が灯るにつれて高音の分散和音が増える、1:20 網の全景で主題、2:04 急降下で刻みが走る、2:30 地球の夜空で主和音。`mars_and_moon` では、主題に満ちていく地球、終わりの主和音に赤い輪が重なる |
  | `supernova_pulsar` | 同名 | 0:14 脈のような低音が遅くなる、0:32〜0:34 無音、0:34 爆発で全合奏、0:49 星雲で主題が戻る、1:45 から3秒おきに、光の束と同じ時刻に一打 |
  | `binary_sun` | 同名 | 8分の6拍子。0:17 赤い星が昇って主題、0:42 滝がこぼれる、1:03 滝が渡りきる、2:04 ジェットで長調に変わり山場、2:29 静かに主題の頭へ戻る |
  | `comet_tails` | 同名 | 左に金のちり、右に青いイオンの音。0:15 太陽の目印で主題、0:30 尾と一緒に音が左右へ分かれる、1:12 尾が頭の上まで届いて山場、2:00 尾が短くなるにつれて句も短くなる |
  | `ring_occultation` | 同名 | 3拍子。シリウスは高いベルで、見えている間だけ鳴る。0:15 惑星、0:52 星がかすむ、1:05・2:08 環のすき間で光が戻る、1:27〜1:53 惑星の裏、2:31 終わりの主題 |
  | `gas_giants` | `saturn_shadow`・`jupiter_moons` | 0:00 低い持続音で近づく、0:35 天体が空を覆って主題と、左右を巡る分散和音、1:23 分散和音がまばらになる、1:28 深い低音だけの夜側へ変わる、1:48 から笛の帯が左右に揺れる、2:18 主題が静かに戻る。1:28 は `saturn_shadow` で環の面を抜ける時刻。`jupiter_moons` では月の影の中の日食を語る場面に当たり、笛の帯が夜側とオーロラに重なる |
  | `meteor_storm` | 同名 | 0:04 最初の1筋、1:10〜1:52 山場、2:01 無音、2:08 最後の1筋、2:11 夜明け |
  | `calm_sky` | `oyasai_sky`・`tonight`・`winter` | 2分24秒の繰り返し。星を選んだ音（五音音階）と重なっても濁らない音で作る |

- `gravity_waves`（2分45秒）・`pale_blue_dot`（2分50秒）・`rocket_orbit`（2分50秒）・`total_eclipse`（2分45秒）・`trappist_harmony`（2分45秒）も同梱しているが、まだどのコースも使っていない。繰り返さない曲は、コースと長さをそろえて使う（`CourseTest` が確かめる）。
- 曲の長さは、最後の音符の時刻で決まる。`calm_sky` は、周の終わりに音量0の音符を置いて長さをそろえてある。

### 登録と建築

- 登録（`/pla create`）と建築（`/pla build`）は別の操作。登録だけでも投影は動くので、自作の建物でも使える（内側の半径24ブロックが必要）。
- 建てる場所の床より上に、空気と草花以外のブロックが1つでもあれば建てない。地形は自動で削らない。床の高さにチェストなどがある場合も建てない。
- 建てる前と後のブロックを `originals/<ID>.txt` に控える。取り壊しは、建てたときと同じ種類のままのブロックだけを元へ戻す。あとから人が変えた所には触らない。控えだけを見るので、設計図（`DomePlan`）を変えたあとの版でも、前の版で建てたドームを元へ戻せる。
- 出入り口には折れ曲がった前室を付ける。外の光は1ブロック進むごとに1ずつ弱まるので、道のりを15ブロック以上にすると客席に届かない。`DomePlanTest` が光の広がりを計算して確かめる。
- 標準のドームどうしが重なる距離には登録できない。

### データ

- `plugins/OyasaiGames/planetarium/theaters.yml`: 登録したドーム。読めない登録があれば、上書きで失わないようプラネタリウムだけ起動しない。
- `plugins/OyasaiGames/planetarium/courses/`: サーバーで足したコース
- `plugins/OyasaiGames/planetarium/music/`: サーバーで足した曲（`.oyasai`）。同梱の曲と同じ名前なら、こちらを使う
- `plugins/OyasaiGames/planetarium/originals/`: 建てる前と後のブロック
- `plugins/OyasaiGames/planetarium/visitors.yml`: ドームに来た人の UUID・最後の名前・日時
- `plugins/OyasaiGames/planetarium/constellations.yml`: プレイヤーが描いた星座

### 星のデータ

`src/main/resources/planetarium/` の表の出典と利用条件は、同じフォルダの `CREDITS.txt` にある。

| 表 | 内容 | 出典 | 利用条件 |
|---|---|---|---|
| `stars.csv`・`lines.csv`・`names.csv` | 4.5等までの星、星座線、名前 | [d3-celestial](https://github.com/ofrohn/d3-celestial) | BSD 3-Clause |
| `details.csv` | 距離とスペクトル型 | [HYG Database](https://github.com/astronexus/HYG-Database) | CC BY-SA 4.0 |
| `space.csv` | 星と、星座線の端の暗い星の、距離と1年に動く角度 | HYG Database | CC BY-SA 4.0 |
| `milkyway.csv` | 天の川 | [ESO/S. Brunier](https://www.eso.org/public/images/eso0932a/) | CC BY 4.0 |
| `galaxies.csv` | 12等までの銀河の位置・明るさ・大きさ | d3-celestial | BSD 3-Clause |
| `notes.csv` | 有名な星の一言 | 自作 | — |

ESO の写真は、見る人全員に出典を示すことが条件なので、操作パネルの右下に出典を出している。消さないこと。

## マジカルドリンク（`bar/`）

飲むと「魔力濃度」が上がる、お酒を題材にした魔法の飲み物。実在の酒の名前や飲酒の表現は避ける。

### 構成

- `BarModule` が部品を組み立てる。停止時は、自分で登録したリスナーと定期タスクだけを止める（ほかのゲームのタスクに触れない）。
- `service/` が状態（濃度・臨界・昏倒・お金）、`effect/` が演出、`listener/` が入力、`model/` が定義。
- 発光は `obar_` で始まるスコアボードのチームを使い、自分が付けた発光だけを消す。

### 設定とデータ

- 標準は無効。`games.bar.enabled: true` にしてサーバーを再起動すると有効になる（`/games reload` では有効・無効は切り替わらない）。
- 設定は `config.yml` の `games.bar`。`/games reload` で作り直すため、酔いの状態は消える。
- 酔いの状態はメモリだけに持つ。ログアウトと再起動で消える。
- 酒瓶と落とし物は、アイテムの PDC で見分ける。
- 影響を受ける・受けないは、本人が `/bar on`・`/bar off` で選ぶ。保存はせず、ログアウトすると消える。ログイン時の状態は `default-participation`（標準 `false`）。
- お酒で死ぬ、または昏倒中に死ぬ場合は、ゲームルールに関係なく持ち物と経験値を残す。
- お金は OyasaiEconomy の `yen`。倒れたときに所持金の一部を落とし、誰にも拾われず消えた分は持ち主へ払い戻す。
- `splash.affect-mobs` は標準で `false`。`true` にすると、投げた瓶を浴びたモブも見た目だけ酔う。

### テストが保証する範囲

濃度と段階、状態の移り変わり、設定の読み込み、語尾の辞書、段階ごとの演出設定。飲む・投げる・倒れる動きは、ゲーム内で確認する。
