package plotinium.ae2tidy.test;

import java.util.List;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** A key that fails when saved: measuring its size throws, so a test sees whether the size was measured. */
final class UnsavableKey extends AEKey {
    @Override
    public AEKeyType getType() {
        return AEKeyType.items();
    }

    @Override
    public AEKey dropSecondary() {
        return this;
    }

    @Override
    public CompoundTag toTag(HolderLookup.Provider registries) {
        throw new IllegalStateException("measured");
    }

    @Override
    public Object getPrimaryKey() {
        return this;
    }

    @Override
    public ResourceLocation getId() {
        return ResourceLocation.fromNamespaceAndPath("ae2tidy", "unsavable");
    }

    @Override
    public void writeToPacket(RegistryFriendlyByteBuf data) {
        throw new IllegalStateException("measured");
    }

    @Override
    protected Component computeDisplayName() {
        return Component.literal("unsavable");
    }

    @Override
    public void addDrops(long amount, List<ItemStack> drops, Level level, BlockPos pos) {
    }

    @Override
    public boolean hasComponents() {
        return false;
    }
}
