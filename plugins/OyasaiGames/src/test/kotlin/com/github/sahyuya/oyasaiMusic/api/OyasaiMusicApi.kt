package com.github.sahyuya.oyasaiMusic.api

import org.bukkit.entity.Player

/** OyasaiMusic が登録するサービスの代役。[icu.oyasai.games.planetarium.MusicBridge] が名前で探すので、名前と形をそろえる。 */
interface OyasaiMusicApi {
  fun startGroupPlayback(
      songId: Int,
      initialListeners: Collection<Player>,
      loop: Boolean = false,
  ): GroupPlaybackSession?

  fun startGroupPlayback(
      oyasaiBytes: ByteArray,
      initialListeners: Collection<Player>,
      loop: Boolean = false,
  ): GroupPlaybackSession?
}

interface GroupPlaybackSession {
  val isActive: Boolean

  fun addListener(player: Player)

  fun removeListener(player: Player)

  fun stop()
}
