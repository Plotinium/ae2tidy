package plotinium.ae2tidy.test;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import appeng.api.util.AEColor;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEParts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import plotinium.ae2tidy.Ae2Tidy;
import plotinium.ae2tidy.part.InventoryBusPart;

/**
 * A small grid in the test structure: a creative energy cell, a cable with the bus, and the chest the bus faces.
 * The rig at column x sits at z 0-2 with the chest at z 2; the "south" rig faces the same chest from z 3-4.
 */
final class Rig {
    final GameTestHelper h;
    final InventoryBusPart bus;
    final BlockPos chestPos;

    private Rig(GameTestHelper h, InventoryBusPart bus, BlockPos chestPos) {
        this.h = h;
        this.bus = bus;
        this.chestPos = chestPos;
    }

    /** Places a chest and a rig facing it from the north, in column 1. */
    static Rig create(GameTestHelper h) {
        return create(h, 1);
    }

    static Rig create(GameTestHelper h, int x) {
        h.setBlock(new BlockPos(x, 1, 2), Blocks.CHEST);
        return place(h, new BlockPos(x, 1, 0), new BlockPos(x, 1, 1), Direction.SOUTH, new BlockPos(x, 1, 2));
    }

    /** A second rig facing the chest of {@code create(h)} from the south. */
    static Rig south(GameTestHelper h) {
        return place(h, new BlockPos(1, 1, 4), new BlockPos(1, 1, 3), Direction.NORTH, new BlockPos(1, 1, 2));
    }

    private static Rig place(GameTestHelper h, BlockPos cell, BlockPos cable, Direction facing, BlockPos chest) {
        h.setBlock(cell, AEBlocks.CREATIVE_ENERGY_CELL.block());
        var pos = h.absolutePos(cable);
        PartHelper.setPart(h.getLevel(), pos, null, null, AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT));
        InventoryBusPart bus = PartHelper.setPart(h.getLevel(), pos, facing, null, Ae2Tidy.INVENTORY_BUS.get());
        if (bus == null) {
            throw new IllegalStateException("the bus was not placed");
        }
        return new Rig(h, bus, chest);
    }

    MEStorage network() {
        var grid = bus.getMainNode().getGrid();
        if (grid == null) {
            throw new IllegalStateException("the bus has no grid yet");
        }
        return grid.getStorageService().getInventory();
    }

    long insert(AEKey key, long amount) {
        return network().insert(key, amount, Actionable.MODULATE, IActionSource.empty());
    }

    long extract(AEKey key, long amount) {
        return network().extract(key, amount, Actionable.MODULATE, IActionSource.empty());
    }

    long visible(AEKey key) {
        return network().getAvailableStacks().get(key);
    }

    ChestBlockEntity chest() {
        return (ChestBlockEntity) h.getBlockEntity(chestPos);
    }

    /** Takes every stack of an item out of the chest, as a hopper would. */
    void takeFromChest(Item item) {
        var chest = chest();
        for (int i = 0; i < chest.getContainerSize(); i++) {
            if (chest.getItem(i).is(item)) {
                chest.setItem(i, ItemStack.EMPTY);
            }
        }
        chest.setChanged();
    }

    /** Puts a stack straight into the chest, as a hopper would. */
    void putInChest(ItemStack stack) {
        var chest = chest();
        for (int i = 0; i < chest.getContainerSize(); i++) {
            if (chest.getItem(i).isEmpty()) {
                chest.setItem(i, stack);
                chest.setChanged();
                return;
            }
        }
        throw new IllegalStateException("the chest is full");
    }

    int countInChest(Item item) {
        var chest = chest();
        int n = 0;
        for (int i = 0; i < chest.getContainerSize(); i++) {
            if (chest.getItem(i).is(item)) {
                n += chest.getItem(i).getCount();
            }
        }
        return n;
    }

    void clearChest() {
        chest().clearContent();
        chest().setChanged();
    }

    static AEItemKey key(Item item) {
        return AEItemKey.of(item);
    }
}
