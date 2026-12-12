package plotinium.ae2tidy.test;

import java.io.IOException;
import javax.imageio.ImageIO;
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

    /** Each toolbar glyph of ours has the same margin left and right, and above and below (shadow apart). */
    @GameTest(template = "empty")
    public static void toolbarIconsAreCentred(GameTestHelper h) throws IOException {
        var icons = ImageIO.read(Ae2Tidy.class.getResourceAsStream("/assets/ae2tidy/textures/gui/icons.png"));
        for (int cell = 0; cell < icons.getWidth() / 16; cell++) {
            int left = 16, right = -1, top = 16, bottom = -1;
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    if (icons.getRGB(cell * 16 + x, y) == 0xFFF2F2F2) {
                        left = Math.min(left, x);
                        right = Math.max(right, x);
                        top = Math.min(top, y);
                        bottom = Math.max(bottom, y);
                    }
                }
            }
            h.assertValueEqual(left, 15 - right, "horizontal margin of glyph " + cell);
            h.assertValueEqual(top, 15 - bottom, "vertical margin of glyph " + cell);
        }
        h.succeed();
    }
}
