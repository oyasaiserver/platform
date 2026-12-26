package com.github.sahyuya.oyasaiMusic.api

import org.bukkit.entity.Player

/**
 * 他のプラグインから楽曲を流すためのサービス。`ServicesManager` から取得する。
 *
 * すべてメインスレッドから呼び出すこと。別スレッドからの呼び出しは [IllegalStateException] になる。
 *
 * jar 内では Kotlin 標準ライブラリを再配置しているため、公開シグネチャに `kotlin.*` の型（関数型など）を使わない。
 */
interface OyasaiMusicApi {
  /**
   * 指定した曲ID（songs.id）を観客グループ向けに同期再生するセッションを開始する。
   *
   * DBと音源は非同期で読み込み、準備でき次第、その時点の観客へ曲の先頭から再生する。曲が存在しない・読み込めない場合も例外を投げず、 読込後にセッションが停止済みになる
   * （[GroupPlaybackSession.isActive] が false）。IDが正でない場合やサービス停止後は null を返す。
   *
   * 観客が0人でも曲は進む。曲の公開状態は検査しないため、流してよい曲かどうかは呼び出し側が決める。
   *
   * @param loop true の場合は曲終了時に先頭から繰り返す。[GroupPlaybackSession.stop] を呼ぶまで続く。
   */
  fun startGroupPlayback(
      songId: Int,
      initialListeners: Collection<Player>,
      loop: Boolean = false,
  ): GroupPlaybackSession?

  /**
   * `.oyasai`（OYMI v1〜v4）形式の音源バイト列を観客グループ向けに同期再生するセッションを開始する。
   *
   * 楽曲としては登録せず、メモリ上で変換して再生する。変換は非同期で行い、準備でき次第、その時点の観客へ先頭から再生する。
   * 内容が不正な場合も例外を投げず、警告をログへ出してセッションが停止済みになる（[GroupPlaybackSession.isActive] が false）。
   * 空の配列（警告あり）やサービス停止後は null を返す。
   *
   * 渡した配列は呼び出し時に複製するため、後から書き換えても再生には影響しない。観客と [loop] の扱いは曲IDを渡す場合と同じ。
   */
  fun startGroupPlayback(
      oyasaiBytes: ByteArray,
      initialListeners: Collection<Player>,
      loop: Boolean = false,
  ): GroupPlaybackSession?
}

/** 観客グループへの1回の再生。停止・終了した後の操作は何もしない。 */
interface GroupPlaybackSession {
  /** 音源の準備中と再生中は true。停止・曲の終了・読込失敗の後は false。 */
  val isActive: Boolean

  /** 途中入場したプレイヤーを現在の再生時刻から合流させる。 */
  fun addListener(player: Player)

  /** 退場したプレイヤーへの再生を止める。サーバーから退出したプレイヤーは自動で外れる。 */
  fun removeListener(player: Player)

  /** セッション全体を停止しリソースを解放する。 */
  fun stop()
}
