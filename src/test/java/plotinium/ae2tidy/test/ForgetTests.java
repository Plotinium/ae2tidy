package plotinium.ae2tidy.test;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.core.definitions.AEItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import plotinium.ae2tidy.Ae2Tidy;
import plotinium.ae2tidy.part.BusMemory;
import plotinium.ae2tidy.part.ForgetMode;

/** Forgetting, prune, remove and add by hand (decision 7, 4, 5, 6). */
@GameTestHolder(Ae2Tidy.ID)
@PrefixGameTestTemplate(false)
public final class ForgetTests {
    private static final AEItemKey STONE = Rig.key(Items.STONE);
    private static final AEItemKey DIRT = Rig.key(Items.DIRT);
    private static final AEItemKey SAND = Rig.key(Items.SAND);
    private static final AEItemKey GRAVEL = Rig.key(Items.GRAVEL);

    private static void fill(Rig r) {
        r.putInChest(new ItemStack(Items.STONE, 4));
        r.putInChest(new ItemStack(Items.DIRT, 4));
    }

    private static void assertLearned(GameTestHelper h, Rig r) {
        h.assertTrue(r.bus.getMemory().contains(STONE) && r.bus.getMemory().contains(DIRT), "not learned yet");
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void immediatelyForgetsWhatLeavesTheChestNeverKeepsIt(GameTestHelper h) {
        var never = Rig.create(h);
        var now = Rig.south(h);
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> fill(never))
                .thenWaitUntil(() -> {
                    assertLearned(h, never);
                    assertLearned(h, now);
                })
                .thenExecute(() -> {
                    h.assertTrue(now.bus.setForgetMode(ForgetMode.IMMEDIATELY), "nothing absent, yet refused");
                    never.takeFromChest(Items.DIRT);
                })
                .thenWaitUntil(() -> h.assertFalse(now.bus.getMemory().contains(DIRT), "dirt not forgotten"))
                .thenExecute(() -> {
                    h.assertTrue(now.bus.getMemory().contains(STONE), "stone, still in the chest, forgotten");
                    h.assertTrue(never.bus.getMemory().contains(DIRT), "never forget mode forgot dirt");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void forgetImmediatelyWithAbsentEntriesNeedsConfirmation(GameTestHelper h) {
        var r = Rig.create(h);
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> fill(r))
                .thenWaitUntil(() -> assertLearned(h, r))
                .thenExecute(() -> r.takeFromChest(Items.DIRT))
                .thenWaitUntil(() -> h.assertValueEqual(r.bus.getAbsentCount(), 1, "absent entries"))
                .thenExecute(() -> {
                    h.assertFalse(r.bus.setForgetMode(ForgetMode.IMMEDIATELY), "switched without confirmation");
                    h.assertValueEqual(r.bus.getMemory().mode(), ForgetMode.NEVER, "mode");
                })
                .thenIdle(80)
                .thenExecute(() -> {
                    h.assertTrue(r.bus.getMemory().contains(DIRT), "dirt forgotten without confirmation");
                    r.bus.confirmForgetImmediately();
                    h.assertValueEqual(r.bus.getMemory().mode(), ForgetMode.IMMEDIATELY, "mode after confirming");
                    h.assertFalse(r.bus.getMemory().contains(DIRT), "confirming kept dirt");
                    h.assertTrue(r.bus.getMemory().contains(STONE), "confirming removed stone");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void afterTimeForgetsOnlyWhileTheChestIsConnected(GameTestHelper h) {
        var a = Rig.create(h, 1);
        var b = Rig.create(h, 3);
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    fill(a);
                    fill(b);
                })
                .thenWaitUntil(() -> {
                    assertLearned(h, a);
                    assertLearned(h, b);
                })
                .thenExecute(() -> {
                    for (var r : new Rig[] { a, b }) {
                        h.assertTrue(r.bus.setForgetMode(ForgetMode.AFTER_TIME), "after a time refused");
                        h.assertTrue(r.bus.setForgetDelay(30), "30 seconds refused");
                    }
                    h.assertFalse(a.bus.setForgetDelay(31), "31 seconds accepted");
                    a.takeFromChest(Items.DIRT);
                    b.takeFromChest(Items.DIRT);
                    h.setBlock(b.chestPos, Blocks.AIR);
                })
                .thenIdle(400)
                .thenExecute(() -> h.assertTrue(a.bus.getMemory().contains(DIRT), "forgotten before 30 seconds"))
                .thenWaitUntil(() -> h.assertFalse(a.bus.getMemory().contains(DIRT), "not forgotten after 30 s"))
                .thenExecute(() -> {
                    h.assertTrue(a.bus.getMemory().contains(STONE), "stone, in the chest, forgotten");
                    h.assertTrue(b.bus.getMemory().contains(DIRT), "dirt forgotten with the chest broken");
                    h.assertTrue(b.bus.getMemory().contains(STONE), "stone forgotten with the chest broken");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void brokenOrReplacedChestHoldsTheEntriesUntilSeenAgain(GameTestHelper h) {
        var a = Rig.create(h, 1);
        var b = Rig.create(h, 3);
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    fill(a);
                    fill(b);
                })
                .thenWaitUntil(() -> {
                    assertLearned(h, a);
                    assertLearned(h, b);
                })
                .thenExecute(() -> {
                    h.assertTrue(a.bus.setForgetMode(ForgetMode.IMMEDIATELY), "a refused forget immediately");
                    h.assertTrue(b.bus.setForgetMode(ForgetMode.IMMEDIATELY), "b refused forget immediately");
                    h.setBlock(b.chestPos, Blocks.AIR);
                    a.takeFromChest(Items.DIRT);
                })
                .thenWaitUntil(() -> h.assertFalse(a.bus.getMemory().contains(DIRT), "a did not forget dirt"))
                .thenIdle(80)
                .thenExecute(() -> {
                    assertLearned(h, b);
                    // A player action reads the chest now: with no chest, it still forgets nothing.
                    h.assertTrue(b.bus.setForgetMode(ForgetMode.AFTER_TIME), "mode change refused");
                    h.assertTrue(b.bus.setForgetMode(ForgetMode.IMMEDIATELY), "refused with no chest to read");
                    h.assertFalse(b.bus.removeEntry(SAND), "removed sand, never added");
                    assertLearned(h, b);
                    h.setBlock(b.chestPos, Blocks.CHEST);
                })
                .thenWaitUntil(() -> h.assertTrue(b.bus.getMemory().isHeld(STONE), "stone not held"))
                .thenIdle(80)
                .thenExecute(() -> {
                    assertLearned(h, b);
                    h.assertTrue(b.bus.getMemory().isHeld(DIRT), "dirt not held");
                    b.putInChest(new ItemStack(Items.STONE));
                })
                .thenWaitUntil(() -> h.assertFalse(b.bus.getMemory().isHeld(STONE), "stone, seen, still held"))
                .thenExecute(() -> b.takeFromChest(Items.STONE))
                .thenWaitUntil(() -> h.assertFalse(b.bus.getMemory().contains(STONE), "stone not forgotten"))
                .thenExecute(() -> {
                    h.assertTrue(b.bus.getMemory().contains(DIRT), "held dirt forgotten");
                    h.assertTrue(b.bus.setForgetMode(ForgetMode.AFTER_TIME), "mode change refused");
                    h.assertTrue(b.bus.getMemory().isHeld(DIRT), "a mode change released dirt");
                    h.assertFalse(b.bus.setForgetMode(ForgetMode.IMMEDIATELY), "switched with held dirt");
                    b.bus.confirmForgetImmediately();
                    h.assertFalse(b.bus.getMemory().contains(DIRT), "confirming kept held dirt");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void chestReplacedAtOnceByAnotherContainerHoldsTheEntries(GameTestHelper h) {
        var r = Rig.create(h);
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> fill(r))
                .thenWaitUntil(() -> assertLearned(h, r))
                .thenExecute(() -> {
                    h.assertTrue(r.bus.setForgetMode(ForgetMode.IMMEDIATELY), "forget immediately refused");
                    h.setBlock(r.chestPos, Blocks.BARREL);
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    var barrel = (net.minecraft.world.level.block.entity.BarrelBlockEntity) h
                            .getBlockEntity(r.chestPos);
                    barrel.setItem(0, new ItemStack(Items.SAND));
                    barrel.setChanged();
                })
                .thenWaitUntil(() -> h.assertTrue(r.bus.getMemory().contains(SAND), "sand in the barrel not learned"))
                .thenExecute(() -> {
                    assertLearned(h, r);
                    h.assertTrue(r.bus.getMemory().isHeld(DIRT), "dirt not held");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void doubleChestHalfAddedIsSeenHalfBrokenHoldsItsEntries(GameTestHelper h) {
        var r = Rig.create(h);
        var half = new BlockPos(2, 1, 2);
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    r.putInChest(new ItemStack(Items.STONE, 4));
                    h.setBlock(half, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH)
                            .setValue(ChestBlock.TYPE, ChestType.RIGHT));
                    h.assertValueEqual(h.getBlockState(r.chestPos).getValue(ChestBlock.TYPE), ChestType.LEFT,
                            "the chest did not become double");
                    var other = (ChestBlockEntity) h.getBlockEntity(half);
                    other.setItem(0, new ItemStack(Items.DIRT, 4));
                    other.setChanged();
                })
                .thenWaitUntil(() -> assertLearned(h, r))
                .thenExecute(() -> {
                    h.assertTrue(r.bus.setForgetMode(ForgetMode.IMMEDIATELY), "forget immediately refused");
                    h.setBlock(half, Blocks.AIR);
                })
                .thenIdle(80)
                .thenExecute(() -> {
                    h.assertTrue(r.bus.getMemory().contains(DIRT), "dirt of the broken half forgotten");
                    r.takeFromChest(Items.STONE);
                })
                .thenWaitUntil(() -> h.assertFalse(r.bus.getMemory().contains(STONE), "stone not forgotten"))
                .thenExecute(() -> h.assertTrue(r.bus.getMemory().isHeld(DIRT), "dirt not held"))
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void pruneAndRemoveOnlyTakeWhatIsNotInTheChest(GameTestHelper h) {
        var never = Rig.create(h);
        var timed = Rig.south(h);
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> fill(never))
                .thenWaitUntil(() -> {
                    assertLearned(h, never);
                    assertLearned(h, timed);
                })
                .thenExecute(() -> {
                    h.assertTrue(timed.bus.setForgetMode(ForgetMode.AFTER_TIME), "after a time refused");
                    never.takeFromChest(Items.DIRT);
                })
                .thenWaitUntil(() -> h.assertValueEqual(never.bus.getAbsentCount(), 1, "absent entries"))
                .thenExecute(() -> {
                    h.assertValueEqual(timed.bus.prune(), 0, "prune while forgetting by itself");
                    h.assertTrue(timed.bus.getMemory().contains(DIRT), "prune removed dirt while forgetting");
                    h.assertFalse(never.bus.removeEntry(STONE), "removed stone, which is in the chest");
                    h.assertTrue(never.bus.getMemory().contains(STONE), "stone left the memory");
                    h.assertTrue(timed.bus.removeEntry(DIRT), "dirt, not in the chest, not removed");
                    h.assertFalse(timed.bus.getMemory().contains(DIRT), "removed dirt still there");
                    never.bus.addEntry(SAND);
                    h.assertValueEqual(never.bus.prune(), 2, "pruned entries (dirt and sand)");
                    h.assertTrue(never.bus.getMemory().contains(STONE), "prune removed stone");
                    h.assertFalse(never.bus.getMemory().contains(DIRT), "prune kept dirt");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void addByHandOnlyInNeverModeAndNeverExcluded(GameTestHelper h) {
        var never = Rig.create(h);
        var timed = Rig.south(h);
        var worn = new ItemStack(Items.IRON_SWORD);
        worn.setDamageValue(10);
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    h.assertTrue(timed.bus.setForgetMode(ForgetMode.AFTER_TIME), "after a time refused");
                    h.assertValueEqual(timed.bus.addEntry(SAND), BusMemory.AddResult.REFUSED, "add while forgetting");
                    h.assertValueEqual(never.bus.addEntry(SAND), BusMemory.AddResult.ADDED, "add in never mode");
                })
                .thenWaitUntil(() -> h.assertValueEqual(never.insert(SAND, 1), 1L, "sand added by hand, inserted"))
                .thenExecute(() -> {
                    h.assertValueEqual(timed.insert(GRAVEL, 1), 0L, "gravel, never added");
                    never.bus.getConfig().setStack(0, new GenericStack(GRAVEL, 1));
                    h.assertValueEqual(never.bus.addEntry(GRAVEL), BusMemory.AddResult.REFUSED, "excluded add");
                    h.assertFalse(never.bus.getMemory().contains(GRAVEL), "excluded gravel in the memory");
                    never.bus.getUpgrades().addItems(AEItems.FUZZY_CARD.stack());
                    h.assertValueEqual(never.bus.addEntry(AEItemKey.of(worn)), BusMemory.AddResult.ADDED, "sword");
                    h.assertTrue(never.bus.getMemory().contains(Rig.key(Items.IRON_SWORD)), "no plain sword");
                })
                .thenSucceed();
    }
}
