package icu.oyasai.games.timer.group

import java.util.UUID

/**
 * 「全体表示」の状態を管理する。全体表示にできるグループはサーバーで同時に1つだけで、各プレイヤーは自分の画面だけ非表示にできる。 Bukkit
 * には依存しないので、単体テストで動作を確認できます。
 */
class GlobalDisplay {
  /** 全体表示中のグループ。null ならどのグループも全体表示していない。 */
  var groupId: UUID? = null
    private set

  private val hiddenPlayers = HashSet<UUID>()

  /** 全体表示を切り替える。別のグループが全体表示中なら、このグループに置き換える。 @return オンになったら true */
  fun toggle(target: UUID): Boolean {
    groupId = if (groupId == target) null else target
    return groupId == target
  }

  /** グループが消えたときに呼ぶ。そのグループが全体表示中ならオフにする。 */
  fun forget(target: UUID) {
    if (groupId == target) groupId = null
  }

  fun isHidden(player: UUID): Boolean = player in hiddenPlayers

  /** @return 非表示にしたら true */
  fun toggleHidden(player: UUID): Boolean {
    if (hiddenPlayers.remove(player)) return false
    hiddenPlayers.add(player)
    return true
  }

  /** そのグループのタイマーが見える人。メンバーは常に見える。 */
  fun viewers(target: UUID, members: Set<UUID>, online: Collection<UUID>): Set<UUID> {
    if (groupId != target) return members
    return members + online.filter { it !in hiddenPlayers }
  }
}
