package plotinium.ae2tidy.test;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.core.definitions.AEItems;
import net.minecraft.gametest.framework.GameTest;
import java.util.List;
import java.util.function.Consumer;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import plotinium.ae2tidy.Ae2Tidy;
import plotinium.ae2tidy.menu.InventoryBusMenu;
import plotinium.ae2tidy.menu.MemoryPayloads;
import static plotinium.ae2tidy.menu.MemoryPayloads.KeyAction.Kind.*;
import plotinium.ae2tidy.part.BusMemory;
import plotinium.ae2tidy.part.ForgetMode;

/** The screen's messages: the server checks the sender, the menu and the data. Uses mock players. */
@GameTestHolder(Ae2Tidy.ID)
@PrefixGameTestTemplate(false)
public final class MenuPlayerTests {
    private static final AEItemKey STONE = Rig.key(Items.STONE);
    private static final AEItemKey DIRT = Rig.key(Items.DIRT);
    private static final AEItemKey SAND = Rig.key(Items.SAND);
    private static final AEItemKey GRAVEL = Rig.key(Items.GRAVEL);

    /**
     * Opens the menu on the server only, for the length of one test step: a mock player's connection refuses mod
     * payloads, which the menu sends when the player ticks. The synchronised state is read with
     * {@link InventoryBusMenu#readHost()}.
     */
    private static void withMenu(ServerPlayer player, Rig r, Consumer<InventoryBusMenu> step) {
        var menu = new InventoryBusMenu(InventoryBusMenu.TYPE, 7, player.getInventory(), r.bus);
        player.containerMenu = menu;
        try {
            step.accept(menu);
        } finally {
            player.containerMenu = player.inventoryMenu;
        }
    }

    @GameTest(template = "empty")
    public static void memoryListIsSplitInParts(GameTestHelper h) {
        var reg = h.getLevel().registryAccess();
        var views = List.of(new BusMemory.View(STONE, true), new BusMemory.View(DIRT, false),
                new BusMemory.View(SAND, true));
        var one = MemoryPayloads.MemoryList.split(3, views, reg, 1 << 20);
        h.assertValueEqual(one.size(), 1, "parts of a small list");
        h.assertTrue(one.get(0).first() && one.get(0).last(), "a single part is first and last");
        h.assertValueEqual(one.get(0).entries(), views, "entries");
        var three = MemoryPayloads.MemoryList.split(3, views, reg, BusMemory.sizeOf(STONE, reg) + 1);
        h.assertTrue(three.size() >= 2, "a large list was not split");
        h.assertTrue(three.get(0).first() && !three.get(0).last(), "first part");
        h.assertTrue(!three.get(three.size() - 1).first() && three.get(three.size() - 1).last(), "last part");
        var all = new java.util.ArrayList<BusMemory.View>();
        three.forEach(p -> all.addAll(p.entries()));
        h.assertValueEqual(all, views, "entries across the parts");
        var empty = MemoryPayloads.MemoryList.split(3, List.of(), reg, 1);
        h.assertTrue(empty.size() == 1 && empty.get(0).first() && empty.get(0).last(), "an empty list");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void keyActionsNeedTheSendersOpenMenu(GameTestHelper h) {
        var r = Rig.create(h);
        var player = h.makeMockServerPlayerInLevel();
        var other = h.makeMockServerPlayerInLevel();
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> withMenu(player, r, menu -> {
                    int id = menu.containerId;
                    MemoryPayloads.handleKeyAction(player, new MemoryPayloads.KeyAction(id + 1, ADD, SAND));
                    MemoryPayloads.handleKeyAction(other, new MemoryPayloads.KeyAction(id, ADD, GRAVEL));
                    MemoryPayloads.handleKeyAction(player, new MemoryPayloads.KeyAction(id, ADD, null));
                    MemoryPayloads.handleKeyAction(player, new MemoryPayloads.KeyAction(id, ADD, DIRT));
                    h.assertTrue(r.bus.getMemory().contains(DIRT), "the open menu could not add dirt");
                    h.assertFalse(r.bus.getMemory().contains(SAND), "added through another menu id");
                    h.assertFalse(r.bus.getMemory().contains(GRAVEL), "added by a player without the menu");
                    h.assertValueEqual(r.bus.getMemory().size(), 1, "entries");

                    MemoryPayloads.handleKeyAction(player, new MemoryPayloads.KeyAction(id, REMOVE, DIRT));
                    h.assertFalse(r.bus.getMemory().contains(DIRT), "dirt not removed");
                    player.closeContainer();
                    MemoryPayloads.handleKeyAction(player, new MemoryPayloads.KeyAction(id, ADD, STONE));
                    h.assertFalse(r.bus.getMemory().contains(STONE), "added after the menu closed");
                }))
                .thenSucceed();
    }

