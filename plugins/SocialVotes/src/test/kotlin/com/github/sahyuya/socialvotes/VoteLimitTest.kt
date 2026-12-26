package com.github.sahyuya.socialvotes

import com.github.sahyuya.socialvotes.data.SVGroup
import com.github.sahyuya.socialvotes.data.SVSign
import com.github.sahyuya.socialvotes.data.updateVoteLimit
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

class VoteLimitTest {
  @Test
  fun loweringGroupLimitOnlyClampsExistingMembersAndRaisingDoesNotResetThem() {
    val group = SVGroup("group", mutableListOf(1, 2, 99), UUID(0, 1))
    val signs =
        (1..3).associateWith { id ->
          SVSign(id, "world", id, 0, 0, "sign", maxVotesPerSign = id * 2, votes = 7)
        }
    group.updateVoteLimit(3, signs)
    assertEquals(3, group.maxVotesPerPlayer)
    assertEquals(listOf(2, 3, 6), signs.values.map { it.maxVotesPerSign })
    group.updateVoteLimit(10, signs)
    assertEquals(10, group.maxVotesPerPlayer)
    assertEquals(listOf(2, 3, 6), signs.values.map { it.maxVotesPerSign })
    assertEquals(listOf(7, 7, 7), signs.values.map { it.votes })
  }
}
