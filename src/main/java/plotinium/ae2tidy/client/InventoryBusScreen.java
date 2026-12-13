package plotinium.ae2tidy.client;

import appeng.api.behaviors.ContainerItemStrategies;
import appeng.api.client.AEKeyRendering;
import appeng.api.config.AccessRestriction;
import appeng.api.config.Settings;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AmountFormat;
import appeng.api.stacks.GenericStack;
import appeng.client.gui.Icon;
import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.client.gui.style.Blitter;
import appeng.client.gui.style.PaletteColor;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.AE2Button;
import appeng.client.gui.widgets.Scrollbar;
import appeng.client.gui.widgets.ServerSettingToggleButton;
import appeng.client.gui.widgets.SettingToggleButton;
import appeng.client.gui.widgets.TabButton;
import appeng.menu.SlotSemantic;
import appeng.menu.SlotSemantics;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import plotinium.ae2tidy.menu.InventoryBusMenu;
import plotinium.ae2tidy.part.BusMemory;
import plotinium.ae2tidy.part.ForgetMode;

/**
 * Two tabs: the accepted list (a scrolling grid fed by the server) and the excluded keys (AE2's own filter slots).
 */
public class InventoryBusScreen extends UpgradeableScreen<InventoryBusMenu> {

    private static final int COLS = 9;
    private static final int ROWS = 7;
    /** Rows whose slots are already painted in AE2's background. */
    private static final int PAINTED_ROWS = 2;
    private static final int GRID_X = 8;
    private static final int GRID_Y = 29;
    private static final SlotSemantic MEMORY = SlotSemantics.register("AE2TIDY_MEMORY", false);
    /** How much of its colour an empty cell keeps while the bus forgets. */
    private static final float DARK = 0.6f;
    /** The scrollbar column of AE2's terminal, drawn along the grid: it widens the panel from 176 to 195. */
    private static final int TRACK_X = 169;
    private static final int TRACK_WIDTH = 195 - TRACK_X;
    private static final int TRACK_BOTTOM = GRID_Y - 1 + ROWS * 18 + 9;

    private final SettingToggleButton<AccessRestriction> rwMode;
    private final Scrollbar scrollbar;
    private final TabButton acceptedTab;
    private final TabButton excludedTab;
    private final SideButton forget;
    private final SideButton delay;
    private final SideButton prune;

    /** The tab last shown, to come back to it from AE2's priority screen, which opens a new menu. */
    private static boolean lastExcluded;

    private boolean excluded;
    @Nullable
    private Slot removedFrom;
    private long removedAt;
    /** The entry whose amount in the chest was last asked for. */
    @Nullable
    private AEKey hovered;

    public InventoryBusScreen(InventoryBusMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
        widgets.addOpenPriorityButton();
        this.excluded = menu.isReturnedFromSubScreen() && lastExcluded;
        this.rwMode = new ServerSettingToggleButton<>(Settings.ACCESS, AccessRestriction.READ_WRITE);
        addToLeftToolbar(this.rwMode);
        this.scrollbar = widgets.addScrollBar("scrollbar");
        menu.showExcluded(excluded);

        this.acceptedTab = new TopTab(new ItemStack(Items.CHEST), text("tab.accepted"), b -> showExcluded(false));
        this.excludedTab = new TopTab(new ItemStack(Items.BARRIER), text("tab.excluded"), b -> showExcluded(true));
        this.forget = addToLeftToolbar(new SideButton(this::cycleForgetMode));
        this.delay = addToLeftToolbar(new SideButton(this::cycleDelay));
        this.prune = addToLeftToolbar(new SideButton(menu::prune).show(Icon.CONDENSER_OUTPUT_TRASH));
        prune.describe(text("prune"), text("prune.tooltip"));

        for (int cell = 0; cell < ROWS * COLS; cell++) {
            menu.addClientSideSlot(new MemorySlot(cell, this::entryIn), MEMORY);
        }
    }

