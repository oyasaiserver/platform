package icu.oyasai.games.dice

import java.util.UUID
import kotlin.random.Random
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.entity.Display
import org.bukkit.entity.Interaction
import org.bukkit.entity.Item
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.TextDisplay
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Transformation
import org.bukkit.util.Vector
import org.joml.Quaternionf
import org.joml.Vector3f

class DiceInstance(
    val plugin: Plugin,
    val ownerUuid: UUID,
    val startLoc: Location,
    private val initialVelocity: Vector,
    val mode: DiceMode,
    val diceIndex: Int = 1,
    private val onSettledCallback: (DiceInstance) -> Unit,
) {
  companion object {
    /** サイコロの ItemDisplay 描画スケール */
    const val DICE_SCALE = 0.65f

    /** サイコロの接地時におけるY軸中心オフセット */
    const val DICE_Y_OFFSET = 0.325f

    /** 頭上ホログラムのY軸オフセット（サイコロ上面からの高さ） */
    const val HOLO_Y_OFFSET = 0.85

    // --- 物理シミュレーション定数 ---
    /** 毎tick加算される重力加速度 (ブロック/tick^2) */
    const val GRAVITY_ACCELERATION = 0.04

    /** 水平方向(X/Z)の毎tick空気抵抗減衰率 */
    const val AIR_RESISTANCE_XZ = 0.985

    /** 床面衝突時の垂直(Y)反発係数 */
    const val FLOOR_BOUNCE_RESTITUTION = 0.42

    /** 床面衝突時の水平(X/Z)摩擦減衰率 */
    const val FLOOR_FRICTION_XZ = 0.75

    /** 壁面衝突時の反発・速度減衰率 */
    const val WALL_BOUNCE_RESTITUTION = 0.55

    /** 床面での微小バウンドを0に収束させて速やかに静止させる速度閾値 */
    const val BOUNCE_DAMPING_THRESHOLD = 0.035

    /** 足元ブロック判定で下方を探索するYオフセット */
    const val GROUND_CHECK_OFFSET_Y = 0.15

    /** 足元衝突検知レイキャストの最大探索距離 */
    const val GROUND_CHECK_RAY_DISTANCE = 0.25

    /** 静止判定（停止カウンター加算）に入る速度の二乗閾値 */
    const val REST_VELOCITY_SQ_THRESHOLD = 0.005

    /** 静止確定（出目確定）に必要な連続接地静止tick数 */
    const val REQUIRED_REST_TICKS = 4

    /** 万が一斜面等で転がり続けた場合の強制停止タイムアウト（100tick = 5秒） */
    const val PHYSICS_TIMEOUT_TICKS = 100

    /** タイムアウト時に空中のサイコロを真下の地面へ降ろすための探索距離 */
    const val TIMEOUT_DROP_RAY_DISTANCE = 384.0

    /** 回転アニメーションを適用する最低移動速度 */
    const val MIN_ROTATION_SPEED = 0.02
  }

  var isSettled: Boolean = false
    private set

  var resultEye: Int = 0
    private set

  internal val ownerKey = NamespacedKey(plugin, "dice_owner")
  private val diceItemIdKey = NamespacedKey(plugin, "dice_item_id")
  internal var itemDisplay: ItemDisplay? = null
  var textDisplayJava: TextDisplay? = null
    internal set

  var textDisplayBedrock: TextDisplay? = null
    internal set

  internal var interactionEntity: Interaction? = null
  var bedrockItem: Item? = null
    private set

  internal var physicsTask: BukkitTask? = null
  private var settleStayTask: BukkitTask? = null

  internal val currentLocation = startLoc.clone()

  /** 現在（静止後は最終）の位置。合計ホログラムなど、サイコロの停止位置を基準にする処理で使う。 */
  val settledLocation: Location
    get() = currentLocation.clone()

  internal val velocity = initialVelocity.clone()
  internal var restTickCount = 0

  internal var rotYaw = Random.nextFloat() * 360f
  internal var rotPitch = Random.nextFloat() * 360f
  internal var rotRoll = Random.nextFloat() * 360f

  fun spawnAndRoll() {
    val world = startLoc.world ?: return

    val display =
        world.spawn(startLoc, ItemDisplay::class.java) { entity ->
          entity.setItemStack(ItemStack(mode.material))
          entity.itemDisplayTransform = ItemDisplay.ItemDisplayTransform.FIXED
          entity.transformation =
              Transformation(
                  Vector3f(0f, DICE_Y_OFFSET, 0f),
                  Quaternionf(),
                  Vector3f(DICE_SCALE, DICE_SCALE, DICE_SCALE),
                  Quaternionf(),
              )
          entity.interpolationDuration = 1
          entity.interpolationDelay = 0
          entity.brightness = Display.Brightness(15, 15)
          entity.isPersistent = false
          entity.persistentDataContainer.set(
              ownerKey,
              PersistentDataType.STRING,
              ownerUuid.toString(),
          )
        }
    this.itemDisplay = display

    // 統合版（Bedrock / Floodgate）用エンティティの生成
    // ※ ホログラムはGeyserがTextDisplayを描画するため、customNameは設定せず本体ブロックのみ同期表示する
    val diceItem = ItemStack(mode.material)
    diceItem.editMeta { meta ->
      meta.persistentDataContainer.set(
          diceItemIdKey,
          PersistentDataType.STRING,
          UUID.randomUUID().toString(),
      )
    }

    val bItem =
        world.spawn(startLoc, Item::class.java) { entity ->
          entity.itemStack = diceItem
          entity.pickupDelay = 32767
          entity.setCanMobPickup(false)
          entity.setCanPlayerPickup(false)
          entity.isPersistent = false
          entity.setWillAge(false)
          entity.setGravity(false)
          entity.persistentDataContainer.set(
              ownerKey,
              PersistentDataType.STRING,
              ownerUuid.toString(),
          )
        }
    this.bedrockItem = bItem

    // Java版プレイヤーにはBedrock用エンティティを非表示にする（二重表示防止）
    BedrockSupport.hideBedrockEntityFromJava(plugin, bItem)

    startPhysicsLoop()
  }

  internal fun settle() {
    if (isSettled) return
    isSettled = true

    // 出目の決定
    resultEye = Random.nextInt(1, mode.maxEyes + 1)

    // サイコロの表示を確定＆正面上向きに姿勢を整える
    val display = itemDisplay
    if (display != null && display.isValid) {
      // 強制停止で位置が補正された場合も、表示を最終位置に合わせる
      display.teleport(currentLocation)
      display.setItemStack(ItemStack(mode.material))

      val rotQuat =
          if (mode.type == DiceType.D2 && resultEye == 2) {
            // コインの裏: 180度反転
            Quaternionf().rotateX(Math.toRadians(180.0).toFloat())
          } else {
            Quaternionf()
          }

      // 水平に安定して置かれた状態にする
      display.transformation =
          Transformation(
              Vector3f(0f, DICE_Y_OFFSET, 0f),
              rotQuat,
              Vector3f(DICE_SCALE, DICE_SCALE, DICE_SCALE),
              Quaternionf(),
          )
    }

    // 統合版アイテムの最終位置固定と慣性速度の完全消去
    bedrockItem?.let { bItem ->
      if (bItem.isValid) {
        bItem.teleport(currentLocation)
        bItem.velocity = Vector(0.0, 0.0, 0.0)
      }
    }

    // 停止後の位置ロックタスク（プレイヤーの接触やバニラ物理によるスライドを完全防止）
    settleStayTask =
        plugin.server.scheduler.runTaskTimer(
            plugin,
            Runnable {
              val bItem = bedrockItem
              if (bItem != null && bItem.isValid) {
                if (bItem.location.distanceSquared(currentLocation) > 0.005) {
                  bItem.teleport(currentLocation)
                  bItem.velocity = Vector(0.0, 0.0, 0.0)
                }
              } else {
                settleStayTask?.cancel()
                settleStayTask = null
              }
            },
            1L,
            2L,
        )

    // 頭上ホログラム（TextDisplay）のスポーン
    spawnHologram()

    // 手動回収用インタラクション判定（広めの当たり判定）のスポーン
    spawnInteraction()

    onSettledCallback(this)
  }

  fun matchesEntity(entityId: Int): Boolean {
    return itemDisplay?.entityId == entityId ||
        textDisplayJava?.entityId == entityId ||
        textDisplayBedrock?.entityId == entityId ||
        interactionEntity?.entityId == entityId ||
        bedrockItem?.entityId == entityId
  }

  fun getDistanceSquared(loc: Location): Double {
    if (loc.world != currentLocation.world) return Double.MAX_VALUE
    return currentLocation.distanceSquared(loc)
  }

  fun remove() {
    physicsTask?.cancel()
    physicsTask = null
    settleStayTask?.cancel()
    settleStayTask = null
    interactionEntity?.remove()
    interactionEntity = null
    itemDisplay?.remove()
    itemDisplay = null
    textDisplayJava?.remove()
    textDisplayJava = null
    textDisplayBedrock?.remove()
    textDisplayBedrock = null
    bedrockItem?.remove()
    bedrockItem = null
  }
}
