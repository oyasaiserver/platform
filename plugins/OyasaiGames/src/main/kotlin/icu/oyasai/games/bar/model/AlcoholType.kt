package icu.oyasai.games.bar.model

import org.bukkit.Color

/** ドリンク（ファンタジーポーション・魔法エキス）の定義 */
enum class AlcoholType(
    val id: String,
    val displayName: String,
    val abv: Double, // マナ濃度 (%)
    val bacIncrease: Double, // 魔力上昇量 (マイナスは魔力中和)
    val potionColor: Color,
    val description: String,
    val tip: String, // メニューに出す、選ぶときの目安
    val price: Long, // 値段 (円)。config.yml の economy.prices で変更可能
) {
  BEER(
      id = "beer",
      displayName = "🍺 おやさいゴールデンサイダー",
      abv = 5.0,
      bacIncrease = 6.0,
      potionColor = Color.fromRGB(255, 200, 50),
      description = "黄金色に輝く爽快な微炭酸果実水。グビグビ飲めて喉ごし爽やか！",
      tip = "いちばん弱い1杯。4杯でほんのり。ゆっくり楽しみたい人に",
      price = 100L,
  ),
  WINE(
      id = "wine",
      displayName = "🍷 ルビーベリーの秘伝ネクター",
      abv = 12.0,
      bacIncrease = 10.0,
      potionColor = Color.fromRGB(150, 20, 40),
      description = "完熟野菜とルビーベリーを濃縮した極上果汁。豊かな香りと深いコク。",
      tip = "2杯でほんのり。ゆっくり酔いたい人に",
      price = 200L,
  ),
  SAKE(
      id = "sake",
      displayName = "🍶 おやさい米の神撰あまざけ",
      abv = 16.0,
      bacIncrease = 14.0,
      potionColor = Color.fromRGB(230, 240, 255),
      description = "霊峰の湧き水とお米で醸した至高の神撰飲料。じわじわ魔力が満ちる。",
      tip = "3杯でキラキラ覚醒。お祝いの席に",
      price = 300L,
  ),
  WHISKY(
      id = "whisky",
      displayName = "🥃 燻製オーク樽の琥珀シロップ",
      abv = 40.0,
      bacIncrease = 24.0,
      potionColor = Color.fromRGB(200, 100, 20),
      description = "オーク樽で熟成された琥珀色の一杯。2杯も飲めば魔力が高鳴る！",
      tip = "2杯でキラキラ覚醒。手早く盛り上がりたい人に",
      price = 500L,
  ),
  TEQUILA(
      id = "tequila",
      displayName = "🍸 灼熱アガベの太陽ショット",
      abv = 50.0,
      bacIncrease = 32.0,
      potionColor = Color.fromRGB(180, 255, 120),
      description = "砂漠の太陽を浴びた情熱のパワーショット。一気に覚醒の世界へ！",
      tip = "2杯で過熱。飲みすぎに注意！",
      price = 700L,
  ),
  SPIRYTUS(
      id = "spirytus",
      displayName = "🧪 純度99% 濃縮マナ結晶水",
      abv = 96.0,
      bacIncrease = 70.0,
      potionColor = Color.fromRGB(220, 230, 255),
      description = "禁断の超高純度マナ結晶エキス。一口で体中の魔力回路が一気に過熱する！",
      tip = "2杯で魔力暴走！水を用意してから飲んでください",
      price = 1000L,
  ),
  DETOX_WATER(
      id = "detox_water",
      displayName = "🥛 朝露ハーブミント水",
      abv = 0.0,
      bacIncrease = -15.0,
      potionColor = Color.fromRGB(100, 220, 255),
      description = "天然ハーブとミントの清涼水。体内の魔力熱を冷まし、中和する。(魔力 -15%)",
      tip = "酔いざまし。飲みすぎたと思ったらこれ",
      price = 50L,
  );

  companion object {
    /** 投げた酒瓶を浴びた場合の効果倍率（飲んだ場合の8%） */
    const val SPLASH_EFFECT_RATE = 0.08

    /** 飲酒所要時間（秒） */
    const val CONSUME_SECONDS = 1.6f

    /** ドリンク判定用 PDC キー名 */
    const val ALCOHOL_PDC_KEY_NAME = "alcohol_id"

    fun fromId(id: String): AlcoholType? {
      return entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
  }
}
