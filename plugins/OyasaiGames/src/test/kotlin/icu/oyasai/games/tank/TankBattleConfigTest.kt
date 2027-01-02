package icu.oyasai.games.tank

import kotlin.test.*
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.util.BoundingBox

class TankBattleConfigTest {
  private fun bundled() =
      checkNotNull(javaClass.classLoader.getResourceAsStream("config.yml")).bufferedReader().use {
        YamlConfiguration.loadConfiguration(it)
      }

  @Test
  fun `bundled settings match the battle defaults and leave ordinary tanks alone`() {
    val yaml = bundled()
    val config = TankBattleConfig.read(yaml)
    assertEquals("", config.worldName)
    assertEquals(3, config.minTeamSize)
    assertEquals(5, config.maxTeamSize)
    assertTrue(config.fillBots)
    assertEquals(BotDifficulty.NORMAL, config.difficulty)
    assertEquals(listOf(-14.0, 14.0, -14.0, 14.0), config.baseBounds)
    assertEquals(-150.0..150.0, config.xRange)
    assertEquals(-100.0..100.0, config.zRange)
    assertEquals(0, config.scoring.kill)
    assertEquals(CaptureMode.B, config.scoring.mode)
    val alternative = bundled().apply { set("tank.battle.capture-mode", "A") }
    assertEquals(CaptureMode.A, TankBattleConfig.read(alternative).scoring.mode)
    // 試行中の目標点だけは設定1行で従来の値にも戻せるようにする。
    val target = yaml.getInt("tank.battle.target")
    assertTrue(target == 200 || target == 500)
    assertEquals(BattleScoring(target = target), config.scoring)
    assertEquals(listOf(1, 1, 1, 2, 2), config.heavyLimits)
    assertEquals(listOf("light", "sherman", "heavy"), config.vehicles.keys.toList())
    assertEquals(listOf(5, 7, 12), config.vehicles.values.map { it.respawnSeconds })
    assertEquals(listOf(false, false, true), config.vehicles.values.map { it.heavy })

    val tiger = config.vehicles.getValue("heavy").spec
    val original = TankRules.spec("heavy")!!
    assertEquals(38.0, tiger.maxSpeedKmh)
    assertEquals(45.4, original.maxSpeedKmh)
    for ((changed, stock) in
        listOf(tiger.armor to original.armor, tiger.turretArmor to original.turretArmor)) {
      assertEquals(60.0, changed.side)
      assertEquals(60.0, changed.rear)
      assertEquals(80.0, stock.side)
      assertEquals(80.0, stock.rear)
      assertEquals(stock.front, changed.front)
      assertEquals(stock.frontSlope, changed.frontSlope)
      assertEquals(stock.top, changed.top)
    }
  }

  @Test
  fun `switching targets changes only the victory threshold`() {
    val yaml = bundled()
    for (target in listOf(200, 500)) {
      yaml.set("tank.battle.target", target)
      assertEquals(BattleScoring(target = target), TankBattleConfig.read(yaml).scoring)
    }
  }

  @Test
  fun `a preexisting config inherits the bundled arena with five separate spawns per team`() {
    val yaml = YamlConfiguration()
    yaml.set("tank.wheel-rpm", 100)
    yaml.set("tank.battle.world", "arena")
    yaml.setDefaults(bundled())
    val config = TankBattleConfig.read(yaml)
    assertEquals("arena", config.worldName)
    assertTrue(config.contains(-150.0, 100.0))
    assertFalse(config.contains(-150.01, 100.0))
    assertTrue(config.inBase(14.0, 0.0))
    assertTrue(config.inBase(-14.0, 14.0))
    assertTrue(config.inBase(14.0, -14.0))
    assertFalse(config.inBase(14.01, 0.0))
    val red = config.spawnPoints.getValue(BattleTeam.RED)
    assertEquals(5, red.size)
    assertTrue(config.spawnPoints.values.flatten().all { it.y == 64.0 })
    assertEquals(BattleSpawn(-138.0, 64.0, 0.0, -90f), red[1])
    assertEquals(
        red.map { it.copy(x = -it.x, yaw = -it.yaw) },
        config.spawnPoints.getValue(BattleTeam.BLUE),
    )
  }

