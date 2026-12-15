package icu.oyasai.games.timer.group

import java.util.UUID

/**
 * 「誰がどのグループに入っているか」だけを管理する名簿。 1人が入れるグループは常に1つだけで、メンバーがいなくなったグループは自動的に消えます。 Bukkit
 * には依存しないので、単体テストで動作を確認できます。
 */
class GroupMembership {
  /** グループから抜けた結果。emptied が true なら、そのグループは空になって消えた。 */
  data class Removal(val groupId: UUID, val emptied: Boolean)

  private val membersByGroup = LinkedHashMap<UUID, LinkedHashSet<UUID>>()
  private val groupByPlayer = HashMap<UUID, UUID>()

  fun groupIdOf(player: UUID): UUID? = groupByPlayer[player]

  fun membersOf(groupId: UUID): Set<UUID> = membersByGroup[groupId] ?: emptySet()

  fun groupIds(): Set<UUID> = membersByGroup.keys.toSet()

  fun create(groupId: UUID, initialMembers: Collection<UUID> = emptyList()) {
    membersByGroup.getOrPut(groupId) { LinkedHashSet() }
    for (member in initialMembers) {
      add(groupId, member)
    }
  }

  /**
   * プレイヤーを指定グループへ入れる。すでに別のグループにいる場合は、そこから抜けてから入る。
   *
   * @return 抜けた元のグループ情報。もともと無所属、または同じグループなら null
   */
  fun add(groupId: UUID, player: UUID): Removal? {
    if (groupByPlayer[player] == groupId) return null
    val previous = remove(player)
    membersByGroup.getOrPut(groupId) { LinkedHashSet() }.add(player)
    groupByPlayer[player] = groupId
    return previous
  }

  /** プレイヤーを今のグループから外す。無所属なら null。空になったグループは消す。 */
  fun remove(player: UUID): Removal? {
    val groupId = groupByPlayer.remove(player) ?: return null
    val members = membersByGroup[groupId]
    members?.remove(player)
    val emptied = members == null || members.isEmpty()
    if (emptied) {
      membersByGroup.remove(groupId)
    }
    return Removal(groupId, emptied)
  }
}
