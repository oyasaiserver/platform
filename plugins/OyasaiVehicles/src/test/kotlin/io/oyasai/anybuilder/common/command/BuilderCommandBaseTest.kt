package io.oyasai.anybuilder.common.command

import io.oyasai.toolbox.Tools
import java.util.UUID
import java.util.logging.Logger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitScheduler
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyString
import org.mockito.MockedStatic
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.`when`

class BuilderCommandBaseTest {
  private lateinit var bukkit: MockedStatic<Bukkit>
  private val messages = mutableListOf<String>()
  private val player = mock(Player::class.java)
  private val command =
      object : BuilderCommandBase() {
        override fun onCommand(
            sender: CommandSender,
            command: Command,
            label: String,
            args: Array<out String>,
        ) = true
      }

  @BeforeTest
  fun setUp() {
    `when`(player.uniqueId).thenReturn(UUID.randomUUID())
    `when`(player.name).thenReturn("builder")
    `when`(player.sendMessage(anyString())).thenAnswer { messages += it.getArgument<String>(0) }
    val scheduler = mock(BukkitScheduler::class.java)
    `when`(scheduler.runTaskAsynchronously(any(Plugin::class.java), any(Runnable::class.java)))
        .thenAnswer {
          it.getArgument<Runnable>(1).run()
          null
        }
    `when`(scheduler.runTask(any(Plugin::class.java), any(Runnable::class.java))).thenAnswer {
      it.getArgument<Runnable>(1).run()
      null
    }
    bukkit = mockStatic(Bukkit::class.java)
    bukkit.`when`<BukkitScheduler> { Bukkit.getScheduler() }.thenReturn(scheduler)
    val logger = Logger.getAnonymousLogger().apply { useParentHandlers = false }
    bukkit.`when`<Logger> { Bukkit.getLogger() }.thenReturn(logger)
    Tools.pl = mock(JavaPlugin::class.java)
  }

  @AfterTest
  fun tearDown() {
    Tools.pl = null
    bukkit.close()
  }

  @Test
  fun `保存や読み直しに失敗しても次の保存を受け付ける`() {
    save { error("write failed") }
    save { reload(reloadTask = { error("read failed") }) }
    save { reload(onComplete = { error("config failed") }) }
    save { reload(onComplete = { messages += "done" }) }
    save { reload(onComplete = { messages += "done" }) }

    assertEquals(listOf("failed", "failed", "failed", "done", "done"), messages)
  }

  @Test
  fun `保存中は次の保存を断る`() {
    save {}
    save { messages += "started twice" }

    assertEquals(listOf("busy"), messages)
  }

  private fun reload(reloadTask: () -> Unit = {}, onComplete: () -> Unit = {}) =
      command.runSaveReloadTask(player, "failed", reloadTask, onComplete)

  private fun save(onReady: () -> Unit) {
    command.executeSaveFlow(
        sender = player,
        name = "car",
        existingData = "car",
        deniedMessage = "denied",
        canCreate = { true },
        busyMessage = "busy",
        invalidNameMessage = "invalid",
        failedMessage = "failed",
        resolveData = { it },
        canEdit = { _, _ -> true },
        onReady = { _, _ -> onReady() },
    )
  }
}