  @Test
  fun `arena scoring and available vehicles can be replaced without inheriting omitted overrides`() {
    val yaml = YamlConfiguration()
    yaml.loadFromString(
        """
        tank:
          battle:
            world: test
            min-team-size: 1
            max-team-size: 2
            fill-bots: false
            difficulty: hard
            bounds: [100, 180, 40, 100]
            base: [140, 70, 5]
            red-spawns: [[102, 20, 70, -90], [102, 20, 55, -90]]
            blue-spawns: [[178, 20, 70, 90], [178, 20, 55, 90]]
            seconds: 120
            target: 60
            capture: 3
            kill: 15
            loss: -2
            heavy-limits: [0, 1, 1, 1, 2]
            vehicles:
              - {key: heavy, respawn-seconds: 0, heavy: true, hull-side: 65}
              - {key: t34, respawn-seconds: 3, max-speed-kmh: 42.5, turret-rear: 31}
        """
            .trimIndent()
    )
    yaml.setDefaults(bundled())
    val config = TankBattleConfig.read(yaml)
    assertEquals(1, config.minTeamSize)
    assertEquals(2, config.maxTeamSize)
    assertFalse(config.fillBots)
    assertEquals(BotDifficulty.HARD, config.difficulty)
    assertEquals(listOf(135.0, 145.0, 65.0, 75.0), config.baseBounds)
    assertEquals(BattleScoring(120, 60, 3, 15, -2), config.scoring)
    assertEquals(listOf(0, 1, 1, 1, 2), config.heavyLimits)
    assertTrue(config.inBase(143.0, 74.0))
    assertFalse(config.inBase(143.1, 74.0))
    assertEquals(listOf("heavy", "t34"), config.vehicles.keys.toList())
    val heavy = config.vehicles.getValue("heavy")
    assertEquals(0, heavy.respawnSeconds)
    assertEquals(45.4, heavy.spec.maxSpeedKmh)
    assertEquals(65.0, heavy.spec.armor.side)
    assertEquals(80.0, heavy.spec.armor.rear)
    assertEquals(80.0, heavy.spec.turretArmor.side)
    val t34 = config.vehicles.getValue("t34")
    assertFalse(t34.heavy)
    assertEquals(42.5, t34.spec.maxSpeedKmh)
    assertEquals(31.0, t34.spec.turretArmor.rear)
  }

  @Test
  fun `a rectangular base supports unequal sides and includes its full perimeter`() {
    val yaml = bundled()
    yaml.set("tank.battle.base", listOf(-23, 10, -1, 4))
    val config = TankBattleConfig.read(yaml)
    assertEquals(listOf(-23.0, 10.0, -1.0, 4.0), config.baseBounds)
    assertTrue(config.inBase(-23.0, 4.0))
    assertTrue(config.inBase(10.0, -1.0))
    assertFalse(config.inBase(-23.01, 2.0))
    assertFalse(config.inBase(0.0, 4.01))
  }

  @Test
  fun `spawn checks report every buried or floating position including reserves`() {
    val config = TankBattleConfig.read(bundled())
    val full = listOf(BoundingBox(0.0, 0.0, 0.0, 1.0, 1.0, 1.0))
    val slab = listOf(BoundingBox(0.0, 0.0, 0.0, 1.0, 0.5, 1.0))
    assertTrue(
        config
            .spawnWarnings(-64, 320) { _, y, _ ->
              if (y == 63) full else emptyList()
            }
            .isEmpty()
    )
    val warnings =
        config.spawnWarnings(-64, 320) { x, y, z ->
          when {
            x == -138 && y == 64 -> full
            x == 136 && y == 63 && z == 16 -> slab
            y == 63 -> full
            else -> emptyList()
          }
        }
    assertEquals(2, warnings.size)
    assertContains(warnings[0], "赤チームの出撃地点2")
    assertContains(warnings[0], "X -138.0, Y 64.0, Z 0.0")
    assertContains(warnings[0], "埋まっています")
    assertContains(warnings[1], "青チームの出撃地点5")
    assertContains(warnings[1], "浮いています")
    val invalid = config.spawnWarnings(-64, 64) { _, _, _ -> error("outside world") }
    assertEquals(10, invalid.size)
    assertTrue(invalid.all { "範囲外" in it })
  }