    /** The menu slot that shows this slot of the player's inventory. */
    private static int playerSlot(InventoryBusMenu menu, ServerPlayer player, int inventorySlot) {
        for (var slot : menu.slots) {
            if (slot.container == player.getInventory() && slot.getContainerSlot() == inventorySlot) {
                return slot.index;
            }
        }
        throw new IllegalStateException("no menu slot for inventory slot " + inventorySlot);
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void shiftClickFollowsTheOpenTab(GameTestHelper h) {
        var r = Rig.create(h);
        var player = h.makeMockServerPlayerInLevel();
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> withMenu(player, r, menu -> {
                    var inventory = player.getInventory();
                    inventory.setItem(9, new ItemStack(Items.SAND, 5));
                    menu.quickMoveStack(player, playerSlot(menu, player, 9));
                    h.assertTrue(r.bus.getConfig().getKey(0) == null, "shift-click on the accepted tab excluded sand");
                    h.assertTrue(r.bus.getMemory().contains(SAND), "shift-click on the accepted tab did not add sand");
                    h.assertValueEqual(inventory.getItem(9).getCount(), 5, "sand left the inventory");

                    inventory.setItem(10, AEItems.CAPACITY_CARD.stack());
                    menu.quickMoveStack(player, playerSlot(menu, player, 10));
                    h.assertValueEqual(r.bus.getUpgrades().getInstalledUpgrades(AEItems.CAPACITY_CARD), 1,
                            "a shift-clicked card did not go to the upgrade slots");

                    menu.showExcluded(true);
                    inventory.setItem(11, new ItemStack(Items.GRAVEL));
                    try {
                        menu.quickMoveStack(player, playerSlot(menu, player, 11));
                    } catch (UnsupportedOperationException e) {
                        // AE2 syncs the slot it filled at once, which a mock player's connection refuses.
                    }
                    h.assertValueEqual(r.bus.getConfig().getKey(0), GRAVEL, "shift-click on the excluded tab");

                    menu.showExcluded(false);
                    r.bus.setForgetMode(ForgetMode.AFTER_TIME);
                    inventory.setItem(12, new ItemStack(Items.STONE));
                    menu.quickMoveStack(player, playerSlot(menu, player, 12));
                    h.assertFalse(r.bus.getMemory().contains(STONE), "shift-click added while forgetting");
                    h.assertTrue(r.bus.getConfig().getKey(1) == null, "shift-click while forgetting excluded stone");
                }))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void menuActionsAndSyncedState(GameTestHelper h) {
        var r = Rig.create(h);
        var player = h.makeMockServerPlayerInLevel();
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    r.putInChest(new ItemStack(Items.STONE, 3));
                    r.bus.getUpgrades().addItems(AEItems.CAPACITY_CARD.stack());
                    r.bus.getConfig().setStack(20, new GenericStack(STONE, 1));
                    r.bus.getConfig().setStack(30, new GenericStack(STONE, 1));
                })
                .thenWaitUntil(() -> h.assertValueEqual(r.bus.getAmountInChest(STONE), 3L, "stone not seen"))
                .thenExecute(() -> withMenu(player, r, menu -> {
                    menu.readHost();
                    h.assertValueEqual(menu.getExcludedCount(20), 3L, "excluded stone counted");
                    h.assertValueEqual(menu.getExcludedCount(30), 0L, "slot past the capacity cards counted");
                    h.assertTrue(menu.getConnectedTo() != null, "not connected");
                    h.assertValueEqual(menu.getMaxEntries(), 2000, "cap");
                    h.assertValueEqual(menu.getStoredCount(STONE), -1L, "a count before any hover");
                    MemoryPayloads.handleKeyAction(player, new MemoryPayloads.KeyAction(menu.containerId, HOVER, STONE));
                    menu.readHost();
                    h.assertValueEqual(menu.getStoredCount(STONE), 3L, "stone pointed at");
                    h.assertValueEqual(menu.getStoredCount(DIRT), -1L, "a count for a key not pointed at");
                    menu.addEntry(SAND);
                    h.assertTrue(r.bus.getMemory().contains(SAND), "sand not added");
                    menu.readHost();
                    h.assertValueEqual(menu.getAbsentCount(), 1, "absent entries");

                    menu.setForgetDelay(31);
                    h.assertValueEqual(r.bus.getMemory().delaySeconds(), 300, "an invalid delay was set");
                    menu.setForgetDelay(60);
                    h.assertValueEqual(r.bus.getMemory().delaySeconds(), 60, "delay");
                    menu.setForgetMode(ForgetMode.IMMEDIATELY);
                    h.assertValueEqual(r.bus.getMemory().mode(), ForgetMode.NEVER, "switched without confirmation");
                    menu.setForgetMode(ForgetMode.AFTER_TIME);
                    menu.readHost();
                    h.assertValueEqual(menu.getForgetMode(), ForgetMode.AFTER_TIME, "synced mode");
                    h.assertValueEqual(menu.getForgetDelaySeconds(), 60, "synced delay");
                    menu.confirmForgetImmediately();
                    h.assertFalse(r.bus.getMemory().contains(SAND), "confirming kept sand");
                }))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void memoryCardTooHeavyKeepsTheRest(GameTestHelper h) {
        var r = Rig.create(h);
        var player = h.makeMockServerPlayerInLevel();
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    var name = "x".repeat(300);
                    for (int i = 0; i < 300; i++) {
                        var stack = new ItemStack(Items.STONE);
                        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                                net.minecraft.network.chat.Component.literal(name + i));
                        r.bus.addEntry(AEItemKey.of(stack));
                    }
                    r.bus.getConfig().setStack(0, new GenericStack(GRAVEL, 1));
                    var card = AEItems.MEMORY_CARD.stack();
                    player.setItemInHand(InteractionHand.MAIN_HAND, card);
                    player.setShiftKeyDown(true);
                    h.assertTrue(r.bus.onUseItemOn(card, player, InteractionHand.MAIN_HAND, Vec3.ZERO), "not used");
                    var saved = card.get(Ae2Tidy.EXPORTED_MEMORY.get());
                    h.assertTrue(saved != null && !saved.contains("entries"), "the heavy memory went on the card");
                    h.assertTrue(saved.contains("excluded"), "no exclusions on the card");
                })
                .thenSucceed();
    }
}
