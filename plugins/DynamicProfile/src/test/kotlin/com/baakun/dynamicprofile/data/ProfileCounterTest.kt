package com.baakun.dynamicprofile.data

import com.baakun.dynamicprofile.leaderBoard.LBStats
import com.baakun.dynamicprofile.model.BehType
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ProfileCounterTest {
  private val player = UUID.fromString("10a7430b-5d3d-4668-97f2-02694b998f84")

  private fun history() =
      Stats(
          uuid = player.toString(),
          exp = 99,
          move = 1,
          vehicle = 2,
          fly = 3,
          jump = 4,
          block = 5,
          chat = 6,
          vote = 7,
          like = 8,
          receiveLike = 9,
          join = 10,
          playTime = 11,
          distance = 1.5,
          title = 12,
      )

  @Test
  fun combiningCountersPreservesTheRecipientsProfileAndPlayTime() {
    val destination = history()
    val source =
        Stats(
            exp = 5,
            move = 1,
            vehicle = 3,
            fly = 5,
            jump = 7,
            block = 9,
            chat = 11,
            vote = 13,
            like = 15,
            receiveLike = 17,
            join = 19,
            playTime = 900,
            distance = 8.25,
            title = 888,
            introduction = "別の人",
        )
    val expected =
        destination.copy(
            exp = 104,
            move = 2,
            vehicle = 5,
            fly = 8,
            jump = 11,
            block = 14,
            chat = 17,
            vote = 20,
            like = 23,
            receiveLike = 26,
            join = 29,
        )
    val originalSource = source.copy()
    destination.addAllCounts(source)
    assertEquals(expected, destination)
    assertEquals(originalSource, source)
  }

  @Test
  fun countCorrectionsAreAbsoluteAndDoNotRecalculateExperience() {
    val stats = history()
    val expected =
        stats.copy(
            move = 101,
            vehicle = 102,
            fly = 103,
            jump = 104,
            block = 105,
            chat = 106,
            vote = 107,
            like = 108,
            receiveLike = 109,
            join = 110,
            playTime = 0,
        )
    val corrections =
        mapOf(
            BehType.MOVE to 101,
            BehType.VEHICLE to 102,
            BehType.FLY to 103,
            BehType.JUMP to 104,
            BehType.PLACE_BLOCK to 105,
            BehType.CHAT to 106,
            BehType.VOTE to 107,
            BehType.LIKE to 108,
            BehType.RECEIVE_LIKE to 109,
            BehType.JOIN to 110,
            BehType.PLAY_TIME to 0,
        )
    assertEquals(BehType.entries.toSet(), corrections.keys)
    for ((type, count) in corrections) stats.setCount(type, count)
    assertEquals(expected, stats)
    for ((type, count) in corrections) assertEquals(count, stats.get(type), type.name)
  }

  @Test
  fun leaderBoardSnapshotRetainsDistinctVoteChatAndLikeCounts() {
    val stats = history()
    val snapshot = stats.getLBStats()
    stats.setCount(BehType.RECEIVE_LIKE, 0)
    stats.exp = 0
    assertEquals(LBStats(player, 99, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10), snapshot)
  }

  @Test
  fun weeklyIncrementsAccumulateWithoutCreditingPlayTimeOrExperience() {
    val weekly = LBStats(player, exp = 99)
    val counts =
        listOf(
            BehType.MOVE,
            BehType.VEHICLE,
            BehType.FLY,
            BehType.JUMP,
            BehType.PLACE_BLOCK,
            BehType.VOTE,
            BehType.LIKE,
            BehType.RECEIVE_LIKE,
            BehType.JOIN,
            BehType.CHAT,
        )
    for ((index, type) in counts.withIndex()) {
      weekly.add(type, index)
      weekly.add(type, 1)
    }
    assertEquals(LBStats(player, 99, 1, 2, 3, 4, 5, 10, 6, 7, 8, 9), weekly)
    val previous = weekly.copy()
    weekly.add(BehType.PLAY_TIME, Int.MAX_VALUE)
    assertEquals(previous, weekly)
  }

  @Test
  fun invalidIdentityIsNotReplacedByARandomLeaderboardMember() {
    assertFailsWith<IllegalArgumentException> { Stats(uuid = "broken-user-id").getLBStats() }
  }
}
