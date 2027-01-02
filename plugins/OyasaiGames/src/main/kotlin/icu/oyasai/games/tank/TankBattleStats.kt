package icu.oyasai.games.tank

import java.util.UUID

/** 1試合の個人成績。出直しても本人に残し、交代した別の車両には引き継がない。 */
internal class TankBattleStats {
  private class Record(var name: String, val bot: Boolean) {
    var kills = 0
    var assists = 0
    var captureTicks = 0
    var ricochets = 0
    var side = 0
    var rear = 0
  }

  private val records = linkedMapOf<UUID, Record>()
  private val hits = mutableMapOf<UUID, MutableMap<UUID, Int>>()
  private var tick = 0
  private val botNumbers = BattleTeam.entries.associateWith { 0 }.toMutableMap()

  data class Row(
      val name: String,
      val kills: Int,
      val assists: Int,
      val seconds: Int,
      val ricochets: Int,
  )

  fun row(id: UUID): Row =
      records.getValue(id).run {
        Row(name, kills, assists, captureTicks / 20, ricochets)
      }

  fun register(id: UUID, team: BattleTeam, name: String?) {
    val color = if (team == BattleTeam.RED) "赤" else "青"
    val label =
        if (name == null) "[$color・自動${botNumbers.compute(team) { _, n -> (n ?: 0) + 1 }}]"
        else "[$color] $name"
    records.getOrPut(id) { Record(label, name == null) }.name = label
  }

  fun name(id: UUID, vehicle: String): String {
    val record = records.getValue(id)
    return if (record.bot) "${record.name} $vehicle" else record.name
  }

  fun leave(id: UUID) {
    hits.remove(id)
    hits.values.forEach { it.remove(id) }
  }

  fun advance(owner: BattleTeam?, inside: Set<UUID>, members: Map<UUID, BattleMember>) {
    tick++
    if (owner == null) return
    for (id in inside) {
      val member = members[id] ?: continue
      if (member.alive && member.team == owner) records.getValue(id).captureTicks++
    }
  }

  fun ricochet(defender: UUID) {
    records.getValue(defender).ricochets++
  }

  fun damage(victim: UUID, attacker: UUID) {
    hits.getOrPut(victim) { mutableMapOf() }[attacker] = tick
  }

  /** 味方・非貫通は命中処理で除外済み。降車でも、その車両への加害履歴を捨てる。 */
  fun destroyed(victim: UUID, killer: UUID?, face: ArmorFace?): List<UUID> {
    val damage = hits.remove(victim).orEmpty()
    if (killer == null) return emptyList()
    val record = records.getValue(killer)
    record.kills++
    if (face == ArmorFace.SIDE) record.side++
    if (face == ArmorFace.REAR) record.rear++
    return damage
        .filter { (id, at) -> id != killer && tick - at <= 10 * 20 }
        .keys
        .toList()
        .onEach { records.getValue(it).assists++ }
  }

  fun awards(): List<String> {
    fun best(value: (Record) -> Int, format: (Int) -> String = { it.toString() }): String {
      val leader = records.values.maxByOrNull(value) ?: return "なし"
      val count = value(leader)
      if (count == 0) return "なし"
      val tied = records.values.count { value(it) == count } - 1
      val others = if (tied > 0) "ほか${tied}名 " else ""
      return "${leader.name} $others${format(count)}"
    }
    return listOf(
        "最多撃破 ${best(Record::kills)}  最多跳弾 ${best(Record::ricochets)}",
        "最多占領 ${best(Record::captureTicks) { "${it / 20.0}秒" }}",
        "側面撃破 ${best(Record::side)}  背面撃破 ${best(Record::rear)}",
    )
  }
}

internal fun killFeed(attacker: String, victim: String, face: ArmorFace?): String {
  val detail = if (face == ArmorFace.SIDE || face == ArmorFace.REAR) "（${face.label}貫通）" else ""
  return "$attacker が $victim を撃破$detail"
}

internal fun captureNotice(
    previous: CaptureState,
    current: CaptureState,
    team: BattleTeam,
): Pair<String, Float>? {
  if (previous == current) return null
  val lost = previous.owner == team
  return when {
    current.owner == team -> "拠点を占領！" to 1.5f
    current.owner != null -> "敵が拠点を占領！" to 0.6f
    current == CaptureState.CONTESTED -> "拠点を争奪中" to if (lost) 0.6f else 1f
    else -> "拠点が無人になりました" to if (lost) 0.6f else 1f
  }
}
