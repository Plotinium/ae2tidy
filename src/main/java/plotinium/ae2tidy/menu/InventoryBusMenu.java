package plotinium.ae2tidy.menu;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Settings;
import appeng.api.util.IConfigManager;
import appeng.core.definitions.AEItems;
import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.implementations.UpgradeableMenu;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import plotinium.ae2tidy.Ae2Tidy;
import plotinium.ae2tidy.part.InventoryBusPart;

public class InventoryBusMenu extends UpgradeableMenu<InventoryBusPart> {

    public static final MenuType<InventoryBusMenu> TYPE = MenuTypeBuilder
            .create(InventoryBusMenu::new, InventoryBusPart.class)
            .buildUnregistered(Ae2Tidy.id("inventory_bus"));

    @GuiSync(3)
    public AccessRestriction rwMode = AccessRestriction.READ_WRITE;

    public InventoryBusMenu(MenuType<InventoryBusMenu> type, int id, Inventory ip, InventoryBusPart host) {
        super(type, id, ip, host);
    }

    @Override
    protected void setupConfig() {
        addExpandableConfigSlots(getHost().getConfig(), 2, 9, 5);
    }

    @Override
    protected void loadSettingsFromHost(IConfigManager cm) {
        this.setFuzzyMode(cm.getSetting(Settings.FUZZY_MODE));
        this.rwMode = cm.getSetting(Settings.ACCESS);
    }

    @Override
    public boolean isSlotEnabled(int idx) {
        return getUpgrades().getInstalledUpgrades(AEItems.CAPACITY_CARD) > idx;
    }
}
