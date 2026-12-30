package icu.oyasai.games.tank

import kotlin.test.*

class TankRulesTest {
  private val light = TankRules.spec("light")!!
  private val medium = TankRules.spec("medium")!!
  private val heavy = TankRules.spec("heavy")!!

  @Test
  fun `spec defaults to medium and rejects unknown keys`() {
    assertSame(medium, TankRules.spec(null))
    assertNull(TankRules.spec("tiny"))
  }

  @Test
  fun `splash power grows with caliber and stays below tnt for 75mm`() {
    assertEquals(2.0f, TankRules.splashPower(75.0))
    assertTrue(TankRules.splashPower(88.0) > TankRules.splashPower(75.0))
  }

  @Test
  fun `wheels turn at the set rpm at top speed and backwards in reverse`() {
    val top = TankRules.maxSpeed(medium)
    assertEquals((2 * Math.PI / 20).toFloat(), TankRules.spinStep(medium, top, 60.0), 1e-6f)
    assertEquals(
        -TankRules.spinStep(medium, top / 4, 60.0),
        TankRules.spinStep(medium, -top / 4, 60.0),
    )
  }

  @Test
  fun `rotated rectangle overlaps blocks only where its corners reach`() {
    // 幅 2・長さ 6 の箱（半分 1・3）を原点に置く。
    assertTrue(TankRules.overlapsXZ(0.0, 0.0, 1.0, 3.0, 0.0, 0.5, 2.0, 1.5, 3.0))
    assertFalse(TankRules.overlapsXZ(0.0, 0.0, 1.0, 3.0, 0.0, 1.0, 0.0, 2.0, 1.0)) // 接しているだけ
    // 横向き（90 度）なら長い辺が x に沿うので、x = 2.5 のブロックに届く。
    assertTrue(TankRules.overlapsXZ(0.0, 0.0, 1.0, 3.0, Math.PI / 2, 2.0, 0.0, 3.0, 0.5))
    // 45 度では、軸に平行な外接箱の角（2.5, 2.5）付近には届かない。
    assertFalse(TankRules.overlapsXZ(0.0, 0.0, 1.0, 3.0, Math.PI / 4, 2.4, 2.4, 3.0, 3.0))
  }

  @Test
  fun `hit boxes cover the hull width and put the turret on the deck`() {
    for (spec in TankRules.SPECS) {
      val boxes = TankRules.hitBoxes(spec, 1.7)
      assertEquals(4, boxes.size)
      val hull = boxes.filter { !it.turret }
      assertEquals(
          spec.width,
          hull.maxOf { it.x + it.width / 2 } - hull.minOf { it.x - it.width / 2 },
          1e-9,
      )
      assertTrue(boxes.single { it.turret }.height > 0.0)
    }
  }

  @Test
  fun `top speed converts km per hour to blocks per tick`() {
    // パンター 46 km/h = 12.78 m/s = 0.639 ブロック/tick
    assertEquals(0.6389, TankRules.maxSpeed(medium), 1e-3)
    var speed = 0.0
    repeat(2000) { speed = TankRules.nextSpeed(medium, speed, forward = true, backward = false) }
    assertEquals(TankRules.maxSpeed(medium), speed)
    var reverse = 0.0
    repeat(2000) {
      reverse = TankRules.nextSpeed(medium, reverse, forward = false, backward = true)
    }
    assertEquals(-TankRules.maxReverse(medium), reverse)
  }

  @Test
  fun `braking stops at zero and coasting rests at exactly zero`() {
    assertEquals(0.0, TankRules.nextSpeed(heavy, 0.001, forward = false, backward = true))
    assertEquals(0.0, TankRules.nextSpeed(heavy, -0.001, forward = true, backward = false))
    assertEquals(0.0, TankRules.nextSpeed(heavy, 0.0001, forward = true, backward = true))
  }

  @Test
  fun `hull turns at the spec rate and wraps at the half circle`() {
    assertEquals(0.9, TankRules.nextYaw(medium, 0.0, left = false, right = true), 1e-9)
    assertEquals(-179.25, TankRules.nextYaw(heavy, 180.0, left = false, right = true), 1e-9)
    assertEquals(10.0, TankRules.nextYaw(light, 10.0, left = true, right = true))
  }

  @Test
  fun `turret traverses the short way at the spec rate`() {
    // パンター 24 度/秒 = 1.2 度/tick。170 度から -170 度へは右回りに 20 度が近い。
    assertEquals(171.2, TankRules.traverse(medium, 170.0, -170.0), 1e-9)
    assertEquals(-179.2, TankRules.traverse(medium, -178.0, 175.0), 1e-9)
    assertEquals(30.5, TankRules.traverse(medium, 30.0, 30.5), 1e-9)
  }

