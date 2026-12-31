package icu.oyasai.citiesskymine.tree

import com.sk89q.worldedit.bukkit.BukkitAdapter
import icu.oyasai.citiesskymine.Main
import icu.oyasai.citiesskymine.access.CsmAccessController.CommandKey
import icu.oyasai.citiesskymine.shared.ArgSuggest
import icu.oyasai.citiesskymine.util.BuildProtection
import icu.oyasai.citiesskymine.util.MessageUtil
import icu.oyasai.citiesskymine.worldedit.CsmEditSession
import java.util.UUID
import java.util.concurrent.FutureTask
import java.util.logging.Level
import kotlin.random.Random
import org.bukkit.Bukkit
import org.bukkit.GameRules
import org.bukkit.block.Block
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitRunnable

internal data class TreeRequest(val species: TreeSpecies, val seed: Int)

class TreeCommand(private val plugin: Main) : CommandExecutor, TabCompleter {
  // メインスレッドからだけ読み書きする。
  private val busy = HashSet<UUID>()

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<String>,
  ): Boolean {
    if (!MessageUtil.requirePlayer(sender)) return true
    if (!plugin.access.require(sender, CommandKey.TREE)) return true
    if (args.isEmpty()) {
      sendHelp(sender, if (label.startsWith(".")) "/$label" else "/$label tree")
      return true
    }
    val request =
        try {
          parse(args.toList())
        } catch (e: IllegalArgumentException) {
          MessageUtil.error(sender, e.message ?: "入力を確認してください。")
          return true
        }
    if (sender.uniqueId in busy) {
      MessageUtil.warn(sender, "木を生成中です。完了まで待ってください。")
      return true
    }
    val target = sender.getTargetBlockExact(TARGET_RANGE)
    if (target == null) {
      MessageUtil.error(sender, "木を生やすブロックを見て実行してください（${TARGET_RANGE}ブロック以内）。")
      return true
    }
    // 草などを見ているときは、その草の位置から生やす。
    val origin = if (canReplace(target)) target else target.getRelative(0, 1, 0)
    val job = Job(sender, origin, request)
    job.runTaskTimer(plugin, 1L, 1L)
    busy += sender.uniqueId
    return true
  }

  override fun onTabComplete(
      sender: CommandSender,
      command: Command,
      alias: String,
      args: Array<String>,
  ): List<String> {
    val suggestions =
        when (args.size) {
          1 -> TreeSpecies.entries.map { it.id }
          2 -> ArgSuggest.positional("seed", "0-$MAX_SEED", listOf("5", "42", "2026"))
          else -> return emptyList()
        }
    return ArgSuggest.filterSuggestions(suggestions, args.last())
  }

  fun sendHelp(sender: CommandSender, base: String) {
    MessageUtil.header(sender, "Tree Generator")
    // 角括弧と縦棒だけを使い、MiniMessage のタグと解釈されないようにする。
    MessageUtil.helpEntry(sender, "$base 種類 [seed]", "見ているブロックの上に木を1本生成")
    MessageUtil.helpEntry(sender, "$base broadleaf 5", "広葉樹, seed=5")
    MessageUtil.info(
        sender,
        "種類: " + TreeSpecies.entries.joinToString(" / ") { "${it.id}（${it.label}）" },
    )
    MessageUtil.info(sender, "seed は 0 から $MAX_SEED までです。同じ種類と seed なら同じ形になります。省略時はランダムです。")
    MessageUtil.info(sender, "高さは20〜30ブロックです。他のブロックに当たる場所には生成しません。")
  }

  private inner class Job(
      private val player: Player,
      private val origin: Block,
      private val request: TreeRequest,
  ) : BukkitRunnable() {
    private val worker = FutureTask {
      TreeGenerator.generate(request.species, request.seed).toList()
    }
    private var started = false
    private var protectionIndex = 0

    override fun run() {
      var again = false
      try {
        again = step()
      } catch (e: Exception) {
        plugin.logger.log(
            Level.WARNING,
            "木の生成に失敗しました: ${request.species.id} seed=${request.seed}",
            e,
        )
        if (player.isOnline) {
          MessageUtil.error(player, "木の生成に失敗しました。一部が置かれている場合は //undo で戻してください。")
        }
      } finally {
        if (!again) {
          busy -= player.uniqueId
          cancel()
        }
      }
    }

    /** 次の tick も続ける場合だけ true を返す。 */
    private fun step(): Boolean {
      if (!started) {
        started = true
        plugin.server.scheduler.runTaskAsynchronously(plugin, worker)
        return true
      }
      if (!worker.isDone) return true
      if (!player.isOnline) return false
      if (player.world != origin.world) {
        MessageUtil.warn(player, "ワールドを移動したため、木の生成を中止しました。")
        return false
      }
      val blocks = worker.get()
      if (protectionIndex == 0 && !fits(blocks)) return false
      val end = minOf(protectionIndex + PROTECTION_CHECKS_PER_TICK, blocks.size)
      while (protectionIndex < end) {
        val location = at(blocks[protectionIndex++].first).location
        if (!BuildProtection.canBuild(player, location, plugin.logger)) {
          MessageUtil.error(player, "建築できない場所が含まれるため、木を生成しませんでした。")
          return false
        }
      }
      if (protectionIndex < blocks.size) return true
      // 保護の確認は数 tick かかるため、書き込む直前に周囲をもう一度確かめる。
      if (!plugin.access.require(player, CommandKey.TREE) || !fits(blocks)) return false
      place(blocks)
      return false
    }

    private fun at(p: TreePoint): Block = origin.getRelative(p.x, p.y, p.z)

    private fun fits(blocks: List<Pair<TreePoint, String>>): Boolean {
      val limit =
          plugin.config.getLong(
              "limits.max-blocks-tree",
              plugin.config.getLong("limits.max-blocks-csm", 2_000_000L),
          )
      if (limit > 0 && blocks.size > limit) {
        MessageUtil.error(player, "生成ブロック数が上限 ($limit) を超えています: ${blocks.size}")
        return false
      }
      val world = origin.world
      val points = blocks.map { it.first }
      val height = points.maxOf { it.y } + 1
      if (origin.y < world.minHeight || origin.y + height > world.maxHeight) {
        MessageUtil.error(player, "高さの上限を超えるため生成できません。木の高さ: $height")
        return false
      }
      val loaded =
          points
              .map { (origin.x + it.x shr 4) to (origin.z + it.z shr 4) }
              .distinct()
              .all { (x, z) -> world.isChunkLoaded(x, z) }
      if (!loaded) {
        MessageUtil.error(player, "周囲のチャンクが読み込まれていません。近づいてから実行してください。")
        return false
      }
      val obstacles = points.map(::at).filterNot(::canReplace)
      if (obstacles.isNotEmpty()) {
        val first = obstacles.first()
        MessageUtil.error(
            player,
            "他のブロックに当たるため生成しませんでした: ${obstacles.size}か所（例 ${first.x} ${first.y} ${first.z} の ${first.type.key.key}）",
        )
        MessageUtil.info(player, "場所か seed を変えて試してください。今回の seed=${request.seed}")
        return false
      }
      return true
    }

    private fun place(blocks: List<Pair<TreePoint, String>>) {
      // 使えないブロックがある場合は、1つも置かないうちに失敗させる。
      val palette =
          blocks
              .map { it.second }
              .distinct()
              .associateWith { BukkitAdapter.adapt(Bukkit.createBlockData(it)) }
      var changed = 0
      var historyUnavailable = false
      val result =
          CsmEditSession.run(origin.world, player, plugin.logger) { edit ->
            // 履歴が無効だと FAWE は記録せずに正常終了する。
            if (edit.changeSet == null || (edit.actor?.limit?.MAX_HISTORY ?: 0) == 0) {
              historyUnavailable = true
              return@run false
            }
            // 途中で止まっても、置いた分は //undo で戻せるようにする。
            try {
              for ((p, state) in blocks) {
                val block = at(p)
                if (!edit.setBlock(block.x, block.y, block.z, palette.getValue(state))) break
                changed++
              }
            } catch (e: Exception) {
              plugin.logger.log(Level.WARNING, "木の書き込みを中断しました", e)
            }
            changed > 0
          }
      if (historyUnavailable) {
        MessageUtil.warn(player, "FAWE の編集履歴を記録できないため、木を生成しませんでした。")
        return
      }
      if (changed == 0) {
        MessageUtil.error(player, "FAWE の編集制限により置けませんでした。編集できる範囲か確認してください。")
        return
      }
      if (changed < blocks.size) {
        MessageUtil.warn(player, "木の書き込みを中断しました。配置済み: $changed / ${blocks.size} ブロック")
      } else {
        MessageUtil.success(
            player,
            "${request.species.label}を生成しました: ${request.species.id} seed=${request.seed} blocks=$changed",
        )
      }
      MessageUtil.undoResult(
          player,
          result.undoRecorded,
          "FAWE の //undo でこの木を取り消せます。",
          "FAWE undo 履歴への登録に失敗しました。",
      )
      // 苗木が育つときの更新で、支えのない植物が連鎖して崩れる。
      if (origin.world.getGameRuleValue(GameRules.RANDOM_TICK_SPEED) > 0) {
        MessageUtil.warn(player, "このワールドは植物が育つ設定（random_tick_speed）のため、空中の草花や苗木が崩れることがあります。")
      }
    }
  }

  internal companion object {
    const val MAX_SEED = 10_000_000
    private const val TARGET_RANGE = 100
    private const val PROTECTION_CHECKS_PER_TICK = 128

    /** 入力が正しくない場合は、表示用の文を持つ IllegalArgumentException を投げる。 */
    fun parse(args: List<String>): TreeRequest {
      require(args.size <= 2) { "引数が多すぎます。種類と seed だけを指定してください。" }
      val species =
          requireNotNull(TreeSpecies.find(args[0])) {
            "種類は ${TreeSpecies.entries.joinToString(" / ") { it.id }} から選んでください。"
          }
      val raw = args.getOrNull(1)?.takeUnless { ArgSuggest.isPlaceholder(it) }
      val seed =
          if (raw == null) Random.nextInt(0, MAX_SEED + 1)
          else
              requireNotNull(raw.toIntOrNull()?.takeIf { it in 0..MAX_SEED }) {
                "seed は 0 から $MAX_SEED までの整数で指定してください。"
              }
      return TreeRequest(species, seed)
    }

    private fun canReplace(block: Block): Boolean = !block.isLiquid && block.isReplaceable
  }
}
