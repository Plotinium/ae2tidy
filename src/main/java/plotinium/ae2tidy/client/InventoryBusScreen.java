package plotinium.ae2tidy.client;

import appeng.api.behaviors.ContainerItemStrategies;
import appeng.api.client.AEKeyRendering;
import appeng.api.config.AccessRestriction;
import appeng.api.config.Settings;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.client.gui.Icon;
import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.AE2Button;
import appeng.client.gui.widgets.Scrollbar;
import appeng.client.gui.widgets.ServerSettingToggleButton;
import appeng.client.gui.widgets.SettingToggleButton;
import appeng.menu.SlotSemantics;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import plotinium.ae2tidy.menu.InventoryBusMenu;
import plotinium.ae2tidy.part.BusMemory;
import plotinium.ae2tidy.part.ForgetMode;

/**
 * Two tabs: the accepted list (a scrolling grid fed by the server) and the excluded keys (AE2's own filter slots).
 */
public class InventoryBusScreen extends UpgradeableScreen<InventoryBusMenu> {

    private static final int COLS = 8;
    private static final int ROWS = 5;
    private static final int GRID_X = 8;
    private static final int GRID_Y = 29;
    private static final int PANEL_COLOR = 0xFFCBCCD4;

    private final SettingToggleButton<AccessRestriction> rwMode;
    private final Scrollbar scrollbar;
    private final Button acceptedTab;
    private final Button excludedTab;
    private final AddButton add;
    private final Button remove;
    private final Button prune;
    private final Button forget;
    private final Button[] delays = new Button[ForgetMode.DELAYS.length];
    private final Button confirmYes;
    private final Button confirmNo;

    private boolean excluded;
    private boolean confirming;
    @Nullable
    private AEKey selected;

    public InventoryBusScreen(InventoryBusMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
        widgets.addOpenPriorityButton();
        this.rwMode = new ServerSettingToggleButton<>(Settings.ACCESS, AccessRestriction.READ_WRITE);
        addToLeftToolbar(this.rwMode);
        this.scrollbar = widgets.addScrollBar("scrollbar");

        this.acceptedTab = button(text("tab.accepted"), () -> showExcluded(false));
        this.excludedTab = button(text("tab.excluded"), () -> showExcluded(true));
        this.add = new AddButton();
        this.remove = button(text("remove"), () -> {
            if (selected != null) {
                menu.removeEntry(selected);
                selected = null;
            }
        });
        this.prune = button(text("prune"), menu::prune);
        this.prune.setTooltip(Tooltip.create(text("prune.tooltip")));
        this.forget = button(Component.empty(), this::cycleForgetMode);
        for (int i = 0; i < delays.length; i++) {
            int seconds = ForgetMode.DELAYS[i];
            delays[i] = button(Component.literal(seconds < 60 ? seconds + "s" : seconds / 60 + "m"),
                    () -> menu.setForgetDelay(seconds));
        }
        this.confirmYes = button(text("confirm.forget"), () -> {
            menu.confirmForgetImmediately();
            confirming = false;
        });
        this.confirmNo = button(text("confirm.cancel"), () -> confirming = false);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.ae2tidy." + key, args);
    }

    private static Button button(Component label, Runnable action) {
        return new AE2Button(label, b -> action.run());
    }

    @Override
    protected void init() {
        super.init();
        place(acceptedTab, 7, 3, 66, 12);
        place(excludedTab, 75, 3, 66, 12);
        place(add, GRID_X, 122, 18, 16);
        place(remove, 30, 122, 62, 16);
        place(prune, 106, 122, 62, 16);
        place(forget, GRID_X, 139, 94, 14);
        for (int i = 0; i < delays.length; i++) {
            place(delays[i], 105 + i * 21, 139, 21, 14);
        }
        place(confirmYes, 20, 90, 64, 16);
        place(confirmNo, 92, 90, 64, 16);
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
        this.confirming = false;
    }

    /** The button order: never, after a time, immediately. Immediately asks first when it would remove entries. */
    public void cycleForgetMode() {
        var next = menu.getForgetMode().next();
        if (next == ForgetMode.IMMEDIATELY && menu.getAbsentCount() > 0) {
            confirming = true;
        } else {
            menu.setForgetMode(next);
        }
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        rwMode.set(menu.rwMode);
        setSlotsHidden(SlotSemantics.CONFIG, !excluded);

        var entries = menu.getMemoryEntries();
        int hiddenRows = Math.max(0, (entries.size() + COLS - 1) / COLS - ROWS);
        scrollbar.setRange(0, hiddenRows, 1);
        scrollbar.setVisible(!excluded);

        acceptedTab.active = excluded;
        excludedTab.active = !excluded;
        boolean accepted = !excluded && !confirming;
        add.visible = accepted;
        remove.visible = accepted && selected != null
                && entries.stream().anyMatch(e -> e.key().equals(selected) && !e.present());
        prune.visible = accepted && !forgetting() && menu.getAbsentCount() > 0;
        forget.visible = accepted;
        forget.setMessage(text("forget." + menu.getForgetMode().name().toLowerCase(java.util.Locale.ROOT)));
        forget.setTooltip(Tooltip.create(
                text("forget." + menu.getForgetMode().name().toLowerCase(java.util.Locale.ROOT) + ".tooltip")));
        for (int i = 0; i < delays.length; i++) {
            delays[i].visible = accepted && menu.getForgetMode() == ForgetMode.AFTER_TIME;
            delays[i].active = menu.getForgetDelaySeconds() != ForgetMode.DELAYS[i];
        }
        confirmYes.visible = confirmNo.visible = !excluded && confirming;
        add.off = forgetting();
        add.setTooltip(Tooltip.create(text(forgetting() ? "add.off" : "add.tooltip")));
    }

