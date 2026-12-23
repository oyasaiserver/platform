package io.oyasai.chat.paper.chat

import io.oyasai.chat.api.ChatTextSender
import io.oyasai.chat.api.ChatTextSurface
import io.oyasai.chat.api.OyasaiChatApi
import io.oyasai.chat.api.RecipientTextTransformer
import io.oyasai.chat.api.TemporaryChannelHandle
import io.oyasai.chat.api.TemporaryChannelSpec
import io.oyasai.chat.api.TextTransformerDescriptor
import io.oyasai.chat.api.TextTransformerRegistration
import io.oyasai.chat.common.model.ChannelDefinition
import io.oyasai.chat.common.protocol.MAX_PAYLOAD_LENGTH
import io.oyasai.chat.paper.OyasaiChatPlugin
import io.oyasai.chat.paper.transform.RecipientTextTransformerRegistry
import java.util.UUID
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

internal class ManagedTemporaryChannel(
    override val owner: Plugin,
    val definition: ChannelDefinition,
    val restrictedToMembers: Boolean,
    private val manager: TemporaryChannelManager,
) : TemporaryChannelHandle {
  override val id: String = definition.id
  val memberIds: LinkedHashSet<UUID> = linkedSetOf()
  val previousChannels: MutableMap<UUID, String> = mutableMapOf()
  private var closed = false

  override fun addMember(player: Player, switchActive: Boolean) {
    if (closed) return
    manager.addMember(this, player, switchActive)
  }

  override fun removeMember(player: Player, restorePreviousChannel: Boolean) {
    manager.removeMember(this, player, restorePreviousChannel)
  }

  override fun members(): Set<UUID> = memberIds.toSet()

  override fun sendAs(sender: Player, message: String): Boolean {
    if (closed) return false
    return manager.plugin.runtime.chat.sendOneShotChannel(sender, definition, message)
  }

  override fun close() {
    if (closed) return
    closed = true
    manager.closeChannel(this)
  }
}

internal fun resolveRestoredChannel(
    previous: String?,
    joinedChannels: Collection<String>,
    defaultChannelId: String?,
    isValidPersistent: (String) -> Boolean,
): String =
    previous?.takeIf { it in joinedChannels && isValidPersistent(it) }
        ?: defaultChannelId?.takeIf { it in joinedChannels && isValidPersistent(it) }
        ?: joinedChannels.firstOrNull { isValidPersistent(it) }
        ?: defaultChannelId.orEmpty()

internal class TemporaryChannelManager(val plugin: OyasaiChatPlugin) {
  private val channels = linkedMapOf<String, ManagedTemporaryChannel>()

  fun create(owner: Plugin, spec: TemporaryChannelSpec): TemporaryChannelHandle {
    check(plugin.server.isPrimaryThread) {
      "Temporary channels must be created on the primary thread"
    }
    require(spec.id !in channels) { "Temporary channel '${spec.id}' already exists" }
    require(plugin.runtime.config.channels.find(spec.id) == null) {
      "Temporary channel '${spec.id}' conflicts with a configured channel"
    }
    val definition =
        ChannelDefinition(
            id = spec.id.lowercase(),
            displayName = spec.displayName,
            aliases = spec.aliases.map { it.lowercase() }.toSet(),
            prefix = spec.prefix,
            permission = null,
            autoJoin = false,
            defaultChannel = false,
            networkGroup = null,
        )
    val managed = ManagedTemporaryChannel(owner, definition, spec.restrictedToMembers, this)
    channels[definition.id] = managed
    return managed
  }

  fun isTemporary(id: String): Boolean = id.lowercase() in channels

  fun findById(id: String): ManagedTemporaryChannel? = channels[id.lowercase()]

  fun find(input: String, player: Player?): ChannelDefinition? {
    val key = input.trim().lowercase()
    channels[key]?.let { channel ->
      if (player == null || !channel.restrictedToMembers || player.uniqueId in channel.memberIds) {
        return channel.definition
      }
      return null
    }
    val aliasMatches = channels.values.filter { key in it.definition.aliases }
    if (aliasMatches.isEmpty()) return null
    if (player != null) {
      aliasMatches
          .firstOrNull { player.uniqueId in it.memberIds }
          ?.let {
            return it.definition
          }
    }
    return aliasMatches.firstOrNull { !it.restrictedToMembers }?.definition
  }

  fun visibleChannels(player: Player?): List<ChannelDefinition> =
      channels.values
          .filter {
            player == null || !it.restrictedToMembers || player.uniqueId in it.memberIds
          }
          .map { it.definition }

  fun canUse(player: Player, channelId: String): Boolean {
    val channel = channels[channelId.lowercase()] ?: return true
    return !channel.restrictedToMembers || player.uniqueId in channel.memberIds
  }

  fun persistentFallbackChannel(playerId: UUID): String? {
    channels.values.forEach { channel ->
      if (playerId in channel.memberIds) {
        val prev = channel.previousChannels[playerId]
        if (prev != null && !isTemporary(prev)) return prev
      }
    }
    return null
  }