    @Nullable
    private BusMemory.View entryIn(int cell) {
        var entries = menu.getMemoryEntries();
        int index = scrollbar.getCurrentScroll() * COLS + cell;
        return index < entries.size() ? entries.get(index) : null;
    }

    static Component text(String key, Object... args) {
        return Component.translatable("gui.ae2tidy." + key, args);
    }

    @Override
    protected void init() {
        super.init();
        // Side by side inside the header, clear of the priority button.
        place(acceptedTab, 104, -5, 20, 20);
        place(excludedTab, 124, -5, 20, 20);
    }

    private void place(Button button, int x, int y, int width, int height) {
        button.setRectangle(width, height, leftPos + x, topPos + y);
        addRenderableWidget(button);
    }

    private boolean forgetting() {
        return menu.getForgetMode() != ForgetMode.NEVER;
    }

    public void showExcluded(boolean show) {
        this.excluded = show;
        lastExcluded = show;
        menu.showExcluded(show);
    }

    private void cycleDelay() {
        int now = menu.getForgetDelaySeconds();
        for (int i = 0; i < ForgetMode.DELAYS.length; i++) {
            if (ForgetMode.DELAYS[i] == now) {
                menu.setForgetDelay(ForgetMode.DELAYS[(i + 1) % ForgetMode.DELAYS.length]);
                return;
            }
        }
    }

    /** The button order: never, after a time, immediately. Immediately asks first when it would remove entries. */
    public void cycleForgetMode() {
        var next = menu.getForgetMode().next();
        if (next == ForgetMode.IMMEDIATELY && menu.getAbsentCount() > 0) {
            switchToScreen(new ConfirmForgetScreen(this));
        } else {
            menu.setForgetMode(next);
        }
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        rwMode.set(menu.rwMode);
        setSlotsHidden(SlotSemantics.CONFIG, !excluded);
        setSlotsHidden(MEMORY, excluded);

        var entries = menu.getMemoryEntries();
        int hiddenRows = Math.max(0, (entries.size() + COLS - 1) / COLS - ROWS);
        scrollbar.setRange(0, hiddenRows, 1);
        scrollbar.setVisible(!excluded);

        setTextContent("dialog_title", text(excluded ? "tab.excluded" : "tab.accepted"));
        acceptedTab.setSelected(!excluded);
        excludedTab.setSelected(excluded);
        boolean accepted = !excluded;
        var mode = menu.getForgetMode().name().toLowerCase(Locale.ROOT);
        forget.setVisibility(accepted);
        switch (menu.getForgetMode()) {
            case NEVER -> forget.show(Icon.LOCKED);
            case AFTER_TIME -> forget.show(SideButton.Glyph.AFTER_TIME);
            case IMMEDIATELY -> forget.show(SideButton.Glyph.IMMEDIATELY);
        }
        forget.describe(text("forget." + mode), text("forget." + mode + ".tooltip"));
        delay.setVisibility(accepted && menu.getForgetMode() == ForgetMode.AFTER_TIME);
        int seconds = menu.getForgetDelaySeconds();
        delay.show(seconds == 30 ? SideButton.Glyph.SECONDS_30
                : seconds == 60 ? SideButton.Glyph.MINUTE_1 : SideButton.Glyph.MINUTES_5);
        delay.describe(text("delay"), text("delay.tooltip"));
        prune.setVisibility(accepted && !forgetting() && menu.getAbsentCount() > 0);
    }

    @Override
    public void drawBG(GuiGraphics g, int offsetX, int offsetY, int mouseX, int mouseY, float partialTicks) {
        super.drawBG(g, offsetX, offsetY, mouseX, mouseY, partialTicks);
        drawTrack(g, offsetX, offsetY);
        if (excluded) {
            return;
        }
        for (int i = 0; i < ROWS * COLS; i++) {
            boolean dark = forgetting() && entryIn(i) == null;
            if (dark || i >= PAINTED_ROWS * COLS) {
                var cell = Icon.SLOT_BACKGROUND.getBlitter();
                if (dark) {
                    cell.color(DARK, DARK, DARK);
                }
                cell.dest(offsetX + GRID_X - 1 + i % COLS * 18, offsetY + GRID_Y - 1 + i / COLS * 18).blit(g);
            }
        }
    }

