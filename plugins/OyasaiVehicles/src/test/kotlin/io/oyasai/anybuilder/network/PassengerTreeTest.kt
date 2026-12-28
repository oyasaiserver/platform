package io.oyasai.anybuilder.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PassengerTreeTest {
  @Test
  fun `empty passenger list emits single clear edge for root`() {
    val edges = NmsMountBridge.buildPassengerTree(100, IntArray(0))
    assertEquals(1, edges.size)
    assertEquals(100, edges[0].first)
    assertEquals(0, edges[0].second.size)
  }

  @Test
  fun `small passenger count attaches directly under root`() {
    val ids = IntArray(12) { 200 + it }
    val edges = NmsMountBridge.buildPassengerTree(100, ids, maxChildrenPerNode = 12)
    assertEquals(1, edges.size)
    assertEquals(100, edges[0].first)
    assertEquals(ids.toList(), edges[0].second.toList())
  }

  @Test
  fun `1414 displays form shallow tree with at most 12 children per node`() {
    val rootId = 1
    val ids = IntArray(1414) { 100 + it }
    val edges = NmsMountBridge.buildPassengerTree(rootId, ids, maxChildrenPerNode = 12)

    val mounted = linkedSetOf(rootId)
    val childToParent = HashMap<Int, Int>(ids.size)
    val depth = HashMap<Int, Int>(ids.size + 1)
    depth[rootId] = 0

    for ((parentId, children) in edges) {
      assertTrue(parentId in mounted, "Parent $parentId must be mounted before its children")
      assertTrue(
          children.size in 1..12,
          "Node $parentId has ${children.size} children (expected 1..12)",
      )
      val parentDepth = depth.getValue(parentId)
      for (childId in children) {
        assertFalse(childId in childToParent, "Child $childId mounted more than once")
        childToParent[childId] = parentId
        mounted.add(childId)
        depth[childId] = parentDepth + 1
      }
    }

    assertEquals(ids.toSet(), childToParent.keys)
    assertEquals(3, depth.values.max())

    val treeComparisons = edges.sumOf { (_, children) -> children.size.toLong() * children.size }
    val flatComparisons = ids.size.toLong() * ids.size
    assertTrue(
        flatComparisons / treeComparisons >= 100L,
        "Expected >=100x reduction in passenger scan work, got ${flatComparisons.toDouble() / treeComparisons}",
    )
  }

  @Test
  fun `deduplicates passenger ids and excludes root id`() {
    val ids = intArrayOf(50, 10, 20, 10, 50, 30, 20)
    val edges = NmsMountBridge.buildPassengerTree(50, ids, maxChildrenPerNode = 2)

    val allChildren = edges.flatMap { it.second.toList() }
    assertEquals(listOf(10, 20, 30), allChildren)
    assertFalse(50 in allChildren)
    assertEquals(2, edges.size)
    assertEquals(50, edges[0].first)
    assertEquals(listOf(10, 20), edges[0].second.toList())
    assertEquals(10, edges[1].first)
    assertEquals(listOf(30), edges[1].second.toList())
  }
}
