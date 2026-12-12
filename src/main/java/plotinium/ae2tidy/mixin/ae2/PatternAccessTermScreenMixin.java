package plotinium.ae2tidy.mixin.ae2;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.me.patternaccess.PatternAccessTermScreen;
import appeng.client.gui.me.patternaccess.PatternContainerRecord;
import appeng.client.gui.me.patternaccess.PatternSlot;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.AETextField;
import appeng.menu.implementations.PatternAccessTermMenu;
import appeng.util.inv.AppEngInternalInventory;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import plotinium.ae2tidy.client.ClientConfig;
import plotinium.ae2tidy.client.PatternTools;
import plotinium.ae2tidy.patterns.PatternSearch;

/** AE2's pattern access terminal, and the wireless ones built on it. */
@Mixin(value = PatternAccessTermScreen.class, remap = false)
public abstract class PatternAccessTermScreenMixin<C extends PatternAccessTermMenu> extends AEBaseScreen<C> {
    @Shadow
    @Final
    private HashMap<Long, PatternContainerRecord> byId;
    @Shadow
    @Final
    private ArrayList<Object> rows;
    @Shadow
    @Final
    private AETextField searchField;

    @Unique
    private PatternTools ae2tidy$tools;

    private PatternAccessTermScreenMixin(C menu, Inventory inventory, Component title, ScreenStyle style) {
        super(menu, inventory, title, style);
    }

    @Shadow
    private void refreshList() {
    }

    @Shadow
    private void resetScrollbar() {
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void ae2tidy$addButtons(CallbackInfo ci) {
        ae2tidy$tools = new PatternTools(PatternAccessTermScreen.class, this::refreshList);
        ae2tidy$tools.buttons().forEach(this::addToLeftToolbar);
    }

    @Inject(method = "refreshList", at = @At("TAIL"))
    private void ae2tidy$compactRows(CallbackInfo ci) {
        String query = searchField.getValue().trim();
        boolean words = ClientConfig.wordSearch();
        if (ae2tidy$tools.rebuild(rows, byId.values(), query, true,
                (provider, stack) -> PatternSearch.matches(
                        provider.getSearchName() + "\n" + ae2tidy$tools.patternText(stack, true), query, words))) {
            resetScrollbar();
        }
    }

    @Inject(method = "updateBeforeRender", at = @At("TAIL"))
    private void ae2tidy$update(CallbackInfo ci) {
        if (ae2tidy$tools.update(byId.values())) {
            refreshList();
        }
    }

    @WrapOperation(method = "refreshList", at = @At(value = "INVOKE",
            target = "Lappeng/client/gui/me/patternaccess/PatternAccessTermScreen;itemStackMatchesSearchTerm(Lnet/minecraft/world/item/ItemStack;Ljava/lang/String;)Z"))
    private boolean ae2tidy$patternWords(PatternAccessTermScreen<?> screen, ItemStack stack, String query,
            Operation<Boolean> original, @Local PatternContainerRecord provider) {
        if (!ClientConfig.wordSearch()) {
            return original.call(screen, stack, query);
        }
        return !stack.isEmpty() && PatternSearch.matches(
                provider.getSearchName() + "\n" + ae2tidy$tools.patternText(stack, true), query, true);
    }

    @WrapOperation(method = "refreshList", at = @At(value = "INVOKE",
            target = "Ljava/lang/String;contains(Ljava/lang/CharSequence;)Z"))
    private boolean ae2tidy$nameWords(String name, CharSequence query, Operation<Boolean> original) {
        return ClientConfig.wordSearch() ? PatternSearch.matches(name, query.toString(), true)
                : original.call(name, query);
    }

    @WrapOperation(method = "drawFG", at = @At(value = "NEW",
            target = "appeng/client/gui/me/patternaccess/PatternSlot"))
    private PatternSlot ae2tidy$realSlot(PatternContainerRecord provider, int slot, int x, int y,
            Operation<PatternSlot> original) {
        var cell = ae2tidy$tools.cell(provider, slot);
        return original.call(cell.provider(), cell.slot(), x, y);
    }

    /** AE2 reads the slot again to paint a broken pattern red. */
    @WrapOperation(method = "drawFG", at = @At(value = "INVOKE",
            target = "Lappeng/util/inv/AppEngInternalInventory;getStackInSlot(I)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack ae2tidy$realStack(AppEngInternalInventory inventory, int slot, Operation<ItemStack> original) {
        if (!ae2tidy$tools.compact()) {
            return original.call(inventory, slot);
        }
        var cell = ae2tidy$tools.cell(null, slot);
        return original.call(cell.provider().getInventory(), cell.slot());
    }

    @ModifyArg(method = "slotClicked", index = 2, at = @At(value = "INVOKE",
            target = "Lappeng/core/network/serverbound/QuickMovePatternPacket;<init>(IILjava/util/List;)V"))
    private List<Long> ae2tidy$quickMoveTargets(List<Long> shown) {
        return ae2tidy$tools.quickMoveTargets(shown);
    }
}
