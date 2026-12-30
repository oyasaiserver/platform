package com.baakun.dynamicprofile.command

import com.baakun.dynamicprofile.DynamicProfile.Companion.UUIDMap
import com.baakun.dynamicprofile.DynamicProfile.Companion.allStats
import com.baakun.dynamicprofile.DynamicProfile.Companion.allUser
import com.baakun.dynamicprofile.command.LBType.*
import com.baakun.dynamicprofile.model.Calculator
import com.baakun.dynamicprofile.util.Tools.getIndexes
import com.baakun.dynamicprofile.util.Tools.getStats
import com.baakun.dynamicprofile.util.Tools.getWeeklyLB
import com.baakun.dynamicprofile.util.Tools.plugin
import java.util.*
import org.bukkit.Bukkit
import org.bukkit.Statistic
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player

enum class LBType {
  LEVEL,
  LIKE,
  RECEIVE_LIKE,
  CHAT,
  MOVE,
  PLAYTIME,
}

object LeaderBoardCommandCompleter : TabCompleter {
  override fun onTabComplete(
      p0: CommandSender,
      p1: Command,
      p2: String,
      p3: Array<out String>,
  ): List<String?>? {

    when (p3.size) {
      1 -> return mutableListOf("level", "like", "reclike", "chat", "move", "playtime")
      2 -> return mutableListOf("1", "2", "3", "4", "5")
    }
    return null
  }
}

object LeaderBoardCommand : CommandExecutor {
  private fun ranking(): PlaytimeRanking {
    val server = plugin.server
    val directory = server.levelDirectory.resolve("players/stats")
    val scheduler = server.scheduler
    return PlaytimeRanking(
        ticks = { readPlaytime(directory.resolve("$it.json")) },
        async = { scheduler.runTaskAsynchronously(plugin, Runnable(it)) },
        schedule = { delay, job ->
          if (plugin.isEnabled) scheduler.runTaskLater(plugin, Runnable(job), delay)
        },
        online = { values ->
          for (player in server.onlinePlayers) {
            if (player.uniqueId in values) {
              values[player.uniqueId] = player.getStatistic(Statistic.PLAY_ONE_MINUTE)
            }
          }
        },
    )
  }

  private val overall by lazy { ranking() }
  private val weekly by lazy { ranking() }
  private val counts = CountRanking()

  override fun onCommand(
      p0: CommandSender,
      p1: Command,
      p2: String,
      p3: Array<out String>,
  ): Boolean {
    val hi: List<UUID> =
        if (p1.name.equals("dpleaderboard")) {
          synchronized(allUser) { allUser.toList() }
        } else {
          synchronized(UUIDMap) { UUIDMap.keys.toList() }
        }
    fun getSenderStatsRef(uuid: UUID) =
        if (p1.name.equals("dpleaderboard")) getStats(uuid).getLBStats() else getWeeklyLB(uuid)
    var type: LBType = LEVEL
    var page = 0

    if (!p3.isNullOrEmpty()) {
      type =
          when (p3[0]) {
            "level" -> LEVEL
            "like" -> LIKE
            "reclike" -> RECEIVE_LIKE
            "chat" -> CHAT
            "move" -> MOVE
            "playtime" -> PLAYTIME
            else -> LEVEL
          }
      val firstNum = p3[0].toIntOrNull()
      if (firstNum != null) {
        page = firstNum - 1
      }
      if (p3.size >= 2) {
        val secondNum = p3[1].toIntOrNull()
        if (secondNum == null) {
          p0.sendMessage("ページ番号は数字で指定してください")
          return true
        }
        page = secondNum - 1
      }
      if (page < 0) page = 0
    }
    p0.sendMessage("${hi.size} 人分のデータを照合中")
    fun display(result: RankingResult) {
      val sorted = result.order
      if (p0 is Player && !p0.isOnline) return
      try {
        p0.sendMessage("--------------------")
        p0.sendMessage(
            "リーダーボード - ${
                  when(type){
                      LEVEL->"レベル"
                      LIKE->"いいねした回数"
                      RECEIVE_LIKE->"いいねされた回数"
                      CHAT -> "チャットした回数"
                      MOVE -> "移動した距離"
                      PLAYTIME-> "プレイした時間"
                  }
              }  page ${page+1}"
        )
        for (i in getIndexes(page, 11, sorted.size)) {
          val id = sorted.get(i)
          p0.sendMessage(
              "${i+1}位 - ${
                      when(type) {
                          RECEIVE_LIKE, LIKE, CHAT->"${result.value(id)}回"
                          MOVE->"${result.value(id)}メートル"
                          LEVEL->"Lv.${Calculator.calculateLv(result.value(id))}"
                          PLAYTIME->result.text(
                              id,
                              Bukkit.getPlayer(id)?.getStatistic(Statistic.PLAY_ONE_MINUTE),
                          )
                      }}, ${result.name(id) ?: "Unknown"}"
          )
        }
        if (p0 is Player) {
          val data = if (type == PLAYTIME) null else getSenderStatsRef(p0.uniqueId)
          p0.sendMessage("------------")
          p0.sendMessage("あなたの順位")
          p0.sendMessage(
              "${sorted.indexOf(p0.uniqueId)+1}位 - ${
                      when(type) {
                          RECEIVE_LIKE->"${data!!.receiveLike}回"
                          LIKE->"${data!!.like}回"
                          CHAT->"${data!!.chat}回"
                          MOVE->"${data!!.move}メートル"
                          LEVEL->"Lv.${Calculator.getLevel(p0)}"
                          PLAYTIME-> formatPlaytime(p0.getStatistic(Statistic.PLAY_ONE_MINUTE))
                      }}, ${p0.name}"
          )
        }
        p0.sendMessage("--------------------")
      } catch (e: IndexOutOfBoundsException) {
        e.printStackTrace()
        p0.sendMessage("指定の数字が大きすぎます")
      }
    }
    /** 名前の読み込みは playerdata を開くので、表示する人だけを tick に分けて済ませる。 */
    fun show(result: RankingResult) {
      val rows = getIndexes(page, 11, result.order.size).mapNotNull { result.order.getOrNull(it) }
      result.withNames(
          rows,
          online = { Bukkit.getPlayer(it)?.name },
          load = { Bukkit.getOfflinePlayer(it).name },
          nextTick = { job ->
            if (plugin.isEnabled) {
              plugin.server.scheduler.runTaskLater(plugin, Runnable(job), 1L)
            }
          },
      ) {
        display(result)
      }
    }
    val isOverall = p1.name == "dpleaderboard"
    if (type == PLAYTIME) {
      val ranking = if (isOverall) overall else weekly
      ranking.request(hi) { result ->
        // 週間の本人は、表示した時点で集計対象に加わる(次回から順位が付く)。
        if (!isOverall && p0 is Player && p0.isOnline) getWeeklyLB(p0.uniqueId)
        show(result)
      }
      return true
    }
    show(
        counts.get(type to isOverall, hi) { id ->
          // 並べ替えのためだけに空の記録を作らない。レベルは週間でも累積の経験値で並べる。
          val stats = allStats[id]
          val week = if (isOverall) null else UUIDMap[id]
          when (type) {
            LIKE -> if (isOverall) stats?.like else week?.like
            RECEIVE_LIKE -> if (isOverall) stats?.receiveLike else week?.receiveLike
            CHAT -> if (isOverall) stats?.chat else week?.chat
            MOVE -> if (isOverall) stats?.move else week?.move
            else -> stats?.exp
          } ?: 0
        }
    )
    return true
  }
}
