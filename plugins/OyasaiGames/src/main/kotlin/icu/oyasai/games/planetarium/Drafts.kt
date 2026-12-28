package icu.oyasai.games.planetarium

import io.papermc.paper.event.player.AsyncChatEvent
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.plugin.Plugin

/**
 * 『おやさいの空』で、星を結んで自分の星座を描く操作。
 *
 * 道具は渡さない。左クリックで結び、しゃがみ+左クリックで完成し、名前をチャットで付ける。
 */
class Drafts(private val plugin: Plugin, private val community: Community) : Listener {
  /** 1人が描いている途中の星座。 */
  private class Session(val player: Player, val screening: Screening) {
    val draft = Draft()

    /** 操作の結果を、案内の代わりに少しの間出す。 */
    var noteLeft = 0

    /** 最後に星を選んだ tick。 */
    var picked = -100

    /** 名前の入力を待つ残り tick。待っていなければ null。 */
    var naming: Int? = null
  }

  private val sessions = HashMap<UUID, Session>()

  /** 名前の入力を待っている人。チャットは別スレッドで届く。 */
  private val naming = ConcurrentHashMap.newKeySet<UUID>()

  private fun Player.say(text: String, color: NamedTextColor = NamedTextColor.AQUA) =
      sendMessage(Component.text(text, color))

  /** 描き方を伝える。 */
  fun explain(player: Player) = HOW.forEach { player.say(it) }

  /** 左クリック。見ている星まで線を引く。 */
  fun draw(player: Player, screening: Screening) {
    var s = sessions[player.uniqueId]
    if (s?.naming != null) return
    val star = screening.aim(player) ?: return
    if (s?.screening !== screening) {
      s?.let { end(it, null) }
      s = Session(player, screening).also { sessions[player.uniqueId] = it }
    }
    val now = plugin.server.currentTick
    // 二度押しで始点を外してしまわないようにする
    if (star === s.draft.cursor && now - s.picked < TWICE) return
    s.picked = now
    screening.sketch(player, s.draft)
    val step = s.draft.connect(star)
    if (step == Draft.Step.LIFTED && s.draft.lines.isEmpty()) return end(s, null, step.message)
    // 最初の星では、誰の星か・何の星かをカードでも見せる。結び始めたら、隣の星を隠さないように消す
    if (step == Draft.Step.STARTED) screening.introduce(player, star) else screening.dismiss(player)
    if (step == Draft.Step.STARTED || step == Draft.Step.DRAWN) screening.ring(player, star)
    val count = "${s.draft.lines.size}/${Drawing.MOST_LINES}本"
    note(
        s,
        when (step) {
          Draft.Step.STARTED -> "${star.title}　${step.message}"
          Draft.Step.DRAWN -> "${star.title}　$count"
          Draft.Step.UNDONE -> "${step.message}　$count"
          else -> step.message
        },
    )
  }

  /** しゃがみ+左クリック。完成させて名前を聞く。まだ1本も引いていなければ、始点を外すだけ。 */
  fun finish(player: Player) {
    val s = sessions[player.uniqueId]?.takeIf { it.naming == null } ?: return
    if (s.draft.lines.isEmpty()) end(s, null, Draft.Step.LIFTED.message) else askName(s)
  }

  private fun askName(s: Session) {
    s.naming = NAMING / INTERVAL
    naming += s.player.uniqueId
    community.drawing -= s.player.uniqueId
    s.player.say("チャット欄に　星座の名前を入力してください（例：にんじん座／cancel で取消）", NamedTextColor.GOLD)
  }

  private fun note(s: Session, text: String) {
    community.drawing += s.player.uniqueId
    s.noteLeft = NOTE / INTERVAL
    s.player.sendActionBar(Component.text(text))
  }

  /** 名前の入力待ちの人のチャットを受け取る。全体には流さない。 */
  @EventHandler(priority = EventPriority.LOWEST)
  fun onChat(event: AsyncChatEvent) {
    val player = event.player
    if (player.uniqueId !in naming) return
    event.isCancelled = true
    val text = PlainTextComponentSerializer.plainText().serialize(event.originalMessage())
    plugin.server.scheduler.runTask(plugin, Runnable { name(player, text) })
  }

