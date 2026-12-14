package icu.oyasai.games.timer.group

import icu.oyasai.games.timer.TimerManager
import icu.oyasai.games.timer.config.TimerConfig
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin

/**
 * グループごとのタイマー（TimerManager）をまとめて管理するクラス。
 * - 最初は全員「自分1人だけのグループ」（＝自分専用タイマー）です。
 * - 誰かをグループに追加すると、その人とタイマーを共有します。
 * - 1人が入れるグループは常に1つだけです。
 * - OP は1つのグループだけを「全体表示」にできます（再起動するとオフに戻ります）。
 */
class TimerGroupManager(private val plugin: JavaPlugin, private val config: TimerConfig) {
  enum class AddResult {
    ADDED,
    ALREADY_MEMBER,
    TARGET_BUSY,
  }

  private val membership = GroupMembership()
  private val timers = mutableMapOf<UUID, TimerManager>()
  private val globalDisplay = GlobalDisplay()

  /** グループの設定やメンバーが変わったときに呼ばれる（timer-data.yml への保存用） */
  var onChanged: (() -> Unit)? = null

  fun groups(): Collection<TimerManager> = timers.values.toList()

  fun findGroup(player: UUID): TimerManager? = membership.groupIdOf(player)?.let { timers[it] }

  /** プレイヤーのグループを返す。まだ無所属なら、自分1人だけのグループを作る。 */
  fun groupFor(player: UUID): TimerManager =
      findGroup(player) ?: createGroup(UUID.randomUUID(), listOf(player))

  fun createGroup(groupId: UUID, members: Collection<UUID>): TimerManager {
    membership.create(groupId, members)
    val timer =
        TimerManager(plugin, config, groupId, { membership.membersOf(groupId) }) {
          globalDisplay.viewers(
              groupId,
              membership.membersOf(groupId),
              Bukkit.getOnlinePlayers().map { it.uniqueId },
          )
        }
    timer.onSettingsChanged = { onChanged?.invoke() }
    timer.isBusyWithOwnTimer = { uuid ->
      val own = findGroup(uuid)
      own != null && own.groupId != groupId && own.isRunning
    }
    timers[groupId] = timer
    return timer
  }

  fun isGlobal(timer: TimerManager): Boolean = globalDisplay.groupId == timer.groupId

  fun isGlobalHidden(player: UUID): Boolean = globalDisplay.isHidden(player)

  /** 全体表示を切り替える。呼び出し側で権限を確認すること。 @return オンになったら true */
  fun toggleGlobal(timer: TimerManager): Boolean {
    var enabled = false
    changeViewers { enabled = globalDisplay.toggle(timer.groupId) }
    return enabled
  }

  /** 自分の画面だけ、全体表示を隠す／戻す。 @return 隠したら true */
  fun toggleGlobalHidden(player: UUID): Boolean {
    var hidden = false
    changeViewers { hidden = globalDisplay.toggleHidden(player) }
    return hidden
  }

  /** 見える人が変わる操作をして、増えた人には表示し、減った人の画面からは消す。 */
  private fun changeViewers(change: () -> Unit) {
    val before = timers.values.associateWith { it.viewers().toSet() }
    change()
    for ((timer, old) in before) {
      val now = timer.viewers()
      if (now == old) continue
      for (uuid in old - now) {
        Bukkit.getPlayer(uuid)?.let { timer.displayManager.detachPlayer(it) }
      }
      for (uuid in now - old) {
        Bukkit.getPlayer(uuid)?.let { timer.displayManager.attachPlayer(it) }
      }
      timer.updateDisplay()
    }
  }

  /** adder のグループへ target を追加する。相手の同意は不要。 */
  fun addMember(adder: Player, target: Player): AddResult {
    val group = groupFor(adder.uniqueId)
    val oldGroup = findGroup(target.uniqueId)
    if (oldGroup?.groupId == group.groupId) return AddResult.ALREADY_MEMBER

    // 相手が自分1人で動かしているタイマーを、勝手に止めてしまわないようにする
    if (oldGroup != null && oldGroup.members().size == 1 && oldGroup.isRunning) {
      return AddResult.TARGET_BUSY
    }

    removeMember(target.uniqueId)
    membership.add(group.groupId, target.uniqueId)
    group.displayManager.attachPlayer(target)
    group.updateDisplay()
    onChanged?.invoke()
    return AddResult.ADDED
  }

  /** 自分のグループから抜ける。自分1人だけのときは抜けられない（false）。 */
  fun leave(player: Player): Boolean {
    val group = findGroup(player.uniqueId) ?: return false
    if (group.members().size <= 1) return false

    removeMember(player.uniqueId)
    group.updateDisplay()
    onChanged?.invoke()
    return true
  }

  /** メンバーを名簿から外し、その人の画面からタイマー表示を消す。空になったグループは片付ける。 */
  private fun removeMember(uuid: UUID) {
    val removal = membership.remove(uuid) ?: return
    val timer = timers[removal.groupId] ?: return
    // 全体表示中のグループから抜けた人は、そのまま見え続ける
    if (removal.emptied || uuid !in timer.viewers()) {
      Bukkit.getPlayer(uuid)?.let { timer.displayManager.detachPlayer(it) }
    }
    if (removal.emptied) {
      timers.remove(removal.groupId)
      timer.destroy()
      globalDisplay.forget(removal.groupId)
    }
  }

  fun onPlayerJoin(player: Player) {
    for (timer in timers.values) {
      timer.displayManager.onPlayerJoin(player, player.uniqueId in timer.viewers())
    }
  }

  fun shutdown() {
    for (timer in timers.values.toList()) {
      timer.destroy()
    }
    timers.clear()
  }
}
