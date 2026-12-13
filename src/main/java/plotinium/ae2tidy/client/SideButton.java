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

    /** The strip in textures/gui/icons.png, in order. The first cell is no longer drawn. */
    enum Glyph {
        UNUSED, AFTER_TIME, IMMEDIATELY, SECONDS_30, MINUTE_1, MINUTES_5, EXACT, EXACT_ON, INVALID, INVALID_ON
    }

    private List<Component> tooltip = List.of();
    @Nullable
    private Icon icon;
    @Nullable
    private Glyph glyph;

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
        super.renderWidget(g, mouseX, mouseY, partialTicks);

        int y = getY() + 1 + (isHovered() ? 1 : 0);
        if (glyph != null) {
            Blitter.texture(Ae2Tidy.id("textures/gui/icons.png"), 16 * Glyph.values().length, 16)
                    .src(16 * glyph.ordinal(), 0, 16, 16)
                    .dest(getX(), y).zOffset(3).blit(g);
        }
    }
}
