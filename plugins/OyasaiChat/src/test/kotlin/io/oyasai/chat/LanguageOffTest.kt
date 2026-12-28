package io.oyasai.chat

import io.oyasai.chat.common.japanize.*
import io.oyasai.chat.paper.state.PlayerStateFileCodec
import java.io.File
import java.util.UUID
import java.util.concurrent.CompletableFuture
import kotlin.test.*
import net.kyori.adventure.text.Component
import org.junit.jupiter.api.io.TempDir

class LanguageOffTest {
  @TempDir lateinit var dir: File
  private val dictionary = mapOf("kakezumou" to "賭け相撲")
  private val translations = mutableListOf<Pair<String, String>>()
  private val conversions = mutableListOf<String>()

  private fun engine(language: String = "pt") =
      LanguageEngine(
          JapanizeSettings(),
          { text, target ->
            translations += text to target
            CompletableFuture.completedFuture(Translation("unused", language, 1.0))
          },
          {
            conversions += it
            // Conversion that ends up as typed, so detection is still needed afterwards.
            CompletableFuture.completedFuture("boa noite")
          },
      )

  private fun assertNothingSent(text: String, mode: String) {
    val message = engine().prepareSpeech(text, mode, emptyList(), dictionary).join()
    assertEquals(emptyList(), translations, text)
    assertEquals(emptyList(), conversions, text)
    assertFalse(message.foreign, text)
    assertEquals(text, message.input)
    assertEquals(
        Component.empty(),
        RecentSpeech().indicator(message, setOf(UUID.randomUUID())),
        text,
    )
  }

  @Test fun offSendsNothingForEnglishWords() = assertNothingSent("hello world", "off")

  @Test fun offSendsNothingForRomaji() = assertNothingSent("konbanha minasan", "off")

  @Test fun offSendsNothingForDictionaryWords() = assertNothingSent("kakezumou yarou", "off")

  @Test fun offSendsNothingForMarkedText() = assertNothingSent("#hello world", "off")

  @Test
  fun japanizeOffSavedStateSendsNothing() {
    val file = dir.resolve("player.yml")
    PlayerStateFileCodec.saveAtomic(
        file,
        "global",
        listOf("global"),
        privateMessagesEnabled = true,
        japanizeEnabled = false,
    )
    val mode = PlayerStateFileCodec.load(file, defaultPrivateMessagesEnabled = true).languageMode
    assertEquals("off", mode)
    assertNothingSent("hello world", mode)
  }

  @Test
  fun autoStillDetectsForeignSpeech() {
    val message = engine().prepareSpeech("boa noite", "auto", emptyList(), dictionary).join()
    assertTrue(message.foreign)
    assertEquals(listOf("boa noite" to "ja", "boa noite" to "ja"), translations)
  }

  @Test
  fun languageNameModeStillDetectsForeignSpeech() {
    val message = engine().prepareSpeech("boa noite", "pt", emptyList(), dictionary).join()
    assertTrue(message.foreign)
    assertEquals(
        listOf("boa noite" to "pt", "boa noite" to "ja", "boa noite" to "ja"),
        translations,
    )
  }
}
