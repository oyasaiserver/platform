package icu.oyasai.games.tank

/** 車種表。出典は docs/Projects/oyasai-games/PROJECT.md の戦車の節。 */
internal object TankSpecs {
  val all: List<TankSpec> =
      listOf(
              TankSpec(
                  key = "light",
                  label = "小型",
                  model = "M24 チャーフィー",
                  length = 5.03,
                  width = 3.0,
                  height = 2.77,
                  gunLength = 2.92,
                  tonnes = 18.37,
                  horsepower = 220.0,
                  maxSpeedKmh = 56.0,
                  hullTurnDegPerSec = 30.0,
                  turretTraverseDegPerSec = 24.0, // 推定（中型と同程度の旋回として）
                  gunName = "75mm M6",
                  caliberMm = 75.0,
                  muzzleVelocity = 618.0,
                  pen100m = 88.0,
                  pen1000m = 73.0,
                  reloadSeconds = 3.0,
                  ammo = 48,
                  gunElevation = 15.0, // 推定
                  gunDepression = 10.0, // 推定
                  mgName = "M1919A4",
                  mgRoundsPerMinute = 450.0,
                  armor =
                      Armor(front = 25.0, frontSlope = 60.0, side = 25.0, rear = 19.0, top = 13.0),
                  trackWidth = 0.41,
                  turretWidth = 1.9, // 推定
                  turretLength = 2.0, // 推定
                  turretArmor =
                      Armor(front = 38.0, frontSlope = 0.0, side = 25.0, rear = 25.0, top = 13.0),
                  damage = 34.0,
              ),
              TankSpec(
                  key = "medium",
                  label = "中型",
                  model = "V号戦車パンターG型",
                  length = 6.88,
                  width = 3.27,
                  height = 2.99,
                  gunLength = 5.25,
                  tonnes = 44.8,
                  horsepower = 690.0, // 700 PS
                  maxSpeedKmh = 46.0,
                  hullTurnDegPerSec = 18.0, // 推定
                  turretTraverseDegPerSec = 24.0, // 推定
                  gunName = "7.5cm KwK 42 L/70",
                  caliberMm = 75.0,
                  muzzleVelocity = 925.0, // Pzgr. 39/42
                  // 資料は 30 度傾斜板に対する値（100m 138mm、1000m 111mm）。垂直板へは cos30 で割って換算。
                  pen100m = 159.0,
                  pen1000m = 128.0,
                  reloadSeconds = 6.0, // 推定
                  ammo = 79,
                  gunElevation = 20.0, // 推定
                  gunDepression = 8.0, // 推定
                  mgName = "MG 34",
                  mgRoundsPerMinute = 850.0,
                  // 上部前面 80mm・傾斜 55 度、側面 50mm、後面 40mm、上面 16mm。
                  armor =
                      Armor(front = 80.0, frontSlope = 55.0, side = 50.0, rear = 40.0, top = 16.0),
                  trackWidth = 0.66,
                  turretWidth = 2.2, // 推定
                  turretLength = 2.5, // 推定
                  turretArmor =
                      Armor(front = 110.0, frontSlope = 11.0, side = 45.0, rear = 45.0, top = 16.0),
                  damage = 40.0, // ゲーム上の値
              ),
              TankSpec(
                  key = "heavy",
                  label = "大型",
                  model = "ティーガーI",
                  length = 6.316,
                  width = 3.56,
                  height = 3.0,
                  gunLength = 4.93,
                  tonnes = 57.0,
                  horsepower = 690.0,
                  maxSpeedKmh = 45.4,
                  hullTurnDegPerSec = 15.0,
                  turretTraverseDegPerSec = 19.0, // 機関 2000 rpm での高速旋回
                  gunName = "8.8cm KwK 36",
                  caliberMm = 88.0,
                  muzzleVelocity = 773.0,
                  // 資料は 30 度傾斜板に対する値（100m 132mm、1000m 99mm）。垂直板へは cos30 で割って換算。
                  pen100m = 152.0,
                  pen1000m = 114.0,
                  reloadSeconds = 6.0,
                  ammo = 92,
                  gunElevation = 15.0, // 推定
                  gunDepression = 8.0, // 推定
                  mgName = "MG 34",
                  mgRoundsPerMinute = 850.0,
                  armor =
                      Armor(front = 100.0, frontSlope = 0.0, side = 80.0, rear = 80.0, top = 25.0),
                  trackWidth = 0.725,
                  turretWidth = 2.6, // 推定
                  turretLength = 2.8, // 推定
                  turretArmor =
                      Armor(front = 100.0, frontSlope = 0.0, side = 80.0, rear = 80.0, top = 25.0),
                  damage = 50.0,
              ),
              TankSpec(
                  key = "pz3",
                  label = "中型（独）",
                  model = "III号戦車 N型",
                  length = 5.56,
                  width = 2.9,
                  height = 2.5,
                  gunLength = 1.76,
                  tonnes = 23.0,
                  horsepower = 296.0, // 300 PS
                  maxSpeedKmh = 40.0,
                  hullTurnDegPerSec = 20.0,
                  turretTraverseDegPerSec = 15.0, // 推定
                  gunName = "7.5cm KwK 37 L/24",
                  caliberMm = 75.0,
                  muzzleVelocity = 385.0,
                  // Pzgr. 39/1（垂直板への計算値）。成形炸薬弾 Gr.38 Hl/B なら距離によらず 87mm だが、ほかの車種に合わせ徹甲弾にする。
                  pen100m = 54.0,
                  pen1000m = 46.0,
                  reloadSeconds = 4.5, // 毎分 12〜15 発
                  ammo = 64, // 推定
                  gunElevation = 20.0, // 推定
                  gunDepression = 10.0, // 推定
                  mgName = "MG 34",
                  mgRoundsPerMinute = 850.0,
                  // J〜M 型の車体（正面 50mm ＋ 20mm の増加装甲）。傾斜は推定。
                  armor =
                      Armor(front = 70.0, frontSlope = 9.0, side = 30.0, rear = 50.0, top = 16.0),
                  trackWidth = 0.40,
                  turretWidth = 1.9, // 推定
                  turretLength = 2.1, // 推定
                  turretArmor =
                      Armor(front = 57.0, frontSlope = 15.0, side = 30.0, rear = 30.0, top = 10.0),
                  damage = 34.0,
              ),
              TankSpec(
                  key = "chiha",
                  label = "中戦車（日）",
                  model = "九七式中戦車 チハ（新砲塔）",
                  length = 5.52,
                  width = 2.33,
                  height = 2.38,
                  gunLength = 2.25,
                  tonnes = 15.8,
                  horsepower = 170.0,
                  maxSpeedKmh = 38.0,
                  hullTurnDegPerSec = 25.0, // 推定
                  turretTraverseDegPerSec = 15.0, // 推定
                  gunName = "一式四十七粍戦車砲",
                  caliberMm = 47.0,
                  muzzleVelocity = 810.0,
                  pen100m = 70.0, // 推定
                  pen1000m = 50.0, // 推定
                  reloadSeconds = 3.5, // 推定
                  ammo = 104,
                  gunElevation = 20.0, // 推定
                  gunDepression = 15.0, // 推定
                  mgName = "九七式車載重機関銃",
                  mgRoundsPerMinute = 500.0,
                  armor =
                      Armor(front = 25.0, frontSlope = 0.0, side = 25.0, rear = 20.0, top = 10.0),
                  trackWidth = 0.3, // 推定
                  turretWidth = 1.6, // 推定
                  turretLength = 2.0, // 推定
                  turretArmor =
                      Armor(front = 33.0, frontSlope = 0.0, side = 25.0, rear = 25.0, top = 10.0),
                  damage = 28.0,
              ),
              // 戦後の 2 車種の複合装甲は公開値がないので、正面は均質鋼板換算の推定。
              TankSpec(
                  key = "type90",
                  label = "主力（日）",
                  model = "90式戦車",
                  length = 7.5, // 車体長、推定
                  width = 3.33,
                  height = 2.34,
                  gunLength = 5.28,
                  tonnes = 50.2,
                  horsepower = 1500.0,
                  maxSpeedKmh = 70.0,
                  hullTurnDegPerSec = 40.0, // 推定
                  turretTraverseDegPerSec = 40.0, // 推定
                  gunName = "120mm L44",
                  caliberMm = 120.0,
                  muzzleVelocity = 1650.0,
                  pen100m = 500.0, // 推定
                  pen1000m = 470.0, // 推定
                  reloadSeconds = 4.0, // 自動装填、推定
                  ammo = 40,
                  gunElevation = 10.0, // 推定
                  gunDepression = 10.0, // 推定
                  mgName = "74式車載7.62mm機関銃",
                  mgRoundsPerMinute = 700.0,
                  armor =
                      Armor(
                          front = 500.0,
                          frontSlope = 0.0,
                          side = 35.0,
                          rear = 25.0,
                          top = 25.0,
                      ), // 推定
                  trackWidth = 0.6, // 推定
                  turretWidth = 3.0, // 推定
                  turretLength = 3.4, // 推定
                  turretArmor =
                      Armor(
                          front = 550.0,
                          frontSlope = 0.0,
                          side = 60.0,
                          rear = 30.0,
                          top = 30.0,
                      ), // 推定
                  damage = 70.0,
              ),
              TankSpec(
                  key = "type10",
                  label = "主力（日・新）",
                  model = "10式戦車",
                  length = 7.4, // 車体長、推定
                  width = 3.24,
                  height = 2.30,
                  gunLength = 5.28,
                  tonnes = 44.0,
                  horsepower = 1200.0,
                  maxSpeedKmh = 70.0,
                  hullTurnDegPerSec = 45.0, // 推定
                  turretTraverseDegPerSec = 45.0, // 推定
                  gunName = "120mm L44",
                  caliberMm = 120.0,
                  muzzleVelocity = 1780.0, // 推定
                  pen100m = 560.0, // 推定
                  pen1000m = 530.0, // 推定
                  reloadSeconds = 4.0, // 自動装填、推定
                  ammo = 36, // 推定
                  gunElevation = 10.0, // 推定
                  gunDepression = 10.0, // 推定
                  mgName = "74式車載7.62mm機関銃",
                  mgRoundsPerMinute = 700.0,
                  armor =
                      Armor(
                          front = 550.0,
                          frontSlope = 0.0,
                          side = 40.0,
                          rear = 25.0,
                          top = 25.0,
                      ), // 推定
                  trackWidth = 0.55, // 推定
                  turretWidth = 3.0, // 推定
                  turretLength = 3.6, // 推定
                  turretArmor =
                      Armor(
                          front = 600.0,
                          frontSlope = 0.0,
                          side = 60.0,
                          rear = 30.0,
                          top = 30.0,
                      ), // 推定
                  damage = 70.0,
              ),
              TankSpec(
                  key = "hago",
                  label = "軽戦車（日）",
                  model = "九五式軽戦車 ハ号",
                  length = 4.38,
                  width = 2.06,
                  height = 2.13,
                  gunLength = 1.7,
                  tonnes = 7.4,
                  horsepower = 120.0,
                  maxSpeedKmh = 40.0,
                  hullTurnDegPerSec = 30.0, // 推定
                  turretTraverseDegPerSec = 15.0, // 手動、推定
                  gunName = "九四式三十七粍戦車砲",
                  caliberMm = 37.0,
                  muzzleVelocity = 575.0,
                  pen100m = 40.0, // 推定
                  pen1000m = 25.0, // 推定
                  reloadSeconds = 3.0, // 推定
                  ammo = 119,
                  gunElevation = 20.0, // 推定
                  gunDepression = 15.0, // 推定
                  mgName = "九七式車載重機関銃",
                  mgRoundsPerMinute = 500.0,
                  armor =
                      Armor(front = 12.0, frontSlope = 0.0, side = 12.0, rear = 10.0, top = 9.0),
                  trackWidth = 0.25, // 推定
                  turretWidth = 1.2, // 推定
                  turretLength = 1.5, // 推定
                  turretArmor =
                      Armor(front = 12.0, frontSlope = 0.0, side = 12.0, rear = 12.0, top = 9.0),
                  damage = 20.0,
              ),
              TankSpec(
                  key = "sherman",
                  label = "中型（米）",
                  model = "M4A3(75)W シャーマン",
                  length = 5.84,
                  width = 2.62,
                  height = 2.74,
                  gunLength = 3.0,
                  tonnes = 30.3,
                  horsepower = 450.0,
                  maxSpeedKmh = 42.0,
                  hullTurnDegPerSec = 20.0,
                  turretTraverseDegPerSec = 24.0,
                  gunName = "75mm M3",
                  caliberMm = 75.0,
                  muzzleVelocity = 618.0,
                  pen100m = 88.0,
                  pen1000m = 73.0,
                  reloadSeconds = 3.0,
                  ammo = 104,
                  gunElevation = 25.0,
                  gunDepression = 10.0,
                  mgName = "M1919A4",
                  mgRoundsPerMinute = 450.0,
                  armor =
                      Armor(front = 63.5, frontSlope = 47.0, side = 38.1, rear = 38.1, top = 19.0),
                  trackWidth = 0.42,
                  turretWidth = 1.9, // 推定
                  turretLength = 2.3, // 推定
                  turretArmor =
                      Armor(front = 76.0, frontSlope = 0.0, side = 51.0, rear = 51.0, top = 25.0),
                  damage = 34.0,
              ),
              TankSpec(
                  key = "t34",
                  label = "中型（ソ）",
                  model = "T-34-85",
                  length = 6.1,
                  width = 3.0,
                  height = 2.72,
                  gunLength = 4.6,
                  tonnes = 32.0,
                  horsepower = 500.0,
                  maxSpeedKmh = 54.0,
                  hullTurnDegPerSec = 20.0, // 推定
                  turretTraverseDegPerSec = 24.0, // 推定
                  gunName = "85mm ZiS-S-53",
                  caliberMm = 85.0,
                  muzzleVelocity = 792.0,
                  pen100m = 120.0, // 推定
                  pen1000m = 100.0, // 推定
                  reloadSeconds = 8.0, // 毎分 7〜8 発
                  ammo = 56,
                  gunElevation = 22.0,
                  gunDepression = 5.0,
                  mgName = "DT",
                  mgRoundsPerMinute = 600.0,
                  armor =
                      Armor(front = 45.0, frontSlope = 60.0, side = 45.0, rear = 45.0, top = 20.0),
                  trackWidth = 0.5,
                  turretWidth = 2.1, // 推定
                  turretLength = 2.6, // 推定
                  turretArmor =
                      Armor(front = 90.0, frontSlope = 0.0, side = 75.0, rear = 52.0, top = 20.0),
                  damage = 40.0, // ゲーム上の値
              ),
              TankSpec(
                  key = "m3",
                  label = "軽戦車（米）",
                  model = "M3 スチュアート（後期型）",
                  length = 4.53,
                  width = 2.24,
                  height = 2.4,
                  gunLength = 2.1,
                  tonnes = 12.7,
                  horsepower = 250.0,
                  maxSpeedKmh = 58.0,
                  hullTurnDegPerSec = 30.0, // 推定
                  turretTraverseDegPerSec = 20.0, // 推定
                  gunName = "37mm M6",
                  caliberMm = 37.0,
                  muzzleVelocity = 884.0,
                  pen100m = 67.0, // 30 度板の値を換算して延長
                  pen1000m = 52.0, // 同上
                  reloadSeconds = 2.5, // 推定
                  ammo = 103,
                  gunElevation = 20.0,
                  gunDepression = 10.0,
                  mgName = "M1919A4",
                  mgRoundsPerMinute = 450.0,
                  armor =
                      Armor(front = 38.0, frontSlope = 17.0, side = 25.0, rear = 25.0, top = 13.0),
                  trackWidth = 0.295,
                  turretWidth = 1.4, // 推定
                  turretLength = 1.5, // 推定
                  turretArmor =
                      Armor(front = 38.0, frontSlope = 10.0, side = 32.0, rear = 32.0, top = 13.0),
                  damage = 22.0, // ゲーム上の値
              ),
              TankSpec(
                  key = "comet",
                  label = "巡航戦車（英）",
                  model = "コメット",
                  length = 6.4,
                  width = 3.0,
                  height = 2.68,
                  gunLength = 4.2,
                  tonnes = 33.5,
                  horsepower = 600.0,
                  maxSpeedKmh = 51.0,
                  hullTurnDegPerSec = 25.0, // 推定
                  turretTraverseDegPerSec = 24.0, // 推定
                  gunName = "77mm HV",
                  caliberMm = 76.2,
                  muzzleVelocity = 785.0,
                  pen100m = 147.0,
                  pen1000m = 126.0,
                  reloadSeconds = 5.0, // 推定
                  ammo = 61,
                  gunElevation = 20.0,
                  gunDepression = 14.0,
                  mgName = "ベサ",
                  mgRoundsPerMinute = 750.0, // 高速設定 750〜850 の下限
                  // 車体の側面・背面・上面は推定。
                  armor =
                      Armor(front = 76.0, frontSlope = 0.0, side = 32.0, rear = 32.0, top = 14.0),
                  trackWidth = 0.457,
                  turretWidth = 2.0, // 推定
                  turretLength = 2.4, // 推定
                  turretArmor =
                      Armor(front = 102.0, frontSlope = 0.0, side = 63.5, rear = 57.0, top = 20.0),
                  damage = 38.0, // ゲーム上の値
              ),
              TankSpec(
                  key = "kv1",
                  label = "重戦車（ソ）",
                  model = "KV-1（F-34、1941）",
                  length = 6.675,
                  width = 3.32,
                  height = 2.71,
                  gunLength = 3.16,
                  tonnes = 47.5,
                  horsepower = 600.0,
                  maxSpeedKmh = 34.0,
                  hullTurnDegPerSec = 16.0, // 推定
                  turretTraverseDegPerSec = 14.0, // 推定
                  gunName = "76.2mm F-34",
                  caliberMm = 76.2,
                  muzzleVelocity = 655.0,
                  pen100m = 75.0, // 500m・1000m の値から延長
                  pen1000m = 61.0,
                  reloadSeconds = 7.0, // 推定
                  ammo = 114,
                  gunElevation = 25.0,
                  gunDepression = 7.0,
                  mgName = "DT",
                  mgRoundsPerMinute = 600.0,
                  // 車体の傾斜は前面だけを表す。
                  armor =
                      Armor(front = 75.0, frontSlope = 30.0, side = 75.0, rear = 60.0, top = 30.0),
                  trackWidth = 0.7, // 推定
                  turretWidth = 2.4, // 推定
                  turretLength = 2.8, // 推定
                  turretArmor =
                      Armor(front = 75.0, frontSlope = 20.0, side = 75.0, rear = 75.0, top = 40.0),
                  damage = 36.0, // ゲーム上の値
              ),
              // 152mm 榴弾砲も、ほかの車種と同じ「貫通を判定する砲弾」にする。
              TankSpec(
                  key = "kv2",
                  label = "突撃戦車（ソ）",
                  model = "KV-2（1940）",
                  length = 6.67,
                  width = 3.35,
                  height = 3.25,
                  gunLength = 3.7,
                  tonnes = 52.0,
                  horsepower = 600.0,
                  maxSpeedKmh = 28.0,
                  hullTurnDegPerSec = 12.0, // 推定
                  turretTraverseDegPerSec = 8.0, // 推定
                  gunName = "152mm M-10T",
                  caliberMm = 152.4,
                  muzzleVelocity = 457.0,
                  pen100m = 75.0, // 推定
                  pen1000m = 65.0, // 推定
                  reloadSeconds = 20.0, // 推定
                  ammo = 36,
                  gunElevation = 12.0, // 推定
                  gunDepression = 3.0, // 推定
                  mgName = "DT",
                  mgRoundsPerMinute = 600.0,
                  // 車体の傾斜と背面の向き、上面は KV-1 から推定。
                  armor =
                      Armor(front = 75.0, frontSlope = 30.0, side = 75.0, rear = 60.0, top = 30.0),
                  trackWidth = 0.7, // 推定
                  turretWidth = 2.9, // 推定
                  turretLength = 3.0, // 推定
                  turretArmor =
                      Armor(front = 75.0, frontSlope = 0.0, side = 75.0, rear = 75.0, top = 30.0),
                  damage = 70.0, // ゲーム上の値
              ),
              TankSpec(
                  key = "m15",
                  label = "中戦車（伊）",
                  model = "M15/42",
                  length = 5.09,
                  width = 2.28,
                  height = 2.37,
                  gunLength = 1.88,
                  tonnes = 15.5,
                  horsepower = 192.0,
                  maxSpeedKmh = 38.0,
                  hullTurnDegPerSec = 25.0, // 推定
                  turretTraverseDegPerSec = 20.0, // 推定
                  gunName = "47mm L/40",
                  caliberMm = 47.0,
                  muzzleVelocity = 755.0,
                  pen100m = 70.0,
                  pen1000m = 38.0,
                  reloadSeconds = 6.5,
                  ammo = 111,
                  gunElevation = 20.0,
                  gunDepression = 10.0,
                  mgName = "ブレダ M38",
                  mgRoundsPerMinute = 550.0,
                  armor =
                      Armor(front = 42.0, frontSlope = 12.0, side = 25.0, rear = 25.0, top = 15.0),
                  trackWidth = 0.26,
                  turretWidth = 1.5, // 推定
                  turretLength = 1.7, // 推定
                  turretArmor =
                      Armor(front = 45.0, frontSlope = 13.0, side = 25.0, rear = 25.0, top = 15.0),
                  damage = 26.0, // ゲーム上の値
              ),
              TankSpec(
                  key = "m4a2",
                  label = "中型（米・ディーゼル）",
                  model = "M4A2 シャーマン",
                  length = 5.93,
                  width = 2.62,
                  height = 2.74,
                  gunLength = 3.0,
                  tonnes = 29.7,
                  horsepower = 375.0,
                  maxSpeedKmh = 40.0,
                  hullTurnDegPerSec = 20.0, // 推定
                  turretTraverseDegPerSec = 24.0,
                  gunName = "75mm M3",
                  caliberMm = 75.0,
                  muzzleVelocity = 618.0,
                  pen100m = 88.0,
                  pen1000m = 73.0,
                  reloadSeconds = 3.0,
                  ammo = 97,
                  gunElevation = 25.0,
                  gunDepression = 12.0,
                  mgName = "M1919A4",
                  mgRoundsPerMinute = 450.0,
                  armor =
                      Armor(front = 51.0, frontSlope = 56.0, side = 38.0, rear = 38.0, top = 19.0),
                  trackWidth = 0.42,
                  turretWidth = 1.9, // 推定
                  turretLength = 2.3, // 推定
                  turretArmor =
                      Armor(front = 76.0, frontSlope = 0.0, side = 51.0, rear = 51.0, top = 25.0),
                  damage = 34.0, // ゲーム上の値
              ),
              TankSpec(
                  key = "firefly",
                  label = "中型（英）",
                  model = "シャーマン ファイアフライ",
                  length = 5.89,
                  width = 2.64,
                  height = 2.74,
                  gunLength = 4.2,
                  tonnes = 35.3,
                  horsepower = 425.0,
                  maxSpeedKmh = 40.0,
                  hullTurnDegPerSec = 20.0, // 推定
                  turretTraverseDegPerSec = 24.0, // 推定
                  gunName = "17 ポンド砲",
                  caliberMm = 76.2,
                  muzzleVelocity = 884.0,
                  pen100m = 174.0,
                  pen1000m = 150.0,
                  reloadSeconds = 6.0,
                  ammo = 77,
                  gunElevation = 20.0,
                  gunDepression = 5.0,
                  mgName = "M1919",
                  mgRoundsPerMinute = 450.0,
                  armor =
                      Armor(front = 51.0, frontSlope = 56.0, side = 38.0, rear = 38.0, top = 19.0),
                  trackWidth = 0.42,
                  turretWidth = 1.9, // 推定
                  turretLength = 2.7, // 推定
                  turretArmor =
                      Armor(front = 89.0, frontSlope = 0.0, side = 51.0, rear = 65.0, top = 25.0),
                  damage = 42.0, // ゲーム上の値
              ),
              TankSpec(
                  key = "pantherd",
                  label = "中型（独・D型）",
                  model = "V号戦車パンターD型",
                  length = 6.87,
                  width = 3.27,
                  height = 2.99,
                  gunLength = 5.25,
                  tonnes = 44.8,
                  horsepower = 690.0, // 700 PS
                  maxSpeedKmh = 55.0,
                  hullTurnDegPerSec = 18.0, // 推定
                  turretTraverseDegPerSec = 6.0,
                  gunName = "7.5cm KwK 42 L/70",
                  caliberMm = 75.0,
                  muzzleVelocity = 935.0,
                  pen100m = 159.0, // 30 度板の 138 を換算
                  pen1000m = 129.0, // 30 度板の 112 を換算
                  reloadSeconds = 6.0, // 同じ KwK 42 の medium とそろえるゲーム上の値（資料は毎分 6〜7 発）
                  ammo = 79,
                  gunElevation = 18.0,
                  gunDepression = 8.0,
                  mgName = "MG 34",
                  mgRoundsPerMinute = 850.0,
                  armor =
                      Armor(front = 80.0, frontSlope = 55.0, side = 40.0, rear = 40.0, top = 17.0),
                  trackWidth = 0.66,
                  turretWidth = 2.2, // 推定
                  turretLength = 2.5, // 推定
                  // 砲塔の上面は推定。
                  turretArmor =
                      Armor(front = 110.0, frontSlope = 10.0, side = 45.0, rear = 45.0, top = 16.0),
                  damage = 40.0, // ゲーム上の値
              ),
              // 2cm は本来は機関砲。ほかの車種と同じ単発にして、装填を短くする。
              TankSpec(
                  key = "pz2",
                  label = "軽戦車（独）",
                  model = "II号戦車 F型",
                  length = 4.81,
                  width = 2.28,
                  height = 2.02,
                  gunLength = 1.1,
                  tonnes = 9.5,
                  horsepower = 138.0, // 140 PS
                  maxSpeedKmh = 40.0,
                  hullTurnDegPerSec = 30.0, // 推定
                  turretTraverseDegPerSec = 20.0, // 推定
                  gunName = "2cm KwK 30",
                  caliberMm = 20.0,
                  muzzleVelocity = 780.0,
                  pen100m = 27.0, // 30 度板の値を換算
                  pen1000m = 9.0, // 推定
                  reloadSeconds = 0.5, // ゲーム上の値
                  ammo = 180,
                  gunElevation = 20.0,
                  gunDepression = 9.5,
                  mgName = "MG 34",
                  mgRoundsPerMinute = 850.0,
                  // 正面の傾斜 0 度は推定。
                  armor =
                      Armor(front = 35.0, frontSlope = 0.0, side = 15.0, rear = 15.0, top = 10.0),
                  trackWidth = 0.3,
                  turretWidth = 1.3, // 推定
                  turretLength = 1.4, // 推定
                  turretArmor =
                      Armor(front = 30.0, frontSlope = 0.0, side = 15.0, rear = 15.0, top = 10.0),
                  damage = 8.0, // ゲーム上の値
              ),
              TankSpec(
                  key = "pz4",
                  label = "中型（独・IV号）",
                  model = "IV号戦車 H型",
                  length = 5.92,
                  width = 2.88,
                  height = 2.68,
                  gunLength = 3.6,
                  tonnes = 25.0,
                  horsepower = 296.0,
                  maxSpeedKmh = 38.0,
                  hullTurnDegPerSec = 20.0, // 推定
                  turretTraverseDegPerSec = 14.0, // 推定
                  gunName = "7.5cm KwK 40 L/48",
                  caliberMm = 75.0,
                  muzzleVelocity = 750.0,
                  pen100m = 122.0, // 30 度板の 106 を換算
                  pen1000m = 98.0, // 30 度板の 85 を換算
                  reloadSeconds = 5.0,
                  ammo = 87,
                  gunElevation = 20.0,
                  gunDepression = 10.0,
                  mgName = "MG 34",
                  mgRoundsPerMinute = 850.0,
                  // 正面の傾斜と車体上面は推定。
                  armor =
                      Armor(front = 80.0, frontSlope = 10.0, side = 30.0, rear = 20.0, top = 12.0),
                  trackWidth = 0.4,
                  turretWidth = 2.0, // 推定
                  turretLength = 2.3, // 推定
                  turretArmor =
                      Armor(front = 50.0, frontSlope = 0.0, side = 30.0, rear = 30.0, top = 18.0),
                  damage = 38.0, // ゲーム上の値
              ),
              TankSpec(
                  key = "t3476",
                  label = "中型（ソ・76）",
                  model = "T-34-76（F-34、1942）",
                  length = 5.92,
                  width = 3.0,
                  height = 2.405,
                  gunLength = 3.16,
                  tonnes = 30.9,
                  horsepower = 500.0,
                  maxSpeedKmh = 53.0,
                  hullTurnDegPerSec = 22.0, // 推定
                  turretTraverseDegPerSec = 24.0, // 推定
                  gunName = "76.2mm F-34",
                  caliberMm = 76.2,
                  muzzleVelocity = 655.0,
                  pen100m = 75.0, // 500m・1000m の値から延長
                  pen1000m = 61.0,
                  reloadSeconds = 8.0, // 推定
                  ammo = 100,
                  gunElevation = 25.0,
                  gunDepression = 5.0,
                  mgName = "DT",
                  mgRoundsPerMinute = 600.0,
                  // 砲塔正面の傾斜 0 度は推定。
                  armor =
                      Armor(front = 45.0, frontSlope = 60.0, side = 45.0, rear = 40.0, top = 20.0),
                  trackWidth = 0.5, // 推定
                  turretWidth = 1.8, // 推定
                  turretLength = 2.0, // 推定
                  turretArmor =
                      Armor(front = 52.0, frontSlope = 0.0, side = 45.0, rear = 45.0, top = 15.0),
                  damage = 36.0, // ゲーム上の値
              ),
              TankSpec(
                  key = "tiger2",
                  label = "重戦車（独・II型）",
                  model = "ティーガーII",
                  length = 7.38,
                  width = 3.75,
                  height = 3.09,
                  gunLength = 6.25,
                  tonnes = 69.8,
                  horsepower = 690.0, // 700 PS
                  maxSpeedKmh = 41.5,
                  hullTurnDegPerSec = 14.0, // 推定
                  turretTraverseDegPerSec = 19.0, // 機関 2000 rpm での高速旋回
                  gunName = "8.8cm KwK 43",
                  caliberMm = 88.0,
                  muzzleVelocity = 1000.0,
                  pen100m = 233.0, // 30 度板の 202 を換算
                  pen1000m = 191.0, // 30 度板の 165 を換算
                  reloadSeconds = 8.0,
                  ammo = 86,
                  gunElevation = 15.0,
                  gunDepression = 8.0,
                  mgName = "MG 34",
                  mgRoundsPerMinute = 850.0,
                  armor =
                      Armor(front = 150.0, frontSlope = 50.0, side = 80.0, rear = 80.0, top = 40.0),
                  trackWidth = 0.818,
                  turretWidth = 2.7, // 推定
                  turretLength = 3.6, // 推定
                  turretArmor =
                      Armor(front = 185.0, frontSlope = 10.0, side = 80.0, rear = 80.0, top = 44.0),
                  damage = 55.0, // ゲーム上の値
              ),
              TankSpec(
                  key = "vickers",
                  label = "中戦車（英・戦間期）",
                  model = "ヴィッカース中戦車 Mk.I",
                  length = 5.33,
                  width = 2.78,
                  height = 2.82,
                  gunLength = 1.5,
                  tonnes = 11.9,
                  horsepower = 90.0,
                  maxSpeedKmh = 29.0,
                  hullTurnDegPerSec = 20.0, // 推定
                  turretTraverseDegPerSec = 20.0, // 推定
                  gunName = "3 ポンド砲",
                  caliberMm = 47.0,
                  muzzleVelocity = 500.0, // 推定
                  pen100m = 40.0, // 推定
                  pen1000m = 22.0, // 推定
                  reloadSeconds = 4.0, // 推定
                  ammo = 90, // 推定
                  gunElevation = 20.0, // 推定
                  gunDepression = 10.0, // 推定
                  mgName = "ホチキス .303",
                  mgRoundsPerMinute = 500.0, // 400〜600 の中間
                  armor =
                      Armor(front = 6.25, frontSlope = 0.0, side = 6.25, rear = 6.25, top = 6.25),
                  trackWidth = 0.3, // 推定
                  turretWidth = 1.8, // 推定
                  turretLength = 1.8, // 推定
                  turretArmor =
                      Armor(front = 6.25, frontSlope = 0.0, side = 6.25, rear = 6.25, top = 6.25),
                  damage = 24.0, // ゲーム上の値
              ),
              // 計画だけで終わった強化型。装甲は資料の範囲の上限。
              // 幅・高さと砲塔の大きさは、見えている所に当たるよう、見た目のモデルに合わせた。
              TankSpec(
                  key = "9tp",
                  label = "軽戦車（波）",
                  model = "9TP（7TP 強化型、単砲塔）",
                  length = 4.56,
                  width = 1.89, // ゲーム上の値（資料は 2.43）
                  height = 1.84, // ゲーム上の値（資料は 2.30）
                  gunLength = 1.67,
                  tonnes = 10.6,
                  horsepower = 99.0,
                  maxSpeedKmh = 29.0,
                  hullTurnDegPerSec = 28.0, // 推定
                  turretTraverseDegPerSec = 20.0, // 推定
                  gunName = "37mm ボフォース wz.37",
                  caliberMm = 37.0,
                  muzzleVelocity = 810.0,
                  pen100m = 58.0, // 推定
                  pen1000m = 35.0, // 推定
                  reloadSeconds = 6.0,
                  ammo = 80,
                  gunElevation = 25.0,
                  gunDepression = 10.0,
                  mgName = "wz.30",
                  mgRoundsPerMinute = 600.0,
                  // 正面の傾斜・背面・上面は推定。
                  armor =
                      Armor(front = 40.0, frontSlope = 22.0, side = 25.0, rear = 25.0, top = 13.0),
                  trackWidth = 0.32,
                  turretWidth = 1.22, // モデルの実寸
                  turretLength = 1.7, // モデルの実寸
                  // 側面・背面は推定。
                  turretArmor =
                      Armor(front = 40.0, frontSlope = 0.0, side = 25.0, rear = 25.0, top = 10.0),
                  damage = 21.0, // ゲーム上の値
              ),
              // 貫通は 30 度板の 36 / 24 を換算。
              TankSpec(
                  key = "pz38t",
                  label = "軽戦車（独・チェコ製）",
                  model = "38(t)戦車 E/F型",
                  length = 4.61,
                  width = 2.14,
                  height = 2.25,
                  gunLength = 1.77,
                  tonnes = 9.85,
                  horsepower = 123.0,
                  maxSpeedKmh = 42.0,
                  hullTurnDegPerSec = 30.0, // 推定
                  turretTraverseDegPerSec = 20.0, // 推定
                  gunName = "3.7cm KwK 38(t)",
                  caliberMm = 37.0,
                  muzzleVelocity = 741.0,
                  pen100m = 42.0,
                  pen1000m = 28.0,
                  reloadSeconds = 4.0,
                  ammo = 90,
                  gunElevation = 25.0,
                  gunDepression = 10.0,
                  mgName = "MG 37(t)",
                  mgRoundsPerMinute = 650.0,
                  armor =
                      Armor(front = 50.0, frontSlope = 15.0, side = 30.0, rear = 15.0, top = 12.0),
                  trackWidth = 0.293,
                  turretWidth = 1.2, // 推定
                  turretLength = 1.8, // 推定
                  turretArmor =
                      Armor(front = 50.0, frontSlope = 10.0, side = 30.0, rear = 22.0, top = 12.0),
                  damage = 21.0, // ゲーム上の値
              ),
              // 貫通は 30 度板の 34 / 23 を換算。
              TankSpec(
                  key = "pz3e",
                  label = "中型（独・E型）",
                  model = "III号戦車 E型",
                  length = 5.38,
                  width = 2.91,
                  height = 2.44,
                  gunLength = 1.72,
                  tonnes = 19.5,
                  horsepower = 296.0,
                  maxSpeedKmh = 40.0,
                  hullTurnDegPerSec = 20.0, // 推定
                  turretTraverseDegPerSec = 15.0, // 推定
                  gunName = "3.7cm KwK 36",
                  caliberMm = 37.0,
                  muzzleVelocity = 745.0,
                  pen100m = 39.0,
                  pen1000m = 27.0,
                  reloadSeconds = 4.0, // 推定
                  ammo = 131,
                  gunElevation = 20.0,
                  gunDepression = 10.0,
                  mgName = "MG 34",
                  mgRoundsPerMinute = 850.0,
                  armor =
                      Armor(front = 30.0, frontSlope = 9.0, side = 30.0, rear = 21.0, top = 17.0),
                  trackWidth = 0.38,
                  turretWidth = 1.9, // 推定
                  turretLength = 2.0, // 推定
                  turretArmor =
                      Armor(front = 30.0, frontSlope = 15.0, side = 30.0, rear = 30.0, top = 16.0),
                  damage = 21.0, // ゲーム上の値
              ),
              // 同軸の 7.5cm 砲は再現しない。貫通は 30 度板の 1000 m 230・2000 m 200 を換算し、100 m へ延長。
              TankSpec(
                  key = "maus",
                  label = "超重戦車（独）",
                  model = "VIII号戦車マウス（V2）",
                  length = 9.05,
                  width = 3.67,
                  height = 3.66,
                  gunLength = 7.02,
                  tonnes = 188.0,
                  horsepower = 1200.0,
                  maxSpeedKmh = 20.0,
                  hullTurnDegPerSec = 8.0, // 推定
                  turretTraverseDegPerSec = 10.0, // 推定
                  gunName = "12.8cm KwK 44",
                  caliberMm = 128.0,
                  muzzleVelocity = 950.0,
                  pen100m = 297.0, // 推定
                  pen1000m = 266.0,
                  reloadSeconds = 15.0, // 推定
                  ammo = 68,
                  gunElevation = 23.0,
                  gunDepression = 7.0,
                  mgName = "MG 34",
                  mgRoundsPerMinute = 850.0,
                  armor =
                      Armor(
                          front = 200.0,
                          frontSlope = 55.0,
                          side = 185.0,
                          rear = 160.0,
                          top = 55.0,
                      ),
                  trackWidth = 1.1,
                  turretWidth = 3.1, // 推定
                  turretLength = 4.5, // 推定
                  turretArmor =
                      Armor(
                          front = 240.0,
                          frontSlope = 0.0,
                          side = 210.0,
                          rear = 210.0,
                          top = 66.0,
                      ),
                  damage = 75.0, // ゲーム上の値
              ),
              // 主武装は機関銃。撃ち方の仕組みに合わせて 1 発ずつにし、装填を短くする。
              TankSpec(
                  key = "matilda1",
                  label = "歩兵戦車（英・I型）",
                  model = "マチルダI（A11）",
                  length = 4.85,
                  width = 2.5, // ゲーム上の値（資料は 2.28）
                  height = 2.2, // ゲーム上の値（資料は 1.86）
                  gunLength = 0.79,
                  tonnes = 11.2,
                  horsepower = 70.0,
                  maxSpeedKmh = 12.9,
                  hullTurnDegPerSec = 20.0, // 推定
                  turretTraverseDegPerSec = 20.0, // 推定
                  gunName = "0.5 インチ ヴィッカース重機関銃",
                  caliberMm = 12.7,
                  muzzleVelocity = 774.0,
                  pen100m = 18.0,
                  pen1000m = 9.0, // 推定
                  reloadSeconds = 0.25, // ゲーム上の値
                  ammo = 4000,
                  gunElevation = 25.0,
                  gunDepression = 15.0,
                  mgName = "ヴィッカース .303",
                  mgRoundsPerMinute = 500.0,
                  armor =
                      Armor(front = 60.0, frontSlope = 0.0, side = 60.0, rear = 50.0, top = 12.0),
                  trackWidth = 0.292,
                  turretWidth = 1.34, // モデルの実寸
                  turretLength = 1.34, // モデルの実寸
                  // 正面・側面・背面・上面は推定。
                  turretArmor =
                      Armor(front = 60.0, frontSlope = 0.0, side = 60.0, rear = 60.0, top = 10.0),
                  damage = 3.0, // ゲーム上の値
              ),
              // 貫通は 30 度の値 53 / 40（100・1000 ヤード）を換算。
              TankSpec(
                  key = "a10",
                  label = "巡航戦車（英・II型）",
                  model = "巡航戦車 Mk.II（A10）",
                  length = 5.59,
                  width = 2.54,
                  height = 2.64,
                  gunLength = 2.08,
                  tonnes = 14.3,
                  horsepower = 150.0,
                  maxSpeedKmh = 25.7,
                  hullTurnDegPerSec = 22.0, // 推定
                  turretTraverseDegPerSec = 20.0, // 推定
                  gunName = "2 ポンド砲",
                  caliberMm = 40.0,
                  muzzleVelocity = 792.0,
                  pen100m = 61.0,
                  pen1000m = 46.0,
                  reloadSeconds = 3.0,
                  ammo = 100,
                  gunElevation = 20.0, // 推定
                  gunDepression = 15.0, // 推定
                  mgName = "ベサ",
                  mgRoundsPerMinute = 750.0,
                  // 正面の傾斜は推定。
                  armor =
                      Armor(front = 30.0, frontSlope = 0.0, side = 22.0, rear = 12.0, top = 7.0),
                  trackWidth = 0.28, // 推定
                  turretWidth = 1.8, // 推定
                  turretLength = 1.75, // 推定
                  turretArmor =
                      Armor(front = 30.0, frontSlope = 20.0, side = 26.0, rear = 30.0, top = 7.0),
                  damage = 22.0, // ゲーム上の値
              ),
              // 貫通は砲弾が同じ 75mm M3 の値。
              TankSpec(
                  key = "cromwell",
                  label = "巡航戦車（英・クロムウェル）",
                  model = "クロムウェル Mk.IV",
                  length = 6.35,
                  width = 2.91,
                  height = 2.49,
                  gunLength = 2.74,
                  tonnes = 28.0,
                  horsepower = 600.0,
                  maxSpeedKmh = 64.0,
                  hullTurnDegPerSec = 25.0, // 推定
                  turretTraverseDegPerSec = 24.0, // 推定
                  gunName = "75mm QF Mk.V",
                  caliberMm = 75.0,
                  muzzleVelocity = 619.0,
                  pen100m = 88.0,
                  pen1000m = 73.0,
                  reloadSeconds = 3.0, // 推定
                  ammo = 64,
                  gunElevation = 20.0,
                  gunDepression = 12.5,
                  mgName = "ベサ",
                  mgRoundsPerMinute = 750.0,
                  armor =
                      Armor(front = 64.0, frontSlope = 0.0, side = 32.0, rear = 25.0, top = 14.0),
                  trackWidth = 0.356,
                  turretWidth = 1.9, // 推定
                  turretLength = 2.0, // 推定
                  turretArmor =
                      Armor(front = 76.0, frontSlope = 0.0, side = 63.7, rear = 63.7, top = 20.0),
                  damage = 34.0, // ゲーム上の値
              ),
              // 砲塔旋回・俯仰・装填・弾数は同じ砲を積む Mk.IV の値。
              TankSpec(
                  key = "churchill",
                  label = "歩兵戦車（英・III型）",
                  model = "チャーチル Mk.III",
                  length = 7.44,
                  width = 3.25,
                  height = 2.49,
                  gunLength = 2.82,
                  tonnes = 39.6,
                  horsepower = 350.0,
                  maxSpeedKmh = 26.0,
                  hullTurnDegPerSec = 14.0, // 推定
                  turretTraverseDegPerSec = 14.0,
                  gunName = "6 ポンド砲 Mk.V",
                  caliberMm = 57.0,
                  muzzleVelocity = 831.0,
                  pen100m = 115.0,
                  pen1000m = 90.0,
                  reloadSeconds = 5.0,
                  ammo = 84,
                  gunElevation = 20.0,
                  gunDepression = 11.0,
                  mgName = "ベサ",
                  mgRoundsPerMinute = 750.0,
                  armor =
                      Armor(front = 102.0, frontSlope = 0.0, side = 76.0, rear = 51.0, top = 16.0),
                  trackWidth = 0.56, // 推定
                  turretWidth = 2.2, // 推定
                  turretLength = 2.35, // 推定
                  turretArmor =
                      Armor(front = 89.0, frontSlope = 0.0, side = 76.0, rear = 76.0, top = 20.0),
                  damage = 30.0, // ゲーム上の値
              ),
              // 6 ポンド砲を 75mm 砲に替えた車両（Mk.VI と同等）。
              TankSpec(
                  key = "churchill4",
                  label = "歩兵戦車（英・IV型）",
                  model = "チャーチル Mk.IV（75mm 砲）",
                  length = 7.44,
                  width = 3.25,
                  height = 2.49,
                  gunLength = 2.74,
                  tonnes = 39.6,
                  horsepower = 350.0,
                  maxSpeedKmh = 26.0,
                  hullTurnDegPerSec = 14.0, // 推定
                  turretTraverseDegPerSec = 14.0,
                  gunName = "75mm QF Mk.V",
                  caliberMm = 75.0,
                  muzzleVelocity = 619.0,
                  pen100m = 88.0,
                  pen1000m = 73.0,
                  reloadSeconds = 3.0, // 推定
                  ammo = 84, // 推定
                  gunElevation = 20.0,
                  gunDepression = 11.0,
                  mgName = "ベサ",
                  mgRoundsPerMinute = 750.0,
                  armor =
                      Armor(front = 102.0, frontSlope = 0.0, side = 76.0, rear = 51.0, top = 16.0),
                  trackWidth = 0.56, // 推定
                  turretWidth = 1.9, // 推定
                  turretLength = 2.0, // 推定
                  turretArmor =
                      Armor(front = 89.0, frontSlope = 0.0, side = 76.0, rear = 76.0, top = 20.0),
                  damage = 34.0, // ゲーム上の値
              ),
              // 砲塔の上は開いているので、上面はほとんど防げない 1mm にする。
              TankSpec(
                  key = "m10",
                  label = "駆逐戦車（米）",
                  model = "M10 ウルヴァリン",
                  length = 5.97,
                  width = 3.05,
                  height = 2.57,
                  gunLength = 3.81,
                  tonnes = 29.6,
                  horsepower = 375.0,
                  maxSpeedKmh = 48.0,
                  hullTurnDegPerSec = 20.0, // 推定
                  turretTraverseDegPerSec = 4.5,
                  gunName = "3 インチ M7",
                  caliberMm = 76.2,
                  muzzleVelocity = 792.0,
                  pen100m = 125.0,
                  pen1000m = 106.0,
                  reloadSeconds = 4.0, // 推定
                  ammo = 54,
                  gunElevation = 30.0,
                  gunDepression = 10.0,
                  mgName = "M2HB",
                  mgRoundsPerMinute = 500.0,
                  armor =
                      Armor(front = 38.0, frontSlope = 55.0, side = 19.0, rear = 19.0, top = 10.0),
                  trackWidth = 0.42,
                  turretWidth = 2.2, // 推定
                  turretLength = 2.7, // 推定
                  // 上面は推定。
                  turretArmor =
                      Armor(front = 57.0, frontSlope = 45.0, side = 25.0, rear = 25.0, top = 1.0),
                  damage = 38.0, // ゲーム上の値
              ),
              // 貫通は БР-471（とがった徹甲弾）の垂直の値。
              TankSpec(
                  key = "is2",
                  label = "重戦車（ソ・IS-2）",
                  model = "IS-2（1944年型）",
                  length = 6.77,
                  width = 3.07,
                  height = 2.63,
                  gunLength = 5.86,
                  tonnes = 46.0,
                  horsepower = 513.0,
                  maxSpeedKmh = 37.0,
                  hullTurnDegPerSec = 16.0, // 推定
                  turretTraverseDegPerSec = 14.0,
                  gunName = "122mm D-25T",
                  caliberMm = 122.0,
                  muzzleVelocity = 800.0,
                  pen100m = 164.0,
                  pen1000m = 130.0,
                  reloadSeconds = 20.0,
                  ammo = 28,
                  gunElevation = 20.0,
                  gunDepression = 3.0,
                  mgName = "DT",
                  mgRoundsPerMinute = 600.0,
                  armor =
                      Armor(front = 120.0, frontSlope = 60.0, side = 90.0, rear = 60.0, top = 30.0),
                  trackWidth = 0.65, // 推定
                  turretWidth = 2.0, // 推定
                  turretLength = 2.6, // 推定
                  turretArmor =
                      Armor(
                          front = 100.0,
                          frontSlope = 0.0,
                          side = 100.0,
                          rear = 100.0,
                          top = 30.0,
                      ),
                  damage = 68.0, // ゲーム上の値
              ),
              // 正面は上下 56 度・左右 43 度に傾くので、合わせて 66 度にする。
              TankSpec(
                  key = "is3",
                  label = "重戦車（ソ・IS-3）",
                  model = "IS-3",
                  length = 6.9,
                  width = 3.34, // ゲーム上の値（資料は 3.07）
                  height = 2.45,
                  gunLength = 5.86,
                  tonnes = 45.8,
                  horsepower = 513.0,
                  maxSpeedKmh = 37.0,
                  hullTurnDegPerSec = 16.0, // 推定
                  turretTraverseDegPerSec = 14.0, // 推定
                  gunName = "122mm D-25T",
                  caliberMm = 122.0,
                  muzzleVelocity = 800.0,
                  pen100m = 164.0,
                  pen1000m = 130.0,
                  reloadSeconds = 20.0,
                  ammo = 28,
                  gunElevation = 20.0,
                  gunDepression = 3.0,
                  mgName = "DTM",
                  mgRoundsPerMinute = 600.0,
                  armor =
                      Armor(front = 110.0, frontSlope = 66.0, side = 90.0, rear = 60.0, top = 20.0),
                  trackWidth = 0.65,
                  turretWidth = 2.8, // 推定
                  turretLength = 3.0, // 推定
                  // 側面・背面は推定。
                  turretArmor =
                      Armor(
                          front = 250.0,
                          frontSlope = 0.0,
                          side = 165.0,
                          rear = 110.0,
                          top = 20.0,
                      ),
                  damage = 68.0, // ゲーム上の値
              ),
              // 計画だけで終わった量産型。装甲は試作 2 号車の値。
              // 貫通は 300 m 118・500 m 112 を 100 m へ延長。1000 m は別の資料の値で、板の種類と角度の記載はない。
              TankSpec(
                  key = "chito",
                  label = "中戦車（日・チト）",
                  model = "四式中戦車 チト（量産計画型）",
                  length = 6.34,
                  width = 2.87,
                  height = 2.77,
                  gunLength = 4.23,
                  tonnes = 30.0,
                  horsepower = 412.0,
                  maxSpeedKmh = 45.0,
                  hullTurnDegPerSec = 20.0, // 推定
                  turretTraverseDegPerSec = 15.0, // 推定
                  gunName = "五式七糎半戦車砲 II型",
                  caliberMm = 75.0,
                  muzzleVelocity = 821.0,
                  pen100m = 124.0, // 推定
                  pen1000m = 100.0,
                  reloadSeconds = 5.0, // 推定
                  ammo = 65,
                  gunElevation = 20.0,
                  gunDepression = 6.5,
                  mgName = "九七式車載重機関銃",
                  mgRoundsPerMinute = 500.0,
                  // 正面の傾斜は推定。
                  armor =
                      Armor(front = 75.0, frontSlope = 35.0, side = 35.0, rear = 35.0, top = 20.0),
                  trackWidth = 0.45,
                  turretWidth = 1.9, // 推定
                  turretLength = 2.6, // 推定
                  // 正面の傾斜は推定。
                  turretArmor =
                      Armor(front = 75.0, frontSlope = 0.0, side = 50.0, rear = 50.0, top = 20.0),
                  damage = 38.0, // ゲーム上の値
              ),
          )
          // 見た目だけ別のモデル（Tiger E）。諸元は heavy と同じ。
          .let { list ->
            list + list.first { it.key == "heavy" }.copy(key = "tiger", label = "大型（別モデル）")
          }
}
