package plotinium.ae2tidy.client;

import appeng.api.behaviors.ContainerItemStrategies;
import appeng.api.client.AEKeyRendering;
import appeng.api.config.AccessRestriction;
import appeng.api.config.Settings;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.client.gui.Icon;
import appeng.client.gui.implementations.UpgradeableScreen;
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

    private final SettingToggleButton<AccessRestriction> rwMode;
    private final Scrollbar scrollbar;
    private final TabButton acceptedTab;
    private final TabButton excludedTab;
    private final SideButton forget;
    private final SideButton delay;
    private final SideButton add;
    private final SideButton remove;
    private final SideButton prune;

    /** The tab last shown, to come back to it from AE2's priority screen, which opens a new menu. */
    private static boolean lastExcluded;

    private boolean excluded;
    @Nullable
    private AEKey selected;

    public InventoryBusScreen(InventoryBusMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
        widgets.addOpenPriorityButton();
        this.excluded = menu.isReturnedFromSubScreen() && lastExcluded;
        this.rwMode = new ServerSettingToggleButton<>(Settings.ACCESS, AccessRestriction.READ_WRITE);
        addToLeftToolbar(this.rwMode);
        this.scrollbar = widgets.addScrollBar("scrollbar", Scrollbar.SMALL);

        this.acceptedTab = new TabButton(new ItemStack(Items.CHEST), text("tab.accepted"), b -> showExcluded(false));
        this.excludedTab = new TabButton(new ItemStack(Items.BARRIER), text("tab.excluded"), b -> showExcluded(true));
        this.forget = addToLeftToolbar(new SideButton(this::cycleForgetMode));
        this.delay = addToLeftToolbar(new SideButton(this::cycleDelay));
        this.add = addToLeftToolbar(new SideButton(this::addCarried).show(SideButton.Glyph.ADD));
        this.remove = addToLeftToolbar(new SideButton(() -> {
            if (selected != null) {
                menu.removeEntry(selected);
                selected = null;
            }
        }).show(Icon.CLEAR));
        remove.describe(text("remove"), text("remove.tooltip"));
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
        place(acceptedTab, 106, -5, 22, 22);
        place(excludedTab, 129, -5, 22, 22);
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

    /** The "+" button: takes the item in hand. While forgetting it says no, even with an empty hand. */
    private void addCarried() {
        var carried = menu.getCarried();
        tryAdd(carried.isEmpty() ? null : carriedKey(carried, isHandlingRightClick() ? 1 : 0));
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
        scrollbar.setVisible(!excluded && hiddenRows > 0);

        setTextContent("dialog_title", text(excluded ? "tab.excluded" : "tab.accepted"));
        acceptedTab.setSelected(!excluded);
        excludedTab.setSelected(excluded);
        boolean accepted = !excluded;
        var mode = menu.getForgetMode().name().toLowerCase(Locale.ROOT);
        forget.setVisibility(accepted);
        switch (menu.getForgetMode()) {
            case NEVER -> forget.show(SideButton.Glyph.NEVER);
            case AFTER_TIME -> forget.show(SideButton.Glyph.AFTER_TIME);
            case IMMEDIATELY -> forget.show(SideButton.Glyph.IMMEDIATELY);
        }
        forget.describe(text("forget." + mode), text("forget." + mode + ".tooltip"));
        delay.setVisibility(accepted && menu.getForgetMode() == ForgetMode.AFTER_TIME);
        int seconds = menu.getForgetDelaySeconds();
        delay.show(seconds == 30 ? SideButton.Glyph.SECONDS_30
                : seconds == 60 ? SideButton.Glyph.MINUTE_1 : SideButton.Glyph.MINUTES_5);
        delay.describe(text("delay"), text("delay.tooltip"));
        add.setVisibility(accepted);
        add.setDimmed(forgetting());
        add.describe(text("add"), text(forgetting() ? "add.off" : "add.tooltip"));
        remove.setVisibility(accepted && selected != null
                && entries.stream().anyMatch(e -> e.key().equals(selected) && !e.present()));
        prune.setVisibility(accepted && !forgetting() && menu.getAbsentCount() > 0);
    }

    @Override
    public void drawBG(GuiGraphics g, int offsetX, int offsetY, int mouseX, int mouseY, float partialTicks) {
        super.drawBG(g, offsetX, offsetY, mouseX, mouseY, partialTicks);
        if (excluded) {
            return;
        }
        for (int i = PAINTED_ROWS * COLS; i < ROWS * COLS; i++) {
            Icon.SLOT_BACKGROUND.getBlitter()
                    .dest(offsetX + GRID_X - 1 + i % COLS * 18, offsetY + GRID_Y - 1 + i / COLS * 18)
                    .blit(g);
        }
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
        if (entry.key().equals(selected)) {
            g.renderOutline(slot.x - 1, slot.y - 1, 18, 18,
                    style.getColor(PaletteColor.SELECTION_COLOR).toARGB());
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

    /** The area of the accepted grid on screen, empty when it is not shown. */
    public Rect2i gridArea() {
        return excluded ? new Rect2i(0, 0, 0, 0)
                : new Rect2i(leftPos + GRID_X - 1, topPos + GRID_Y - 1, COLS * 18, ROWS * 18);
    }

    public Rect2i addArea() {
        return excluded ? new Rect2i(0, 0, 0, 0)
                : new Rect2i(add.getX(), add.getY(), add.getWidth(), add.getHeight());
    }

    /** Adds a key by hand, from a click or from JEI. While forgetting it only shows that it cannot. */
    public void tryAdd(@Nullable AEKey key) {
        if (forgetting()) {
            add.refuse();
        } else if (key != null) {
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

    /** A click on a cell: with an item in hand it adds it, otherwise it selects the entry. */
    @Override
    protected void slotClicked(@Nullable Slot slot, int slotId, int button, ClickType type) {
        if (!(slot instanceof MemorySlot memory)) {
            super.slotClicked(slot, slotId, button, type);
        } else if (!menu.getCarried().isEmpty()) {
            tryAdd(carriedKey(menu.getCarried(), button));
        } else {
            var entry = memory.entry();
            selected = entry == null ? null : entry.key();
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double deltaX, double deltaY) {
        if (gridArea().contains((int) x, (int) y)) {
            scrollbar.setCurrentScroll(scrollbar.getCurrentScroll() - (int) Math.signum(deltaY));
            return true;
        }
        return super.mouseScrolled(x, y, deltaX, deltaY);
    }

    @Override
    protected void renderTooltip(GuiGraphics g, int mouseX, int mouseY) {
        var entry = hoveredSlot instanceof MemorySlot memory && menu.getCarried().isEmpty() ? memory.entry() : null;
        if (entry == null) {
            super.renderTooltip(g, mouseX, mouseY);
            return;
        }
        List<Component> lines = new ArrayList<>(AEKeyRendering.getTooltip(entry.key()));
        if (!entry.present()) {
            lines.add(text("absent").copy().withStyle(ChatFormatting.GRAY));
        }
        drawTooltip(g, mouseX, mouseY, lines);
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        var lines = new ArrayList<>(super.getTooltipFromContainerItem(stack));
        int slot = menu.getSlots(SlotSemantics.CONFIG).indexOf(hoveredSlot);
        if (slot >= 0) {
            lines.add(text("in_chest", menu.getExcludedCount(slot)).copy().withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }
}