  @Test
  fun `half block floors support fractional spawn heights and fences can protrude`() {
    val yaml = bundled()
    yaml.set("tank.battle.min-team-size", 1)
    yaml.set("tank.battle.max-team-size", 1)
    yaml.set("tank.battle.red-spawns", listOf(listOf(-2.5, 63.5, 0.5, -90)))
    yaml.set("tank.battle.blue-spawns", listOf(listOf(2.5, 64, 0.5, 90)))
    val warnings =
        TankBattleConfig.read(yaml).spawnWarnings(-64, 320) { x, y, _ ->
          when {
            y != 63 -> emptyList()
            x == -3 -> listOf(BoundingBox(0.0, 0.0, 0.0, 1.0, 0.5, 1.0))
            else -> listOf(BoundingBox(0.375, 0.0, 0.375, 0.625, 1.5, 0.625))
          }
        }
    assertContains(warnings.single(), "青チームの出撃地点1")
    assertContains(warnings.single(), "埋まっています")
  }

  @Test
  fun `invalid or ambiguous settings are rejected before a match`() {
    val vehicle = mapOf("key" to "light", "respawn-seconds" to 5)
    val errors =
        listOf(
            "bounds" to listOf(9, 1, -2, 2),
            "min-team-size" to 0,
            "max-team-size" to 2,
            "max-team-size" to 6,
            "fill-bots" to "false",
            "difficulty" to "unknown",
            "capture-mode" to "unknown",
            "base" to listOf(-151, 10, -20, 20),
            "base" to listOf(4, -4, -10, 10),
            "base" to listOf(0, 0, Double.NaN),
            "base" to listOf(0, 0, -1),
            "red-spawns" to listOf(listOf(-120, 64, 20, -90)),
            "red-spawns" to
                listOf(listOf(999, 64, 10, 90), listOf(12, 64, 1, 90), listOf(10, 64, 0, 90)),
            "blue-spawns" to
                listOf(listOf(-136, 64, -26, -90), listOf(12, 64, 1, 90), listOf(10, 64, 0, 90)),
            "seconds" to 0,
            "seconds" to Int.MAX_VALUE,
            "target" to -1,
            "heavy-limits" to listOf(1, 2, 3),
            "heavy-limits" to listOf(-1, 1, 1, 2, 2),
            "vehicles" to emptyList<Any>(),
            "vehicles" to listOf(vehicle, vehicle),
            "vehicles" to listOf(vehicle + ("key" to "unknown")),
            "vehicles" to listOf(vehicle + ("respawn-seconds" to -1)),
            "vehicles" to listOf(vehicle + ("max-speed-kmh" to Double.POSITIVE_INFINITY)),
            "vehicles" to listOf(vehicle + ("hull-rear" to 0)),
        )
    val defaults = bundled()
    val short = bundled()
    short.set("tank.battle.blue-spawns", short.getList("tank.battle.blue-spawns")!!.take(3))
    assertFailsWith<IllegalArgumentException> { TankBattleConfig.read(short) }
    for ((key, value) in errors) {
      val yaml = YamlConfiguration()
      yaml.setDefaults(defaults)
      yaml.set("tank.battle.$key", value)
      assertFailsWith<IllegalArgumentException>("$key = $value") { TankBattleConfig.read(yaml) }
    }
  }
}
