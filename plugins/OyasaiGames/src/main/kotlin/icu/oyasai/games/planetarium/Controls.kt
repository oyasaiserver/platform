package icu.oyasai.games.planetarium

import java.util.UUID
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.EquipmentSlot

/** 投影機・ボタンなど押すと操作パネルが開くブロックと、星を選ぶ左クリック。 */
class Controls(
    private val store: TheaterStore,
    private val screenings: Map<String, Screening>,
    private val panel: Panel,
    private val drafts: Drafts,
    private val save: (Theater) -> Unit,
) : Listener {
  /** 次に押したブロックを登録する運営 → ドームの ID。 */
  private val choosing = HashMap<UUID, String>()

  fun choose(player: Player, id: String) {
    choosing[player.uniqueId] = id
  }

  private fun owner(b: Block) = store.all.firstOrNull { it.isControl(b.world.name, b.cell()) }

  private fun Block.cell() = Cell(x, y, z)

  // 建築が禁止された保護の中でも押せるよう、取り消し済みのイベントも受け取る
  @EventHandler(priority = EventPriority.HIGH)
  fun onInteract(event: PlayerInteractEvent) {
    if (!event.action.isRightClick) return
    val player = event.player
    val block = event.clickedBlock ?: return
    if (player.uniqueId in choosing) {
      event.isCancelled = true
      if (event.hand == EquipmentSlot.HAND) register(player, block)
      return
    }
    val theater = owner(block) ?: return
    // しゃがみながらの設置など、運営の建築は邪魔しない
    if (player.isSneaking && player.hasPermission(Screening.ADMIN)) return
    event.setUseInteractedBlock(Event.Result.DENY)
    event.setUseItemInHand(Event.Result.DENY)
    if (event.hand != EquipmentSlot.HAND || !player.hasPermission("oyasaigames.planetarium.use"))
        return
    screenings[theater.id]?.let { panel.open(player, it) }
  }

  /**
   * 上映中に空を左クリックしたら、見ている方向の星の説明を出す。『おやさいの空』では星を結び、しゃがんでいれば完成させる。
   *
   * 空振りは最初から取り消し扱いで届く。
   */
  @EventHandler
  fun onSwing(event: PlayerInteractEvent) {
    if (event.action != Action.LEFT_CLICK_AIR) return
    val player = event.player
    val drawing = screenings.values.firstOrNull { it.canDraw(player) }
    if (drawing == null) screenings.values.forEach { it.select(player) }
    else if (player.isSneaking) drafts.finish(player) else drafts.draw(player, drawing)
  }

  private fun register(player: Player, block: Block) {
    val theater = choosing.remove(player.uniqueId)?.let(store::get) ?: return
    if (!player.hasPermission(Screening.ADMIN)) return
    val at = block.cell()
    val message =
        when {
          block.world.name != theater.world ||
              theater.bukkitWorld()?.let {
                block.location.distance(theater.center(it)) > Panel.RANGE - 6
              } != false -> "ドームから遠すぎます"
          at in theater.controls -> {
            save(theater.copy(controls = theater.controls - at))
            "操作ブロックから外しました"
          }
          owner(block) != null -> "すでに操作ブロックです"
          else -> {
            save(theater.copy(controls = theater.controls + at))
            "操作ブロックにしました。右クリックで操作パネルが開きます"
          }
        }
    player.sendMessage(Component.text(message, NamedTextColor.AQUA))
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  fun onBreak(event: BlockBreakEvent) {
    val theater = owner(event.block) ?: return
    if (!event.player.hasPermission(Screening.ADMIN)) {
      event.isCancelled = true
      return
    }
    val at = event.block.cell()
    if (at in theater.controls) save(theater.copy(controls = theater.controls - at))
  }

  @EventHandler
  fun onQuit(event: PlayerQuitEvent) {
    choosing.remove(event.player.uniqueId)
  }
}
