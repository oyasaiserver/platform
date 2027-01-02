package icu.oyasai.games.tank

import kotlin.math.abs

internal data class BattleDestination(
    val goal: BotPoint,
    val waypoints: List<BotPoint>,
    val support: BotPoint = goal,
    val guard: Boolean = false,
    val direct: Boolean = false,
) {
  fun rush() = BattleDestination(if (guard) support else goal, emptyList(), direct = true)
}

/** index と count は人を除いた自チームの車両について数える。最後の1〜2両が広場を外から見張る。 */
internal fun battleDestination(
    config: TankBattleConfig,
    team: BattleTeam,
    index: Int,
    count: Int,
    spawn: BattleSpawn,
    guardNorth: Boolean = true,
): BattleDestination {
  require(count in 1..5 && index in 0 until count)
  val attackers =
      when (count) {
        1,
        2 -> 1
        3,
        4 -> 2
        else -> 3
      }
  val side = if (team == BattleTeam.RED) -1.0 else 1.0
  val (west, east, north, south) = config.baseBounds
  val cx = (west + east) / 2
  val cz = (north + south) / 2
  val dx = (east - west) / 2
  val dz = (south - north) / 2
  // 円形でも内側に収まり、中央の記念碑（X=-4〜4、Z=-9〜9）から車体の幅を離す。
  val row =
      when (attackers) {
        1 -> 0
        2 -> 2 * index - 1
        else -> index - 1
      }
  // 町の鏡像はブロック番号 x と -x。セルの中心はそれぞれ x + 0.5 と -x + 0.5。
  val town =
      config.baseBounds == listOf(-14.0, 14.0, -14.0, 14.0) &&
          config.inBase(west, north) &&
          config.contains(0.0, -14.5) &&
          config.contains(0.0, 14.5)
  val entry =
      BotPoint(if (town) 0.5 + side * 10 else cx + side * dx * 0.7, spawn.y, cz + row * dz * 0.65)
  val guard = index >= attackers
  // 見張り1両なら両軍で同じ抽選結果を使う。2両なら出撃位置に合わせ南北を分担する。
  val northern =
      when (count) {
        4,
        5 -> index == 3
        else -> guardNorth
      }

  // 北は広場と大聖堂の間、南は農道に続く道から見張る。ほかの地図で端に当たる場合は反対側も試す。
  val goal =
      if (!guard) entry
      else {
        val n = BotPoint(cx + side * (dx + 4), spawn.y, north - 2)
        val s = BotPoint(cx + side * dx * 0.5, spawn.y, south + 9)
        val flank = if (northern) -1 else 1
        val lane = cz + flank * dz * 0.75
        val options =
            listOf(
                if (northern) n else s,
                BotPoint(cx + side * (dx + 7), spawn.y, lane),
                BotPoint(cx + side * dx * 0.3, spawn.y, if (northern) south + 7 else north - 7),
                BotPoint(cx - side * (dx + 7), spawn.y, lane),
            )
        options
            .map { it.copy(x = it.x.coerceIn(config.xRange), z = it.z.coerceIn(config.zRange)) }
            .firstOrNull { !config.inBase(it.x, it.z) }
            // アリーナ全体が拠点なら、せめて占領役とは異なる位置にする。
            ?: BotPoint(cx + side * dx * 0.5, spawn.y, cz + flank * dz * 0.75)
      }

  // 占領役は記念碑の角から反対の車線を見通す。見張りの加勢先も拠点内にする。
  val flank =
      when {
        guard -> if (northern) -1 else 1
        row != 0 -> row
        guardNorth -> -1
        else -> 1
      }
  val support =
      when {
        !town -> BotPoint(cx + side * dx * 0.3, spawn.y, cz + flank * dz * 0.85)
        guard -> BotPoint(0.5 + side * 10, spawn.y, flank * 13.5)
        row == 0 -> BotPoint(0.5 + side * 9, spawn.y, flank * 6.5)
        // 記念碑の端を回って反対側へ。重戦車がその場で旋回して戻れる余白を取る。
        else -> BotPoint(0.5 - side * 2, spawn.y, flank * 14.5)
      }
  val order = BattleDestination(goal, emptyList(), support, guard)

  // 町でのみ既知の交差点に誘導する。別のアリーナで町の座標を経由させない。
  if (!town || spawn.x * side !in 130.0..145.0 || abs(spawn.z) > 32.0) return order

  fun via(x: Int, z: Int) = BotPoint(side * x, spawn.y, z.toDouble())
  val path = buildList {
    if (abs(spawn.z) >= 12.0) add(via(120, if (spawn.z < 0) -25 else 25))
    when {
      !guard -> { // 大通りの中で車線を分ける。
        val lane = row * 4
        add(via(120, lane))
        add(via(24, lane))
        // 3両が広場に入るときは中央車の手前で両端を外に振り、先着した味方の脇を通る。
        if (attackers == 3 && row != 0) {
          add(via(18, row * 8))
        }
      }
      northern -> {
        add(via(120, -60))
        add(via(60, -60))
        add(via(60, -75))
        add(via(18, -75))
      }
      else -> {
        add(via(120, 62))
        add(via(54, 62))
        add(via(54, 74))
        add(via(26, 74))
        add(via(26, 62))
        add(via(7, 62))
      }
    }
  }
  return order.copy(
      waypoints = path.takeIf { points -> points.all { config.contains(it.x, it.z) } }.orEmpty(),
  )
}
