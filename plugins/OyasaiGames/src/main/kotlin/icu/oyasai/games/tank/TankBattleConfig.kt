package icu.oyasai.games.tank

import kotlin.math.abs
import kotlin.math.floor
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.util.BoundingBox

internal data class BattleVehicle(val spec: TankSpec, val respawnSeconds: Int, val heavy: Boolean)

internal data class BattleSpawn(val x: Double, val y: Double, val z: Double, val yaw: Float)

private class CaptureZone(val bounds: List<Double>, val contains: (Double, Double) -> Boolean)

/** 1 試合分の設定。未設定の項目は JavaPlugin が同梱の config.yml から補う。 */
internal class TankBattleConfig
private constructor(
    val worldName: String,
    val minTeamSize: Int,
    val maxTeamSize: Int,
    val fillBots: Boolean,
    val difficulty: BotDifficulty,
    val scoring: BattleScoring,
    val heavyLimits: List<Int>,
    val vehicles: Map<String, BattleVehicle>,
    val xRange: ClosedFloatingPointRange<Double>,
    val zRange: ClosedFloatingPointRange<Double>,
    private val base: CaptureZone,
    val spawnPoints: Map<BattleTeam, List<BattleSpawn>>,
) {
  /** 拠点の外接矩形。順序は設定の bounds と同じ。 */
  val baseBounds: List<Double>
    get() = base.bounds

  fun contains(x: Double, z: Double): Boolean = x in xRange && z in zRange

  fun inBase(x: Double, z: Double): Boolean = base.contains(x, z)

  fun spawns(team: BattleTeam, world: World): List<Location> =
      spawnPoints.getValue(team).map { Location(world, it.x, it.y, it.z, it.yaw, 0f) }

  /** 開始前に予備の出撃地点も含め、足元の中心と地面の接触を調べる。 */
  fun spawnWarnings(world: World): List<String> =
      spawnWarnings(world.minHeight, world.maxHeight) { x, y, z ->
        world.getBlockAt(x, y, z).collisionShape.boundingBoxes
      }

  internal fun spawnWarnings(
      minHeight: Int,
      maxHeight: Int,
      shapes: (Int, Int, Int) -> Collection<BoundingBox>,
  ): List<String> = buildList {
    for ((team, points) in spawnPoints) {
      val color = if (team == BattleTeam.RED) "赤" else "青"
      points.forEachIndexed { index, p ->
        val at = "${color}チームの出撃地点${index + 1}（X ${p.x}, Y ${p.y}, Z ${p.z}）"
        if (p.y < minHeight || p.y >= maxHeight) {
          add("${at}の高さがワールドの範囲外です。")
          return@forEachIndexed
        }
        val x = floor(p.x).toInt()
        val y = floor(p.y).toInt()
        val z = floor(p.z).toInt()
        var supported = false
        // 下付きハーフブロックや高さが1を超える柵も、実際の当たり判定で確認する。
        for (by in maxOf(minHeight, y - 1)..y) {
          for (box in shapes(x, by, z)) {
            if (p.x - x !in box.minX..<box.maxX || p.z - z !in box.minZ..<box.maxZ) continue
            val top = by + box.maxY
            if (by + box.minY <= p.y && p.y < top) {
              add("${at}の足元が埋まっています。")
              return@forEachIndexed
            }
            if (abs(top - p.y) < 1e-6) supported = true
          }
        }
        if (!supported) add("${at}の足元が浮いています。")
      }
    }
  }

  companion object {
    private const val MAX_SECONDS = Int.MAX_VALUE / 20

    fun read(config: ConfigurationSection): TankBattleConfig {
      fun value(key: String) = config.get("tank.battle.$key")
      fun list(key: String) = requireNotNull(value(key) as? List<*>) { "tank.battle.$key" }
      fun integer(key: String) = requireNotNull(value(key) as? Int) { "tank.battle.$key" }

      val minTeamSize = integer("min-team-size")
      val maxTeamSize = integer("max-team-size")
      require(minTeamSize in 1..5) { "tank.battle.min-team-size" }
      require(maxTeamSize in minTeamSize..5) { "tank.battle.max-team-size" }
      val fillBots = requireNotNull(value("fill-bots") as? Boolean) { "tank.battle.fill-bots" }
      val difficulty =
          requireNotNull(
              BotDifficulty.entries.find {
                it.name.equals(value("difficulty") as? String, ignoreCase = true)
              }
          ) {
            "tank.battle.difficulty"
          }
      val seconds = integer("seconds")
      val target = integer("target")
      require(seconds in 1..MAX_SECONDS) { "tank.battle.seconds" }
      require(target > 0) { "tank.battle.target" }
      val mode =
          when (val raw = value("capture-mode")) {
            null -> CaptureMode.B
            else ->
                requireNotNull(
                    CaptureMode.entries.firstOrNull {
                      it.name.equals(raw as? String, ignoreCase = true)
                    }
                ) {
                  "tank.battle.capture-mode"
                }
          }
      val scoring =
          BattleScoring(seconds, target, integer("capture"), integer("kill"), integer("loss"), mode)
      val limits =
          list("heavy-limits").map {
            require(it is Int && it in 0..5) { "tank.battle.heavy-limits" }
            it
          }
      require(limits.size == 5) { "tank.battle.heavy-limits" }
      val vehicles = list("vehicles").map(::vehicle)
      val byKey = vehicles.associateBy { it.spec.key }
      require(vehicles.isNotEmpty() && byKey.size == vehicles.size) { "tank.battle.vehicles" }

      val (minX, maxX, minZ, maxZ) = numbers(list("bounds"), 4, "bounds")
      require(minX < maxX && minZ < maxZ) { "tank.battle.bounds" }
      val xRange = minX..maxX
      val zRange = minZ..maxZ

      fun spawns(key: String): List<BattleSpawn> {
        val rows = list(key)
        require(rows.size in maxTeamSize..5) { "tank.battle.$key" }
        return rows.map {
          val (x, y, z, yaw) = numbers(it, 4, key)
          require(x in xRange && z in zRange && yaw.toFloat().isFinite()) {
            "tank.battle.$key"
          }
          BattleSpawn(x, y, z, yaw.toFloat())
        }
      }
      val points =
          mapOf(BattleTeam.RED to spawns("red-spawns"), BattleTeam.BLUE to spawns("blue-spawns"))
      val all = points.values.flatten()
      require(all.distinctBy { it.x to it.z }.size == all.size) { "tank.battle: 出撃地点が重複しています。" }

      return TankBattleConfig(
          requireNotNull(value("world") as? String) { "tank.battle.world" }.trim(),
          minTeamSize,
          maxTeamSize,
          fillBots,
          difficulty,
          scoring,
          limits,
          byKey,
          xRange,
          zRange,
          captureZone(list("base"), xRange, zRange),
          points,
      )
    }

    /** 4 要素は範囲と同じ X / Z の上下限、3 要素は中心 X / Z と半径。 */
    private fun captureZone(
        values: List<*>,
        xRange: ClosedFloatingPointRange<Double>,
        zRange: ClosedFloatingPointRange<Double>,
    ): CaptureZone {
      if (values.size == 4) {
        val (x1, x2, z1, z2) = numbers(values, 4, "base")
        require(
            x1 < x2 && z1 < z2 && x1 in xRange && x2 in xRange && z1 in zRange && z2 in zRange
        ) {
          "tank.battle.base"
        }
        return CaptureZone(listOf(x1, x2, z1, z2)) { x, z -> x in x1..x2 && z in z1..z2 }
      }
      val (cx, cz, radius) = numbers(values, 3, "base")
      require(
          radius > 0 &&
              cx - radius in xRange &&
              cx + radius in xRange &&
              cz - radius in zRange &&
              cz + radius in zRange
      ) {
        "tank.battle.base"
      }
      return CaptureZone(listOf(cx - radius, cx + radius, cz - radius, cz + radius)) { x, z ->
        val dx = x - cx
        val dz = z - cz
        dx * dx + dz * dz <= radius * radius
      }
    }

    private fun numbers(value: Any?, size: Int, key: String): List<Double> {
      require(value is List<*> && value.size == size) { "tank.battle.$key" }
      return value.map {
        require(it is Number && it.toDouble().isFinite()) { "tank.battle.$key" }
        it.toDouble()
      }
    }

    private fun vehicle(row: Any?): BattleVehicle {
      require(row is Map<*, *>) { "tank.battle.vehicles" }
      val key = requireNotNull(row["key"] as? String) { "tank.battle.vehicles.key" }
      val original = requireNotNull(TankRules.spec(key)) { "未知の車種: $key" }
      val seconds = row["respawn-seconds"]
      val heavy = row["heavy"] ?: false
      require(seconds is Int && seconds in 0..MAX_SECONDS) { "$key.respawn-seconds" }
      require(heavy is Boolean) { "$key.heavy" }

      fun overrideValue(name: String, default: Double): Double {
        val value = row[name] ?: return default
        require(value is Number && value.toDouble().isFinite() && value.toDouble() > 0) {
          "$key.$name"
        }
        return value.toDouble()
      }
      fun armor(part: String, source: Armor) =
          Armor(
              source.front,
              source.frontSlope,
              overrideValue("$part-side", source.side),
              overrideValue("$part-rear", source.rear),
              source.top,
          )

      val spec =
          original.copy(
              maxSpeedKmh = overrideValue("max-speed-kmh", original.maxSpeedKmh),
              armor = armor("hull", original.armor),
              turretArmor = armor("turret", original.turretArmor),
          )
      return BattleVehicle(spec, seconds, heavy)
    }
  }
}
