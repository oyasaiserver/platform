package icu.oyasai.games.tank

import io.papermc.paper.dialog.Dialog
import io.papermc.paper.dialog.DialogResponseView
import io.papermc.paper.registry.data.dialog.ActionButton
import io.papermc.paper.registry.data.dialog.DialogBase
import io.papermc.paper.registry.data.dialog.action.DialogAction
import io.papermc.paper.registry.data.dialog.body.DialogBody
import io.papermc.paper.registry.data.dialog.input.DialogInput
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput.OptionEntry
import io.papermc.paper.registry.data.dialog.type.DialogType
import java.time.Duration
import java.util.UUID
import net.kyori.adventure.text.event.ClickCallback
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin

/** 予約済みの車種と地点だけが有効。選択欄の操作中に再描画して入力を消さない。 */
internal class TankBattleDialogs(private val plugin: Plugin) {
  private val active = mutableMapOf<UUID, Any>()

  private fun button(
      player: Player,
      token: Any,
      text: String,
      tip: String,
      action: (DialogResponseView) -> Unit,
  ): ActionButton {
    val options = ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(30)).build()
    return ActionButton.create(
        battleText(text),
        battleText(tip),
        112,
        DialogAction.customClick(
            { response, who ->
              if (
                  who === player &&
                      plugin.isEnabled &&
                      player.isOnline &&
                      active.remove(player.uniqueId, token)
              )
                  action(response)
            },
            options,
        ),
    )
  }

  fun close(player: Player) {
    if (active.remove(player.uniqueId) != null && player.isOnline) player.closeDialog()
  }

  fun equip(player: Player) {
    player.inventory.setItem(
        0,
        ItemStack(Material.COMPASS).apply {
          editMeta { it.displayName(battleText("§a出撃メニューを開く §7（右クリック）")) }
        },
    )
    player.inventory.heldItemSlot = 0
  }

  fun menu(
      player: Player,
      view: BattleView,
      cause: String?,
      feedback: String?,
      reserve: (BattleVehicle, Int?) -> Unit,
  ) {
    val id = player.uniqueId
    val rules = view.rules
    val member = rules.members[id] ?: return
    if (member.alive || rules.finished) return
    val token = Any()
    active[id] = token
    val team = member.team
    val config = view.config
    val match = view.match
    val selected = match.point(id)
    val limit = config.heavyLimits[rules.teamSize - 1]
    val points = config.spawnPoints.getValue(team)
    fun pointName(i: Int) =
        if (i == 0) "おまかせ（空き）" else "${i}番  X ${points[i-1].x.toInt()}  Z ${points[i-1].z.toInt()}"
    val input =
        DialogInput.singleOption(
            "point",
            340,
            (0..points.size).map { i ->
              OptionEntry.create(
                  i.toString(),
                  battleText("§b${pointName(i)}"),
                  i == (selected ?: 0),
              )
            },
            battleText("出撃地点"),
            true,
        )
    val body = buildList {
      fun line(value: String) {
        add(DialogBody.plainMessage(battleText(value), 360))
      }
      if (rules.running) {
        line("§f${cause ?: "途中参加"}    §e出直しまで ${member.waitSeconds}秒 §f（表示時）")
        line("${view.score}   残り ${view.clock}   ${view.base}")
        line("§e${view.prediction(team)}")
      } else {
        val countdown =
            if (match.countdownSeconds > 0) "開始まで ${match.countdownSeconds}秒（表示時）"
            else "Esc → /tank start で開始"
        line("§e$countdown")
        line(view.lineup)
        val rule = if (view.scoring.mode == CaptureMode.A) "無人でも加点" else "自軍がいる間だけ加点"
        line(
            "中央5秒・${view.scoring.capture}点/秒（$rule） ${view.scoring.target}点先取 / ${clockText(view.scoring.seconds)}"
        )
      }
      line("${team.tag} 重戦車 ${match.heavyCount(team)}/$limit 両 §f（人を優先）")
      line("§a予約  ${member.vehicle.spec.shortName()}  ・  ${pointName(selected ?: 0)}")
      line(feedback ?: "§f地点を切り替え、車種を押して予約。変更しなければこのまま自動出撃")
    }
    val buttons =
        config.vehicles.values.map { car ->
          val label = car.spec.shortName()
          val hint =
              when (car.spec.key) {
                "light" -> "素早く中央へ"
                "heavy" -> "正面装甲が厚い"
                "sherman" -> "走りと装甲のバランス型"
                else -> car.spec.model
              }
          if (!match.canReserve(id, car))
              ActionButton.create(battleText("§7$label 満枠"), battleText("味方プレイヤーが使用中"), 112, null)
          else
              button(
                  player,
                  token,
                  "${if(car==member.vehicle)"§a★ " else ""}$label (${car.respawnSeconds}秒)",
                  "$hint・最高 ${car.spec.maxSpeedKmh.toInt()} km/h\n撃破後の待ち時間 ${car.respawnSeconds}秒",
              ) { response ->
                val point = response.getText("point")?.toIntOrNull() ?: return@button
                if (point in 0..points.size) reserve(car, point.takeIf { it > 0 })
              }
        }
    val title = if (rules.running) "出直しの準備  §e0秒で自動出撃" else "戦車バトル  §e出撃予約"
    player.showDialog(
        Dialog.create { factory ->
          factory
              .empty()
              .base(
                  DialogBase.builder(battleText("§f§l$title"))
                      .canCloseWithEscape(true)
                      .body(body)
                      .inputs(listOf(input))
                      .build()
              )
              .type(DialogType.multiAction(buttons, null, 3))
        }
    )
  }

  fun results(player: Player, view: BattleView, title: String, done: (Boolean) -> Unit) {
    val token = Any()
    active[player.uniqueId] = token
    val body = buildList {
      add(
          DialogBody.plainMessage(
              battleText(
                  "${view.score}   試合時間 ${clockText(view.scoring.seconds-view.rules.remainingSeconds)}"
              ),
              380,
          )
      )
      add(
          DialogBody.plainMessage(
              battleText("§e" + view.match.stats.awards().joinToString("\n")),
              380,
          )
      )
      add(DialogBody.plainMessage(view.table(player.uniqueId), 380))
    }
    val again = button(player, token, "§aもう1戦 参加する", "次の試合の出撃予約へ") { done(true) }
    val close = button(player, token, "閉じる", "参加前の場所に戻る") { done(false) }
    player.showDialog(
        Dialog.create { f ->
          f.empty()
              .base(
                  DialogBase.builder(battleText("§6試合終了  $title"))
                      .body(body)
                      .canCloseWithEscape(true)
                      .build()
              )
              .type(DialogType.multiAction(listOf(again), close, 1))
        }
    )
  }
}
