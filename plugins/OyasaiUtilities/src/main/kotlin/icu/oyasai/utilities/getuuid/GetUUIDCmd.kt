package icu.oyasai.utilities.getuuid

import icu.oyasai.utilities.OyasaiUtilities.color
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender

object GetUUIDCmd : CommandExecutor {
  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (command.name != "uuid") return false
    if (args.size != 1) return false
    val offPlayer = Bukkit.getOfflinePlayer(args[0])
    if (offPlayer.firstPlayed == 0L) {
      sender.sendMessage("${args[0]}というユーザーは鯖に一度もログインしていません。")
      return true
    }
    val hover =
        HoverEvent.showText(
            LegacyComponentSerializer.legacySection().deserialize("&7クリックでコピー".color())
        )
    val rawUuid = offPlayer.uniqueId.toString()
    val plainUuid = rawUuid.replace("-", "")
    sender.sendMessage(
        Component.text("${args[0]}: $rawUuid")
            .clickEvent(ClickEvent.copyToClipboard(rawUuid))
            .hoverEvent(hover)
    )
    sender.sendMessage(
        Component.text("${args[0]}: $plainUuid")
            .clickEvent(ClickEvent.copyToClipboard(plainUuid))
            .hoverEvent(hover)
    )
    return true
  }
}
