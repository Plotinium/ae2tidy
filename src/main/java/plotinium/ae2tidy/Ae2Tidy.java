package plotinium.ae2tidy;

import appeng.api.parts.PartModels;
import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import appeng.items.parts.PartItem;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import plotinium.ae2tidy.menu.InventoryBusMenu;
import plotinium.ae2tidy.menu.MemoryPayloads;
import plotinium.ae2tidy.part.InventoryBusPart;

@Mod(Ae2Tidy.ID)
public final class Ae2Tidy {
    public static final String ID = "ae2tidy";

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ID);

    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister
            .createDataComponents(Registries.DATA_COMPONENT_TYPE, ID);

    /** The accepted list and forget settings on a memory card; listed in the ae2:exported_settings tag. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CompoundTag>> EXPORTED_MEMORY = COMPONENTS
            .registerComponentType("exported_memory",
                    b -> b.persistent(CompoundTag.CODEC).networkSynchronized(ByteBufCodecs.COMPOUND_TAG));

    public static final DeferredItem<PartItem<InventoryBusPart>> INVENTORY_BUS = ITEMS.register("inventory_bus",
            () -> new PartItem<>(new Item.Properties(), InventoryBusPart.class, InventoryBusPart::new));

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }

    public Ae2Tidy(IEventBus bus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, Ae2TidyConfig.SPEC);
        ITEMS.register(bus);
        MENUS.register("inventory_bus", () -> InventoryBusMenu.TYPE);
        MENUS.register(bus);
        COMPONENTS.register(bus);
        bus.addListener(MemoryPayloads::register);
        PartModels.registerModels(InventoryBusPart.MODEL_BASE);
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            Upgrades.add(AEItems.CAPACITY_CARD, INVENTORY_BUS, 5);
            Upgrades.add(AEItems.FUZZY_CARD, INVENTORY_BUS, 1);
        }));
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey().location().equals(ResourceLocation.fromNamespaceAndPath("ae2", "main"))) {
                event.accept(INVENTORY_BUS);
            }
        });
    }
}
