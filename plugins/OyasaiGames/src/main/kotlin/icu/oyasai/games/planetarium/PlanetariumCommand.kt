package icu.oyasai.games.planetarium

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.command.TabExecutor
import org.bukkit.entity.Player

/** /planetarium（/pla）。引数なしは誰でも使え、残りは運営だけ。 */
class PlanetariumCommand(
    private val store: TheaterStore,
    private val screenings: Map<String, Screening>,
    private val builder: DomeBuilder,
    private val panel: Panel,
    private val controls: Controls,
    private val drawings: Drawings,
    private val save: (Theater) -> Unit,
    private val delete: (Theater) -> Unit,
    private val reload: () -> List<String>,
) : TabExecutor {
  private fun CommandSender.say(m: String) = sendMessage(Component.text(m, NamedTextColor.AQUA))

  private fun CommandSender.fail(m: String) = sendMessage(Component.text(m, NamedTextColor.RED))

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<String>,
  ): Boolean {
    if (args.isEmpty()) {
      openNearest(sender)
      return true
    }
    if (!sender.hasPermission(Screening.ADMIN)) {
      sender.fail("ドームの中で /pla と打つか、投影機のボタンを押してください")
      return true
    }
    val sub = args[0].lowercase()
    if (sub == "list") {
      if (store.all.isEmpty()) sender.say("ドームはまだありません。/pla create <ID> で登録します")
      store.all.forEach { sender.say(describe(it)) }
      return true
    }
    if (sub == "reload") {
      val problems = reload()
      sender.say("コースと曲を読み直しました。上映中のドームには、終わってから反映します")
      problems.forEach { sender.fail(it) }
      return true
    }
    if (sub == "erase") {
      erase(sender, args.getOrNull(1))
      return true
    }
    if (sub !in WITH_ID) {
      HELP.forEach { sender.say(it) }
      return true
    }
    val id = args.getOrNull(1)?.lowercase()
    if (id == null) {
      sender.fail("ID を付けてください: /pla $sub <ID>")
      return true
    }
    if (sub == "create") {
      create(sender, id, args.drop(2).joinToString(" "))
      return true
    }
    val theater = store[id]
    if (theater == null) {
      sender.fail("$id というドームはありません")
      return true
    }
    when (sub) {
      "build" -> build(sender, theater)
      "demolish" -> demolish(sender, theater)
      "delete" ->
          when {
            theater.built -> sender.fail("先に /pla demolish $id で取り壊してください")
            builder.isBusy(theater) -> sender.fail("建築中です")
            else -> {
              delete(theater)
              sender.say("$id の登録を消しました")
            }
          }
      "button" ->
          if (sender is Player) {
            controls.choose(sender, id)
            sender.say("操作パネルを開くブロックを右クリックしてください（登録済みなら外します）")
          } else {
            sender.fail("ゲーム内で実行してください")
          }
      "stop" -> screenings.getValue(id).stop("運営が上映を止めました")
      "tp" -> teleport(sender, theater)
      "info" -> info(sender, theater)
    }
    return true
  }

  /** ふさわしくない星座を消す。[owner] は描いた人の名前。 */
  private fun erase(sender: CommandSender, owner: String?) {
    val drawing = drawings.all.firstOrNull { it.owner.equals(owner, ignoreCase = true) }
    if (drawing == null) return sender.fail("その人の星座はありません: /pla erase <描いた人>")
    drawings.remove(drawing.author)
    sender.say("${drawing.owner} さんの「${drawing.name}」を消しました")
  }

  private fun openNearest(sender: CommandSender) {
    if (sender !is Player) {
      HELP.forEach { sender.say(it) }
      return
    }
    val near =
        screenings.values.firstOrNull { s ->
          val w = s.theater.bukkitWorld()
          w != null && sender.world == w && sender.location.distance(s.theater.center(w)) < INSIDE
        }
    if (near == null) sender.fail("プラネタリウムの中で使ってください") else panel.open(sender, near)
  }

  private fun create(sender: CommandSender, id: String, name: String) {
    if (sender !is Player) return sender.fail("ゲーム内で実行してください")
    if (!Theater.validId(id)) return sender.fail("ID は半角の英小文字・数字・_・- で32文字までです")
    if (store[id] != null) return sender.fail("$id はすでにあります")
    val at = sender.location
    val y = at.blockY - 1
    store.all
        .firstOrNull { it.overlaps(at.world.name, at.blockX, y, at.blockZ) }
        ?.let {
          return sender.fail("${it.id} に近すぎます。${DomePlan.REACH * 2}ブロックより離してください")
        }
    if (y < at.world.minHeight || y + DomePlan.HEIGHT >= at.world.maxHeight) {
      return sender.fail("高さが足りません。床から上に${DomePlan.HEIGHT}ブロック必要です")
    }
    val entrance = Entrance.valueOf(sender.facing.name)
    save(
        Theater(
            id,
            name.ifBlank { "プラネタリウム" },
            at.world.name,
            at.blockX,
            y,
            at.blockZ,
            entrance,
        )
    )
    sender.say("$id を登録しました。中心は足元、入口は${entrance.label}向きです")
    sender.say("ドームを建てるなら /pla build $id、自作の建物を使うなら /pla button $id")
  }

  private fun build(sender: CommandSender, t: Theater) {
    val world = t.bukkitWorld() ?: return sender.fail("ワールド ${t.world} がありません")
    if (t.built || builder.isBusy(t)) return sender.fail("すでに建っているか、建築中です")
    val obstacles = builder.obstacles(t, world)
    if (obstacles.isNotEmpty()) {
      val b = obstacles.first()
      return sender.fail(
          "邪魔なブロックが${obstacles.size}個あるため建てませんでした（例: ${b.x} ${b.y} ${b.z} の ${b.type.key.key}）"
      )
    }
    builder.build(t, world) {
      save(checkNotNull(store[t.id]).copy(built = true))
      sender.say("${t.id} を建てました。投影機のボタンで上映できます")
    }
  }

  private fun demolish(sender: CommandSender, t: Theater) {
    val world = t.bukkitWorld() ?: return sender.fail("ワールド ${t.world} がありません")
    if (!t.built || builder.isBusy(t)) return sender.fail("建っていないか、作業中です")
    if (!builder.canDemolish(t)) return sender.fail("建てたときの控えがないため、取り壊せません")
    val screening = screenings.getValue(t.id)
    if (screening.audience.any { it != sender }) return sender.fail("中に人がいるため取り壊しません")
    screening.close()
    builder.demolish(t, world) {
      save(checkNotNull(store[t.id]).copy(built = false))
      sender.say("${t.id} を取り壊し、元のブロックへ戻しました。登録は残っています")
    }
  }

  private fun teleport(sender: CommandSender, t: Theater) {
    if (sender !is Player) return sender.fail("ゲーム内で実行してください")
    val world = t.bukkitWorld() ?: return sender.fail("ワールド ${t.world} がありません")
    // 中心には投影機があるので、入口側の通路に立たせる
    val c = t.absolute(t.entrance.turn(Cell(10, 1, 0)))
    val to = org.bukkit.Location(world, c.x + .5, c.y + .1, c.z + .5)
    to.direction = t.center(world).toVector().subtract(to.toVector()).setY(6)
    sender.teleportAsync(to).thenAccept { ok ->
      if (!ok || sender.location.distance(to) > 3) sender.fail("移動できませんでした。ワールドの境界などを確認してください")
    }
  }

  private fun info(sender: CommandSender, t: Theater) {
    val s = screenings.getValue(t.id)
    sender.say(describe(t))
    val title = s.course?.title ?: s.upcoming?.let { "幕間（次は「${it.title}」）" } ?: "なし"
    sender.say(
        "上映: $title、観客 ${s.audience.size}人、" +
            "表示 ${s.visibleEntities}/${s.entities}、" +
            "最大表示 ${s.peakVisible}、直近の更新 ${s.lastUpdated}（最長 ${"%.1f".format(s.worstMillis)}ms）"
    )
  }

  private fun describe(t: Theater) =
      "${t.id}（${t.name}）: ${t.world} ${t.x} ${t.y} ${t.z}、入口は${t.entrance.label}、" +
          if (t.built) "標準のドーム" else "登録のみ"

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<String>,
  ): List<String> {
    if (!sender.hasPermission(Screening.ADMIN)) return emptyList()
    val candidates =
        when {
          args.size == 1 -> WITH_ID + "list" + "reload" + "erase" + "help"
          args.size == 2 && args[0] == "erase" -> drawings.all.map { it.owner }
          args.size == 2 && args[0] in WITH_ID && args[0] != "create" -> store.all.map { it.id }
          else -> emptyList()
        }
    return candidates.filter { it.startsWith(args.last().lowercase()) }
  }

  companion object {
    private const val INSIDE = 30.0
    private val WITH_ID =
        listOf("create", "build", "demolish", "delete", "button", "stop", "tp", "info")
    private val HELP =
        listOf(
            "/pla — ドームの中で操作パネルを開く",
            "/pla create <ID> [名前] — 足元を中心に登録する（向いている方角が入口）",
            "/pla build <ID> — 標準のドームを建てる",
            "/pla button <ID> — 操作パネルを開くブロックを選ぶ",
            "/pla demolish <ID> — 取り壊して元へ戻す",
            "/pla delete <ID> — 登録を消す",
            "/pla reload — コースの設定と曲を読み直す",
            "/pla erase <描いた人> — その人の星座を空から消す",
            "/pla list | info <ID> | tp <ID> | stop <ID>",
        )
  }
}
