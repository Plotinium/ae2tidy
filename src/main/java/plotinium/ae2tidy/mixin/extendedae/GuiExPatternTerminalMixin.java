package plotinium.ae2tidy.mixin.extendedae;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.me.patternaccess.PatternContainerRecord;
import appeng.client.gui.me.patternaccess.PatternSlot;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.AETextField;
import com.glodblock.github.extendedae.client.button.HighlightButton;
import com.glodblock.github.extendedae.client.gui.GuiExPatternTerminal;
import com.glodblock.github.extendedae.container.ContainerExPatternTerminal;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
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

/** ExtendedAE's pattern access terminal, wired and wireless. Its search modes and locate buttons stay as they are. */
@Mixin(value = GuiExPatternTerminal.class, remap = false)
public abstract class GuiExPatternTerminalMixin<T extends ContainerExPatternTerminal> extends AEBaseScreen<T> {
    @Shadow
    @Final
    private HashMap<Long, PatternContainerRecord> byId;
    @Shadow
    @Final
    private ArrayList<Object> rows;
    @Shadow
    @Final
    private HashMap<Integer, HighlightButton> highlightBtns;
    @Shadow
    @Final
    private Set<ItemStack> matchedStack;
    @Shadow
    @Final
    private Set<PatternContainerRecord> matchedProvider;
    @Shadow
    @Final
    private AETextField searchField;

    @Unique
    private PatternTools ae2tidy$tools;
    /**
     * The stacks that matched, by instance: ExtendedAE's own set counts an equal pattern in another provider too.
     * Made on first use, as field initialisers of a mixin run before the screen is built.
     */
    @Unique
    private Set<ItemStack> ae2tidy$found;

    private GuiExPatternTerminalMixin(T menu, Inventory inventory, Component title, ScreenStyle style) {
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
        ae2tidy$tools = new PatternTools(GuiExPatternTerminal.class, this::refreshList);
        ae2tidy$tools.buttons().forEach(this::addToLeftToolbar);
    }

    @Inject(method = "refreshList", at = @At("HEAD"))
    private void ae2tidy$forgetMatches(CallbackInfo ci) {
        ae2tidy$found = Collections.newSetFromMap(new IdentityHashMap<>());
    }

    @Inject(method = "refreshList", at = @At("TAIL"))
    private void ae2tidy$compactRows(CallbackInfo ci) {
        // The locate buttons hang on row numbers: remember whose each one is before the rows move.
        var buttons = new HashMap<PatternContainerRecord, HighlightButton>();
        highlightBtns.forEach((row, button) -> buttons.put(ae2tidy$tools.provider(rows.get(row)), button));
        // ExtendedAE has already noted what matches, in the mode it is set to.
        if (!ae2tidy$tools.rebuild(rows, byId.values(), searchField.getValue().trim(), false,
                (provider, stack) -> ae2tidy$found.contains(stack) || matchedProvider.contains(provider))) {
            return;
        }
        highlightBtns.clear();
        for (int row = 0; row < rows.size(); row++) {
            var button = buttons.remove(ae2tidy$tools.provider(rows.get(row)));
            if (button != null) {
                highlightBtns.put(row, button);
            }
        }
        buttons.values().forEach(this::removeWidget);
        resetScrollbar();
    }

    @Inject(method = "updateBeforeRender", at = @At("TAIL"))
    private void ae2tidy$update(CallbackInfo ci) {
        if (ae2tidy$tools.update(byId.values())) {
            refreshList();
        }
    }

    @WrapOperation(method = "refreshList", at = @At(value = "INVOKE",
            target = "Lcom/glodblock/github/extendedae/client/gui/GuiExPatternTerminal;itemStackMatchesSearchTerm(Lnet/minecraft/world/item/ItemStack;Ljava/util/List;Z)Z"))
    private boolean ae2tidy$patternWords(GuiExPatternTerminal<?> screen, ItemStack stack, List<String> words,
            boolean outputs, Operation<Boolean> original, @Local PatternContainerRecord provider) {
        boolean matches;
        if (ClientConfig.wordSearch()) {
            matches = !stack.isEmpty() && PatternSearch.matches(
                    provider.getSearchName() + "\n" + ae2tidy$tools.patternText(stack, outputs),
                    String.join(" ", words), true);
            // ExtendedAE highlights from its own set, which only its own search fills.
            if (matches) {
                matchedStack.add(stack);
            }
        } else {
            matches = original.call(screen, stack, words, outputs);
        }
        if (matches) {
            ae2tidy$found.add(stack);
        }
        return matches;
    }

    @WrapOperation(method = "refreshList", at = @At(value = "INVOKE",
            target = "Lcom/glodblock/github/extendedae/util/FCUtil;compareTokens(Ljava/util/List;Ljava/util/List;)Z"))
    private boolean ae2tidy$nameWords(List<String> words, List<String> name, Operation<Boolean> original) {
        return ClientConfig.wordSearch()
                ? PatternSearch.matches(String.join(" ", name), String.join(" ", words), true)
                : original.call(words, name);
    }

    @WrapOperation(method = "drawFG", at = @At(value = "NEW",
            target = "appeng/client/gui/me/patternaccess/PatternSlot"))
    private PatternSlot ae2tidy$realSlot(PatternContainerRecord provider, int slot, int x, int y,
            Operation<PatternSlot> original) {
        var cell = ae2tidy$tools.cell(provider, slot);
        return original.call(cell.provider(), cell.slot(), x, y);
    }

    @ModifyArg(method = "slotClicked", index = 2, at = @At(value = "INVOKE",
            target = "Lappeng/core/network/serverbound/QuickMovePatternPacket;<init>(IILjava/util/List;)V"))
    private List<Long> ae2tidy$quickMoveTargets(List<Long> shown) {
        return ae2tidy$tools.quickMoveTargets(shown);
    }
}