  @Test
  fun `gun pitch is limited to the mount's elevation and depression`() {
    assertEquals(-20.0, TankRules.clampGunPitch(medium, -80.0))
    assertEquals(8.0, TankRules.clampGunPitch(heavy, 60.0))
  }

  @Test
  fun `penetration falls linearly from 100 m to 1000 m`() {
    assertEquals(159.0, TankRules.penetration(medium, 10.0))
    assertEquals(143.5, TankRules.penetration(medium, 550.0), 1e-9)
    assertEquals(128.0, TankRules.penetration(medium, 1000.0), 1e-9)
  }

  @Test
  fun `sloped front plate is thicker in line of sight`() {
    val armor = medium.armor
    // 正面から水平に当たると 80mm / cos55 = 約 139.5mm。
    val cos = TankRules.impactCos(0.0, 0.0, -1.0, TankRules.normal(armor, ArmorFace.FRONT))
    assertEquals(139.5, armor.front / cos, 0.1)
    // 側面に 60 度斜めに当たると 50 / cos60 = 100mm。
    val side =
        TankRules.impactCos(
            -Math.cos(Math.toRadians(60.0)),
            0.0,
            Math.sin(Math.toRadians(60.0)),
            TankRules.normal(armor, ArmorFace.SIDE),
        )
    assertEquals(100.0, armor.side / side, 0.1)
  }

  @Test
  fun `the panther gun pierces the tiger front but the tiger gun cannot pierce the sloped panther front`() {
    assertTrue(TankRules.penetration(medium, 1000.0) > heavy.armor.front)
    assertTrue(TankRules.penetration(heavy, 100.0) > 139.5)
    assertTrue(TankRules.penetration(heavy, 1000.0) < 139.5)
  }

  @Test
  fun `spec keys are unique and every figure is positive`() {
    assertEquals(TankRules.SPECS.size, TankRules.SPECS.map { it.key }.toSet().size)
    for (spec in TankRules.SPECS) {
      val armors =
          listOf(spec.armor, spec.turretArmor).flatMap {
            listOf(it.front, it.side, it.rear, it.top)
          }
      val figures =
          with(spec) {
            listOf(length, width, height, gunLength, tonnes, horsepower, maxSpeedKmh) +
                listOf(hullTurnDegPerSec, turretTraverseDegPerSec, caliberMm, muzzleVelocity) +
                listOf(pen100m, pen1000m, reloadSeconds, ammo.toDouble(), gunElevation) +
                listOf(gunDepression, mgRoundsPerMinute, trackWidth, turretWidth, turretLength) +
                damage
          } + armors
      assertTrue(figures.all { it > 0.0 }, spec.key)
      assertTrue(spec.pen100m >= spec.pen1000m, spec.key)
      for (armor in listOf(spec.armor, spec.turretArmor)) {
        assertTrue(armor.frontSlope in 0.0..<90.0, spec.key)
      }
      assertTrue(spec.turretWidth <= spec.width && spec.turretLength <= spec.length, spec.key)
      assertTrue(2 * spec.trackWidth < spec.width, spec.key)
    }
  }

  @Test
  fun `hit boxes stay above the ground`() {
    for (spec in TankRules.SPECS) {
      for (box in TankRules.hitBoxes(spec, TankModels.create(spec).pivot.y.toDouble())) {
        // 砲塔の箱は回転中心（車体の上面）から上へ置く。
        assertTrue(box.y - box.height / 2 >= -1e-9, "${spec.key} ${box.label}")
      }
    }
  }

