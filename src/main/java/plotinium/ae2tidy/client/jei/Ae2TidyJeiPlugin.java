package plotinium.ae2tidy.client.jei;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;
import plotinium.ae2tidy.Ae2Tidy;
import plotinium.ae2tidy.client.InventoryBusScreen;

/** Dragging from JEI's list into the accepted tab. The excluded slots are AE2's own. */
@JeiPlugin
public class Ae2TidyJeiPlugin implements IModPlugin {
    /** JEI once it runs: the visual check drags from its list. */
    @Nullable
    public static IJeiRuntime runtime;

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
    }

    @Override
    public ResourceLocation getPluginUid() {
        return Ae2Tidy.id("jei");
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGhostIngredientHandler(InventoryBusScreen.class, new IGhostIngredientHandler<>() {
            @Override
            public <I> List<Target<I>> getTargetsTyped(InventoryBusScreen screen, ITypedIngredient<I> ingredient,
                    boolean doStart) {
                var key = key(ingredient.getIngredient());
                var targets = new ArrayList<Target<I>>();
                if (key != null) {
                    for (var area : List.of(screen.gridArea(), screen.addArea())) {
                        if (area.getWidth() > 0) {
                            targets.add(new Target<>() {
                                @Override
                                public Rect2i getArea() {
                                    return area;
                                }

                                @Override
                                public void accept(I dropped) {
                                    screen.tryAdd(key);
                                }
                            });
                        }
                    }
                }
                return targets;
            }

            @Override
            public void onComplete() {
            }
        });
    }

    @Nullable
    private static AEKey key(Object ingredient) {
        if (ingredient instanceof ItemStack item) {
            return AEItemKey.of(item);
        }
        if (ingredient instanceof FluidStack fluid) {
            return AEFluidKey.of(fluid);
        }
        return ModList.get().isLoaded("appmek") ? ChemicalIngredients.key(ingredient) : null;
    }
}