    /**
     * The scrollbar's groove, cut from AE2's terminal background so that resource packs restyle it: the header, a
     * filler down to the grid, the rows, and the step back to the panel's width.
     */
    private static void drawTrack(GuiGraphics g, int x, int y) {
        int left = x + TRACK_X;
        int top = y + GRID_Y - 1;
        track(0, 17).dest(left, y).blit(g);
        track(16, 1).dest(left, y + 17, TRACK_WIDTH, top - y - 17).blit(g);
        track(17, 18).dest(left, top).blit(g);
        for (int row = 1; row < ROWS - 1; row++) {
            track(35, 18).dest(left, top + row * 18).blit(g);
        }
        track(53, 18).dest(left, top + (ROWS - 1) * 18).blit(g);
        track(71, 9).dest(left, top + ROWS * 18).blit(g);
    }

    private static Blitter track(int srcY, int height) {
        return Blitter.texture("guis/terminal.png").src(TRACK_X, srcY, TRACK_WIDTH, height);
    }

    @Override
    public void drawFG(GuiGraphics g, int offsetX, int offsetY, int mouseX, int mouseY) {
        super.drawFG(g, offsetX, offsetY, mouseX, mouseY);
        // Every colour comes from AE2's palette, which resource packs replace.
        int color = style.getColor(PaletteColor.DEFAULT_TEXT_COLOR).toARGB();
        small(g, connectedText(), 8, 19, color);
        if (excluded) {
            return;
        }
        int size = menu.getMemoryEntries().size();
        Component count = menu.isMemoryFull() ? text("full", size, menu.getMaxEntries())
                : Component.literal(size + " / " + menu.getMaxEntries());
        small(g, count, 169 - (int) (font.width(count) * 0.6f), 19,
                menu.isMemoryFull() ? style.getColor(PaletteColor.ERROR).toARGB() : color);
    }

    @Override
    public void renderSlot(GuiGraphics g, Slot slot) {
        if (!(slot instanceof MemorySlot memory)) {
            super.renderSlot(g, slot);
            return;
        }
        var entry = memory.entry();
        if (entry == null) {
            return;
        }
        // Drawn the way AE2's terminals draw their entries.
        AEKeyRendering.drawInGui(minecraft, g, slot.x, slot.y, entry.key());
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        if (!entry.present()) {
            // Faded: the slot's own background, half over the item.
            Icon.SLOT_BACKGROUND.getBlitter().copy().src(193, 193, 16, 16).opacity(0.6f).dest(slot.x, slot.y).blit(g);
        }
        g.pose().popPose();
    }

    private Component connectedText() {
        var connected = menu.getConnectedTo();
        return connected != null ? connected : text("unconnected");
    }

    private void small(GuiGraphics g, Component text, int x, int y, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.6f, 0.6f, 1);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    /** The area of the accepted grid on screen, where JEI can drop; empty when it is not shown or the bus forgets. */
    public Rect2i gridArea() {
        return excluded || forgetting() ? new Rect2i(0, 0, 0, 0)
                : new Rect2i(leftPos + GRID_X - 1, topPos + GRID_Y - 1, COLS * 18, ROWS * 18);
    }

    /** The part of the panel past AE2's 176 pixels, around the scrollbar. */
    private Rect2i trackArea() {
        return new Rect2i(leftPos + 176, topPos, TRACK_WIDTH - 7, TRACK_BOTTOM);
    }

    @Override
    public List<Rect2i> getExclusionZones() {
        var zones = new ArrayList<>(super.getExclusionZones());
        zones.add(trackArea());
        return zones;
    }

    @Override
    protected boolean hasClickedOutside(double x, double y, int left, int top, int button) {
        return !trackArea().contains((int) x, (int) y) && super.hasClickedOutside(x, y, left, top, button);
    }

