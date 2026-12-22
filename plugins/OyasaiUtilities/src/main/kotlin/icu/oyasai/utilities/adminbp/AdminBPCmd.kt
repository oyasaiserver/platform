package icu.oyasai.utilities.adminbp

import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

object AdminBPCmd : CommandExecutor {
  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (command.name != "adminbp") return false
    if (!sender.isOp) return false
    if (sender !is Player) return false

    val page = if (args.isEmpty()) 1 else args.singleOrNull()?.toIntOrNull()
    if (page == null || page !in 1..AdminBP.MAX_PAGE) {
      sender.sendMessage("§c使い方: /$label [1-${AdminBP.MAX_PAGE}]")
      return true
    }
    AdminBPGui.openInventoryGUI(sender, page)
    return true
  }
}
