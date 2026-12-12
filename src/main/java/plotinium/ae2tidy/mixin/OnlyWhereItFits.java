package plotinium.ae2tidy.mixin;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

/**
 * The terminal screens belong to other mods and may change with their versions. A mixin is applied only where
 * everything it hooks into is there: otherwise the game starts, without these tools on that screen. A missing mod
 * is the same case.
 */
public final class OnlyWhereItFits implements IMixinConfigPlugin {
    private static final Logger LOGGER = LoggerFactory.getLogger("ae2tidy");

    /** For each mixin, what each method of its target must still call, as owner.name. */
    private static final Map<String, Map<String, List<String>>> CALLS = Map.of(
            "PatternAccessTermScreenMixin", Map.of(
                    "refreshList", List.of("PatternAccessTermScreen.itemStackMatchesSearchTerm", "String.contains"),
                    "drawFG", List.of("PatternSlot.<init>", "AppEngInternalInventory.getStackInSlot"),
                    "slotClicked", List.of("QuickMovePatternPacket.<init>"),
                    "updateBeforeRender", List.of()),
            "GuiExPatternTerminalMixin", Map.of(
                    "refreshList", List.of("GuiExPatternTerminal.itemStackMatchesSearchTerm", "FCUtil.compareTokens"),
                    "drawFG", List.of("PatternSlot.<init>"),
                    "slotClicked", List.of("QuickMovePatternPacket.<init>"),
                    "updateBeforeRender", List.of()));

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        ClassNode screen;
        try {
            screen = MixinService.getService().getBytecodeProvider().getClassNode(target);
        } catch (ClassNotFoundException | IOException e) {
            return false;
        }
        var wanted = CALLS.get(mixin.substring(mixin.lastIndexOf('.') + 1));
        for (var method : wanted.entrySet()) {
            var found = screen.methods.stream().filter(m -> m.name.equals(method.getKey())).findFirst();
            boolean fits = found.isPresent() && method.getValue().stream().allMatch(call -> {
                for (var instruction : found.get().instructions) {
                    if (instruction instanceof MethodInsnNode invoke
                            && (invoke.owner.substring(invoke.owner.lastIndexOf('/') + 1) + "." + invoke.name)
                                    .equals(call)) {
                        return true;
                    }
                }
                return false;
            });
            if (!fits) {
                LOGGER.warn("{} is not the version AE2 Tidy knows ({} changed): its pattern tools are off there",
                        target, method.getKey());
                return false;
            }
        }
        return true;
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> mine, Set<String> others) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {
    }

    @Override
    public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
    }
}
