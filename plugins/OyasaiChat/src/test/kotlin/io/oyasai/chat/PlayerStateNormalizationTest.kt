package io.oyasai.chat

import io.oyasai.chat.common.model.ChannelDefinition
import io.oyasai.chat.common.model.ChannelRegistry
import io.oyasai.chat.common.model.ChatConfig
import io.oyasai.chat.common.model.DiscordSettings
import io.oyasai.chat.common.model.NetworkSettings
import io.oyasai.chat.common.model.PrivateMessageSoundSettings
import io.oyasai.chat.paper.state.PlayerChatState
import io.oyasai.chat.paper.state.PlayerStateFileCodec
import io.oyasai.chat.paper.state.PlayerStateNormalization
import java.io.File
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class PlayerStateNormalizationTest {
  private val config =
      ChatConfig(
          network = NetworkSettings("main", emptyMap()),
          channels =
              ChannelRegistry(
                  listOf(
                      ChannelDefinition("global", "Global", autoJoin = true, defaultChannel = true),
                      ChannelDefinition("staff", "Staff", autoJoin = true),
                      ChannelDefinition("2", "2"),
                  )
              ),
          chatFormat = "",
          privateMessageFormat = "",
          externalChatFormat = "",
          linkDomains = emptyList(),
          linkDomainFilter = true,
          playerNameHover = "",
          playerNameClickCommand = "",
          pmEnabledByDefault = true,
          privateMessageReceiveSound = PrivateMessageSoundSettings(false, "", 1f, 1f),
          discord = DiscordSettings(false),
      )

  private fun state(joined: Set<String>, left: Set<String>, active: String = "2") =
      PlayerChatState(active, joined.toMutableSet(), leftChannels = left.toMutableSet())

  private fun normalize(state: PlayerChatState, hasTemporaryChannel: Boolean = false) =
      PlayerStateNormalization.normalize(state, config, hasTemporaryChannel) { true }

  @Test
  fun leftAutoJoinChannelsAreNotJoinedAgain() {
    val result = normalize(state(setOf("2"), setOf("global", "staff")))
    assertEquals(setOf("2"), result.joinedChannels)
    assertEquals("2", result.activeChannel)
  }

  @Test
  fun autoJoinChannelsThatWereNotLeftAreStillJoined() {
    val result = normalize(state(setOf("2"), setOf("staff")))
    assertEquals(setOf("2", "global"), result.joinedChannels)
  }

  @Test
  fun defaultChannelIsRestoredWhenNothingElseIsJoined() {
    val result = normalize(state(emptySet(), setOf("global", "staff")))
    assertEquals(setOf("global"), result.joinedChannels)
  }

  @Test
  fun temporaryChannelKeepsLeftDefaultChannelAway() {
    val result = normalize(state(emptySet(), setOf("global", "staff")), true)
    assertEquals(emptySet(), result.joinedChannels)
  }

  @Test
  fun leftChannelsSurviveSaveAndLoad(@TempDir directory: File) {
    val file = File(directory, "player.yml")
    PlayerStateFileCodec.saveAtomic(
        file,
        "2",
        listOf("2"),
        true,
        leftChannels = listOf("global"),
    )
    assertEquals(setOf("global"), PlayerStateFileCodec.load(file, true).leftChannels)
  }
}
