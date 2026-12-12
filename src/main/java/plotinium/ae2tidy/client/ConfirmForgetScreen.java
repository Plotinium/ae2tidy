package plotinium.ae2tidy.client;

import appeng.client.gui.AESubScreen;
import appeng.client.gui.Icon;
import appeng.client.gui.widgets.TabButton;
import net.minecraft.network.chat.Component;
import plotinium.ae2tidy.menu.InventoryBusMenu;

/** Asks before "forget at once" removes entries. A sub screen of AE2, like its priority and settings screens. */
public class ConfirmForgetScreen extends AESubScreen<InventoryBusMenu, InventoryBusScreen> {

    public ConfirmForgetScreen(InventoryBusScreen parent) {
        super(parent, "/screens/ae2tidy/confirm_forget.json");
        widgets.add("back", new TabButton(Icon.BACK, InventoryBusScreen.text("confirm.cancel"), b -> returnToParent()));
        widgets.addButton("forget", InventoryBusScreen.text("confirm.forget"), () -> {
            menu.confirmForgetImmediately();
            returnToParent();
        });
        widgets.addButton("cancel", InventoryBusScreen.text("confirm.cancel"), this::returnToParent);
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        Component question = InventoryBusScreen.text("confirm", menu.getAbsentCount());
        setTextContent("question", question);
    }
}
