package plotinium.ae2tidy.client;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.stacks.GenericStack;
import appeng.client.gui.me.patternaccess.PatternContainerRecord;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiPredicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.world.item.ItemStack;
import plotinium.ae2tidy.patterns.PatternSearch;
import plotinium.ae2tidy.patterns.PatternSearch.Cell;

/**
 * The buttons and compact views of one pattern terminal screen. AE2's and ExtendedAE's screens have rows of the same
 * shape, a provider with a first slot and a count, so both are rebuilt here; in a compact view the first slot of a row
 * is instead the position of its first cell in {@link #cells}.
 */
public final class PatternTools {
    /** Kept from one opening to the next. */
    private static boolean exact;
    private boolean invalid;

    private final SideButton exactButton;
    private final SideButton invalidButton;
    private final Constructor<?> headerRow;
    private final Constructor<?> slotsRow;
    private final Method slotsRowProvider;
    private final List<Cell<PatternContainerRecord>> cells = new ArrayList<>();
    private final LinkedHashSet<Long> normalProviders = new LinkedHashSet<>();
    // Per stack instance (ItemStack has no equals): a slot that changes gets a new one.
    private final Map<ItemStack, Boolean> broken = new WeakHashMap<>();
    private final Map<ItemStack, String> outputTexts = new WeakHashMap<>();
    private final Map<ItemStack, String> inputTexts = new WeakHashMap<>();
    private boolean compact;

    /** @param screen the class whose nested row records are to be built */
    public PatternTools(Class<?> screen, Runnable refresh) {
        try {
            headerRow = nested(screen, "GroupHeaderRow", PatternContainerGroup.class);
            slotsRow = nested(screen, "SlotsRow", PatternContainerRecord.class, int.class, int.class);
            slotsRowProvider = slotsRow.getDeclaringClass().getDeclaredMethod("container");
            slotsRowProvider.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unexpected pattern terminal screen: " + screen, e);
        }
        exactButton = new SideButton(() -> {
            exact = !exact;
            invalid = false;
            describe();
            refresh.run();
        }).show(SideButton.Glyph.EXACT);
        invalidButton = new SideButton(() -> {
            invalid = !invalid;
            exact = false;
            describe();
            refresh.run();
        }).show(SideButton.Glyph.INVALID);
        invalidButton.visible = false;
        describe();
    }

    private static Constructor<?> nested(Class<?> screen, String name, Class<?>... parameters)
            throws ReflectiveOperationException {
        var constructor = Class.forName(screen.getName() + "$" + name, false, screen.getClassLoader())
                .getDeclaredConstructor(parameters);
        constructor.setAccessible(true);
        return constructor;
    }

    public List<Button> buttons() {
        return List.of(exactButton, invalidButton);
    }

    private void describe() {
        exactButton.show(exact ? SideButton.Glyph.EXACT_ON : SideButton.Glyph.EXACT);
        exactButton.describe(InventoryBusScreen.text("patterns.exact"),
                InventoryBusScreen.text(exact ? "patterns.exact.on" : "patterns.exact.off"));
        invalidButton.show(invalid ? SideButton.Glyph.INVALID_ON : SideButton.Glyph.INVALID);
        invalidButton.describe(InventoryBusScreen.text("patterns.invalid"),
                InventoryBusScreen.text(invalid ? "patterns.invalid.on" : "patterns.invalid.off"));
    }

    /**
     * Called each frame: the invalid button is there only while there is something for it.
     *
     * @return whether the rows have to be built again
     */
    public boolean update(Collection<PatternContainerRecord> providers) {
        boolean any = providers.stream().anyMatch(provider -> {
            for (ItemStack stack : provider.getInventory()) {
                if (isBroken(stack)) {
                    return true;
                }
            }
            return false;
        });
        invalidButton.visible = any;
        if (invalid && !any) {
            invalid = false;
            describe();
            return true;
        }
        return false;
    }

    private boolean isBroken(ItemStack stack) {
        return !stack.isEmpty() && broken.computeIfAbsent(stack,
                s -> PatternDetailsHelper.decodePattern(s, Minecraft.getInstance().level) == null);
    }

