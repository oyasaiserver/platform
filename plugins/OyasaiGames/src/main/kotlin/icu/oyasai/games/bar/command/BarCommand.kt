package icu.oyasai.games.bar.command

import icu.oyasai.games.bar.gui.BarMenuGui
import icu.oyasai.games.bar.model.AlcoholType
import icu.oyasai.games.bar.service.BarEconomy
import icu.oyasai.games.bar.service.DrunkManager
import icu.oyasai.games.bar.service.ParticipationService
import icu.oyasai.games.bar.util.mini
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player

/** /bar コマンド（別名: /magicaldrink, /md） */
class BarCommand(
    private val drunkManager: DrunkManager,
    private val economy: BarEconomy,
    private val menu: BarMenuGui,
    private val participation: ParticipationService,
) : CommandExecutor, TabCompleter {

  companion object {
    private const val ADMIN_PERMISSION = "oyasaigames.bar.admin"

    // サブコマンドと、その短縮形
    private val LIST = setOf("list", "l")
    private val GET = setOf("get", "g")
    private val SET = setOf("set", "s")
    private val RESET = setOf("reset", "r")

    /** /bar <値> で直接指定できる魔力濃度の例（補完用） */
    private val BAC_EXAMPLES = listOf("0", "30", "55", "75", "90", "100")
  }

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (args.isEmpty()) {
      openMenu(sender)
      return true
    }

    // 管理者は /bar <値> [プレイヤー] で魔力濃度を直接設定できる
    val directBac = args[0].toDoubleOrNull()
    if (directBac != null && sender.hasPermission(ADMIN_PERMISSION)) {
      setBac(sender, directBac, args.getOrNull(1))
      return true
    }

    when (args[0].lowercase()) {
      in LIST -> list(sender)
      in GET -> get(sender, args.getOrNull(1))
      in SET -> set(sender, args)
      in RESET -> reset(sender, args.getOrNull(1))
      "on" -> participate(sender, true)
      "off" -> participate(sender, false)
      else -> sendHelp(sender)
    }
    return true
  }

  private fun openMenu(sender: CommandSender) {
    val player = requirePlayer(sender) ?: return
    menu.open(player)
  }

  private fun participate(sender: CommandSender, participate: Boolean) {
    val player = requirePlayer(sender) ?: return
    participation.change(player, participate)
  }

  private fun list(sender: CommandSender) {
    sender.send("<gold>===== 🍹 マジカルドリンク一覧 =====</gold>")
    for (alcohol in AlcoholType.entries) {
      sender.send(
          "<yellow>- ${alcohol.displayName}</yellow> <gray>(ID: <white>${alcohol.id}</white>, マナ: ${alcohol.abv}%, チャージ: +${alcohol.bacIncrease.toInt()}, 値段: ¥${economy.price(alcohol)})</gray>"
      )
    }
  }

  private fun get(sender: CommandSender, id: String?) {
    val player = requirePlayer(sender) ?: return
    if (id == null) {
      sender.send("<red>使用法: /bar get <ドリンクID> (短縮: /bar g <ID>)")
      return
    }
    val alcohol = AlcoholType.fromId(id)
    if (alcohol == null) {
      sender.send("<red>指定されたドリンク '$id' は見つかりません。/bar list で確認してください。")
      return
    }
    if (economy.sell(player, alcohol)) {
      sender.send("<green>✔ <yellow>${alcohol.displayName}</yellow> を入手しました！")
    }
  }

  private fun set(sender: CommandSender, args: Array<out String>) {
    if (!requireAdmin(sender)) return
    if (args.size < 2) {
      sender.send("<red>使用法: /bar set <0-100> [プレイヤー] (短縮: /bar s <値> または /bar <値>)")
      return
    }
    val bac = args[1].toDoubleOrNull()
    if (bac == null || bac !in 0.0..100.0) {
      sender.send("<red>魔力濃度は 0.0 〜 100.0 の数値を指定してください。")
      return
    }
    setBac(sender, bac, args.getOrNull(2))
  }

  private fun setBac(sender: CommandSender, bac: Double, targetName: String?) {
    val target = findTarget(sender, targetName) ?: return
    if (!participation.isParticipating(target)) {
      sender.send("<red>${target.name} は、お酒の影響を受けない設定です。")
      return
    }
    drunkManager.setBac(target, bac)
    sender.send("<green>✔ <yellow>${target.name}</yellow> の魔力濃度を <gold>${bac}%</gold> に設定しました。")
  }

  private fun reset(sender: CommandSender, targetName: String?) {
    if (!requireAdmin(sender)) return
    val target = findTarget(sender, targetName) ?: return
    drunkManager.reset(target)
    sender.send("<green>✔ <yellow>${target.name}</yellow> の体内魔力を完全にリセットしました。")
  }

  /** プレイヤーでなければ理由を伝えて null */
  private fun requirePlayer(sender: CommandSender): Player? {
    if (sender is Player) return sender
    sender.send("<red>このコマンドはプレイヤーのみ実行できます。（/bar help で一覧表示）")
    return null
  }

  private fun requireAdmin(sender: CommandSender): Boolean {
    if (sender.hasPermission(ADMIN_PERMISSION)) return true
    sender.send("<red>権限がありません。")
    return false
  }

  /** 名前の指定がなければ自分。見つからなければ理由を伝えて null */
  private fun findTarget(sender: CommandSender, name: String?): Player? {
    val target = if (name != null) Bukkit.getPlayer(name) else sender as? Player
    if (target == null) sender.send("<red>対象のプレイヤーが見つかりません。")
    return target
  }

  private fun sendHelp(sender: CommandSender) {
    sender.send("<gold>===== 🍹 マジカルドリンク コマンド一覧 =====</gold>")
    sender.send("<gray>ドリンクは、右クリックで飲む／しゃがみ＋右クリックで投げる（浴びた相手が酔う）</gray>")
    sender.send("<yellow>/bar</yellow> <gray>(別名: /magicaldrink, /md) - ドリンクメニューGUIを開く</gray>")
    sender.send("<yellow>/bar list</yellow> <gray>(短縮: /bar l) - ドリンク一覧を表示</gray>")
    sender.send("<yellow>/bar get <id></yellow> <gray>(短縮: /bar g <id>) - 指定したドリンクを入手</gray>")
    sender.send(
        "<yellow>/bar on</yellow> <gray>- お酒の影響を受ける（<white>/bar off</white> でやめる。ログインするたびに off に戻る）</gray>"
    )
    if (sender.hasPermission(ADMIN_PERMISSION)) {
      sender.send(
          "<yellow>/bar set <0-100> [player]</yellow> <gray>(短縮: /bar s <値> または /bar <値>) - 魔力濃度を設定</gray>"
      )
      sender.send("<yellow>/bar reset [player]</yellow> <gray>(短縮: /bar r) - 体内魔力をリセット</gray>")
    }
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): List<String> {
    val sub = args.first().lowercase()
    val typed = args.last()
    val candidates =
        when {
          args.size == 1 -> subCommands(sender)
          args.size == 2 && sub in GET -> AlcoholType.entries.map { it.id }
          args.size == 2 && sub in SET -> BAC_EXAMPLES
          args.size == 2 && sub in RESET -> onlinePlayerNames()
          args.size == 3 && sub in SET -> onlinePlayerNames()
          else -> emptyList()
        }
    return candidates.filter { it.startsWith(typed, ignoreCase = true) }
  }

  private fun subCommands(sender: CommandSender): List<String> {
    val basic = listOf("list", "get", "on", "off", "l", "g")
    if (!sender.hasPermission(ADMIN_PERMISSION)) return basic
    return basic + listOf("set", "reset", "help", "s", "r", "h") + BAC_EXAMPLES
  }

  private fun onlinePlayerNames(): List<String> = Bukkit.getOnlinePlayers().map { it.name }

  private fun CommandSender.send(text: String) {
    sendMessage(mini(text))
  }
}
