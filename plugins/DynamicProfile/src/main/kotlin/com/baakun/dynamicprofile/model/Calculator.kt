package com.baakun.dynamicprofile.model

import com.baakun.dynamicprofile.util.Tools.getStats
import com.baakun.dynamicprofile.util.Tools.plugin
import org.bukkit.OfflinePlayer

object Calculator {
  fun expAmount(type: BehType): Int {

    return when (type) {
      BehType.MOVE -> plugin.config.getInt("Move", 20) // Default: 20

      BehType.VEHICLE -> plugin.config.getInt("Vehicle", 20)

      BehType.FLY -> plugin.config.getInt("Fly", 10) // Default: 10

      BehType.JUMP -> plugin.config.getInt("Jump", 40) // Default: 40

      BehType.PLACE_BLOCK -> plugin.config.getInt("Block", 20) // Default: 20

      BehType.VOTE -> plugin.config.getInt("Vote", 30000) // Default: 30000

      BehType.LIKE -> plugin.config.getInt("Like", 4000)

      BehType.RECEIVE_LIKE -> plugin.config.getInt("ReceiveLike", 6000)

      BehType.JOIN -> plugin.config.getInt("Join", 10000)

      BehType.CHAT -> plugin.config.getInt("Chat", 300)

      BehType.PLAY_TIME -> plugin.config.getInt("PlayTime", 300)
    }
  }

  fun calculateLv(exp: Int): Int {
    val ref = plugin.config.getInt("basicRequired", 2000).coerceAtLeast(1)
    val maxReq = plugin.config.getInt("maxRequired", 70000).coerceAtLeast(1)
    return calculateLv(exp, ref, maxReq)
  }

  internal fun calculateLv(exp: Int, ref: Int, maxReq: Int): Int {
    var remainExp = exp
    var level = 0
    while (true) {
      var hikuExp = ((level + 4) * ref)
      if (hikuExp > maxReq || hikuExp <= 0) hikuExp = maxReq
      if (remainExp - hikuExp >= 0) {
        remainExp -= hikuExp
        level += 1
      } else {
        break
      }
    }
    return level
  }

  fun OfflinePlayer.getExp(): Int {
    val statsData = getStats(this.uniqueId)
    val remainExp = statsData.exp
    return remainExp
  }

  fun getLevel(player: OfflinePlayer): Int {
    val statsData = getStats(player.uniqueId)
    val remainExp = statsData.exp
    return calculateLv(remainExp)
  }

  fun getExpFromLevel(maxLevel: Int): Int {
    val ref = plugin.config.getInt("basicRequired", 2000).coerceAtLeast(1)
    val maxReq = plugin.config.getInt("maxRequired", 70000).coerceAtLeast(1)
    return getExpFromLevel(maxLevel, ref, maxReq)
  }

  internal fun getExpFromLevel(maxLevel: Int, ref: Int, maxReq: Int): Int {
    var exp = 0
    for (i in 0..<maxLevel) {
      var additional = (i + 4) * ref
      if (additional > maxReq || additional <= 0) additional = maxReq
      exp += additional
    }
    return exp
  }
}
