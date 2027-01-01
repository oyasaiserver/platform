package com.github.sahyuya.oyasaiMusic.economy

import com.github.sahyuya.oyasaiMusic.OyasaiMusic
import com.github.sahyuya.oyasaiMusic.audio.PluginSoundEffect
import com.github.sahyuya.oyasaiMusic.audio.SoundEffectService
import com.github.sahyuya.oyasaiMusic.db.DatabaseManager
import com.github.sahyuya.oyasaiMusic.db.RecordSaleRepository
import com.github.sahyuya.oyasaiMusic.db.SongRepository
import com.github.sahyuya.oyasaiMusic.db.UserRepository
import io.oyasai.economy.api.EconomyOperation
import io.oyasai.economy.api.EconomyResult
import io.oyasai.economy.api.OyasaiEconomyApi
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit.SECONDS
import java.util.logging.Logger
import kotlin.test.*
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.Server
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.plugin.ServicesManager
import org.bukkit.scheduler.BukkitScheduler
import org.bukkit.scheduler.BukkitTask
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.api.parallel.Isolated
import org.mockito.Mockito

/**
 * Real transaction worker, repositories and SQLite. Only Bukkit and the external ledger are fakes.
 */
@Isolated
class MusicTransactionsTest {
  @TempDir lateinit var directory: Path

  private val owner = UUID.randomUUID()
  private val author = UUID.randomUUID()
  private val player = Mockito.mock(Player::class.java)
  private val listenerWithoutPermission = Mockito.mock(Player::class.java)
  private val sounds = Mockito.mock(SoundEffectService::class.java)
  private val api = Mockito.mock(OyasaiEconomyApi::class.java)
  private val charge = CompletableFuture<EconomyResult>()
  private val refund = CompletableFuture<EconomyResult>()
  private val tasks = LinkedBlockingQueue<Runnable>()
  private lateinit var db: DatabaseManager
  private lateinit var songs: SongRepository
  private lateinit var transactions: MusicTransactions
  private var id = 0L
  private lateinit var identity: String

  private fun fixture(currency: String, amount: Long, check: () -> Unit) {
    val plugin = Mockito.mock(OyasaiMusic::class.java)
    val server = Mockito.mock(Server::class.java)
    val services = Mockito.mock(ServicesManager::class.java)
    val task = Mockito.mock(BukkitTask::class.java)
    val scheduler =
        Mockito.mock(BukkitScheduler::class.java) {
          assertEquals("runTask", it.method.name)
          tasks.add(it.getArgument<Runnable>(1))
          task
        }
    Mockito.`when`(server.scheduler).thenReturn(scheduler)
    Mockito.`when`(server.servicesManager).thenReturn(services)
    Mockito.`when`(services.load(OyasaiEconomyApi::class.java)).thenReturn(api)
    Mockito.`when`(server.getPlayer(owner)).thenReturn(player)
    Mockito.`when`(server.getOfflinePlayer(owner)).thenReturn(player)
    Mockito.`when`(server.onlinePlayers).thenReturn(listOf(player, listenerWithoutPermission))
    Mockito.`when`(player.uniqueId).thenReturn(owner)
    Mockito.`when`(player.name).thenReturn("buyer")
    Mockito.`when`(player.isOnline).thenReturn(true)
    Mockito.`when`(player.hasPermission("oyasaimusic.notify")).thenReturn(true)
    Mockito.`when`(api.withdraw(currency, owner, amount)).thenReturn(EconomyOperation(true, charge))
    Mockito.`when`(api.deposit(currency, owner, amount)).thenReturn(EconomyOperation(true, refund))

    db = DatabaseManager(directory.resolve("music.db").toFile())
    songs = SongRepository(db)
    Mockito.`when`(plugin.databaseManager).thenReturn(db)
    Mockito.`when`(plugin.songRepository).thenReturn(songs)
    Mockito.`when`(plugin.recordSaleRepository).thenReturn(RecordSaleRepository(db))
    Mockito.`when`(plugin.economyService).thenReturn(EconomyService())
    Mockito.`when`(plugin.soundEffectService).thenReturn(sounds)
    Mockito.`when`(plugin.logger).thenReturn(Logger.getAnonymousLogger())
    Mockito.`when`(plugin.config).thenReturn(YamlConfiguration())
    Mockito.`when`(plugin.isEnabled).thenReturn(true)
    transactions = MusicTransactions(plugin)
    val field = Bukkit::class.java.getDeclaredField("server").apply { isAccessible = true }
    val previous = field.get(null)
    field.set(null, server)
    try {
      db.connect()
      transactions.initialize()
      id = songs.insertDraft(author, "original", 120, "MUSIC_DISC_13", 80, "original.bin")
      identity = songs.togglePublication(id, limitedClick = false).first.recordIdentity
      check()
      Mockito.verify(api).withdraw(currency, owner, amount)
      Mockito.verifyNoMoreInteractions(api)
      assertTrue(tasks.isEmpty())
    } finally {
      transactions.close()
      field.set(null, previous)
      db.close()
    }
  }

  private fun nextTask() = assertNotNull(tasks.poll(5, SECONDS), "Expected a game-thread task")

  private fun pay(): String {
    nextTask().run()
    val entry = transactions.journal.unresolved().single()
    assertEquals("SUBMITTED", entry.phase)
    charge.complete(EconomyResult.Success(0, -entry.amount))
    return entry.id
  }

