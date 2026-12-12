package plotinium.ae2tidy.test;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import plotinium.ae2tidy.Ae2Tidy;

@GameTestHolder(Ae2Tidy.ID)
@PrefixGameTestTemplate(false)
public final class LoadTests {
    @GameTest(template = "empty")
    public static void modsAreLoaded(GameTestHelper h) {
        h.assertTrue(ModList.get().isLoaded("ae2"), "AE2 is not loaded");
        h.assertTrue(ModList.get().isLoaded(Ae2Tidy.ID), "AE2 Tidy is not loaded");
        h.succeed();
    }
}
