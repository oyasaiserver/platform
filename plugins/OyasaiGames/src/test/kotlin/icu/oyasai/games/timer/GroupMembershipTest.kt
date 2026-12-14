package icu.oyasai.games.timer

import icu.oyasai.games.timer.group.GroupMembership
import java.util.UUID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GroupMembershipTest {
  private val alice = UUID.randomUUID()
  private val bob = UUID.randomUUID()
  private val carol = UUID.randomUUID()

  @Test
  fun testCreateSoloGroup() {
    val membership = GroupMembership()
    val group = UUID.randomUUID()
    membership.create(group, listOf(alice))

    assertEquals(group, membership.groupIdOf(alice))
    assertEquals(setOf(alice), membership.membersOf(group))
    assertNull(membership.groupIdOf(bob))
  }

  @Test
  fun testAddMemberSharesGroup() {
    val membership = GroupMembership()
    val group = UUID.randomUUID()
    membership.create(group, listOf(alice))

    assertNull(membership.add(group, bob))

    assertEquals(group, membership.groupIdOf(bob))
    assertEquals(setOf(alice, bob), membership.membersOf(group))
  }

  @Test
  fun testAddingSameMemberTwiceDoesNothing() {
    val membership = GroupMembership()
    val group = UUID.randomUUID()
    membership.create(group, listOf(alice, bob))

    assertNull(membership.add(group, bob))
    assertEquals(setOf(alice, bob), membership.membersOf(group))
  }

  @Test
  fun testOnePlayerBelongsToOnlyOneGroup() {
    val membership = GroupMembership()
    val aliceGroup = UUID.randomUUID()
    val carolGroup = UUID.randomUUID()
    membership.create(aliceGroup, listOf(alice, bob))
    membership.create(carolGroup, listOf(carol))

    // bob は alice のグループから carol のグループへ移る
    val previous = membership.add(carolGroup, bob)

    assertEquals(GroupMembership.Removal(aliceGroup, emptied = false), previous)
    assertEquals(carolGroup, membership.groupIdOf(bob))
    assertEquals(setOf(alice), membership.membersOf(aliceGroup))
    assertEquals(setOf(carol, bob), membership.membersOf(carolGroup))
  }

  @Test
  fun testLeavingLastMemberRemovesGroup() {
    val membership = GroupMembership()
    val aliceGroup = UUID.randomUUID()
    val carolGroup = UUID.randomUUID()
    membership.create(aliceGroup, listOf(alice))
    membership.create(carolGroup, listOf(carol))

    // 自分1人のグループにいた alice が carol のグループへ移ると、元のグループは消える
    val previous = membership.add(carolGroup, alice)

    assertEquals(GroupMembership.Removal(aliceGroup, emptied = true), previous)
    assertFalse(aliceGroup in membership.groupIds())
    assertTrue(membership.membersOf(aliceGroup).isEmpty())
  }

  @Test
  fun testRemoveUnknownPlayerReturnsNull() {
    val membership = GroupMembership()
    assertNull(membership.remove(alice))
  }

  @Test
  fun testRemoveFromSharedGroupKeepsGroup() {
    val membership = GroupMembership()
    val group = UUID.randomUUID()
    membership.create(group, listOf(alice, bob))

    val removal = membership.remove(bob)

    assertEquals(GroupMembership.Removal(group, emptied = false), removal)
    assertNull(membership.groupIdOf(bob))
    assertEquals(setOf(alice), membership.membersOf(group))
  }
}