  @Test
  fun reusedSongIdRefundsTheOriginalPriceWithoutCreditingTheAuthor() =
      fixture("yen", 80) {
        songs.updateSettings(id, identity, referenceUrl = "https://example.invalid")
        val result = transactions.purchase(player, id, identity)
        nextTask().run()
        val entry = transactions.journal.unresolved().single()
        assertEquals("SUBMITTED", entry.phase)
        assertEquals("original.bin", songs.deleteMatching(id, identity))
        assertEquals(id, songs.insertDraft(author, "other", 120, "MUSIC_DISC_13", 20, "other.bin"))
        charge.complete(EconomyResult.Success(0, -80))
        nextTask().run()
        Mockito.verify(api).deposit("yen", owner, 80)
        assertEquals("REFUNDING", transactions.journal.get(entry.id)?.phase)
        assertFalse(result.isDone)
        refund.complete(EconomyResult.Success(80, 80))
        assertEquals("対象曲が変更されたため、支払額を返金しました。", result.get(5, SECONDS))
        val saved = assertNotNull(transactions.journal.get(entry.id))
        assertEquals("DONE", saved.phase)
        assertEquals("Refunded: Song identity changed", saved.note)
        assertEquals(0L, UserRepository(db).get(author).pendingMoney)
      }

  @Test
  fun failedSaleWriteRollsBackDeliveryAndReleasesTheGuard() =
      fixture("yen", 80) {
        songs.updateSettings(id, identity, referenceUrl = "https://example.invalid")
        db.transaction { connection ->
          connection.createStatement().use {
            it.executeUpdate(
                "CREATE TRIGGER fail_sale AFTER INSERT ON record_sales " +
                    "BEGIN SELECT RAISE(ABORT,'sale write failed'); END"
            )
          }
        }
        val result = transactions.purchase(player, id, identity)
        val tx = pay()
        assertEquals("取引を完了できませんでした。", result.get(5, SECONDS))
        val entry = assertNotNull(transactions.journal.get(tx))
        assertEquals("REVIEW", entry.phase)
        assertEquals("SUCCESS", entry.external)
        assertContains(entry.note, "sale write failed")
        assertEquals(0L, UserRepository(db).get(author).pendingMoney)
        db.transaction { connection ->
          connection.createStatement().use { statement ->
            statement.executeQuery("SELECT count(*) FROM music_transaction_effects").use {
              assertTrue(it.next())
              assertEquals(0, it.getInt(1))
            }
          }
        }
        assertEquals("original.bin", songs.deleteMatching(id, identity))
      }

  @Test
  fun hiddenAdvertisementWithUncertainRefundRemainsBlocked() =
      fixture("token", 10) {
        val result = transactions.advertise(player, id, identity)
        nextTask().run()
        songs.togglePublication(id, limitedClick = false)
        charge.complete(EconomyResult.Success(0, -10))
        nextTask().run()
        Mockito.verify(api).deposit("token", owner, 10)
        refund.completeExceptionally(IllegalStateException("lost response"))
        assertEquals("返金の完了を確認できませんでした。", result.get(5, SECONDS))
        val entry = transactions.journal.unresolved().single()
        assertEquals("REFUND_REVIEW", entry.phase)
        assertEquals("SUCCESS", entry.external)
        assertContains(entry.note, "Song is no longer publicly listed")
        songs.togglePublication(id, limitedClick = false)
        val retry =
            assertFailsWith<ExecutionException> {
              transactions.advertise(player, id, identity).get(5, SECONDS)
            }
        assertEquals("処理中または要照合の同じ取引があります", retry.cause?.message)
        Mockito.verifyNoInteractions(sounds)
      }

  @Test
  fun deliveryLocksTheSongUntilTheAdvertisementCompletes() =
      fixture("token", 10) {
        val result = transactions.advertise(player, id, identity)
        val tx = pay()
        val delivery = nextTask()
        assertEquals("EFFECTING", transactions.journal.get(tx)?.phase)
        assertFailsWith<IllegalStateException> { songs.deleteMatching(id, identity) }
        delivery.run()
        assertEquals("10Pを消費して宣伝しました。", result.get(5, SECONDS))
        val message = messages(player).single()
        val plain = PlainTextComponentSerializer.plainText()
        assertEquals("[OyasaiMusic] buyer がリポスト: 「original」 [クリックで開く]", plain.serialize(message))
        val link = message.children().single { it.clickEvent() != null }
        assertEquals("「original」 [クリックで開く]", plain.serialize(link))
        assertEquals(ClickEvent.runCommand("/mm open $id"), link.clickEvent())
        assertTrue(messages(listenerWithoutPermission).isEmpty())
        Mockito.verify(sounds).play(PluginSoundEffect.ADVERTISE, listOf(player))
        assertEquals("DONE", transactions.journal.get(tx)?.phase)
        assertEquals("original.bin", songs.deleteMatching(id, identity))
      }

  private fun messages(recipient: Player): List<Component> =
      Mockito.mockingDetails(recipient)
          .invocations
          .filter { it.method.name == "sendMessage" }
          .map { it.arguments.single() as Component }

  @Test
  fun disconnectAfterSaleKeepsAuthorCreditAndRequiresReviewWithoutRefund() =
      fixture("yen", 80) {
        songs.updateSettings(id, identity, referenceUrl = "https://example.invalid")
        val result = transactions.purchase(player, id, identity)
        val tx = pay()
        val delivery = nextTask()
        assertEquals("EFFECTING", transactions.journal.get(tx)?.phase)
        assertEquals(64L, UserRepository(db).get(author).pendingMoney)
        Mockito.`when`(player.isOnline).thenReturn(false)
        delivery.run()
        assertEquals("取引を完了できませんでした。", result.get(5, SECONDS))
        assertEquals("REVIEW", transactions.journal.get(tx)?.phase)
        assertEquals(64L, UserRepository(db).get(author).pendingMoney)
        assertEquals("original.bin", songs.deleteMatching(id, identity))
      }
}
