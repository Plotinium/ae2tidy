package plotinium.ae2tidy.client;

import appeng.client.gui.Icon;
import appeng.client.gui.style.Blitter;
import appeng.client.gui.widgets.IconButton;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import plotinium.ae2tidy.Ae2Tidy;

/** A button of AE2's left toolbar, showing one of AE2's icons or one of ours, drawn in the same style. */
class SideButton extends IconButton {

    /** The strip in textures/gui/icons.png, in order. */
    enum Glyph {
        ADD, AFTER_TIME, IMMEDIATELY, SECONDS_30, MINUTE_1, MINUTES_5, NEVER, EXACT, INVALID
    }

    private List<Component> tooltip = List.of();
    @Nullable
    private Icon icon;
    @Nullable
    private Glyph glyph;
    private boolean dimmed;
    private boolean marked;
    private long refusedAt = -1000;

    SideButton(Runnable action) {
        super(b -> action.run());
    }

    /** The message is the button's name; the description is the second line of the tooltip. */
    void describe(Component name, Component description) {
        setMessage(name);
        tooltip = List.of(name, description);
    }

    SideButton show(Icon icon) {
        this.icon = icon;
        this.glyph = null;
        return this;
    }

    SideButton show(Glyph glyph) {
        this.glyph = glyph;
        this.icon = null;
        return this;
    }

    /** Greyed out, but still clickable: it has to say no. */
    void setDimmed(boolean dimmed) {
        this.dimmed = dimmed;
    }

    /** A green line under the icon: the button is switched on. */
    void mark(boolean on) {
        this.marked = on;
    }

    void refuse() {
        refusedAt = System.currentTimeMillis();
    }

    @Override
    public List<Component> getTooltipMessage() {
        return tooltip;
    }

    @Override
    @Nullable
    protected Icon getIcon() {
        return icon;
    }

    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTicks) {
        long since = System.currentTimeMillis() - refusedAt;
        boolean refusing = since < 500;
        g.pose().pushPose();
        g.pose().translate(refusing ? (float) Math.sin(since / 25.0) * 3 : 0, 0, 0);
        super.renderWidget(g, mouseX, mouseY, partialTicks);

        int y = getY() + 1 + (isHovered() ? 1 : 0);
        if (glyph != null) {
            var blitter = Blitter.texture(Ae2Tidy.id("textures/gui/icons.png"), 16 * Glyph.values().length, 16)
                    .src(16 * glyph.ordinal(), 0, 16, 16);
            if (dimmed) {
                blitter.opacity(0.4f);
            }
            blitter.dest(getX(), y).zOffset(3).blit(g);
        }
        if (marked) {
            g.pose().translate(0, 0, 10);
            g.fill(getX() + 2, y + 14, getX() + 14, y + 16, 0xFF55DD55);
            g.pose().translate(0, 0, -10);
        }
        if (refusing) {
            // Over the button, whose background and icon are drawn above the screen.
            g.pose().translate(0, 0, 10);
            g.fill(getX(), y - 1, getX() + 16, y + 16, 0x99E03030);
        }
        g.pose().popPose();
    }
}
