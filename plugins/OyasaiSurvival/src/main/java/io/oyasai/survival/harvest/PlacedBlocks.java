package io.oyasai.survival.harvest;

import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.persistence.PersistentDataType;

/**
 * Marks player-placed blocks in the chunk's data so Veinminer chains leave them standing.
 * Only blocks placed after this listener existed are marked; pistons do not move the mark.
 * Each mark changes together with a block in the same chunk, which already saves the chunk.
 */
final class PlacedBlocks implements Listener {
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (event instanceof BlockMultiPlaceEvent multi) {
            for (BlockState state : multi.getReplacedBlockStates()) {
                mark(state.getBlock());
            }
        } else {
            mark(event.getBlockPlaced());
        }
    }

    // Veinminer fires its own BlockBreakEvent subclass for every block after the first.
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onVeinmine(BlockBreakEvent event) {
        if (event.getClass().getSimpleName().equals("VeinminerEvent") && isPlaced(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        unmark(event.getBlock());
    }

    // A tree grown from a planted sapling is natural, including its bottom log.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGrow(StructureGrowEvent event) {
        for (BlockState state : event.getBlocks()) {
            unmark(state.getBlock());
        }
    }

    static boolean isPlaced(Block block) {
        return block.getChunk().getPersistentDataContainer().has(key(block));
    }

    private static void mark(Block block) {
        block.getChunk().getPersistentDataContainer().set(key(block), PersistentDataType.BOOLEAN, true);
    }

    private static void unmark(Block block) {
        block.getChunk().getPersistentDataContainer().remove(key(block));
    }

    private static NamespacedKey key(Block block) {
        return new NamespacedKey("oyasaisurvival",
                "placed/" + (block.getX() & 15) + "/" + block.getY() + "/" + (block.getZ() & 15));
    }
}
