package plotinium.ae2tidy.client;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Settings;
import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.ServerSettingToggleButton;
import appeng.client.gui.widgets.SettingToggleButton;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import plotinium.ae2tidy.menu.InventoryBusMenu;

public class InventoryBusScreen extends UpgradeableScreen<InventoryBusMenu> {

    private final SettingToggleButton<AccessRestriction> rwMode;

    public InventoryBusScreen(InventoryBusMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
        widgets.addOpenPriorityButton();
        this.rwMode = new ServerSettingToggleButton<>(Settings.ACCESS, AccessRestriction.READ_WRITE);
        addToLeftToolbar(this.rwMode);
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        this.rwMode.set(menu.rwMode);
    }
}