    @Override
    public void drawBG(GuiGraphics g, int offsetX, int offsetY, int mouseX, int mouseY, float partialTicks) {
        super.drawBG(g, offsetX, offsetY, mouseX, mouseY, partialTicks);
        if (excluded) {
            return;
        }
        // Cover the two filter rows painted in AE2's background.
        g.fill(offsetX + GRID_X, offsetY + GRID_Y, offsetX + 168, offsetY + 65, PANEL_COLOR);
        if (confirming) {
            return;
        }
        for (int i = 0; i < ROWS * COLS; i++) {
            Icon.SLOT_BACKGROUND.getBlitter()
                    .dest(offsetX + GRID_X + i % COLS * 18, offsetY + GRID_Y + i / COLS * 18)
                    .blit(g);
        }
    }

    @Override
    public void drawFG(GuiGraphics g, int offsetX, int offsetY, int mouseX, int mouseY) {
        super.drawFG(g, offsetX, offsetY, mouseX, mouseY);
        int color = 0xFF413F54;
        if (excluded) {
            small(g, connectedText(), 8, 19, color);
            return;
        }
        var entries = menu.getMemoryEntries();
        small(g, connectedText(), 8, 19, color);
        Component count = menu.isMemoryFull()
                ? text("full", entries.size(), menu.getMaxEntries()).copy().withStyle(ChatFormatting.DARK_RED)
                : Component.literal(entries.size() + " / " + menu.getMaxEntries());
        small(g, count, 169 - (int) (font.width(count) * 0.6f), 19, color);

        if (confirming) {
            int y = 50;
            for (var line : font.split(text("confirm", menu.getAbsentCount()), 150)) {
                g.drawString(font, line, (imageWidth - font.width(line)) / 2, y, color, false);
                y += font.lineHeight;
            }
            return;
        }
        for (int i = 0; i < ROWS * COLS; i++) {
            int index = scrollbar.getCurrentScroll() * COLS + i;
            if (index >= entries.size()) {
                break;
            }
            var entry = entries.get(index);
            int x = GRID_X + i % COLS * 18 + 1;
            int y = GRID_Y + i / COLS * 18 + 1;
            AEKeyRendering.drawInGui(minecraft, g, x, y, entry.key());
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            if (!entry.present()) {
                g.fill(x, y, x + 16, y + 16, 0x99ADB0C4);
            }
            if (entry.key().equals(selected)) {
                g.renderOutline(x - 1, y - 1, 18, 18, 0xFFFFFFFF);
            }
            g.pose().popPose();
        }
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
        return excluded || confirming ? new Rect2i(0, 0, 0, 0)
                : new Rect2i(leftPos + GRID_X, topPos + GRID_Y, COLS * 18, ROWS * 18);
    }

    public Rect2i addArea() {
        return excluded || confirming ? new Rect2i(0, 0, 0, 0)
                : new Rect2i(add.getX(), add.getY(), add.getWidth(), add.getHeight());
    }

    @Nullable
    private BusMemory.View entryAt(double mouseX, double mouseY) {
        var area = gridArea();
        if (!area.contains((int) mouseX, (int) mouseY)) {
            return null;
        }
        int index = (scrollbar.getCurrentScroll() + ((int) mouseY - area.getY()) / 18) * COLS
                + ((int) mouseX - area.getX()) / 18;
        var entries = menu.getMemoryEntries();
        return index < entries.size() ? entries.get(index) : null;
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

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (gridArea().contains((int) mouseX, (int) mouseY)) {
            if (!menu.getCarried().isEmpty()) {
                tryAdd(carriedKey(menu.getCarried(), button));
            } else {
                var entry = entryAt(mouseX, mouseY);
                selected = entry == null ? null : entry.key();
            }
            return true;
        }
        if (add.visible && add.isMouseOver(mouseX, mouseY)) {
            // With nothing in hand there is nothing to add, but while forgetting the button still says no.
            tryAdd(menu.getCarried().isEmpty() ? null : carriedKey(menu.getCarried(), button));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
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
        var entry = menu.getCarried().isEmpty() ? entryAt(mouseX, mouseY) : null;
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

    /** "+": takes the item in hand. While forgetting it is greyed out, and flashes and shakes when tried. */
    private static final class AddButton extends AE2Button {
        private long refusedAt = -1000;
        private boolean off;

        AddButton() {
            super(Component.literal("+"), b -> {
            });
        }

        void refuse() {
            refusedAt = System.currentTimeMillis();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTicks) {
            long since = System.currentTimeMillis() - refusedAt;
            boolean refusing = since < 500;
            int shake = refusing ? (int) Math.round(Math.sin(since / 25.0) * 3) : 0;
            g.pose().pushPose();
            g.pose().translate(shake, 0, 0);
            active = !off;
            super.renderWidget(g, mouseX, mouseY, partialTicks);
            active = true;
            if (refusing) {
                g.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), 0x99E03030);
            }
            g.pose().popPose();
        }
    }
}
