package com.baakun.dynamicprofile.command

import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

class RecommendTabCompleterTest {
  private val completer = RecommendTabCompleter()

  private fun command(name: String) =
      object : Command(name) {
        override fun execute(
            sender: CommandSender,
            label: String,
            args: Array<out String>,
        ): Boolean = error("Completion must not execute the command")
      }

  private fun <T : CommandSender> sender(type: Class<T>): T =
      type.cast(
          Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ ->
            error("Static suggestions must not query the sender: $method")
          }
      )

  private val player = sender(Player::class.java)

  private fun complete(vararg args: String) =
      completer.onTabComplete(player, command("dpsuki"), "dpsuki", args)

  @Test
  fun senderAndCommandNameBothGateSuggestions() {
    assertNull(completer.onTabComplete(player, command("dp"), "dpsuki", arrayOf("")))
    assertNull(
        completer.onTabComplete(
            sender(CommandSender::class.java),
            command("dpsuki"),
            "dpsuki",
            arrayOf(""),
        )
    )
  }

  @Test
  fun verbSuggestionsUseTheCurrentPrefix() {
    assertEquals(listOf("add", "remove", "list"), complete(""))
    assertEquals(listOf("remove"), complete("re"))
    assertEquals(emptyList(), complete("other"))
  }

  @Test
  fun addAndRemoveOfferOnlyTheFiveUserFacingSlotNumbers() {
    for (verb in listOf("add", "remove")) {
      assertEquals(listOf("1", "2", "3", "4", "5"), complete(verb, ""))
      assertEquals(listOf("5"), complete(verb, "5"))
      for (bad in listOf("-1", "0", "6", "01")) {
        assertEquals(emptyList(), complete(verb, bad))
      }
    }
  }

  @Test
  fun listAndExtraArgumentsDoNotOfferSlotsOrBuildingIds() {
    assertNull(complete())
    assertNull(complete("list", ""))
    assertNull(complete("remove", "1", ""))
    assertNull(complete("add", "1", "123", ""))
  }
}
