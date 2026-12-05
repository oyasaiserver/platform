package io.oyasai.survival.harvest;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PlacedBlocksTest {
    private final PlacedBlocks listener = new PlacedBlocks();
    private final Set<NamespacedKey> marks = new HashSet<>();
    private final Player player = mock(Player.class);
    private final Block block = blockAt(17, -3, -2);

    // Same name as Veinminer's own BlockBreakEvent subclass.
    static final class VeinminerEvent extends BlockBreakEvent {
        VeinminerEvent(Block block, Player player) { super(block, player); }
    }

    private Block blockAt(int x, int y, int z) {
        var container = mock(PersistentDataContainer.class);
        when(container.has(any(NamespacedKey.class))).thenAnswer(call -> marks.contains(call.getArgument(0)));
        doAnswer(call -> marks.add(call.getArgument(0)))
                .when(container).set(any(NamespacedKey.class), eq(PersistentDataType.BOOLEAN), eq(true));
        doAnswer(call -> marks.remove(call.getArgument(0))).when(container).remove(any(NamespacedKey.class));
        var chunk = mock(Chunk.class);
        when(chunk.getPersistentDataContainer()).thenReturn(container);
        var block = mock(Block.class);
        when(block.getChunk()).thenReturn(chunk);
        when(block.getX()).thenReturn(x);
        when(block.getY()).thenReturn(y);
        when(block.getZ()).thenReturn(z);
        return block;
    }

    private void place(Block block) {
        var event = mock(BlockPlaceEvent.class);
        when(event.getBlockPlaced()).thenReturn(block);
        listener.onPlace(event);
    }

    @Test
    void veinmineSkipsPlacedBlockButNotNaturalOne() {
        place(block);
        var placed = new VeinminerEvent(block, player);
        listener.onVeinmine(placed);
        assertTrue(placed.isCancelled());

        var natural = new VeinminerEvent(blockAt(18, -3, -2), player);
        listener.onVeinmine(natural);
        assertFalse(natural.isCancelled());
    }

    @Test
    void playerCanStillBreakPlacedBlockAndMarkIsCleared() {
        place(block);
        var direct = new BlockBreakEvent(block, player);
        listener.onVeinmine(direct);
        assertFalse(direct.isCancelled());

        listener.onBreak(direct);
        assertFalse(PlacedBlocks.isPlaced(block));
    }

    @Test
    void grownTreeIsNatural() {
        place(block);
        var log = mock(BlockState.class);
        when(log.getBlock()).thenReturn(block);
        var grow = mock(StructureGrowEvent.class);
        when(grow.getBlocks()).thenReturn(List.of(log));
        listener.onGrow(grow);
        assertFalse(PlacedBlocks.isPlaced(block));
    }
}