    /** The names of what a pattern makes, or of the first choice of each thing it takes. */
    public String patternText(ItemStack stack, boolean outputs) {
        return (outputs ? outputTexts : inputTexts).computeIfAbsent(stack, s -> readText(s, outputs));
    }

    private static String readText(ItemStack stack, boolean outputs) {
        var pattern = stack.isEmpty() ? null : PatternDetailsHelper.decodePattern(stack, Minecraft.getInstance().level);
        if (pattern == null) {
            return "";
        }
        var text = new StringBuilder();
        if (outputs) {
            for (GenericStack output : pattern.getOutputs()) {
                text.append(output.what().getDisplayName().getString()).append('\n');
            }
        } else {
            for (var input : pattern.getInputs()) {
                var choices = input == null ? null : input.getPossibleInputs();
                if (choices != null && choices.length > 0 && choices[0] != null) {
                    text.append(choices[0].what().getDisplayName().getString()).append('\n');
                }
            }
        }
        return text.toString();
    }

    /**
     * Replaces the rows the screen has just built, if a compact view is on.
     *
     * @param rows       the screen's rows
     * @param query      what is typed in the search field
     * @param sharedRows whether providers of one name share their rows
     * @param found      whether this pattern of this provider is a result of the search
     * @return whether the rows were replaced
     */
    public boolean rebuild(List<Object> rows, Collection<PatternContainerRecord> providers, String query,
            boolean sharedRows, BiPredicate<PatternContainerRecord, ItemStack> found) {
        // The providers of the screen's own view, where shift-clicking a pattern goes.
        normalProviders.clear();
        for (Object row : rows) {
            var provider = provider(row);
            if (provider != null) {
                normalProviders.add(provider.getServerId());
            }
        }
        cells.clear();
        compact = invalid || exact && !query.isBlank();
        if (!compact) {
            return false;
        }

        var groups = new LinkedHashMap<PatternContainerGroup, List<PatternContainerRecord>>();
        providers.stream()
                .sorted(Comparator.<PatternContainerRecord, String>comparing(
                        p -> p.getGroup().name().getString().toLowerCase(Locale.ROOT))
                        .thenComparing(Comparator.naturalOrder()))
                .forEach(p -> groups.computeIfAbsent(p.getGroup(), g -> new ArrayList<>()).add(p));

        rows.clear();
        for (var group : groups.entrySet()) {
            var lists = sharedRows ? List.of(group.getValue())
                    : group.getValue().stream().map(List::of).toList();
            boolean headed = false;
            for (var list : lists) {
                var built = PatternSearch.rows(list, p -> p.getInventory().size(), (p, slot) -> {
                    var stack = p.getInventory().getStackInSlot(slot);
                    if (stack.isEmpty()) {
                        return false;
                    }
                    if (!invalid) {
                        return found.test(p, stack);
                    }
                    // A broken pattern makes nothing: only its provider's name can be searched.
                    return isBroken(stack) && (query.isBlank()
                            || PatternSearch.matches(p.getSearchName(), query.trim(), ClientConfig.wordSearch()));
                });
                for (var row : built) {
                    if (!headed) {
                        rows.add(create(headerRow, group.getKey()));
                        headed = true;
                    }
                    rows.add(create(slotsRow, row.getFirst().provider(), cells.size(), row.size()));
                    cells.addAll(row);
                }
            }
        }
        return true;
    }

    private static Object create(Constructor<?> constructor, Object... arguments) {
        try {
            return constructor.newInstance(arguments);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The provider of a row of slots, or null for a heading. */
    public PatternContainerRecord provider(Object row) {
        if (row.getClass() != slotsRow.getDeclaringClass()) {
            return null;
        }
        try {
            return (PatternContainerRecord) slotsRowProvider.invoke(row);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    public boolean compact() {
        return compact;
    }

    /** The real slot behind the slot number a row asks for. */
    public Cell<PatternContainerRecord> cell(PatternContainerRecord provider, int slot) {
        return compact ? cells.get(slot) : new Cell<>(provider, slot);
    }

    /** Where a shift-clicked pattern may go: as without a compact view, and nowhere among the broken ones. */
    public List<Long> quickMoveTargets(List<Long> shown) {
        if (invalid) {
            return List.of();
        }
        return compact ? List.copyOf(normalProviders) : shown;
    }
}
