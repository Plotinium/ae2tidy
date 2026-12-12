package plotinium.ae2tidy.client;

import appeng.client.gui.me.common.ClientReadOnlySlot;
import java.util.function.IntFunction;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import plotinium.ae2tidy.part.BusMemory;

/**
 * A cell of the accepted grid: a slot that exists only on the client, like the ones of AE2's terminals, so that
 * highlighting, tooltips and JEI's recipe keys work as on any slot.
 */
class MemorySlot extends ClientReadOnlySlot {

    private final int cell;
    private final IntFunction<BusMemory.View> entries;

    /** @param entries the entry shown by a cell, or null */
    MemorySlot(int cell, IntFunction<BusMemory.View> entries) {
        this.cell = cell;
        this.entries = entries;
    }

    @Nullable
    BusMemory.View entry() {
        return entries.apply(cell);
    }

    @Override
    public ItemStack getItem() {
        var entry = entry();
        return entry == null ? ItemStack.EMPTY : entry.key().wrapForDisplayOrFilter();
    }

    @Override
    public boolean hasItem() {
        return entry() != null;
    }
}
