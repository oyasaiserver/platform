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
          )
          // 見た目だけ別のモデル（Tiger E）。諸元は heavy と同じ。
          .let { list ->
            list + list.first { it.key == "heavy" }.copy(key = "tiger", label = "大型（別モデル）")
          }
}
