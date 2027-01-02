package icu.oyasai.games.planetarium

import kotlin.math.max
import kotlin.math.min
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
    private val drafts: Drafts,
    private val drawings: Drawings,
) : Listener {
  /** 描画とクリックで同じ対応表を使う。画面の大きさは絞り込む前の本数で決める。 */
  class Menu(
      private val all: List<Course>,
      val category: Category? = null,
      val page: Int = 0,
  ) {
    val courses = category?.filter(all) ?: all
    val seriesSlot = size(all.size) - 6
    val shows = Series.candidates(courses).size
    val items = choices(courses.size, page).mapValues { courses[it.value] }
    val arrows = turns(courses.size, page)

    fun navigate(slot: Int): Menu? {
      if (slot in tabs) return Menu(all, tabs[slot])
      return arrows[slot]?.let { Menu(all, category, it) }
    }
  }

  /** 画面の見分けに使う。 */
  class Holder(val theater: String, title: String, courses: List<Course>) : InventoryHolder {
    /** 「自分の星座を消す」を1度押した。 */
    var erasing = false

    var menu = Menu(courses)
    var showingStop = false

    private val content = Bukkit.createInventory(this, size(courses.size), Component.text(title))

    override fun getInventory(): Inventory = content
  }

  fun open(player: Player, screening: Screening) {
    val holder = Holder(screening.theater.id, screening.theater.name, library.all)
    draw(holder, screening, player)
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
      else draw(holder, screening, player)
    }
  }

  /** 星座を描けるコース。隠してあれば null。 */
  private val sky
    get() = library.all.firstOrNull { it.players }

  private fun draw(holder: Holder, screening: Screening, player: Player) {
    val inventory = holder.inventory
    inventory.clear()
    sky?.let { drawTools(holder, screening, player, it) }
    inventory.setItem(inventory.size - 1, icon("PAPER", "データの出典", CREDITS))
    val now = screening.course
    holder.showingStop = screening.active
    if (!screening.active) {
      val menu = holder.menu
      for ((slot, category) in tabs) {
        val selected = category == menu.category
        val title = category?.title ?: "すべて"
        val count = library.all.count { category == null || it.category == category }
        val name = if (selected) "選択中　$title" else title
        val lore = listOf("${count}本", if (selected) "クリックで最初のページへ" else "クリックで切り替える")
        inventory.setItem(slot, icon(category?.icon ?: "BOOKSHELF", name, lore, selected))
      }
      val hint =
          when (menu.shows) {
            0 -> "対象の演目がありません　ほかのタブを選んでください"
            1 -> "対象は1本です　1回だけ上映します"
            else -> "対象の${menu.shows}本を順番を変えながら繰り返します"
          }
      val description = listOf(menu.category?.title ?: "すべて", "2分〜3分30秒のショーが対象です", hint)
      inventory.setItem(
          menu.seriesSlot,
          icon(if (menu.shows == 0) "GRAY_DYE" else "JUKEBOX", "おまかせ連続上映", description),
      )
      for ((slot, course) in menu.items) {
        val lore = course.description + course.length + "クリックで始める"
        inventory.setItem(slot, icon(course.icon, course.title, lore))
      }
      for ((slot, page) in menu.arrows) {
        val name = if (page < menu.page) "前のページ" else "次のページ"
        val lore = listOf("いま ${menu.page + 1} / ${pages(menu.courses.size)} ページ", "クリックで切り替える")
        inventory.setItem(slot, icon("ARROW", name, lore))
      }
    } else {
      val audience = "観客 ${screening.audience.size}人"
      if (now == null) {
        inventory.setItem(
            STATUS,
            icon("CLOCK", "連続上映の幕間", listOf("次は「${screening.upcoming?.title}」", audience)),
        )
      } else {
        val left = screening.remainingSeconds
        val lore = listOf("残り %d:%02d".format(left / 60, left % 60), audience)
        val status = if (screening.continuous) "連続上映中" else "上映中"
        inventory.setItem(
            STATUS,
            icon("CLOCK", "$status: ${now.title}", lore + if (now.players) DRAWING else HINT),
        )
      }
      val stop = if (screening.canStop(player)) "クリックで上映を終了します" else "始めた人が中にいる間は本人と運営が止められます"
      inventory.setItem(STOP, icon("BARRIER", "上映を止める", listOf(stop)))
    }
  }

  /** 下の段の、自分の星座を描く・消すボタン。 */
  private fun drawTools(holder: Holder, screening: Screening, player: Player, sky: Course) {
    val now = screening.course
    val guide =
        when {
          screening.continuous -> "連続上映が終わると描けます"
          now == null -> "押すと「${sky.title}」が始まり　星を結べます"
          now.players -> "上映中の空で　星を左クリックすると結べます"
          else -> "「${sky.title}」の上映中に描けます"
        }
    val own = drawings[player.uniqueId]
    val size = holder.inventory.size
    val lore = listOf(guide, own?.let { "描き直すと「${it.name}」と置き換わります" } ?: "1人ひとつ　名前を付けて残せます")
    holder.inventory.setItem(size - DRAW, icon("WRITABLE_BOOK", "自分の星座を描く", lore))
    if (own == null) return
    val erase = if (holder.erasing) "もう一度押すと消えます" else "この空から取り除きます"
    holder.inventory.setItem(size - ERASE, icon("FLINT", "「${own.name}」を消す", listOf(erase)))
  }

  /** 上映していなければ『おやさいの空』を始める。始まりには描き方が全員に伝わるので、途中のときだけ伝える。 */
  private fun startDrawing(player: Player, screening: Screening, sky: Course) {
    val now = screening.course
    if (screening.continuous) {
      player.sendMessage(Component.text("連続上映が終わってから　もう一度押してください", NamedTextColor.YELLOW))
      return
    }
    if (now != null && !now.players) {
      player.sendMessage(Component.text("「${now.title}」が終わってから　もう一度押してください", NamedTextColor.YELLOW))
      return
    }
    if (Screening.isBedrock(player))
        player.sendMessage(Component.text("統合版では星が表示されないため　描けません", NamedTextColor.YELLOW))
    else if (now == null) screening.start(player, sky) else drafts.explain(player)
  }

  private fun erase(holder: Holder, player: Player, screening: Screening) {
    if (drawings[player.uniqueId] == null) return
    if (holder.erasing) {
      drawings.remove(player.uniqueId)?.let {
        player.sendMessage(Component.text("「${it.name}」を消しました", NamedTextColor.AQUA))
      }
    }
    holder.erasing = !holder.erasing
    draw(holder, screening, player)
  }

  private fun icon(
      material: String,
      name: String,
      lore: List<String>,
      selected: Boolean = false,
  ): ItemStack =
      ItemStack.of(Material.valueOf(material)).apply {
        editMeta { m ->
          if (selected) m.setEnchantmentGlintOverride(true)
          m.displayName(line(name, if (selected) NamedTextColor.GOLD else NamedTextColor.WHITE))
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
    // 表示の更新前に別の人が始めたり止めたりしたら、同じ場所の別のボタンを押させない。
    if (holder.showingStop != screening.active) return draw(holder, screening, player)
    val size = holder.inventory.size
    val sky = sky
    if (sky != null && event.rawSlot == size - DRAW) {
      player.closeInventory()
      return startDrawing(player, screening, sky)
    }
    if (event.rawSlot == size - ERASE) return erase(holder, player, screening)
    if (!screening.active) {
      if (event.rawSlot == holder.menu.seriesSlot) {
        if (screening.startSeries(player, holder.menu.category)) player.closeInventory()
        else player.sendMessage(Component.text("このカテゴリには連続上映できる演目がありません", NamedTextColor.YELLOW))
        return
      }
      holder.menu.navigate(event.rawSlot)?.let {
        holder.menu = it
        return draw(holder, screening, player)
      }
      val chosen = holder.menu.items[event.rawSlot] ?: return
      screening.start(player, chosen)
      player.closeInventory()
    } else if (event.rawSlot == STOP) {
      if (screening.canStop(player)) {
        screening.stop("${player.name} さんが上映を止めました")
        player.closeInventory()
      } else {
        player.sendMessage(Component.text("始めた人が中にいる間は本人と運営が止められます", NamedTextColor.RED))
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
    private val HINT = listOf("星を左クリックすると説明が出ます", "同じ星をもう一度左クリックで、全員に見える印")
    private val DRAWING = listOf("星を左クリックして結びます", "しゃがみながら左クリックで完成")
    private val CREDITS =
        listOf(
            "天の川の写真: ESO/S. Brunier（加工、CC BY 4.0）",
            "eso.org/public/images/eso0932a",
            "星の距離: HYG Database（CC BY-SA 4.0）",
            "星と星座線: d3-celestial",
        )
    val tabs =
        (listOf(null) + Category.entries).withIndex().associate { (i, category) ->
          2 * i to category
        }
    private const val STATUS = 13
    private const val STOP = 15

    /** 星座を描く・消すボタンの場所。下の段の右端から数える。 */
    private const val DRAW = 5
    private const val ERASE = 3

    /** 前・次のページのボタンの場所。同じく右端から数える。 */
    private const val BACK = 9
    private const val NEXT = 7

    /** 1段に7つまで。上下を1段ずつ空ける。 */
    private const val PER_ROW = 7

    /** 1ページに3段まで。 */
    const val PER_PAGE = 3 * PER_ROW

    fun pages(courses: Int) = max(1, (courses + PER_PAGE - 1) / PER_PAGE)

    /** 画面の大きさ。ページが分かれるときは、どのページも1ページ目に合わせる。 */
    fun size(courses: Int) = 9 * (2 + max(1, (min(courses, PER_PAGE) + PER_ROW - 1) / PER_ROW))

    /** [page] ページ目の、スロットと、そこに置くコースの番号（全体で何番目か。0から）。 */
    fun choices(courses: Int, page: Int): Map<Int, Int> {
      val first = page * PER_PAGE
      val shown = (courses - first).coerceIn(0, PER_PAGE)
      return slots(shown).withIndex().associate { (i, slot) -> slot to first + i }
    }

    /** [page] ページ目に出す切り替えボタンの、スロットと行き先のページ。 */
    fun turns(courses: Int, page: Int): Map<Int, Int> = buildMap {
      if (page > 0) put(size(courses) - BACK, page - 1)
      if (page < pages(courses) - 1) put(size(courses) - NEXT, page + 1)
    }

    /** 上映していないときに、下の段のほかのボタンが使うスロット。 */
    fun tools(courses: Int) = size(courses).let { setOf(it - DRAW, it - ERASE, it - 1) }

    /** 1ページに [courses] 本を置く場所。各段の中央に寄せ、5つまでは1つおきにする。 */
    fun slots(courses: Int): List<Int> =
        (0 until courses).chunked(PER_ROW).flatMapIndexed { row, line ->
          val gap = if (line.size <= 5) 2 else 1
          val first = 4 - (line.size - 1) * gap / 2
          line.indices.map { 9 * (row + 1) + first + it * gap }
        }
  }
}
