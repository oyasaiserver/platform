package icu.oyasai.games.weapons

internal data class DeviceInfo(
    val type: String,
    val limit: Int = 0,
    val speed: Double = 0.0,
    val before: String = "",
    val after: String = "",
    val flags: List<Boolean> = emptyList(),
) {
  companion object {
    fun parse(type: String, value: String): DeviceInfo {
      return when (type) {
        "landmine" -> {
          val p = value.split(',', '-')
          require(p.size == 2 && p[1] == "MINECART")
          DeviceInfo(type, before = p[0])
        }
        "remote" -> {
          val p = value.split('-', limit = 3)
          require(p.size == 3 && p[0].toInt() > 0 && p[1].length == 2)
          DeviceInfo(type, limit = p[0].toInt(), before = p[1].lowercase(), after = p[2])
        }
        "itembomb" -> {
          val p = value.split(',')
          require(p.size == 4 && p[0].toInt() > 0 && p[1].toDouble() >= 0)
          DeviceInfo(type, p[0].toInt(), p[1].toDouble(), p[2], p[3])
        }
        "trap" -> {
          val p = value.split('-')
          require(p.size == 5)
          DeviceInfo(type, flags = p.map { it.toBooleanStrict() })
        }
        else -> error("Unknown explosive device type")
      }
    }

    fun canDeploy(active: Int, pending: Int, limit: Int): Boolean =
        active >= 0 && pending >= 0 && limit > 0 && active.toLong() + pending < limit

    fun price(value: String): Pair<String, Int>? {
      val p = value.split('-')
      if (p.size != 2 || p[0].isEmpty()) return null
      val amount = p[1].toIntOrNull()?.takeIf { it > 0 } ?: return null
      return p[0] to amount
    }

    fun signId(line: String): Int? =
        Regex("^\\[CS](\\d{1,3})$").matchEntire(line)?.groupValues?.get(1)?.toIntOrNull()?.takeIf {
          it in 1..999
        }

    fun blocksFromFront(
        facingX: Double,
        facingZ: Double,
        attackX: Double,
        attackZ: Double,
    ): Boolean = facingX * attackX + facingZ * attackZ >= 0
  }
}
