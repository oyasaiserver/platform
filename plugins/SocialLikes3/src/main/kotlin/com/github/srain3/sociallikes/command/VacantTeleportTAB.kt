package com.github.srain3.sociallikes.command

import io.papermc.paper.registry.RegistryAccess
import io.papermc.paper.registry.RegistryKey
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player

object VacantTeleportTAB : TabCompleter {
  private val biomeList = mutableListOf<String>()

  init {
    RegistryAccess.registryAccess().getRegistry(RegistryKey.BIOME).stream().forEach {
      biomeList.add(VacantTeleport.biomeToken(it))
    }
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): MutableList<String>? {
    if (command.name != "vacanttp") return null
    if (sender !is Player) return null

    if (args.isEmpty()) {
      return biomeList
    }
    if (args.size <= 1) {
      val regex = Regex(Regex.escape(args[0]), RegexOption.IGNORE_CASE)
      return biomeList.filter { regex.containsMatchIn(it) }.toMutableList()
    }
    return mutableListOf()
  }
}
