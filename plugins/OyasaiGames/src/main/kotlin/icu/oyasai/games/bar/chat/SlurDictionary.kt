package icu.oyasai.games.bar.chat

import icu.oyasai.games.bar.model.DrunkLevel

/** 酔ったときの発言に付ける語尾。語尾を増やすときはこのファイルに書き足す */
data class SlurStyle(
    /** 語尾が付く確率 (1.0 = 必ず) */
    val chance: Double,
    val japanese: List<String>,
    val english: List<String>,
)

object SlurDictionary {

  private val STYLES =
      mapOf(
          // キラキラ覚醒（ハイテンション）
          DrunkLevel.ECSTASY to
              SlurStyle(
                  chance = 0.5,
                  japanese =
                      listOf(
                          "〜〜ッ！！！ww",
                          "だぜぇぇ！！✨",
                          "〜☆彡",
                          "なのだ〜！！ｗｗｗ",
                          "ひゃっほー！！",
                          "〜♪♪",
                          "さいこーー！！！",
                          "うぇ〜〜いｗ",
                          "キラッ☆",
                          "ふぉおおお！！",
                          "やりますね～",
                          "さいこうー！",
                          "おやさい～",
                          "ちゅ～♡",
                          "はいさい",
                          "もっとくれ～",
                          "ござる",
                          "なり～",
                          "エンダーーーーー！",
                      ),
                  english =
                      listOf(
                          " yeahhh!!!",
                          " woohoo~!",
                          " lol lol",
                          " so goood!!",
                          " let's gooo!!",
                          " *sparkle*☆",
                      ),
              ),
          // 過熱（熱くてふわふわ）
          DrunkLevel.DRUNK to
              SlurStyle(
                  chance = 1.0,
                  japanese =
                      listOf(
                          "…っ",
                          "ひっく",
                          "〜だよぉ",
                          "なのら〜",
                          "でしゅ…",
                          "あつぅい…",
                          "らよね〜？",
                          "〜にゃ",
                          "…ふぇ？",
                          "って言ってるれしょ！",
                          "にゃん♡",
                          "わん♡",
                          "だっぺ",
                          "ですわ～",
                          "建築しろ～",
                          "こんにゃろ～♡",
                          "だいしゅき！",
                          "しゅき～♡",
                          "魔力酔いだ～",
                          "ざます",
                          "だなも～",
                      ),
                  english =
                      listOf(
                          " *hic*",
                          " ya knoww~",
                          " meow♡",
                          " hehe~",
                          " sooo hot...",
                          " my dear~",
                      ),
              ),
          // 魔力過負荷（ぐったり）
          DrunkLevel.VERY_DRUNK to
              SlurStyle(
                  chance = 0.6,
                  japanese =
                      listOf(
                          "…ぅ…おぇっ",
                          "…きもちわるい…",
                          "…うぷっ",
                          "…むり…",
                          "…せかいがまわるぅ…",
                          "…もう…だめぽ…",
                          "…みず…みずを…",
                          "…ぐぅ…",
                          "…あたまがぐるぐる…",
                          "…たすけてぇ…",
                          "おろろ～",
                          "引退します",
                      ),
                  english =
                      listOf(
                          "... urp",
                          "... bleeegh",
                          "... i feel sick...",
                          "... so dizzy...",
                          "... water... pls...",
                          "... help me...",
                      ),
              ),
      )

  /** 発言が変化しない段階では null */
  fun styleOf(level: DrunkLevel): SlurStyle? = STYLES[level]
}
