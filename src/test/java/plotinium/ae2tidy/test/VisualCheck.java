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
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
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
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;
import plotinium.ae2tidy.Ae2Tidy;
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
    private static int boot, t;
    private static InventoryBusPart bus;
    private static BlockPos chestPos;
    private static int[] jeiFrom;
    private static ItemStack jeiItem = ItemStack.EMPTY;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("ae2tidy.visual")) return;
        Minecraft mc = Minecraft.getInstance();
        // An inactive window never grabs the real mouse, whose clip is shared across desktops.
        mc.setWindowActive(false);
        if (mc.level == null) {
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
        if (t == 60) server(mc, VisualCheck::build);
        if (t == 100) shot(mc, "01_world");
        if (t == 105) server(mc, player -> bus.onUseWithoutItem(player, Vec3.ZERO));
        if (t < 140) return;
        if (t > 700) {
            check("the run finished in time", false);
            finish(mc);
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
            server(mc, player -> take(player, Items.IRON_INGOT));
        }
        if (t == 220) {
            shot(mc, "03_absent");
            check("two entries are absent, got " + menu.getAbsentCount(), menu.getAbsentCount() == 2);
            clickEntry(screen, AEItemKey.of(Items.APPLE));
        }
        if (t == 224) {
            shot(mc, "04_selected");
            int i = index(menu, AEItemKey.of(Items.APPLE));
            move(mc, screen.getGuiLeft() + 17 + i % 8 * 18, screen.getGuiTop() + 38 + i / 8 * 18);
        }
        if (t == 228) {
            shot(mc, "05_tooltip");
            move(mc, 0, 0);
            click(screen, 55, 146);
        }
        if (t == 245) {
            check("after a time, got " + menu.getForgetMode(), menu.getForgetMode() == ForgetMode.AFTER_TIME);
            shot(mc, "06_after_time");
            click(screen, 55, 146);
        }
        if (t == 249) {
            shot(mc, "07_confirm");
            click(screen, 124, 98); // cancel
        }
        if (t == 260) {
            check("cancel kept the mode", menu.getForgetMode() == ForgetMode.AFTER_TIME);
            click(screen, 55, 146);
        }
        if (t == 263) click(screen, 52, 98); // forget
        if (t == 285) {
            check("forget at once removed the absent ones, got " + menu.getMemoryEntries(),
                    menu.getForgetMode() == ForgetMode.IMMEDIATELY && menu.getMemoryEntries().size() == 3);
            shot(mc, "08_at_once");
            click(screen, 17, 130); // the greyed out "+"
        }
        if (t == 287) shot(mc, "09_refused");
        if (t == 300) click(screen, 55, 146);
        if (t == 320) {
            check("back to never", menu.getForgetMode() == ForgetMode.NEVER);
            click(screen, 108, 9);
        }
        if (t == 325) {
            shot(mc, "10_excluded");
            var slot = menu.getSlots(appeng.menu.SlotSemantics.CONFIG).getFirst();
            move(mc, screen.getGuiLeft() + slot.x + 8, screen.getGuiTop() + slot.y + 8);
        }
        if (t == 330) {
            shot(mc, "11_excluded_tooltip");
            check("the excluded count is 5, got " + menu.getExcludedCount(0), menu.getExcludedCount(0) == 5);
            move(mc, 0, 0);
            click(screen, 40, 9);
            mc.options.languageCode = "it_it";
            mc.getLanguageManager().setSelected("it_it");
            mc.reloadResourcePacks();
        }
        if (t == 460) {
            shot(mc, "12_accepted_it");
            click(screen, 55, 146);
        }
        if (t == 475) {
            shot(mc, "13_after_time_it");
            click(screen, 55, 146); // nothing is absent: straight to at once
        }
        if (t == 490) shot(mc, "14_at_once_it");
        if (t == 495) click(screen, 55, 146);
        // A real drag from JEI's list into the accepted grid.
        if (t == 520) {
            var runtime = Ae2TidyJeiPlugin.runtime;
            check("JEI runs", runtime != null);
            var window = mc.getWindow();
            for (int x = window.getGuiScaledWidth() - 10; x > screen.getGuiLeft() + 200 && jeiFrom == null; x -= 6) {
                for (int y = 30; y < window.getGuiScaledHeight() - 30 && jeiFrom == null; y += 6) {
                    move(mc, x, y);
                    var under = runtime == null ? null
                            : runtime.getIngredientListOverlay().getIngredientUnderMouse(VanillaTypes.ITEM_STACK);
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
        if (t == 580) finish(mc);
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
        if (i >= 0) click(screen, 17 + i % 8 * 18, 38 + i / 8 * 18);
    }

    private static void click(AbstractContainerScreen<?> screen, int x, int y) {
        screen.mouseClicked(screen.getGuiLeft() + x, screen.getGuiTop() + y, 0);
        screen.mouseReleased(screen.getGuiLeft() + x, screen.getGuiTop() + y, 0);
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

    private static void check(String what, boolean passed) {
        LOGGER.info("visual check: {} {}", passed ? "passed" : "FAILED", what);
        ok &= passed;
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), c -> { });
    }
}
