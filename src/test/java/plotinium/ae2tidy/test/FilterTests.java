package plotinium.ae2tidy.test;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Settings;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.core.definitions.AEItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import plotinium.ae2tidy.Ae2Tidy;
import plotinium.ae2tidy.Ae2TidyConfig;
import plotinium.ae2tidy.part.BusMemory;

/** The storage handler: memory, exclusions, fuzzy card, caps and access (decisions 3, 8, 9, 14). */
@GameTestHolder(Ae2Tidy.ID)
@PrefixGameTestTemplate(false)
public final class FilterTests {
    private static final AEItemKey STONE = Rig.key(Items.STONE);
    private static final AEItemKey DIRT = Rig.key(Items.DIRT);
    private static final AEItemKey SAND = Rig.key(Items.SAND);

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void emptyMemoryAcceptsNothingAndLearnsWhatEntersTheChest(GameTestHelper h) {
        var r = Rig.create(h);
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> r.putInChest(new ItemStack(Items.STONE, 5)))
                .thenWaitUntil(() -> h.assertTrue(r.bus.getMemory().contains(STONE), "stone was not learned"))
                .thenExecute(() -> {
                    h.assertValueEqual(r.insert(STONE, 3), 3L, "learned stone");
                    h.assertValueEqual(r.countInChest(Items.STONE), 8, "stone in the chest");
                    h.assertValueEqual(r.insert(DIRT, 1), 0L, "dirt, never in the chest");
                    h.assertValueEqual(r.countInChest(Items.DIRT), 0, "dirt in the chest");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void excludedKeysDoNotGoInComeOutOrShowAndLeaveTheMemory(GameTestHelper h) {
        var r = Rig.create(h);
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    r.putInChest(new ItemStack(Items.DIRT, 4));
                    r.putInChest(new ItemStack(Items.STONE, 4));
                })
                .thenWaitUntil(() -> {
                    h.assertTrue(r.bus.getMemory().contains(DIRT), "dirt was not learned");
                    h.assertTrue(r.bus.getMemory().contains(STONE), "stone was not learned");
                    h.assertValueEqual(r.visible(DIRT), 4L, "dirt visible before excluding it");
                })
                .thenExecute(() -> {
                    r.bus.getConfig().setStack(0, new GenericStack(DIRT, 1));
                    h.assertFalse(r.bus.getMemory().contains(DIRT), "excluding dirt left it in the memory");
                    h.assertTrue(r.bus.getMemory().contains(STONE), "stone left the memory");
                    h.assertValueEqual(r.visible(DIRT), 0L, "excluded dirt visible");
                    h.assertValueEqual(r.visible(STONE), 4L, "stone visible");
                    h.assertValueEqual(r.extract(DIRT, 1), 0L, "excluded dirt extracted");
                    h.assertValueEqual(r.extract(STONE, 1), 1L, "stone extracted");
                    h.assertValueEqual(r.insert(DIRT, 1), 0L, "excluded dirt inserted");
                    h.assertValueEqual(r.insert(STONE, 1), 1L, "stone inserted");
                    h.assertValueEqual(r.bus.getAmountInChest(DIRT), 4L, "excluded dirt counted in the chest");
                })
                .thenIdle(80)
                .thenExecute(() -> {
                    h.assertFalse(r.bus.getMemory().contains(DIRT), "excluded dirt was learned again");
                    h.assertTrue(r.bus.getMemory().contains(STONE), "stone left the memory");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void withoutFuzzyCardEachVariantIsAnEntryWithItOneEntryPerItem(GameTestHelper h) {
        var r = Rig.create(h);
        var worn = new ItemStack(Items.IRON_SWORD);
        worn.setDamageValue(10);
        var wornKey = AEItemKey.of(worn);
        var freshKey = Rig.key(Items.IRON_SWORD);
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> r.putInChest(worn.copy()))
                .thenWaitUntil(() -> h.assertTrue(r.bus.getMemory().contains(wornKey), "worn sword not learned"))
                .thenExecute(() -> {
                    h.assertValueEqual(r.insert(freshKey, 1), 0L, "a fresh sword went in without the fuzzy card");
                    h.assertValueEqual(r.insert(wornKey, 1), 1L, "the same worn sword");
                    r.bus.getUpgrades().addItems(AEItems.FUZZY_CARD.stack());
                    h.assertTrue(r.bus.isFuzzy(), "the fuzzy card is not seen");
                    h.assertValueEqual(r.insert(freshKey, 1), 1L, "a fresh sword with the fuzzy card");
                    r.putInChest(new ItemStack(Items.STONE));
                })
                .thenWaitUntil(() -> h.assertTrue(r.bus.getMemory().contains(STONE), "stone not learned"))
                .thenExecute(() -> {
                    // Installing the card turned the worn entry into the plain sword: no second sword entry.
                    h.assertValueEqual(r.bus.getMemory().size(), 2, "entries (sword and stone)");
                    h.assertTrue(r.bus.getMemory().contains(freshKey), "the worn entry was not grouped");
                    r.bus.getConfig().setStack(0, new GenericStack(freshKey, 1));
                    h.assertFalse(r.bus.getMemory().contains(freshKey), "fuzzy exclusion left the sword");
                    h.assertValueEqual(r.visible(wornKey), 0L, "worn sword visible after a fuzzy exclusion");
                    h.assertValueEqual(r.visible(STONE), 1L, "stone visible");
                    h.assertValueEqual(r.bus.getAmountInChest(freshKey), 3L, "swords counted by the exclusion");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void fuzzyCardLearnsOneEntryWithoutSecondaryData(GameTestHelper h) {
        var r = Rig.create(h);
        r.bus.getUpgrades().addItems(AEItems.FUZZY_CARD.stack());
        var worn = new ItemStack(Items.IRON_SWORD);
        worn.setDamageValue(10);
        var worse = new ItemStack(Items.IRON_SWORD);
        worse.setDamageValue(100);
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    r.putInChest(worn);
                    r.putInChest(worse);
                    r.putInChest(new ItemStack(Items.STONE));
                })
                .thenWaitUntil(() -> h.assertTrue(r.bus.getMemory().contains(STONE), "stone not learned"))
                .thenExecute(() -> {
                    h.assertValueEqual(r.bus.getMemory().size(), 2, "entries");
                    h.assertTrue(r.bus.getMemory().contains(Rig.key(Items.IRON_SWORD)), "no plain sword entry");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void accessSettingIsHonoured(GameTestHelper h) {
        var r = Rig.create(h);
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> r.putInChest(new ItemStack(Items.STONE, 4)))
                .thenWaitUntil(() -> h.assertTrue(r.bus.getMemory().contains(STONE), "stone not learned"))
                .thenExecute(() -> {
                    r.bus.getConfigManager().putSetting(Settings.ACCESS, AccessRestriction.READ);
                    h.assertValueEqual(r.insert(STONE, 1), 0L, "inserted in read mode");
                    h.assertValueEqual(r.extract(STONE, 1), 1L, "extracted in read mode");
                    r.bus.getConfigManager().putSetting(Settings.ACCESS, AccessRestriction.WRITE);
                    h.assertValueEqual(r.extract(STONE, 1), 0L, "extracted in write mode");
                    h.assertValueEqual(r.insert(STONE, 1), 1L, "inserted in write mode");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void twoBusesOnOneChestKeepTheirOwnMemory(GameTestHelper h) {
        var a = Rig.create(h);
        var b = Rig.south(h);
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> a.putInChest(new ItemStack(Items.STONE, 2)))
                .thenWaitUntil(() -> {
                    h.assertTrue(a.bus.getMemory().contains(STONE), "a did not learn stone");
                    h.assertTrue(b.bus.getMemory().contains(STONE), "b did not learn stone");
                })
                .thenExecute(() -> {
                    h.assertValueEqual(a.insert(DIRT, 1), 0L, "dirt through a");
                    a.putInChest(new ItemStack(Items.DIRT));
                })
                .thenWaitUntil(() -> h.assertTrue(b.bus.getMemory().contains(DIRT), "b did not learn dirt"))
                .thenExecute(() -> {
                    b.bus.getConfig().setStack(0, new GenericStack(STONE, 1));
                    h.assertFalse(b.bus.getMemory().contains(STONE), "b kept excluded stone");
                    h.assertTrue(a.bus.getMemory().contains(STONE), "a lost stone excluded on b");
                    h.assertValueEqual(b.visible(STONE), 0L, "stone through b");
                    h.assertValueEqual(a.visible(STONE), 2L, "stone through a");
                    h.assertValueEqual(b.insert(DIRT, 1), 1L, "dirt through b");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void memoryStopsAtTheCaps(GameTestHelper h) {
        var reg = h.getLevel().registryAccess();
        h.assertValueEqual(Ae2TidyConfig.maxEntries(), 2000, "default entry cap");
        h.assertValueEqual(Ae2TidyConfig.maxBytes(), 524288, "default byte cap");

        var m = new BusMemory();
        h.assertValueEqual(m.add(STONE, reg, 2, 1 << 20), BusMemory.AddResult.ADDED, "first entry");
        h.assertValueEqual(m.add(DIRT, reg, 2, 1 << 20), BusMemory.AddResult.ADDED, "second entry");
        h.assertFalse(m.isFull(3), "full below the cap");
        h.assertValueEqual(m.add(SAND, reg, 2, 1 << 20), BusMemory.AddResult.FULL, "over the entry cap");
        h.assertTrue(m.isFull(2), "not full at the cap");
        // Full by count: a new key is refused without measuring it (a big network would be measured every scan).
        h.assertValueEqual(m.add(new UnsavableKey(), reg, 2, 1 << 20), BusMemory.AddResult.FULL, "unmeasured key");
        m.remove(DIRT);
        h.assertValueEqual(m.add(SAND, reg, 2, 1 << 20), BusMemory.AddResult.ADDED, "after a removal");

        long room = BusMemory.sizeOf(STONE, reg) + BusMemory.sizeOf(DIRT, reg) - 1;
        var b = new BusMemory();
        h.assertValueEqual(b.add(STONE, reg, 100, room), BusMemory.AddResult.ADDED, "within the byte cap");
        h.assertValueEqual(b.add(DIRT, reg, 100, room), BusMemory.AddResult.FULL, "over the byte cap");
        h.assertTrue(b.isFull(100), "not full after a refused add");
        h.succeed();
    }
}
