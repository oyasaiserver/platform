package icu.oyasai.citiesskymine.rooftop

import com.sk89q.worldedit.IncompleteRegionException
import com.sk89q.worldedit.WorldEdit
import com.sk89q.worldedit.bukkit.BukkitAdapter
import com.sk89q.worldedit.regions.CuboidRegion
import icu.oyasai.citiesskymine.Main
import icu.oyasai.citiesskymine.access.CsmAccessController.CommandKey
import icu.oyasai.citiesskymine.util.BuildProtection
import icu.oyasai.citiesskymine.util.CuboidBounds
import icu.oyasai.citiesskymine.util.MessageUtil
import icu.oyasai.citiesskymine.worldedit.CsmEditSession
import java.util.concurrent.FutureTask
import java.util.logging.Level
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockSupport
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitRunnable

internal class RooftopCommand(private val plugin: Main) : CommandExecutor, TabCompleter {
  // The main thread owns this flag and all Bukkit/WorldEdit access, including undo registration.
  private var busy = false

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (!MessageUtil.requirePlayer(sender) || !plugin.access.require(sender, CommandKey.FACADE))
        return true
    val request = RooftopRequest.parse(args)
    if (request == null) {
      MessageUtil.helpEntry(sender, "/rooftop 建物 [密度] [シード]", "屋上とその上の空間を直方体で選択します。")
      MessageUtil.info(sender, "建物: office / apartment / commercial / factory / highrise")
      MessageUtil.info(sender, "密度: low / medium / high（既定 medium）、シード: 整数（既定 0）")
      return true
    }
    if (busy) {
      MessageUtil.warn(sender, "屋上設備を生成中です。しばらく待ってから実行してください。")
      return true
    }
    val bounds = selection(sender)
    if (bounds == null) {
      MessageUtil.error(sender, "現在のワールドで屋上と上の空間を直方体で選択してください。")
      return true
    }
    val world = sender.world
    val limit = plugin.config.getLong("limits.max-blocks-csm", 2_000_000L)
    val roof = bounds.roofSnapshot(world.minHeight, world.maxHeight, limit)
    if (roof == null) {
      val maxVolume = if (limit > 0) minOf(limit, 200_000L) else 200_000L
      MessageUtil.error(sender, "高さ制限内で幅・奥行き各96以下、高さ2〜32、体積${maxVolume}以下の範囲を選択してください。")
      return true
    }
    Job(sender, world, bounds, roof, request).runTaskTimer(plugin, 1L, 1L)
    busy = true
    MessageUtil.info(sender, "屋上を調べています。完了まで選択範囲を変えないでください。")
    return true
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<out String>,
  ): List<String> {
    if (sender !is Player || !plugin.access.canUse(sender, CommandKey.FACADE)) return emptyList()
    val choices =
        when (args.size) {
          1 -> Preset.entries.map { it.name.lowercase() }
          2 -> Density.entries.map { it.name.lowercase() }
          3 -> listOf("0")
          else -> return emptyList()
        }
    return choices.filter { it.startsWith(args.last(), ignoreCase = true) }
  }

  private fun selection(player: Player): CuboidBounds? {
    val session = WorldEdit.getInstance().sessionManager.get(BukkitAdapter.adapt(player))
    // getSelection rejects a different world without resetting the current selector.
    val region =
        try {
          session.getSelection(BukkitAdapter.adapt(player.world))
        } catch (_: IncompleteRegionException) {
          return null
        }
    return (region as? CuboidRegion)?.let { CuboidBounds.from(it) }
  }

  private inner class Job(
      val player: Player,
      val world: World,
      val bounds: CuboidBounds,
      val roof: Roof,
      val request: RooftopRequest,
  ) : BukkitRunnable() {
    private var readIndex = 0
    private var protectionIndex = 0
    private var planning: FutureTask<Plan>? = null

    override fun run() {
      var again = false
      try {
        again = step()
      } catch (e: Exception) {
        plugin.logger.log(Level.WARNING, "屋上設備の生成に失敗しました", e)
        if (player.isOnline) MessageUtil.error(player, "生成に失敗しました。部分的な変更がある場合は履歴を確認してください。")
      } finally {
        if (!again) {
          busy = false
          cancel()
        }
      }
    }

    /** Return true only if another tick is required. */
    private fun step(): Boolean {
      val task = planning
      // Keep the slot until the bounded worker is done, even if the player reconnects.
      if (task != null && !task.isDone) return true
      if (!player.isOnline || Bukkit.getPlayer(player.uniqueId) !== player) return false
      if (player.world !== world) {
        MessageUtil.warn(player, "選択したワールドから移動したため、屋上設備の生成を中止しました。")
        return false
      }
      if (!allLoaded()) {
        MessageUtil.error(player, "範囲内のチャンクをすべて読み込んだ状態で実行してください。")
        return false
      }
      if (task == null) {
        val end = minOf(readIndex + 2048, roof.cells.size)
        while (readIndex < end) {
          val column = readIndex / roof.width
          roof.cells[readIndex] =
              readCell(readIndex % roof.width, column / roof.depth, column % roof.depth)
          readIndex++
        }
        if (readIndex == roof.cells.size) {
          val snapshot = roof
          val options = request
          val worker = FutureTask {
            RooftopPlanner.generate(snapshot, options.preset, options.density, options.seed)
          }
          plugin.server.scheduler.runTaskAsynchronously(plugin, worker)
          planning = worker
        }
        return true
      }

      val plan = task.get()
      if (plan.blocks.isEmpty()) {
        MessageUtil.info(player, "設備を置ける平らな屋上が見つかりません。屋上と十分な高さの空間を選択してください。")
        return false
      }
      if (plan.blocks.size > RooftopPlanner.MAX_BLOCKS) {
        MessageUtil.error(player, "配置上限 (${RooftopPlanner.MAX_BLOCKS}) を超えます。密度または範囲を小さくしてください。")
        return false
      }
      val end = minOf(protectionIndex + 128, plan.blocks.size)
      while (protectionIndex < end) {
        val block = plan.blocks[protectionIndex++]
        val location =
            Location(
                world,
                bounds.minX.toDouble() + block.x,
                bounds.minY.toDouble() + block.y,
                bounds.minZ.toDouble() + block.z,
            )
        if (!BuildProtection.canBuild(player, location, plugin.logger)) {
          MessageUtil.error(player, "建築できない場所が含まれるため中止しました。")
          return false
        }
      }
      if (protectionIndex < plan.blocks.size) return true
      if (!plugin.access.require(player, CommandKey.FACADE)) return false
      if (selection(player) != bounds || !plan.stillClear(roof, ::readCell)) {
        MessageUtil.warn(player, "選択範囲または屋上が変わったため中止しました。もう一度実行してください。")
        return false
      }
      applyPlan(plan)
      return false
    }

    private fun allLoaded(): Boolean {
      for (cx in (bounds.minX shr 4)..(bounds.maxX shr 4)) {
        for (cz in (bounds.minZ shr 4)..(bounds.maxZ shr 4)) {
          if (!world.isChunkLoaded(cx, cz)) return false
        }
      }
      return true
    }

    private fun readCell(x: Int, y: Int, z: Int): Byte {
      val block = world.getBlockAt(bounds.minX + x, bounds.minY + y, bounds.minZ + z)
      return when {
        block.type.isAir -> 0
        !block.isLiquid && block.blockData.isFaceSturdy(BlockFace.UP, BlockSupport.FULL) -> 1
        else -> 2
      }
    }

    private fun applyPlan(plan: Plan) {
      val palette =
          plan.blocks
              .map { it.state }
              .distinct()
              .associateWith {
                BukkitAdapter.adapt(Bukkit.createBlockData(it))
              }
      var changed = 0
      var historyUnavailable = false
      val result =
          CsmEditSession.run(world, player, plugin.logger) { edit ->
            // FAWE can silently skip remember() when history is disabled.
            if (edit.changeSet == null || (edit.actor?.limit?.MAX_HISTORY ?: 0) == 0) {
              historyUnavailable = true
              return@run false
            }
            // Keep successful writes undoable if a mask or limit interrupts the batch.
            try {
              for (block in plan.blocks) {
                val x = bounds.minX + block.x
                val y = bounds.minY + block.y
                val z = bounds.minZ + block.z
                if (
                    !edit.getBlock(x, y, z).blockType.material.isAir ||
                        !edit.setBlock(x, y, z, palette.getValue(block.state))
                )
                    break
                changed++
              }
            } catch (e: Exception) {
              plugin.logger.log(Level.WARNING, "屋上設備の書き込みを中断しました", e)
            }
            changed > 0
          }
      if (historyUnavailable) {
        MessageUtil.warn(player, "FAWE の編集履歴を記録できないため、屋上設備の配置を中止しました。")
        return
      }
      if (changed != plan.blocks.size) {
        MessageUtil.warn(player, "書き込みを中断しました。配置済み: $changed / ${plan.blocks.size} ブロック")
      } else {
        MessageUtil.success(
            player,
            "屋上設備 ${plan.equipment.size} 件、配管 ${plan.pipes.size} ブロックを配置しました（合計 $changed ブロック）。",
        )
      }
      if (changed > 0) {
        MessageUtil.undoResult(
            player,
            result.undoRecorded,
            "取り消す場合は FAWE の編集履歴を確認してから //undo を使ってください。",
            "FAWE の履歴登録に失敗しました。",
        )
      }
    }
  }
}
