package io.oyasai.chat.api

import java.util.UUID
import java.util.concurrent.CompletionStage
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

enum class ChatTextSurface {
  PUBLIC_CHAT,
  PRIVATE_MESSAGE,
  EXTERNAL_CHAT,
}

data class ChatTextSender(
    val playerId: UUID?,
    val name: String,
    val locale: String?,
)

data class RecipientTextTransformRequest(
    val messageId: UUID,
    val surface: ChatTextSurface,
    val sender: ChatTextSender,
    val recipient: Player,
    val originalText: String,
)

sealed interface RecipientTextTransformResult {
  data object PassThrough : RecipientTextTransformResult

  data class Replace(val component: Component) : RecipientTextTransformResult
}

data class TextTransformerDescriptor(
    val id: String,
    val surfaces: Set<ChatTextSurface>,
    val priority: Int = 0,
    /** この受信者別変換を送信者本人にも適用できるかどうか。 */
    val includeSender: Boolean = false,
) {
  init {
    require(id.matches(Regex("[a-z0-9][a-z0-9._-]{0,63}"))) {
      "Transformer id must be a lowercase identifier"
    }
    require(surfaces.isNotEmpty()) { "Transformer must declare at least one surface" }
  }
}

fun interface RecipientTextTransformer {
  /** メインスレッドで呼び出されるため、外部I/Oを待たずにStageを返す。 `null` は要求を処理せず、次の変換器へ進む。null 以外のFutureは要求を処理する。 */
  fun transform(
      request: RecipientTextTransformRequest
  ): CompletionStage<RecipientTextTransformResult>?
}

interface TextTransformerRegistration : AutoCloseable {
  val descriptor: TextTransformerDescriptor
  val owner: Plugin

  override fun close()
}

data class TemporaryChannelSpec(
    val id: String,
    val displayName: String,
    val prefix: String = displayName,
    val aliases: Set<String> = emptySet(),
    val restrictedToMembers: Boolean = true,
) {
  init {
    require(id.matches(Regex("[a-z0-9][a-z0-9._-]{0,63}"))) {
      "Temporary channel id must be a lowercase identifier"
    }
  }
}

interface TemporaryChannelHandle : AutoCloseable {
  val id: String
  val owner: Plugin

  fun addMember(player: Player, switchActive: Boolean = true)

  fun removeMember(player: Player, restorePreviousChannel: Boolean = true)

  fun members(): Set<UUID>

  fun sendAs(sender: Player, message: String): Boolean

  override fun close()
}

interface OyasaiChatApi {
  /** Paperのメインスレッド限定。優先度の高い順、同じ優先度では先に登録した順に処理する。 */
  fun registerTextTransformer(
      owner: Plugin,
      descriptor: TextTransformerDescriptor,
      transformer: RecipientTextTransformer,
  ): TextTransformerRegistration

  /** Paperのメインスレッド限定。メモリ上のみの一時チャンネルを作成する。 */
  fun createTemporaryChannel(owner: Plugin, spec: TemporaryChannelSpec): TemporaryChannelHandle

  /** 複数の一時チャンネルの全メンバーへ送信する（/shout 等の試合内全体発言用）。 */
  fun broadcastToTemporaryChannels(
      sender: Player,
      displayPrefix: String,
      displayName: String,
      channels: Collection<TemporaryChannelHandle>,
      message: String,
  ): Boolean

  /** 指定されたコマンドラベルが OyasaiChat の管理対象コマンドか判定する。 */
  fun isChatCommand(label: String): Boolean
}