    /** Adds a key by hand, from a click or from JEI; nothing while the bus forgets. */
    public void tryAdd(@Nullable AEKey key) {
        if (!forgetting() && key != null) {
            menu.addEntry(key);
        }
    }

    /** The carried item; with the right button, the fluid or chemical inside it. */
    @Nullable
    private static AEKey carriedKey(ItemStack carried, int button) {
        if (button == 1) {
            var content = ContainerItemStrategies.getContainedStack(carried);
            if (content != null) {
                return content.what();
            }
        }
        return AEItemKey.of(carried);
    }

    /**
     * A click on a cell, as on AE2's filter slots: with an item in hand it adds it, with an empty hand (also with
     * shift) it removes the entry, unless the entry is in the chest.
     */
    @Override
    protected void slotClicked(@Nullable Slot slot, int slotId, int button, ClickType type) {
        if (!(slot instanceof MemorySlot memory)) {
            super.slotClicked(slot, slotId, button, type);
        } else if (type != ClickType.PICKUP && type != ClickType.QUICK_MOVE) {
            // Number keys, drop, middle click and the double click's extra event: nothing to do on this list.
            return;
        } else if (!menu.getCarried().isEmpty()) {
            tryAdd(carriedKey(menu.getCarried(), button));
        } else {
            var entry = memory.entry();
            // The list closes up after a removal: the second click of a double click must not take the next entry.
            boolean again = slot == removedFrom && Util.getMillis() - removedAt < 250;
            if (entry != null && !entry.present() && !again) {
                removedFrom = slot;
                removedAt = Util.getMillis();
                menu.removeEntry(entry.key());
            }
        }
    }

    @Override
    protected void renderTooltip(GuiGraphics g, int mouseX, int mouseY) {
        if (!(hoveredSlot instanceof MemorySlot memory)) {
            super.renderTooltip(g, mouseX, mouseY);
            return;
        }
        var entry = memory.entry();
        if (entry == null) {
            if (forgetting()) {
                drawTooltip(g, mouseX, mouseY, List.of(hint(text("add.off"))));
            }
            return;
        }
        if (!menu.getCarried().isEmpty()) {
            return;
        }
        List<Component> lines = new ArrayList<>(AEKeyRendering.getTooltip(entry.key()));
        if (entry.present()) {
            if (!entry.key().equals(hovered)) {
                hovered = entry.key();
                menu.hover(hovered);
            }
            long stored = menu.getStoredCount(entry.key());
            if (stored >= 0) {
                lines.add(hint(stored(entry.key(), stored)));
            }
            lines.add(hint(text("not_removable")));
        } else {
            lines.add(hint(text("absent")));
        }
        drawTooltip(g, mouseX, mouseY, lines);
    }

    private static Component hint(Component text) {
        return text.copy().withStyle(ChatFormatting.GRAY);
    }

    private static Component stored(@Nullable AEKey key, long amount) {
        return text("in_chest", key == null ? String.valueOf(amount) : key.formatAmount(amount, AmountFormat.FULL));
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        var lines = new ArrayList<>(super.getTooltipFromContainerItem(stack));
        int slot = menu.getSlots(SlotSemantics.CONFIG).indexOf(hoveredSlot);
        if (slot >= 0) {
            var what = GenericStack.unwrapItemStack(stack);
            lines.add(hint(stored(what == null ? null : what.what(), menu.getExcludedCount(slot))));
        }
        return lines;
    }

    /** AE2's boxed button, as its priority button: the one of the open tab is lit with AE2's focus look. */
    private static final class TopTab extends TabButton {
        TopTab(ItemStack icon, Component name, OnPress onPress) {
            super(icon, name, onPress);
            setDisableBackground(true);
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
            if (!visible) {
                return;
            }
            (isSelected() ? Icon.TAB_BUTTON_BACKGROUND_FOCUS : Icon.TAB_BUTTON_BACKGROUND).getBlitter()
                    .dest(getX(), getY()).blit(g);
            super.renderWidget(g, mouseX, mouseY, partial);
        }
    }
}
