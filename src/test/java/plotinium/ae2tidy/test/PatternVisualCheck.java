package plotinium.ae2tidy.test;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.parts.IPartItem;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.util.AEColor;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.client.gui.me.patternaccess.PatternSlot;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEParts;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import plotinium.ae2tidy.Ae2Tidy;

/**
 * The second half of the visual check: two pattern providers and each pattern access terminal. The clicks that matter
 * are real ones, checked on the server: the pattern that leaves must be the one that was shown where the mouse was.
 */
final class PatternVisualCheck {
    private static final List<Runnable> STEPS = new ArrayList<>();
    private static int step = -1, wait;
    private static BlockPos cable, first, second;
    private static String prefix;

    private PatternVisualCheck() {
    }

    /** @return true when every step has run */
    static boolean tick(Minecraft mc) {
        if (step < 0) {
            plan(mc);
            step = 0;
        }
        if (wait-- > 0) return false;
        wait = 8;
        if (step == STEPS.size()) return true;
        try {
            STEPS.get(step++).run();
        } catch (RuntimeException e) {
            com.mojang.logging.LogUtils.getLogger().error("visual check: pattern step", e);
            VisualCheck.check("pattern step " + step + " ran: " + e, false);
            return true;
        }
        return false;
    }

    private static void plan(Minecraft mc) {
        STEPS.add(() -> {
            mc.player.closeContainer();
            // At the bus's scale ExtendedAE's terminal has too few rows for the checks below.
            if (Boolean.getBoolean("ae2tidy.gallery")) {
                mc.options.guiScale().set(2);
                mc.resizeDisplay();
            }
            // The searches below are in English; the first half of the check leaves the game in Italian.
            mc.options.languageCode = "en_us";
            mc.getLanguageManager().setSelected("en_us");
            mc.reloadResourcePacks();
            server(mc, player -> {
                var level = player.serverLevel();
                cable = player.blockPosition().offset(0, 0, -3);
                first = cable.east();
                second = cable.west();
                level.setBlockAndUpdate(cable.below(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
                PartHelper.setPart(level, cable, null, null, AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT));
                level.setBlockAndUpdate(first, AEBlocks.PATTERN_PROVIDER.block().defaultBlockState());
                level.setBlockAndUpdate(second, AEBlocks.PATTERN_PROVIDER.block().defaultBlockState());
                fill(player.serverLevel(), first, processing(Items.OAK_PLANKS), broken(), processing(Items.IRON_INGOT));
                fill(player.serverLevel(), second, processing(Items.BIRCH_PLANKS), processing(Items.STICK),
                        processing(Items.OAK_PLANKS));
            });
        });
        for (int i = 0; i < 20; i++) {
            STEPS.add(() -> { });
        }
        terminal(mc, "ae2", () -> AEParts.PATTERN_ACCESS_TERMINAL.asItem());
        if (ModList.get().isLoaded("extendedae")) {
            terminal(mc, "extendedae", () -> BuiltInRegistries.ITEM
                    .get(ResourceLocation.parse("extendedae:ex_pattern_access_part")));
        }
    }

    private static void terminal(Minecraft mc, String name, java.util.function.Supplier<net.minecraft.world.item.Item> item) {
        STEPS.add(() -> {
            prefix = "patterns_" + name + "_";
            mc.player.closeContainer();
            server(mc, player -> {
                var level = player.serverLevel();
                var face = Direction.SOUTH;
                var host = PartHelper.getPartHost(level, cable);
                if (host.getPart(face) != null) host.removePartFromSide(face);
                @SuppressWarnings("unchecked")
                var type = (IPartItem<appeng.parts.AEBasePart>) item.get();
                PartHelper.setPart(level, cable, face, null, type);
            });
        });
        // The client has to know the part, and the network to power it, before its screen can open.
        STEPS.add(() -> { });
        STEPS.add(() -> { });
        STEPS.add(() -> server(mc, player -> ((appeng.parts.AEBasePart) PartHelper.getPartHost(player.serverLevel(), cable)
                .getPart(Direction.SOUTH)).onUseWithoutItem(player, Vec3.ZERO)));
        STEPS.add(() -> { });
        STEPS.add(() -> { });
        STEPS.add(() -> {
            shot(mc, "1_all");
            VisualCheck.check(name + ": every slot is there, got " + shown(mc).size(), shown(mc).size() >= 18);
            search(mc, "planks oak");
        });
        STEPS.add(() -> {
            shot(mc, "2_words");
            VisualCheck.check(name + ": words in any order keep both providers, got " + patterns(mc),
                    patterns(mc).stream().filter("Oak Planks"::equals).count() == 2 && shown(mc).size() >= 18);
            press(mc, "gui.ae2tidy.patterns.exact");
        });
        STEPS.add(() -> {
            shot(mc, "3_exact");
            VisualCheck.check(name + ": the exact view shows only what was found, got " + patterns(mc),
                    patterns(mc).equals(List.of("Oak Planks", "Oak Planks")) && shown(mc).size() == 2);
            search(mc, "stick");
        });
        STEPS.add(() -> {
            VisualCheck.check(name + ": one result, got " + patterns(mc), patterns(mc).equals(List.of("Stick")));
            // The stick is the middle pattern of the second provider: a wrong slot mapping takes another one.
            click(mc, shown(mc).getFirst());
        });
        STEPS.add(() -> {
            var carried = screen(mc).getMenu().getCarried();
            VisualCheck.check(name + ": the click took the pattern shown, got " + text(carried),
                    text(carried).equals("Stick"));
            VisualCheck.check(name + ": the view did not move under the mouse, got " + shown(mc).size(),
                    shown(mc).size() == 1);
            click(mc, shown(mc).getFirst());
        });
        STEPS.add(() -> {
            VisualCheck.check(name + ": the pattern went back, got " + patterns(mc),
                    patterns(mc).equals(List.of("Stick")) && screen(mc).getMenu().getCarried().isEmpty());
            server(mc, player -> player.getInventory().setItem(0, processing(Items.APPLE)));
        });
        // Shift-click in the exact view goes where it goes without it, and shows that it can insert at all.
        STEPS.add(() -> shiftClick(mc));
        STEPS.add(() -> { }); // the server has to answer before "nothing moved" means anything
        STEPS.add(() -> {
            VisualCheck.check(name + ": shift-click inserts from the exact view",
                    mc.player.getInventory().getItem(0).isEmpty());
            search(mc, "");
        });
        STEPS.add(() -> {
            var apple = shown(mc).stream().filter(s -> s.hasItem() && text(s.getItem()).equals("Apple")).findFirst();
            VisualCheck.check(name + ": the shift-clicked pattern is in a provider", apple.isPresent());
            apple.ifPresent(s -> click(mc, s));
        });
        STEPS.add(() -> server(mc, player -> player.containerMenu.setCarried(ItemStack.EMPTY)));
        STEPS.add(() -> {
            VisualCheck.check(name + ": an empty search is the normal view, got " + shown(mc).size(),
                    shown(mc).size() >= 18);
            press(mc, "gui.ae2tidy.patterns.invalid");
        });
        STEPS.add(() -> {
            shot(mc, "4_invalid");
            VisualCheck.check(name + ": only the broken pattern, got " + shown(mc).size(),
                    shown(mc).size() == 1 && patterns(mc).equals(List.of("")));
            server(mc, player -> player.getInventory().setItem(0, processing(Items.APPLE)));
        });
        STEPS.add(() -> shiftClick(mc));
        STEPS.add(() -> { }); // the server has to answer before "nothing moved" means anything
        STEPS.add(() -> {
            VisualCheck.check(name + ": shift-click inserts nothing among the broken ones",
                    !mc.player.getInventory().getItem(0).isEmpty());
            click(mc, shown(mc).getFirst());
        });
        STEPS.add(() -> {
            VisualCheck.check(name + ": back to the normal view with nothing broken, got " + shown(mc).size(),
                    shown(mc).size() >= 18 && widget(mc, "gui.ae2tidy.patterns.invalid") == null);
            // Put the broken pattern back where it was, for the next terminal.
            var empty = shown(mc).stream().filter(s -> !s.hasItem() && s.getContainerSlot() == 1).findFirst();
            VisualCheck.check(name + ": its slot is free", empty.isPresent());
            empty.ifPresent(s -> click(mc, s));
            server(mc, player -> player.getInventory().setItem(0, ItemStack.EMPTY));
        });
        STEPS.add(() -> {
            VisualCheck.check(name + ": the broken button is back",
                    widget(mc, "gui.ae2tidy.patterns.invalid") != null);
        });
        // Both providers hold the same Oak Planks pattern: only the one whose provider also matches is a result.
        STEPS.add(() -> server(mc, player -> ((PatternProviderBlockEntity) player.serverLevel().getBlockEntity(second))
                .setName("Smeltery")));
        STEPS.add(() -> { });
        STEPS.add(() -> {
            press(mc, "gui.ae2tidy.patterns.exact");
            search(mc, "smeltery oak");
        });
        STEPS.add(() -> {
            // All the rows, not only the ones that fit in the window: a heading and one row of results.
            VisualCheck.check(name + ": the same pattern elsewhere is not a result, got " + rows(mc),
                    patterns(mc).equals(List.of("Oak Planks")) && rows(mc).size() == 2);
            press(mc, "gui.ae2tidy.patterns.exact");
            search(mc, "");
            server(mc, player -> unname((PatternProviderBlockEntity) player.serverLevel().getBlockEntity(second)));
        });
        STEPS.add(() -> { });
    }

    private static void unname(PatternProviderBlockEntity provider) {
        try {
            field(provider.getClass(), "customName").set(provider, null);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        provider.saveChanges();
    }

    private static void fill(net.minecraft.server.level.ServerLevel level, BlockPos pos, ItemStack... patterns) {
        var logic = ((PatternProviderBlockEntity) level.getBlockEntity(pos)).getLogic();
        for (int i = 0; i < patterns.length; i++) {
            logic.getPatternInv().setItemDirect(i, patterns[i]);
        }
        logic.updatePatterns();
    }

    private static ItemStack processing(net.minecraft.world.item.Item output) {
        return PatternDetailsHelper.encodeProcessingPattern(
                List.of(new GenericStack(AEItemKey.of(Items.STONE), 1)),
                List.of(new GenericStack(AEItemKey.of(output), 1)));
    }

    /** A crafting pattern of a recipe that does not exist, as after its mod is removed. */
    private static ItemStack broken() {
        CraftingRecipe recipe = new ShapelessRecipe("", CraftingBookCategory.MISC, new ItemStack(Items.DIRT),
                net.minecraft.core.NonNullList.of(net.minecraft.world.item.crafting.Ingredient.EMPTY,
                        net.minecraft.world.item.crafting.Ingredient.of(Blocks.STONE)));
        var inputs = new ItemStack[9];
        java.util.Arrays.fill(inputs, ItemStack.EMPTY);
        inputs[0] = new ItemStack(Items.STONE);
        return PatternDetailsHelper.encodeCraftingPattern(
                new RecipeHolder<>(Ae2Tidy.id("gone"), recipe), inputs, new ItemStack(Items.DIRT), false, false);
    }

    private static AbstractContainerScreen<?> screen(Minecraft mc) {
        if (mc.screen instanceof AbstractContainerScreen<?> screen) return screen;
        throw new IllegalStateException("no terminal open, but " + mc.screen);
    }

    private static List<?> rows(Minecraft mc) {
        try {
            return (List<?>) field(screen(mc).getClass(), "rows").get(screen(mc));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<PatternSlot> shown(Minecraft mc) {
        return screen(mc).getMenu().slots.stream().filter(PatternSlot.class::isInstance).map(PatternSlot.class::cast)
                .toList();
    }

    private static List<String> patterns(Minecraft mc) {
        return shown(mc).stream().filter(Slot::hasItem).map(slot -> text(slot.getItem())).toList();
    }

    /** What a pattern makes; empty for one that no longer works. */
    private static String text(ItemStack stack) {
        var pattern = stack.isEmpty() ? null : PatternDetailsHelper.decodePattern(stack, Minecraft.getInstance().level);
        return pattern == null ? "" : pattern.getOutputs().getFirst().what().getDisplayName().getString();
    }

    private static void search(Minecraft mc, String text) {
        try {
            var field = field(screen(mc).getClass(), "searchField");
            ((appeng.client.gui.widgets.AETextField) field.get(screen(mc))).setValue(text);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static java.lang.reflect.Field field(Class<?> type, String name) {
        for (var c = type; c != null; c = c.getSuperclass()) {
            for (var field : c.getDeclaredFields()) {
                if (field.getName().equals(name)) {
                    field.setAccessible(true);
                    return field;
                }
            }
        }
        throw new IllegalStateException("no field " + name + " in " + type);
    }

    /** Shift cannot be faked for the mouse, so this calls what the click would call, on the apple in the hotbar. */
    private static void shiftClick(Minecraft mc) {
        var screen = screen(mc);
        var slot = screen.getMenu().slots.stream()
                .filter(s -> s.container == mc.player.getInventory() && s.getContainerSlot() == 0).findFirst()
                .orElseThrow();
        try {
            for (Class<?> c = screen.getClass(); c != null; c = c.getSuperclass()) {
                for (var method : c.getDeclaredMethods()) {
                    if (method.getName().equals("slotClicked") && method.getParameterCount() == 4) {
                        method.setAccessible(true);
                        method.invoke(screen, slot, slot.index, 0, ClickType.QUICK_MOVE);
                        return;
                    }
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void click(Minecraft mc, Slot slot) {
        var screen = screen(mc);
        double x = screen.getGuiLeft() + slot.x + 8, y = screen.getGuiTop() + slot.y + 8;
        screen.mouseClicked(x, y, 0);
        screen.mouseReleased(x, y, 0);
    }

    private static net.minecraft.client.gui.components.AbstractWidget widget(Minecraft mc, String key) {
        for (var child : screen(mc).children()) {
            if (child instanceof net.minecraft.client.gui.components.AbstractWidget widget && widget.visible
                    && widget.getMessage().getContents() instanceof TranslatableContents text
                    && text.getKey().equals(key)) {
                return widget;
            }
        }
        return null;
    }

    private static void press(Minecraft mc, String key) {
        var widget = widget(mc, key);
        VisualCheck.check("a visible button named " + key, widget != null);
        if (widget != null) {
            screen(mc).mouseClicked(widget.getX() + 8, widget.getY() + 8, 0);
            screen(mc).mouseReleased(widget.getX() + 8, widget.getY() + 8, 0);
        }
    }

    private static void server(Minecraft mc, java.util.function.Consumer<net.minecraft.server.level.ServerPlayer> action) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> action.accept(server.getPlayerList().getPlayers().getFirst()));
    }

    private static void shot(Minecraft mc, String name) {
        mc.getToasts().clear();
        Screenshot.grab(mc.gameDirectory, prefix + name + ".png", mc.getMainRenderTarget(), c -> { });
    }
}
