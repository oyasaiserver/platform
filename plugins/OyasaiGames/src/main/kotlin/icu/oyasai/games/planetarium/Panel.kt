package icu.oyasai.games.planetarium

import kotlin.math.max
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack

/** 上映を選ぶチェスト画面。 */
class Panel(
    private val screenings: Map<String, Screening>,
    private val library: CourseLibrary,
) : Listener {
  /** 画面の見分けに使う。 */
  class Holder(val theater: String, title: String, size: Int) : InventoryHolder {
    private val content = Bukkit.createInventory(this, size, Component.text(title))

    override fun getInventory(): Inventory = content
  }

  fun open(player: Player, screening: Screening) {
    val holder = Holder(screening.theater.id, screening.theater.name, size(library.all.size))
    draw(holder.inventory, screening)
    player.openInventory(holder.inventory)
    if (Screening.isBedrock(player)) {
      player.sendMessage(Component.text("統合版では星が表示されません（Java版のみ対応）", NamedTextColor.YELLOW))
    }
  }

  /** コースが変わったので、並びの古い画面を閉じる。 */
  fun closeAll() {
    for (player in Bukkit.getOnlinePlayers()) {
      if (player.openInventory.topInventory.getHolder(false) is Holder) player.closeInventory()
    }
  }

  /** 開いている画面の残り時間などを書き直す。 */
  fun refresh() {
    for (player in Bukkit.getOnlinePlayers()) {
      val holder = player.openInventory.topInventory.getHolder(false) as? Holder ?: continue
      val screening = screenings[holder.theater]
      if (screening == null || !canUse(player, screening)) player.closeInventory()
      else draw(holder.inventory, screening)
    }
  }

  private fun draw(inventory: Inventory, screening: Screening) {
    inventory.clear()
    inventory.setItem(inventory.size - 1, icon("PAPER", "データの出典", CREDITS))
    val now = screening.course
    if (now == null) {
      for ((slot, course) in slots(library.all.size).zip(library.all)) {
        val lore = course.description + course.length + "クリックで始める"
        inventory.setItem(slot, icon(course.icon, course.title, lore))
      }
    } else {
      val left = screening.remainingSeconds
      val lore = listOf("残り %d:%02d".format(left / 60, left % 60), "観客 ${screening.audience.size}人")
      inventory.setItem(STATUS, icon("CLOCK", "上映中: ${now.title}", lore + HINT))
      inventory.setItem(STOP, icon("BARRIER", "上映を止める", listOf("始めた人だけが止められます")))
    }
  }

  private fun icon(material: String, name: String, lore: List<String>): ItemStack =
      ItemStack.of(Material.valueOf(material)).apply {
        editMeta { m ->
          m.displayName(line(name, NamedTextColor.WHITE))
          m.lore(lore.map { line(it, NamedTextColor.GRAY) })
        }
      }

  private fun line(text: String, color: NamedTextColor) =
      Component.text(text, color).decoration(TextDecoration.ITALIC, false)

  /** 開いたあとで離れた人には操作させない。 */
  private fun canUse(player: Player, screening: Screening): Boolean {
    val world = screening.theater.bukkitWorld() ?: return false
    return player.hasPermission("oyasaigames.planetarium.use") &&
        player.world == world &&
        player.location.distanceSquared(screening.theater.center(world)) < RANGE * RANGE
  }

  @EventHandler(priority = EventPriority.HIGH)
  fun onClick(event: InventoryClickEvent) {
    val holder = event.view.topInventory.getHolder(false) as? Holder ?: return
    event.isCancelled = true
    val player = event.whoClicked as? Player ?: return
    val screening = screenings[holder.theater] ?: return
    if (!canUse(player, screening)) return
    if (screening.course == null) {
      val index = slots(library.all.size).indexOf(event.rawSlot)
      val chosen = library.all.getOrNull(index) ?: return
      screening.start(player, chosen)
      player.closeInventory()
    } else if (event.rawSlot == STOP) {
      if (screening.canStop(player)) {
        screening.stop("${player.name} さんが上映を止めました")
        player.closeInventory()
      } else {
        player.sendMessage(Component.text("始めた人が中にいる間は、その人だけが止められます", NamedTextColor.RED))
      }
    }
  }

  @EventHandler(priority = EventPriority.HIGH)
  fun onDrag(event: InventoryDragEvent) {
    if (event.view.topInventory.getHolder(false) is Holder) event.isCancelled = true
  }

  companion object {
    /** 登録したブロックが外にあっても使えるよう、上映の範囲より広くする。 */
    const val RANGE = 48.0
    private const val HINT = "星を左クリックすると説明が出ます"
    private val CREDITS =
        listOf(
            "天の川の写真: ESO/S. Brunier（加工、CC BY 4.0）",
            "eso.org/public/images/eso0932a",
            "星の距離: HYG Database（CC BY-SA 4.0）",
            "星と星座線: d3-celestial",
        )
    private const val STATUS = 13
    private const val STOP = 15

    /** 1段に7つまで。上下を1段ずつ空ける。 */
    private const val PER_ROW = 7

    fun size(courses: Int) = 9 * (2 + max(1, (courses + PER_ROW - 1) / PER_ROW))

    /** コースを置く場所。各段の中央に寄せ、5つまでは1つおきにする。 */
    fun slots(courses: Int): List<Int> =
        (0 until courses).chunked(PER_ROW).flatMapIndexed { row, line ->
          val gap = if (line.size <= 5) 2 else 1
          val first = 4 - (line.size - 1) * gap / 2
          line.indices.map { 9 * (row + 1) + first + it * gap }
        }
  }
}
