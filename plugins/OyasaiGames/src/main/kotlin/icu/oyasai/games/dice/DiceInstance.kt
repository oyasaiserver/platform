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
import org.bukkit.util.Vector
import org.joml.Quaternionf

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
          entity.transformation = cubeTransformation(Quaternionf())
          entity.interpolationDuration = 1
          entity.interpolationDelay = 0
          entity.brightness = Display.Brightness(15, 15)
          entity.isPersistent = false
          tagOwner(entity)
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
          tagOwner(entity)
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
      display.transformation = cubeTransformation(rotQuat)
    }

    // 統合版アイテムの最終位置固定と慣性速度の完全消去
    holdBedrockItem()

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
