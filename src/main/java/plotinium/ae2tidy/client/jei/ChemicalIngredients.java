package plotinium.ae2tidy.client.jei;

import appeng.api.stacks.AEKey;
import me.ramidzkh.mekae2.ae2.MekanismKey;
import mekanism.api.chemical.ChemicalStack;
import org.jetbrains.annotations.Nullable;

/** Only loaded when Applied Mekanistics is installed. */
final class ChemicalIngredients {
    @Nullable
    static AEKey key(Object ingredient) {
        return ingredient instanceof ChemicalStack chemical ? MekanismKey.of(chemical) : null;
    }
}