  fun addMember(channel: ManagedTemporaryChannel, player: Player, switchActive: Boolean) {
    val state = plugin.runtime.states.initialize(player)
    if (switchActive) {
      val previous =
          if (!isTemporary(state.activeChannel)) state.activeChannel
          else persistentFallbackChannel(player.uniqueId)
      if (previous != null) {
        channel.previousChannels[player.uniqueId] = previous
      }
    }
    channel.memberIds.add(player.uniqueId)
    state.joinedChannels.add(channel.id)
    if (switchActive) {
      state.activeChannel = channel.id
      plugin.runtime.privateMessages.stopConversation(player)
    }
  }

  fun removeMember(
      channel: ManagedTemporaryChannel,
      player: Player,
      restorePreviousChannel: Boolean,
  ) {
    val removed = channel.memberIds.remove(player.uniqueId)
    val previous = channel.previousChannels.remove(player.uniqueId)
    if (!removed && previous == null) return
    val state = plugin.runtime.states.allLoaded()[player.uniqueId] ?: return
    state.joinedChannels.remove(channel.id)
    if (restorePreviousChannel && state.activeChannel == channel.id) {
      val config = plugin.runtime.config
      state.activeChannel =
          resolveRestoredChannel(
              previous = previous,
              joinedChannels = state.joinedChannels,
              defaultChannelId = config.channels.defaultChannel()?.id,
              isValidPersistent = { !isTemporary(it) && config.channels.find(it) != null },
          )
    }
  }

  fun onQuit(player: Player) {
    channels.values.toList().forEach { channel -> removeMember(channel, player, true) }
  }

  fun closeChannel(channel: ManagedTemporaryChannel) {
    channels.remove(channel.id)
    channel.memberIds.toList().forEach { uuid ->
      val player = plugin.server.getPlayer(uuid)
      if (player != null) {
        removeMember(channel, player, true)
      } else {
        channel.memberIds.remove(uuid)
        channel.previousChannels.remove(uuid)
      }
    }
  }

  fun broadcast(
      sender: Player,
      displayPrefix: String,
      displayName: String,
      handles: Collection<TemporaryChannelHandle>,
      message: String,
  ): Boolean {
    if (plugin.rejectMuted(sender)) return false
    if (message.isBlank()) {
      sender.sendMessage(plugin.runtime.formatter.error("Message must not be blank."))
      return false
    }
    if (message.length > MAX_PAYLOAD_LENGTH) {
      sender.sendMessage(plugin.runtime.formatter.error("Message is too long."))
      return false
    }
    val recipientIds = linkedSetOf(sender.uniqueId)
    handles.forEach { handle -> recipientIds.addAll(handle.members()) }
    val recipients = recipientIds.mapNotNull { plugin.server.getPlayer(it) }
    val channelDef =
        ChannelDefinition(
            id = "shout",
            displayName = displayName,
            prefix = displayPrefix,
            permission = null,
            networkGroup = null,
        )
    plugin.sourceMessages.enqueue(sender, message) { prepared ->
      val runtime = plugin.runtime
      val presentation = runtime.formatter.snapshot(sender)
      val indicator = plugin.sourceMessages.indicator(prepared, recipients)
      runtime.delivery.dispatch(
          messageId = UUID.randomUUID(),
          surface = ChatTextSurface.PUBLIC_CHAT,
          sender = ChatTextSender(sender.uniqueId, sender.name, sender.locale().toLanguageTag()),
          originalText = runtime.formatter.plain(runtime.formatter.body(prepared)),
          originalBody = runtime.formatter.body(prepared),
          recipients = recipients,
          render = { _, body ->
            runtime.formatter.chat(channelDef, presentation, body).append(indicator)
          },
      )
      plugin.server.consoleSender.sendMessage(
          runtime.formatter.chat(channelDef, presentation, runtime.formatter.body(prepared))
      )
    }
    return true
  }

  fun unregisterOwner(owner: Plugin) {
    channels.values.filter { it.owner === owner }.toList().forEach { it.close() }
  }

  fun close() {
    channels.values.toList().forEach { it.close() }
    channels.clear()
  }
}

internal class PaperOyasaiChatApi(
    private val plugin: OyasaiChatPlugin,
    private val transformers: RecipientTextTransformerRegistry,
    private val tempChannels: TemporaryChannelManager,
) : OyasaiChatApi {
  override fun registerTextTransformer(
      owner: Plugin,
      descriptor: TextTransformerDescriptor,
      transformer: RecipientTextTransformer,
  ): TextTransformerRegistration =
      transformers.registerTextTransformer(owner, descriptor, transformer)

  override fun createTemporaryChannel(
      owner: Plugin,
      spec: TemporaryChannelSpec,
  ): TemporaryChannelHandle = tempChannels.create(owner, spec)

  override fun broadcastToTemporaryChannels(
      sender: Player,
      displayPrefix: String,
      displayName: String,
      channels: Collection<TemporaryChannelHandle>,
      message: String,
  ): Boolean = tempChannels.broadcast(sender, displayPrefix, displayName, channels, message)

  override fun isChatCommand(label: String): Boolean = plugin.isChatCommand(label)
}
