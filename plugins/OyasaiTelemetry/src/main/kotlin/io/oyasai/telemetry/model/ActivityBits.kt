package io.oyasai.telemetry.model

/** 16-bit composite activity mask stored in t_presence_samples.activity_bits. */
object ActivityBits {
  const val MOVE: Int = 1 shl 0 // 1: moved >= 1m
  const val LOOK: Int = 1 shl 1 // 2: rotated >= 5 deg
  const val FLY: Int = 1 shl 2 // 4: creative flight / elytra
  const val BLOCK: Int = 1 shl 3 // 8: hand block place/break/sign/frame
  const val TOOL: Int = 1 shl 4 // 16: FAWE / DirectState / Axiom / EP / BuildAI
  const val CHAT: Int = 1 shl 5 // 32: public chat message
  const val INTERACT_CMD: Int = 1 shl 6 // 64: inventory / click / command
  const val MINIGAME: Int = 1 shl 7 // 128: active minigame match
  const val BODY: Int = 1 shl 8 // 256: sneak / jump / sit / lay
  const val VEHICLE: Int = 1 shl 9 // 512: riding vehicle / boat / minecart / pet
  const val MINING: Int = 1 shl 10 // 1024: mining in resource worlds
  const val CASINO: Int = 1 shl 11 // 2048: casino / slot / gacha
}
