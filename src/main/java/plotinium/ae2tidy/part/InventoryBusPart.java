/*
 * This file is part of AE2 Tidy.
 * Adapted from appeng.parts.storagebus.StorageBusPart of Applied Energistics 2,
 * Copyright (c) 2013 - 2015, AlgorithmX2. Modified for AE2 Tidy in 2026: its own filter and memory.
 *
 * Licensed under the GNU Lesser General Public License version 3 or later, see LICENSE.
 */
package plotinium.ae2tidy.part;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Settings;
import appeng.api.parts.IPartCollisionHelper;
import appeng.api.parts.IPartItem;
import appeng.api.parts.IPartModel;
import appeng.api.util.AECableType;
import appeng.api.util.IConfigManagerBuilder;
import appeng.core.AppEng;
import appeng.helpers.IConfigInvHost;
import appeng.helpers.IPriorityHost;
import appeng.menu.ISubMenu;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import appeng.parts.PartModel;
import appeng.parts.automation.UpgradeablePart;
import appeng.util.ConfigInventory;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import plotinium.ae2tidy.Ae2Tidy;
import plotinium.ae2tidy.menu.InventoryBusMenu;

public class InventoryBusPart extends UpgradeablePart implements IPriorityHost, IConfigInvHost {

    public static final ResourceLocation MODEL_BASE = Ae2Tidy.id("part/inventory_bus_base");
    private static final IPartModel MODELS_OFF = new PartModel(MODEL_BASE, AppEng.makeId("part/storage_bus_off"));
    private static final IPartModel MODELS_ON = new PartModel(MODEL_BASE, AppEng.makeId("part/storage_bus_on"));
    private static final IPartModel MODELS_HAS_CHANNEL = new PartModel(MODEL_BASE,
            AppEng.makeId("part/storage_bus_has_channel"));

    /** Higher than the drives' default of 0, so that accepted things go to the chest first. */
    public static final int DEFAULT_PRIORITY = 10;

    /** The excluded keys, set by hand only. */
    private final ConfigInventory config = ConfigInventory.configTypes(63).changeListener(this::onConfigurationChanged)
            .build();
    private int priority = DEFAULT_PRIORITY;

    public InventoryBusPart(IPartItem<?> partItem) {
        super(partItem);
    }

    @Override
    protected void registerSettings(IConfigManagerBuilder builder) {
        super.registerSettings(builder);
        builder.registerSetting(Settings.ACCESS, AccessRestriction.READ_WRITE);
    }

    protected void onConfigurationChanged() {
        getHost().markForSave();
    }

    @Override
    public void readFromNBT(CompoundTag data, HolderLookup.Provider registries) {
        super.readFromNBT(data, registries);
        this.priority = data.getInt("priority");
        config.readFromChildTag(data, "config", registries);
    }

    @Override
    public void writeToNBT(CompoundTag data, HolderLookup.Provider registries) {
        super.writeToNBT(data, registries);
        data.putInt("priority", this.priority);
        config.writeToChildTag(data, "config", registries);
    }

    @Override
    public boolean onUseWithoutItem(Player player, Vec3 pos) {
        if (!isClientSide()) {
            MenuOpener.open(InventoryBusMenu.TYPE, player, MenuLocators.forPart(this));
        }
        return true;
    }

    @Override
    public void returnToMainMenu(Player player, ISubMenu subMenu) {
        MenuOpener.returnTo(InventoryBusMenu.TYPE, player, MenuLocators.forPart(this));
    }

    @Override
    public ItemStack getMainMenuIcon() {
        return new ItemStack(getPartItem());
    }

    @Override
    public void getBoxes(IPartCollisionHelper bch) {
        bch.addBox(3, 3, 15, 13, 13, 16);
        bch.addBox(2, 2, 14, 14, 14, 15);
        bch.addBox(5, 5, 12, 11, 11, 14);
    }

    /** One more than the storage bus: 5 capacity cards and a fuzzy card. */
    @Override
    protected int getUpgradeSlots() {
        return 6;
    }

    @Override
    public float getCableConnectionLength(AECableType cable) {
        return 4;
    }

    @Override
    public int getPriority() {
        return this.priority;
    }

    @Override
    public void setPriority(int newValue) {
        this.priority = newValue;
        getHost().markForSave();
    }

    @Override
    public ConfigInventory getConfig() {
        return this.config;
    }

    @Override
    public IPartModel getStaticModels() {
        if (this.isActive() && this.isPowered()) {
            return MODELS_HAS_CHANNEL;
        } else if (this.isPowered()) {
            return MODELS_ON;
        }
        return MODELS_OFF;
    }
}
