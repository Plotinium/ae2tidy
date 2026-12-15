package plotinium.ae2tidy.test;

import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.util.AEColor;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEParts;
import mezz.jei.api.constants.VanillaTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;
import plotinium.ae2tidy.Ae2Tidy;
import plotinium.ae2tidy.client.ConfirmForgetScreen;
import plotinium.ae2tidy.client.InventoryBusScreen;
import plotinium.ae2tidy.client.jei.Ae2TidyJeiPlugin;
import plotinium.ae2tidy.menu.InventoryBusMenu;
import plotinium.ae2tidy.part.ForgetMode;
import plotinium.ae2tidy.part.InventoryBusPart;

/**
 * Runs only in the visual client: builds a bus on a chest, goes through its screen, saves screenshots and quits.
 * Look at the screenshots; the log line "visual check: ok" only says that the checks in here held.
 */
@EventBusSubscriber(modid = Ae2Tidy.ID, value = Dist.CLIENT)
public final class VisualCheck {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static boolean ok = true;
    private static int boot, t, guideAt;
    private static InventoryBusPart bus;
    private static BlockPos chestPos;
    private static int[] jeiFrom;
    private static ItemStack jeiItem = ItemStack.EMPTY;
    private static java.util.List<plotinium.ae2tidy.part.BusMemory.View> before = java.util.List.of();

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("ae2tidy.visual")) return;
        Minecraft mc = Minecraft.getInstance();
        // An inactive window never grabs the real mouse, whose clip is shared across desktops.
        mc.setWindowActive(false);
        if (mc.level == null) {
            if (t > 0) {
                check("the world is still open at tick " + t, false);
                finish(mc);
                return;
            }
            if (++boot == 60) {
                mc.createWorldOpenFlows().createFreshLevel("smoke" + System.currentTimeMillis(),
                        new LevelSettings("smoke", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                                new GameRules(), WorldDataConfiguration.DEFAULT),
                        new WorldOptions(1, false, false),
                        r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                                .createWorldDimensions(),
                        mc.screen);
            }
            return;
        }
        if (mc.player == null) return;
        t++;
        // The system trims a window with a frame to the size of the screen: without one it gets all of 1920x1080.
        if (t == 1 && Boolean.getBoolean("ae2tidy.gallery")) {
            GLFW.glfwSetWindowAttrib(mc.getWindow().getWindow(), GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);
            GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1920, 1080);
        }
        if (t == 60) {
            mc.options.hideGui = Boolean.getBoolean("ae2tidy.gallery");
            server(mc, VisualCheck::build);
        }
        if (t == 100) shot(mc, "01_world");
        if (t == 102) mc.options.hideGui = false;
        if (t == 105) server(mc, player -> bus.onUseWithoutItem(player, Vec3.ZERO));
        if (t < 140) return;
        if (t > 640) {
            if (guideAt > 0) guide(mc);
            else if (PatternVisualCheck.tick(mc)) guideAt = t;
            else if (t > 2000) {
                check("the pattern part finished in time", false);
                finish(mc);
            }
            return;
        }
        if (t > 700) {
            check("the run finished in time", false);
            finish(mc);
            return;
        }
        // The confirmation is a sub screen on the same menu.
        if (mc.screen instanceof ConfirmForgetScreen confirm) {
            if (t == 249) {
                shot(mc, "07_confirm");
                press(confirm, "gui.ae2tidy.confirm.cancel");
            }
            if (t == 263) press(confirm, "gui.ae2tidy.confirm.forget");
            return;
        }
        if (!(mc.screen instanceof InventoryBusScreen screen)) {
            check("the bus screen is open at tick " + t, false);
            finish(mc);
            return;
        }
        var menu = screen.getMenu();

        if (t == 140) {
            shot(mc, "02_accepted");
            check("learned what is in the chest, got " + menu.getMemoryEntries(), menu.getMemoryEntries().size() == 4);
            menu.addEntry(AEItemKey.of(Items.APPLE));
            menu.addEntry(AEItemKey.of(Items.BOOK)); // absent too, right after the apple
            server(mc, player -> {
                take(player, Items.IRON_INGOT);
                player.getInventory().setItem(9, new ItemStack(Items.SAND, 16));
                player.getInventory().setItem(10, new ItemStack(Items.CLAY_BALL, 4));
            });
        }
        if (t == 220) {
            shot(mc, "03_absent");
            check("three entries are absent, got " + menu.getAbsentCount(), menu.getAbsentCount() == 3);
            // Empty hand: the cobblestone in the chest stays, the absent apple goes.
            before = menu.getMemoryEntries();
            clickEntry(screen, AEItemKey.of(Items.COBBLESTONE));
        }
        if (t == 224) {
            // Removed, it would come back at the end of the list.
            check("a click kept the cobblestone in the chest", menu.getMemoryEntries().equals(before));
            clickEntry(screen, AEItemKey.of(Items.APPLE));
        }
        // A second click on the same cell, after the book has slid into it: the other half of a double click.
        if (t == 227) clickEntry(screen, AEItemKey.of(Items.BOOK));
        if (t == 232) {
            check("a double click took only the apple", index(menu, AEItemKey.of(Items.BOOK)) >= 0);
            menu.removeEntry(AEItemKey.of(Items.BOOK));
        }
        if (t == 228) {
            check("a click removed the absent apple", index(menu, AEItemKey.of(Items.APPLE)) < 0);
            moveToCell(mc, screen, index(menu, AEItemKey.of(Items.COBBLESTONE)));
        }
        if (t == 234) {
            shot(mc, "05_tooltip");
            check("the tooltip counts 64 cobblestone, got " + menu.getStoredCount(AEItemKey.of(Items.COBBLESTONE)),
                    menu.getStoredCount(AEItemKey.of(Items.COBBLESTONE)) == 64);
            move(mc, 0, 0);
            press(screen, "gui.ae2tidy.forget.never");
        }
        if (t == 245) {
            check("after a time, got " + menu.getForgetMode(), menu.getForgetMode() == ForgetMode.AFTER_TIME);
            shot(mc, "06_after_time");
            shiftClick(mc, menu, 10);
            press(screen, "gui.ae2tidy.forget.after_time");
        }
        if (t == 249) check("switching to at once asks first", false);
        if (t == 260) {
            check("cancel kept the mode", menu.getForgetMode() == ForgetMode.AFTER_TIME);
            // Forgotten only after five minutes, had it been added.
            check("a shift-click added nothing while forgetting", index(menu, AEItemKey.of(Items.CLAY_BALL)) < 0);
            press(screen, "gui.ae2tidy.forget.after_time");
        }
        if (t == 285) {
            check("forget at once removed the absent ones, got " + menu.getMemoryEntries(),
                    menu.getForgetMode() == ForgetMode.IMMEDIATELY && menu.getMemoryEntries().size() == 3);
            shot(mc, "08_at_once");
            check("JEI has no target on the grid while forgetting", screen.gridArea().getWidth() == 0);
            moveToCell(mc, screen, 5);
        }
        if (t == 292) {
            shot(mc, "09_forget_hint");
            move(mc, 0, 0);
        }
        if (t == 300) press(screen, "gui.ae2tidy.forget.immediately");
        if (t == 320) {
            check("back to never", menu.getForgetMode() == ForgetMode.NEVER);
            shiftClick(mc, menu, 9);
        }
        if (t == 326) {
            check("a shift-click on the accepted tab added sand", index(menu, AEItemKey.of(Items.SAND)) >= 0);
            check("a shift-click on the accepted tab left the excluded slot empty", !config(menu, 1).hasItem());
            clickEntry(screen, AEItemKey.of(Items.SAND));
        }
        if (t == 330) {
            check("a click removed the absent sand", index(menu, AEItemKey.of(Items.SAND)) < 0);
            press(screen, "gui.ae2tidy.tab.excluded");
            shiftClick(mc, menu, 10);
        }
        if (t == 336) {
            shot(mc, "10_excluded");
            check("a shift-click on the excluded tab filled a slot", config(menu, 1).getItem().is(Items.CLAY_BALL));
            var slot = config(menu, 0);
            move(mc, screen.getGuiLeft() + slot.x + 8, screen.getGuiTop() + slot.y + 8);
        }
        if (t == 341) {
            shot(mc, "11_excluded_tooltip");
            check("the excluded count is 5, got " + menu.getExcludedCount(0), menu.getExcludedCount(0) == 5);
            move(mc, 0, 0);
            press(screen, "gui.ae2tidy.tab.accepted");
            // The pictures of the page stay in English.
            if (!Boolean.getBoolean("ae2tidy.gallery")) {
                mc.options.languageCode = "it_it";
                mc.getLanguageManager().setSelected("it_it");
                mc.reloadResourcePacks();
            }
        }
        if (t == 460) {
            shot(mc, "12_accepted_it");
            press(screen, "gui.ae2tidy.forget.never");
        }
        if (t == 475) {
            shot(mc, "13_after_time_it");
            press(screen, "gui.ae2tidy.forget.after_time"); // nothing is absent: straight to at once
        }
        if (t == 490) shot(mc, "14_at_once_it");
        if (t == 495) press(screen, "gui.ae2tidy.forget.immediately");
        // A real drag from JEI's list into the accepted grid.
        if (t == 520 && ModList.get().isLoaded("jei")) {
            check("JEI runs", Jei.runs());
            var window = mc.getWindow();
            for (int x = window.getGuiScaledWidth() - 10; x > screen.getGuiLeft() + 200 && jeiFrom == null; x -= 6) {
                for (int y = 30; y < window.getGuiScaledHeight() - 30 && jeiFrom == null; y += 6) {
                    move(mc, x, y);
                    var under = Jei.underMouse();
                    if (under != null && !under.isEmpty()
                            && index(menu, AEItemKey.of(under)) < 0) {
                        jeiFrom = new int[] { x, y };
                        jeiItem = under.copy();
                    }
                }
            }
            check("found an item in JEI's list", jeiFrom != null);
        }
        if (jeiFrom != null) {
            if (t == 522) move(mc, jeiFrom[0], jeiFrom[1]);
            if (t == 524) button(mc, GLFW.GLFW_PRESS);
            int tx = screen.getGuiLeft() + 100, ty = screen.getGuiTop() + 90;
            if (t >= 526 && t <= 530) {
                move(mc, jeiFrom[0] + (tx - jeiFrom[0]) * (t - 525) / 5, jeiFrom[1] + (ty - jeiFrom[1]) * (t - 525) / 5);
            }
            if (t == 532) shot(mc, "15_jei_drag");
            if (t == 534) button(mc, GLFW.GLFW_RELEASE);
            if (t == 560) {
                check("a drag from JEI added " + jeiItem, index(menu, AEItemKey.of(jeiItem)) >= 0);
                shot(mc, "16_jei_dropped");
            }
        }
        // Excluded slots are AE2's own: dragging into them is AE2 JEI Integration's job, loaded on request.
        if (t == 565 && ModList.get().isLoaded("ae2jeiintegration")) press(screen, "gui.ae2tidy.tab.excluded");
        if (jeiFrom != null && ModList.get().isLoaded("ae2jeiintegration")) {
            var slot = config(menu, 2);
            int tx = screen.getGuiLeft() + slot.x + 8, ty = screen.getGuiTop() + slot.y + 8;
            if (t == 570) move(mc, jeiFrom[0], jeiFrom[1]);
            if (t == 572) button(mc, GLFW.GLFW_PRESS);
            if (t >= 574 && t <= 578) {
                move(mc, jeiFrom[0] + (tx - jeiFrom[0]) * (t - 573) / 5, jeiFrom[1] + (ty - jeiFrom[1]) * (t - 573) / 5);
            }
            if (t == 580) shot(mc, "17_jei_excluded_drag");
            if (t == 582) button(mc, GLFW.GLFW_RELEASE);
            if (t == 600) {
                check("a drag from JEI filled an excluded slot, got " + slot.getItem(), slot.getItem().is(jeiItem.getItem()));
                shot(mc, "18_jei_excluded");
            }
        }
        // More entries than the grid shows, scrolled by two rows with the wheel.
        if (t == 605) {
            server(mc, player -> BuiltInRegistries.ITEM.stream().skip(1).limit(80)
                    .forEach(item -> bus.addEntry(AEItemKey.of(item))));
            press(screen, "gui.ae2tidy.tab.accepted");
        }
        if (t == 625) {
            check("more than 63 entries, got " + menu.getMemoryEntries().size(), menu.getMemoryEntries().size() > 63);
            int x = screen.getGuiLeft() + 80, y = screen.getGuiTop() + 80;
            screen.mouseScrolled(x, y, 0, -1);
            screen.mouseScrolled(x, y, 0, -1);
        }
        if (t == 630) {
            shot(mc, "19_scrolled");
            var first = menu.slots.stream().filter(s -> s.getClass().getSimpleName().equals("MemorySlot")).findFirst();
            var expected = menu.getMemoryEntries().get(18).key();
            check("the wheel scrolled two rows", first.isPresent()
                    && AEItemKey.of(first.get().getItem()) != null && AEItemKey.of(first.get().getItem()).equals(expected));
        }
    }

    /** Apart, so that this class loads without JEI. */
    private static final class Jei {
        static boolean runs() {
            return Ae2TidyJeiPlugin.runtime != null;
        }

        @javax.annotation.Nullable
        static ItemStack underMouse() {
            var runtime = Ae2TidyJeiPlugin.runtime;
            return runtime == null ? null
                    : runtime.getIngredientListOverlay().getIngredientUnderMouse(VanillaTypes.ITEM_STACK);
        }
    }

    /** Both pages in AE2's guide, and the bus item leading to its own (that is what holding G uses). */
    private static void guide(Minecraft mc) {
        var id = appeng.core.AppEng.makeId("guide");
        var page = Ae2Tidy.id("inventory-bus.md");
        if (t == guideAt + 1) {
            var found = guideme.Guides.getById(id).getIndex(guideme.indices.ItemIndex.class)
                    .get(Ae2Tidy.id("inventory_bus"));
            check("the bus item leads to its guide page, got " + found, found != null && found.pageId().equals(page));
            guideme.GuidesCommon.openGuide(mc.player, id, guideme.PageAnchor.page(page));
        }
        if (t == guideAt + 20) {
            shot(mc, "30_guide_bus");
            guideme.GuidesCommon.openGuide(mc.player, id, guideme.PageAnchor.page(Ae2Tidy.id("pattern-terminals.md")));
        }
        if (t == guideAt + 40) {
            shot(mc, "31_guide_patterns");
            finish(mc);
        }
    }

    private static void finish(Minecraft mc) {
        LOGGER.info("visual check: {}", ok ? "ok" : "failed");
        t = Integer.MIN_VALUE / 2;
        mc.stop();
    }

    private static void server(Minecraft mc, java.util.function.Consumer<ServerPlayer> action) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> action.accept(server.getPlayerList().getPlayers().getFirst()));
    }

    /** Energy cell, cable with the bus, chest: a row in front of the player, the bus facing east. */
    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        BlockPos cable = player.blockPosition().offset(0, 0, 3);
        chestPos = cable.east();
        if (Boolean.getBoolean("ae2tidy.gallery")) stage(level, cable);
        level.setBlockAndUpdate(cable.west(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
        var chest = (ChestBlockEntity) level.getBlockEntity(chestPos);
        chest.setItem(0, new ItemStack(Items.COBBLESTONE, 64));
        chest.setItem(1, new ItemStack(Items.IRON_INGOT, 12));
        var pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
        pickaxe.setDamageValue(400);
        chest.setItem(2, pickaxe);
        chest.setItem(3, new ItemStack(Items.REDSTONE, 3));
        chest.setItem(4, new ItemStack(Items.DIRT, 5));
        PartHelper.setPart(level, cable, null, null, AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT));
        bus = PartHelper.setPart(level, cable, Direction.EAST, null, Ae2Tidy.INVENTORY_BUS.get());
        bus.getConfig().setStack(0, new GenericStack(AEItemKey.of(Items.DIRT), 1));
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(cable));
    }

    /** A floor and a back wall behind the bus, at noon, so that the picture has no empty horizon. */
    private static void stage(net.minecraft.server.level.ServerLevel level, BlockPos cable) {
        level.setDayTime(6000);
        for (int x = -8; x <= 8; x++) {
            for (int z = -4; z <= 2; z++) level.setBlockAndUpdate(cable.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState());
            for (int y = -1; y <= 6; y++) level.setBlockAndUpdate(cable.offset(x, y, 3), Blocks.DEEPSLATE_TILES.defaultBlockState());
        }
    }

    private static void take(ServerPlayer player, Item item) {
        var chest = (ChestBlockEntity) player.serverLevel().getBlockEntity(chestPos);
        for (int i = 0; i < chest.getContainerSize(); i++) {
            if (chest.getItem(i).is(item)) chest.setItem(i, ItemStack.EMPTY);
        }
        chest.setChanged();
    }

    private static int index(InventoryBusMenu menu, AEItemKey key) {
        var entries = menu.getMemoryEntries();
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).key().equals(key)) return i;
        }
        return -1;
    }

    private static void clickEntry(InventoryBusScreen screen, AEItemKey key) {
        int i = index(screen.getMenu(), key);
        check("the entry to click exists: " + key, i >= 0);
        if (i >= 0) click(screen, 16 + i % 9 * 18, 37 + i / 9 * 18);
    }

    private static void moveToCell(Minecraft mc, InventoryBusScreen screen, int i) {
        move(mc, screen.getGuiLeft() + 16 + i % 9 * 18, screen.getGuiTop() + 37 + i / 9 * 18);
    }

    private static net.minecraft.world.inventory.Slot config(InventoryBusMenu menu, int i) {
        return menu.getSlots(appeng.menu.SlotSemantics.CONFIG).get(i);
    }

    /** A shift-click on a slot of the player's inventory, sent to the server as the game sends it. */
    private static void shiftClick(Minecraft mc, InventoryBusMenu menu, int inventorySlot) {
        for (var slot : menu.slots) {
            if (slot.container == mc.player.getInventory() && slot.getContainerSlot() == inventorySlot) {
                mc.gameMode.handleInventoryMouseClick(menu.containerId, slot.index, 0,
                        net.minecraft.world.inventory.ClickType.QUICK_MOVE, mc.player);
                return;
            }
        }
        check("a menu slot for inventory slot " + inventorySlot, false);
    }

    private static void click(AbstractContainerScreen<?> screen, int x, int y) {
        screen.mouseClicked(screen.getGuiLeft() + x, screen.getGuiTop() + y, 0);
        screen.mouseReleased(screen.getGuiLeft() + x, screen.getGuiTop() + y, 0);
    }

    @javax.annotation.Nullable
    private static AbstractWidget widget(AbstractContainerScreen<?> screen, String key) {
        for (var child : screen.children()) {
            if (child instanceof AbstractWidget widget && widget.visible
                    && widget.getMessage().getContents() instanceof TranslatableContents text && text.getKey().equals(key)) {
                return widget;
            }
        }
        return null;
    }

    /** Clicks the visible button named by this translation key, wherever the toolbar put it. */
    private static void press(AbstractContainerScreen<?> screen, String key) {
        var widget = widget(screen, key);
        if (widget == null) check("a visible button named " + key, false);
        if (widget != null) {
            screen.mouseClicked(widget.getX() + 8, widget.getY() + 8, 0);
            screen.mouseReleased(widget.getX() + 8, widget.getY() + 8, 0);
        }
    }

    /** The mouse as the game gets it from the system: events go to JEI too. */
    private static void move(Minecraft mc, int x, int y) {
        double scale = mc.getWindow().getGuiScale();
        try {
            var method = MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
            method.setAccessible(true);
            method.invoke(mc.mouseHandler, mc.getWindow().getWindow(), x * scale, y * scale);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void button(Minecraft mc, int action) {
        try {
            var method = MouseHandler.class.getDeclaredMethod("onPress", long.class, int.class, int.class, int.class);
            method.setAccessible(true);
            method.invoke(mc.mouseHandler, mc.getWindow().getWindow(), 0, action, 0);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static void check(String what, boolean passed) {
        LOGGER.info("visual check: {} {}", passed ? "passed" : "FAILED", what);
        ok &= passed;
    }

    private static void shot(Minecraft mc, String name) {
        mc.getToasts().clear();
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), c -> { });
    }
}
