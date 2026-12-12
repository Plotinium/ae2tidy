package plotinium.ae2tidy.client;

import appeng.init.client.InitScreens;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import plotinium.ae2tidy.Ae2Tidy;
import plotinium.ae2tidy.menu.InventoryBusMenu;

@Mod(value = Ae2Tidy.ID, dist = Dist.CLIENT)
public final class Ae2TidyClient {
    public Ae2TidyClient(IEventBus bus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        bus.addListener((RegisterMenuScreensEvent event) -> InitScreens.register(event, InventoryBusMenu.TYPE,
                InventoryBusScreen::new, "/screens/ae2tidy/inventory_bus.json"));
    }
}