  @Test
  fun `penetration between representative vehicles follows their historical strength`() {
    fun spec(key: String) = TankRules.spec(key)!!
    // 正面から水平に当てたときの実質の厚さ。
    fun front(armor: Armor) =
        armor.front / TankRules.impactCos(0.0, 0.0, -1.0, TankRules.normal(armor, ArmorFace.FRONT))
    fun pierces(gun: String, armor: Armor, distance: Double) =
        TankRules.penetration(spec(gun), distance) >= front(armor)

    // 小口径・短砲身は、重戦車の正面を至近でも抜けない。
    for (gun in listOf("pz2", "m3", "vickers", "m15", "m4a2", "kv1", "t3476")) {
      for (armor in listOf(spec("tiger2").armor, spec("tiger2").turretArmor)) {
        assertFalse(pierces(gun, armor, 100.0), "$gun vs tiger2")
      }
    }
    // Tiger II の砲は、13 車種のどの正面も 1000 m で抜ける。
    val added = "m3 comet kv1 kv2 m15 m4a2 firefly pantherd pz2 pz4 t3476 tiger2 vickers".split(" ")
    for (key in added.filter { it != "tiger2" }) {
      assertTrue(pierces("tiger2", spec(key).armor, 1000.0), key)
      assertTrue(pierces("tiger2", spec(key).turretArmor, 1000.0), key)
    }
    // ファイアフライはティーガーI の正面を抜けるが、M4A2 の 75mm は抜けない。
    assertTrue(pierces("firefly", spec("heavy").armor, 1000.0))
    assertFalse(pierces("m4a2", spec("heavy").armor, 100.0))
    // II号の 2cm は M3 の車体正面を抜けず、戦間期のヴィッカースは何でも抜ける。
    assertFalse(pierces("pz2", spec("m3").armor, 100.0))
    assertTrue(pierces("pz2", spec("vickers").armor, 1000.0))
    // KV-1 の正面は II号・III号（短砲身）の徹甲弾では抜けない。
    assertFalse(pierces("pz2", spec("kv1").armor, 100.0))
    assertFalse(pierces("pz3", spec("kv1").armor, 100.0))
  }

  @Test
  fun `added vehicles follow their historical strength`() {
    fun spec(key: String) = TankRules.spec(key)!!
    fun front(armor: Armor) =
        armor.front / TankRules.impactCos(0.0, 0.0, -1.0, TankRules.normal(armor, ArmorFace.FRONT))
    fun pierces(gun: String, armor: Armor, distance: Double) =
        TankRules.penetration(spec(gun), distance) >= front(armor)

    // 戦前・大戦初期の 37mm は、歩兵戦車・重戦車の正面を至近でも抜けない。
    for (gun in listOf("9tp", "pz38t", "pz3e", "matilda1")) {
      for (key in listOf("churchill", "churchill4", "is2", "is3", "maus", "heavy", "kv1")) {
        assertFalse(pierces(gun, spec(key).armor, 100.0), "$gun vs $key")
        assertFalse(pierces(gun, spec(key).turretArmor, 100.0), "$gun vs $key turret")
      }
    }
    // 38(t)・III号E型の 37mm はマチルダI の 60 mm を抜けず、2 ポンド砲は III号E型の正面を抜ける。
    assertFalse(pierces("pz38t", spec("matilda1").armor, 100.0))
    assertFalse(pierces("pz3e", spec("matilda1").armor, 100.0))
    assertTrue(pierces("a10", spec("pz3e").armor, 1000.0))
    // 重機関銃は II号F型の側面だけを近くで抜き、III号E型の側面は抜けない。
    assertTrue(TankRules.penetration(spec("matilda1"), 100.0) > spec("pz2").armor.side)
    assertFalse(TankRules.penetration(spec("matilda1"), 100.0) > spec("pz3e").armor.side)
    // ティーガーI の正面は、75mm では抜けず、6 ポンド・3 インチは近くで、122mm は 1000 m でも抜ける。
    for (gun in listOf("cromwell", "churchill4")) {
      assertFalse(pierces(gun, spec("heavy").armor, 100.0), gun)
    }
    for (gun in listOf("churchill", "m10")) assertTrue(
        pierces(gun, spec("heavy").armor, 100.0),
        gun,
    )
    assertTrue(pierces("is2", spec("heavy").armor, 1000.0))
    // 122mm は傾いたティーガーII の車体正面を抜けない。
    assertFalse(pierces("is2", spec("tiger2").armor, 100.0))
    // ティーガーII の砲は、IS-2・IS-3・マウスの車体正面を抜けないが、IS-2 の砲塔は抜ける。
    for (key in listOf("is2", "is3", "maus")) assertFalse(
        pierces("tiger2", spec(key).armor, 100.0),
        key,
    )
    assertTrue(pierces("tiger2", spec("is2").turretArmor, 1000.0))
    // マウスの砲は、マウス以外のどの戦中の車種の正面も近くで抜ける。
    for (key in listOf("is2", "is3", "tiger2", "churchill", "medium", "kv1")) {
      assertTrue(pierces("maus", spec(key).armor, 100.0), key)
    }
  }

