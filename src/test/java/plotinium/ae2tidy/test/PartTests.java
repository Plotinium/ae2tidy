package plotinium.ae2tidy.test;

import appeng.api.parts.PartHelper;
import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import appeng.core.definitions.AEParts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import plotinium.ae2tidy.Ae2Tidy;
import plotinium.ae2tidy.part.InventoryBusPart;

@GameTestHolder(Ae2Tidy.ID)
@PrefixGameTestTemplate(false)
public final class PartTests {
    @GameTest(template = "empty")
    public static void placesOnACableWithItsCardsAndPriority(GameTestHelper h) {
        BlockPos pos = h.absolutePos(new BlockPos(1, 1, 1));
        PartHelper.setPart(h.getLevel(), pos, null, null, AEParts.GLASS_CABLE.item(appeng.api.util.AEColor.TRANSPARENT));
        InventoryBusPart bus = PartHelper.setPart(h.getLevel(), pos, Direction.NORTH, null,
                Ae2Tidy.INVENTORY_BUS.get());
        h.assertTrue(bus != null, "the bus was not placed");
        h.assertValueEqual(bus.getPriority(), InventoryBusPart.DEFAULT_PRIORITY, "priority");
        h.assertValueEqual(bus.getUpgrades().size(), 6, "card slots");
        h.assertValueEqual(Upgrades.getMaxInstallable(AEItems.CAPACITY_CARD, Ae2Tidy.INVENTORY_BUS), 5, "capacity");
        h.assertValueEqual(Upgrades.getMaxInstallable(AEItems.FUZZY_CARD, Ae2Tidy.INVENTORY_BUS), 1, "fuzzy");
        h.assertValueEqual(Upgrades.getMaxInstallable(AEItems.INVERTER_CARD, Ae2Tidy.INVENTORY_BUS), 0, "inverter");
        h.assertTrue(h.getLevel().getRecipeManager().byKey(Ae2Tidy.id("inventory_bus")).isPresent(), "no recipe");
        h.succeed();
    }
}