  private fun name(player: Player, text: String) {
    val s = sessions[player.uniqueId]?.takeIf { it.naming != null } ?: return
    if (text.trim().lowercase() in CANCEL) return end(s, "星座を残さずに終わりました")
    val name = Drawing.nameOf(text)
    if (name == null) {
      player.say("名前は1〜12文字で　もう一度入力してください（cancel で取消）", NamedTextColor.YELLOW)
      return
    }
    val drawing = s.draft.finish(player, name, System.currentTimeMillis() / 1000)
    val before = community.drawings[player.uniqueId]
    community.drawings.put(drawing)
    end(s, null)
    val shown = s.screening.reveal(drawing)
    if (!shown) player.say("「$name」を残しました　次の「おやさいの空」で浮かびます")
    if (before != null) player.say("前の「${before.name}」と置き換えました", NamedTextColor.GRAY)
  }

  /** 描くのを終える。[message] はチャット、[note] はアクションバーで伝える。 */
  private fun end(s: Session, message: String?, note: String? = null) {
    val who = s.player.uniqueId
    sessions.remove(who)
    naming -= who
    community.drawing -= who
    s.screening.stopSketch(who)
    message?.let { s.player.say(it) }
    note?.let { s.player.sendActionBar(Component.text(it)) }
  }

  /** [INTERVAL] tick ごとに、ドームを出た・上映が終わった人の分を片付け、描いている人には操作を案内する。 */
  fun tick() {
    for (s in sessions.values.toList()) {
      val player = s.player
      val left = s.naming
      if (left != null) {
        if (left <= 0) end(s, "名前の入力がなかったので　星座を残さずに終わりました") else s.naming = left - 1
        continue
      }
      if (!s.screening.canDraw(player)) {
        // 上映が終わっただけなら、描いたものを無駄にしない
        val over = s.screening.course == null && s.screening.audience.any { it === player }
        if (s.draft.lines.isEmpty()) end(s, null)
        else if (over) askName(s) else end(s, "ドームを出たので　描きかけの星座を片付けました")
        continue
      }
      // 手が止まったら、上映の字幕に戻す
      if (plugin.server.currentTick - s.picked > IDLE) community.drawing -= player.uniqueId
      else if (s.noteLeft-- <= 0) player.sendActionBar(GUIDE)
    }
  }

  /** 全員の分を片付ける。 */
  fun close() = sessions.values.toList().forEach { end(it, null) }

  @EventHandler
  fun onQuit(event: PlayerQuitEvent) {
    sessions[event.player.uniqueId]?.let { end(it, null) }
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun onTeleport(event: PlayerTeleportEvent) {
    val s = sessions[event.player.uniqueId] ?: return
    if (s.naming != null || event.from.world == event.to.world) return
    end(s, "ドームを出たので　描きかけの星座を片付けました".takeIf { s.draft.lines.isNotEmpty() })
  }

  @EventHandler
  fun onDeath(event: PlayerDeathEvent) {
    sessions[event.player.uniqueId]?.let { end(it, null) }
  }

  companion object {
    /** 描き方。上映の始まりと、操作パネルのボタンで伝える。 */
    val HOW =
        listOf(
            "星に照準を合わせて左クリックすると　星と星を線で結べます",
            "しゃがみながら左クリックで完成　名前を付けて残せます",
        )
    private val GUIDE = Component.text("左クリックで星を結ぶ　しゃがみ+左クリックで完成")
    private val CANCEL = setOf("cancel", "キャンセル", "取消", "取り消し")

    /** [tick] を呼ぶ間隔。以下も tick。 */
    const val INTERVAL = 10
    private const val NAMING = 1800
    private const val NOTE = 40
    private const val IDLE = 400

    /** 続けて届いた同じ操作を、1回とみなす間。 */
    private const val TWICE = 10
  }
}