  @Test
  fun `very heavy vehicles still move fire and get hit`() {
    for (key in listOf("is2", "is3", "maus")) {
      val spec = TankRules.spec(key)!!
      // 加速は 0 にならず、1 分以内に最高速へ届き、止まることもできる。
      var speed = 0.0
      var ticks = 0
      while (speed < TankRules.maxSpeed(spec) && ticks < 1200) {
        speed = TankRules.nextSpeed(spec, speed, forward = true, backward = false)
        ticks++
      }
      assertEquals(TankRules.maxSpeed(spec), speed, key)
      repeat(1200) { speed = TankRules.nextSpeed(spec, speed, forward = false, backward = false) }
      assertEquals(0.0, speed, key)

      // 遠くでも貫通は正の値。正面から水平に当てても跳弾にならず、箱はどれも体積がある。
      assertTrue(TankRules.penetration(spec, 2000.0) > 0.0, key)
      for (armor in listOf(spec.armor, spec.turretArmor)) {
        val cos = TankRules.impactCos(0.0, 0.0, -1.0, TankRules.normal(armor, ArmorFace.FRONT))
        assertTrue(cos > TankRules.RICOCHET_COS, key)
      }
      val deck = TankModels.create(spec).pivot.y.toDouble()
      assertTrue(deck in 0.5..spec.height, key)
      for (box in TankRules.hitBoxes(spec, deck)) {
        assertTrue(box.width > 0.0 && box.height > 0.0 && box.length > 0.0, "$key ${box.label}")
      }
      // 爆発の強さは口径 152mm の kv2 を超えない。
      assertTrue(
          TankRules.splashPower(spec.caliberMm) <
              TankRules.splashPower(TankRules.spec("kv2")!!.caliberMm),
          key,
      )
    }
  }

  @Test
  fun `the chi-to outguns the chi-ha and trades with contemporary medium tanks`() {
    fun spec(key: String) = TankRules.spec(key)!!
    fun front(armor: Armor) =
        armor.front / TankRules.impactCos(0.0, 0.0, -1.0, TankRules.normal(armor, ArmorFace.FRONT))
    fun pierces(gun: String, armor: Armor, distance: Double) =
        TankRules.penetration(spec(gun), distance) >= front(armor)

    // チトの正面はチハの 47mm で抜けず、チハの正面はチトの砲で遠くからも抜ける。
    assertFalse(pierces("chiha", spec("chito").armor, 100.0))
    assertTrue(pierces("chito", spec("chiha").armor, 1000.0))
    // M4A2 の車体正面は 1000 m で抜けるが、パンターとティーガーII の車体正面は近くでも抜けない。
    assertTrue(pierces("chito", spec("m4a2").armor, 1000.0))
    assertFalse(pierces("chito", spec("medium").armor, 100.0))
    assertFalse(pierces("chito", spec("tiger2").armor, 100.0))
    // 88mm はチトの車体正面を 1000 m で抜ける。
    assertTrue(pierces("heavy", spec("chito").armor, 1000.0))
  }

  @Test
  fun `the 9tp boxes match the visible model and stay inside the hull`() {
    val spec = TankRules.spec("9tp")!!
    // 見た目のモデルを車体長 4.56 m に合わせたときの、車体の上面の高さと外形（m）。
    val deck = 1.234
    val boxes = TankRules.hitBoxes(spec, deck)
    val turret = boxes.single { it.turret }
    assertEquals(1.886, spec.width, 0.02)
    assertEquals(1.839, deck + turret.y + turret.height / 2, 0.02)
    assertEquals(1.222, turret.width, 0.02)
    // 履帯は車体の幅の内側にあり、間に車体の箱が残る。
    for (box in boxes.filter { !it.turret }) {
      assertTrue(kotlin.math.abs(box.x) + box.width / 2 <= spec.width / 2 + 1e-9, box.label)
    }
    assertTrue(boxes.single { it.label == "車体" }.width > turret.width)
    // 砲塔はどちらへ向けても、車体の前後からはみ出さない。
    assertTrue(turret.length / 2 <= spec.length / 2 - 0.41)
    assertTrue(turret.width <= spec.width && turret.length <= spec.width)
  }

  @Test
  fun `the is-3 and matilda i boxes reach the visible hull sides`() {
    // 見た目のモデルを車体長に合わせたときの、車体の上面の高さと、車体のほぼ全長にわたる片側の幅（m）。
    for ((key, deck, side) in listOf(Triple("is3", 1.419, 1.66), Triple("matilda1", 1.489, 1.24))) {
      val boxes = TankRules.hitBoxes(TankRules.spec(key)!!, deck)
      val reach = boxes.filter { !it.turret }.maxOf { kotlin.math.abs(it.x) + it.width / 2 }
      assertEquals(side, reach, 0.03, key)
    }
    // マチルダI は砲塔の上まで当たる。
    val turret = TankRules.hitBoxes(TankRules.spec("matilda1")!!, 1.489).single { it.turret }
    assertEquals(2.2, 1.489 + turret.y + turret.height / 2, 0.03)
    assertEquals(1.34, turret.width, 0.02)
  }
}
