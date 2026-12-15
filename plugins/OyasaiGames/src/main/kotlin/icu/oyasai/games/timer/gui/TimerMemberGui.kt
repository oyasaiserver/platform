package icu.oyasai.games.timer.gui

import icu.oyasai.games.timer.group.TimerGroupManager
import icu.oyasai.games.timer.listener.timerHolder
import icu.oyasai.games.timer.util.Messages
import icu.oyasai.games.timer.util.sendMini
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.meta.SkullMeta

/** メンバー追加画面。サーバーにいる人の頭アイコンが並び、クリックするとその人を自分のグループに追加する。 相手の同意は不要。追加された人は「グループから抜ける」でいつでも抜けられる。 */
class TimerMemberGui(
    private val groupManager: TimerGroupManager,
    private val timerGui: TimerGui,
) {

  object Slots {
    const val HEADS_PER_PAGE = 45
    const val PREV = 45
    const val LEAVE = 47
    const val BACK = 49
    const val NEXT = 53
  }

  fun open(player: Player, page: Int = 0) {
    val holder = TimerMemberGuiHolder(page)
    val title = Messages.parse("<gold><bold>グループにメンバーを追加</bold></gold>")
    val inv = Bukkit.createInventory(holder, TimerSlots.SIZE, title)
    holder.setInventory(inv)

    render(inv, holder, player)
    player.openInventory(inv)
  }

  private fun render(inv: Inventory, holder: TimerMemberGuiHolder, viewer: Player) {
    inv.clear()
    val filler = TimerGuiItems.createItem(Material.GRAY_STAINED_GLASS_PANE, "<gray> </gray>")
    for (i in 0 until TimerSlots.SIZE) {
      inv.setItem(i, filler)
    }

    val group = groupManager.groupFor(viewer.uniqueId)
    val memberIds = group.members()
    val players = Bukkit.getOnlinePlayers().sortedBy { it.name.lowercase() }

    val maxPage = ((players.size - 1) / Slots.HEADS_PER_PAGE).coerceAtLeast(0)
    holder.page = holder.page.coerceIn(0, maxPage)

    val pagePlayers = players.drop(holder.page * Slots.HEADS_PER_PAGE).take(Slots.HEADS_PER_PAGE)
    for ((index, target) in pagePlayers.withIndex()) {
      val isMember = target.uniqueId in memberIds
      val lore =
          if (isMember) {
            listOf("<green>すでにグループのメンバーです</green>")
          } else {
            listOf("<yellow>クリックでグループに追加</yellow>", "<gray>追加された人は、いつでも自分で抜けられます。</gray>")
          }
      val name =
          if (isMember) "<green><bold>${target.name}</bold> (参加中)</green>"
          else "<white><bold>${target.name}</bold></white>"
      inv.setItem(index, TimerGuiItems.createPlayerHead(target, name, lore, glow = isMember))
    }

    if (holder.page > 0) {
      inv.setItem(
          Slots.PREV,
          TimerGuiItems.createItem(Material.ARROW, "<yellow><bold>◀ 前のページ</bold></yellow>"),
      )
    }
    if (holder.page < maxPage) {
      inv.setItem(
          Slots.NEXT,
          TimerGuiItems.createItem(Material.ARROW, "<yellow><bold>次のページ ▶</bold></yellow>"),
      )
    }
    inv.setItem(Slots.LEAVE, TimerGuiItems.createLeaveItem(memberIds.size > 1))
    inv.setItem(
        Slots.BACK,
        TimerGuiItems.createItem(
            Material.BARRIER,
            "<red><bold>タイマー画面に戻る</bold></red>",
            listOf("<gray>ページ ${holder.page + 1} / ${maxPage + 1}</gray>"),
        ),
    )
  }

  fun handleClick(player: Player, slot: Int, inv: Inventory) {
    val holder = inv.timerHolder() as? TimerMemberGuiHolder ?: return
    player.playSound(player.location, Sound.UI_BUTTON_CLICK, 0.5f, 1.0f)

    when {
      slot < Slots.HEADS_PER_PAGE -> {
        // 並び順が変わっても誤爆しないよう、頭アイコンの持ち主から相手を特定する
        val owner = (inv.getItem(slot)?.itemMeta as? SkullMeta)?.owningPlayer ?: return
        addMember(player, owner.uniqueId)
      }
      slot == Slots.PREV -> holder.page--
      slot == Slots.NEXT -> holder.page++
      slot == Slots.LEAVE -> timerGui.leaveGroup(player)
      slot == Slots.BACK -> {
        timerGui.open(player)
        return
      }
      else -> return
    }

    render(inv, holder, player)
    timerGui.refreshOpenGuis()
  }

  private fun addMember(player: Player, targetId: UUID) {
    val target = Bukkit.getPlayer(targetId)
    if (target == null) {
      player.sendMini("<red>そのプレイヤーは今オンラインではありません。</red>")
      return
    }

    when (groupManager.addMember(player, target)) {
      TimerGroupManager.AddResult.ADDED -> {
        groupManager
            .groupFor(player.uniqueId)
            .broadcastMessage("<green>${target.name} さんがタイマーグループに参加しました！</green>")
        target.sendMini(
            "<yellow>${player.name} さんのタイマーグループに追加されました。</yellow>" +
                "<gray> 抜けるには /timer を開いて「グループから抜ける」を押すか、/timer leave を実行してください。</gray>"
        )
      }
      TimerGroupManager.AddResult.ALREADY_MEMBER ->
          player.sendMini("<gray>${target.name} さんはすでにグループのメンバーです。</gray>")
      TimerGroupManager.AddResult.TARGET_BUSY ->
          player.sendMini("<red>${target.name} さんは自分用のタイマーを使用中のため、追加できません。</red>")
    }
  }
}
