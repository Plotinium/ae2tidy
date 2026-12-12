package plotinium.ae2tidy.test;

import appeng.api.ids.AEComponents;
import appeng.api.parts.PartHelper;
import appeng.api.util.AEColor;
import appeng.core.definitions.AEParts;
import appeng.parts.storagebus.StorageBusPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.core.definitions.AEItems;
import appeng.items.tools.MemoryCardItem;
import appeng.util.SettingsFrom;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import plotinium.ae2tidy.Ae2Tidy;
import plotinium.ae2tidy.part.BusMemory;
import plotinium.ae2tidy.part.ForgetMode;
import plotinium.ae2tidy.part.InventoryBusPart;

/** The memory saved with the part, and copied with the memory card (decision B). */
@GameTestHolder(Ae2Tidy.ID)
@PrefixGameTestTemplate(false)
public final class PersistenceTests {
    private static final AEItemKey STONE = Rig.key(Items.STONE);
    private static final AEItemKey DIRT = Rig.key(Items.DIRT);
    private static final AEItemKey SAND = Rig.key(Items.SAND);
    private static final AEItemKey GRAVEL = Rig.key(Items.GRAVEL);

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void savedMemoryComesBackAndLoadingDoesNotWipeIt(GameTestHelper h) {
        var a = Rig.create(h, 1);
        var b = Rig.create(h, 3);
        var reg = h.getLevel().registryAccess();
        var saved = new CompoundTag();
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    a.putInChest(new ItemStack(Items.STONE, 4));
                    a.putInChest(new ItemStack(Items.DIRT, 4));
                })
                .thenWaitUntil(() -> h.assertTrue(a.bus.getMemory().size() == 2, "not learned yet"))
                .thenExecute(() -> {
                    a.bus.setForgetDelay(60);
                    h.assertTrue(a.bus.setForgetMode(ForgetMode.IMMEDIATELY), "forget immediately refused");
                    a.bus.getConfig().setStack(0, new GenericStack(GRAVEL, 1));
                    a.bus.setPriority(7);
                    a.bus.writeToNBT(saved, reg);
                    var entries = saved.getCompound("memory").getList("entries", Tag.TAG_COMPOUND);
                    var removedMod = entries.getCompound(0).copy();
                    removedMod.getCompound("k").putString("id", "nomod:nothing");
                    entries.add(removedMod);
                    entries.add(new CompoundTag());
                    var unknownType = new CompoundTag();
                    unknownType.putString("#t", "nomod:thing");
                    var corrupt = new CompoundTag();
                    corrupt.put("k", unknownType);
                    entries.add(corrupt);

                    b.bus.readFromNBT(saved, reg);
                    // AE2 keeps a key it cannot read as missing content and saves it back as it was; an entry
                    // without a key is skipped.
                    h.assertValueEqual(b.bus.getMemory().size(), 4, "entries read");
                    var again = new CompoundTag();
                    b.bus.writeToNBT(again, reg);
                    var text = again.getCompound("memory").toString();
                    h.assertTrue(text.contains("nomod:nothing") && text.contains("nomod:thing"), "unread keys lost");
                    h.assertTrue(b.bus.getMemory().contains(STONE) && b.bus.getMemory().contains(DIRT), "entries");
                    h.assertValueEqual(b.bus.getMemory().mode(), ForgetMode.IMMEDIATELY, "mode");
                    h.assertValueEqual(b.bus.getMemory().delaySeconds(), 60, "delay");
                    h.assertValueEqual(b.bus.getPriority(), 7, "priority");
                    h.assertTrue(b.bus.isExcluded(GRAVEL), "exclusion");
                    a.takeFromChest(Items.DIRT);
                })
                .thenWaitUntil(() -> h.assertFalse(a.bus.getMemory().contains(DIRT), "a did not forget dirt"))
                .thenIdle(80)
                .thenExecute(() -> {
                    // b's chest is empty: what was loaded is held, not forgotten.
                    h.assertTrue(b.bus.getMemory().contains(STONE) && b.bus.getMemory().contains(DIRT),
                            "loading next to an empty chest wiped the memory");
                    h.assertTrue(b.bus.getMemory().isHeld(DIRT), "dirt not held");
                    var heldSaved = new CompoundTag();
                    b.bus.writeToNBT(heldSaved, reg);
                    // a has stone but not dirt, and is past its first scan: only the saved flag keeps dirt.
                    a.bus.readFromNBT(heldSaved, reg);
                })
                .thenIdle(80)
                .thenExecute(() -> {
                    h.assertTrue(a.bus.getMemory().contains(DIRT), "the saved held flag was lost");
                    h.assertFalse(a.bus.getMemory().isHeld(STONE), "stone, in a's chest, still held");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void memoryCardCopiesSettingsAndMemoryWithinTheTargetsRules(GameTestHelper h) {
        var a = Rig.create(h, 1);
        var b = Rig.create(h, 3);
        var worn = new ItemStack(Items.IRON_SWORD);
        worn.setDamageValue(10);
        var wornKey = AEItemKey.of(worn);
        var freshKey = Rig.key(Items.IRON_SWORD);
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    a.putInChest(worn);
                    a.putInChest(new ItemStack(Items.STONE));
                    b.putInChest(new ItemStack(Items.SAND));
                    b.bus.getUpgrades().addItems(AEItems.FUZZY_CARD.stack());
                })
                .thenWaitUntil(() -> {
                    h.assertTrue(a.bus.getMemory().contains(wornKey) && a.bus.getMemory().contains(STONE), "a");
                    h.assertTrue(b.bus.getMemory().contains(SAND), "b did not learn sand");
                })
                .thenExecute(() -> {
                    // Exact without the fuzzy card on a; on b, with the card, it excludes every sword.
                    a.bus.getConfig().setStack(0, new GenericStack(freshKey, 1));
                    h.assertTrue(a.bus.getMemory().contains(wornKey), "a lost the worn sword");
                    a.bus.setForgetDelay(30);

                    h.assertTrue(a.bus.exportSettings(SettingsFrom.DISMANTLE_ITEM)
                            .get(Ae2Tidy.EXPORTED_MEMORY.get()) == null, "breaking the part keeps the memory");
                    var settings = a.bus.exportSettings(SettingsFrom.MEMORY_CARD);
                    h.assertTrue(settings.get(Ae2Tidy.EXPORTED_MEMORY.get()).contains("entries"), "no memory");

                    b.bus.importSettings(SettingsFrom.MEMORY_CARD, settings, null);
                    h.assertTrue(b.bus.getMemory().contains(STONE), "stone not pasted");
                    h.assertFalse(b.bus.getMemory().contains(wornKey), "pasted a sword excluded on b");
                    h.assertFalse(b.bus.getMemory().contains(SAND), "pasting did not replace the memory");
                    h.assertValueEqual(b.bus.getMemory().delaySeconds(), 30, "delay");
                    h.assertTrue(b.bus.isExcluded(wornKey), "exclusion not pasted");

                    var card = AEItems.MEMORY_CARD.stack();
                    card.applyComponents(settings);
                    h.assertTrue(card.has(Ae2Tidy.EXPORTED_MEMORY.get()), "the card has no memory");
                    MemoryCardItem.clearCard(card);
                    h.assertFalse(card.has(Ae2Tidy.EXPORTED_MEMORY.get()), "clearing the card kept the memory");
                    h.assertFalse(card.has(AEComponents.EXPORTED_SETTINGS), "clearing the card kept AE2 settings");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void fuzzyCardGroupsTheVariantsAlreadyAcceptedButNotMissingContent(GameTestHelper h) {
        var plain = Rig.create(h, 1);
        var fuzzy = Rig.create(h, 3);
        var reg = h.getLevel().registryAccess();
        var worn = new ItemStack(Items.IRON_SWORD);
        worn.setDamageValue(10);
        var worse = new ItemStack(Items.IRON_SWORD);
        worse.setDamageValue(100);
        var sword = Rig.key(Items.IRON_SWORD);
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    for (var r : new Rig[] { plain, fuzzy }) {
                        r.putInChest(worn.copy());
                        r.putInChest(worse.copy());
                    }
                })
                .thenWaitUntil(() -> {
                    h.assertValueEqual(plain.bus.getMemory().size(), 2, "plain: two variants");
                    h.assertValueEqual(fuzzy.bus.getMemory().size(), 2, "fuzzy: two variants before the card");
                })
                .thenExecute(() -> {
                    fuzzy.bus.getUpgrades().addItems(AEItems.FUZZY_CARD.stack());
                    var m = fuzzy.bus.getMemory();
                    h.assertValueEqual(m.size(), 1, "variants not grouped by the card");
                    h.assertTrue(m.contains(sword) && m.isPresent(sword), "no present plain sword");
                    h.assertValueEqual(m.views().size(), 1, "the screen shows the variants");
                    h.assertValueEqual(m.bytes(), (long) BusMemory.sizeOf(sword, reg), "bytes after grouping");
                    h.assertValueEqual(plain.bus.getMemory().size(), 2, "the bus without the card grouped");

                    // Paste from a memory card into a bus with the card.
                    var card = plain.bus.exportSettings(SettingsFrom.MEMORY_CARD);
                    h.assertValueEqual(card.get(Ae2Tidy.EXPORTED_MEMORY.get()).getList("entries", Tag.TAG_COMPOUND)
                            .size(), 2, "variants on the card");
                    fuzzy.bus.importSettings(SettingsFrom.MEMORY_CARD, card, null);
                    h.assertValueEqual(m.size(), 1, "pasted variants not grouped");
                    h.assertTrue(m.contains(sword), "no pasted plain sword");

                    // Load: the variants of the bus without the card, one held, and two unreadable keys, saved
                    // with the card.
                    var source = new CompoundTag();
                    plain.bus.writeToNBT(source, reg);
                    var entries = source.getCompound("memory").getList("entries", Tag.TAG_COMPOUND);
                    entries.getCompound(0).putBoolean("h", true);
                    for (int i = 0; i < 2; i++) {
                        var removedMod = entries.getCompound(i).copy();
                        removedMod.getCompound("k").putString("id", "nomod:nothing");
                        removedMod.remove("h");
                        entries.add(removedMod);
                    }
                    var saved = new CompoundTag();
                    fuzzy.bus.writeToNBT(saved, reg);
                    saved.put("memory", source.getCompound("memory"));
                    plain.bus.readFromNBT(saved, reg);
                    var l = plain.bus.getMemory();
                    h.assertTrue(plain.bus.isFuzzy(), "the card was not loaded");
                    h.assertValueEqual(l.size(), 3, "entries after loading (sword and two unreadable keys)");
                    h.assertTrue(l.contains(sword) && l.isHeld(sword), "the loaded sword is not held");
                    long bytes = 0;
                    for (var v : l.views()) {
                        bytes += BusMemory.sizeOf(v.key(), reg);
                    }
                    h.assertValueEqual(l.bytes(), bytes, "bytes after loading");
                    var again = new CompoundTag();
                    plain.bus.writeToNBT(again, reg);
                    var text = again.getCompound("memory").toString();
                    h.assertTrue(text.contains("nomod:nothing"), "unreadable keys lost");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void memoryCardDoesNotMixExclusionsWithAe2Filters(GameTestHelper h) {
        var ours = Rig.create(h, 1).bus;
        var storageBus = ae2StorageBus(h, 1);
        var otherStorageBus = ae2StorageBus(h, 3);
        ours.getConfig().setStack(0, new GenericStack(GRAVEL, 1));
        storageBus.getConfig().setStack(0, new GenericStack(SAND, 1));
        var ourCard = ours.exportSettings(SettingsFrom.MEMORY_CARD);
        var ae2Card = storageBus.exportSettings(SettingsFrom.MEMORY_CARD);

        MemoryCardItem.importGenericSettings(otherStorageBus, ae2Card, null);
        h.assertValueEqual(otherStorageBus.getConfig().getKey(0), SAND, "AE2 to AE2 filter copy");
        MemoryCardItem.importGenericSettings(storageBus, ourCard, null);
        h.assertValueEqual(storageBus.getConfig().getKey(0), SAND, "our exclusions became an AE2 filter");
        MemoryCardItem.importGenericSettings(ours, ae2Card, null);
        h.assertTrue(ours.isExcluded(GRAVEL), "AE2's card replaced our exclusions");
        h.assertFalse(ours.isExcluded(SAND), "an AE2 filter became an exclusion");
        h.succeed();
    }

    private static StorageBusPart ae2StorageBus(GameTestHelper h, int x) {
        var pos = h.absolutePos(new BlockPos(x, 1, 4));
        PartHelper.setPart(h.getLevel(), pos, null, null, AEParts.GLASS_CABLE.item(AEColor.TRANSPARENT));
        return PartHelper.setPart(h.getLevel(), pos, Direction.UP, null, AEParts.STORAGE_BUS.asItem());
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void heavyMemoryStaysOffTheCardAndTheRestIsCopied(GameTestHelper h) {
        var a = Rig.create(h, 1);
        var b = Rig.create(h, 3);
        h.startSequence()
                .thenIdle(20)
                .thenExecute(() -> b.putInChest(new ItemStack(Items.SAND)))
                .thenWaitUntil(() -> h.assertTrue(b.bus.getMemory().contains(SAND), "b did not learn sand"))
                .thenExecute(() -> {
                    var name = "x".repeat(300);
                    for (int i = 0; i < 300; i++) {
                        var stack = new ItemStack(Items.STONE);
                        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name + i));
                        a.bus.addEntry(AEItemKey.of(stack));
                    }
                    h.assertValueEqual(a.bus.getMemory().size(), 300, "entries added");
                    h.assertTrue(a.bus.getMemory().bytes() > InventoryBusPart.CARD_MEMORY_LIMIT, "not heavy");
                    a.bus.setForgetDelay(30);
                    a.bus.getConfig().setStack(0, new GenericStack(GRAVEL, 1));

                    var settings = a.bus.exportSettings(SettingsFrom.MEMORY_CARD);
                    var card = settings.get(Ae2Tidy.EXPORTED_MEMORY.get());
                    h.assertFalse(card.contains("entries"), "a heavy memory went on the card");
                    h.assertValueEqual(card.getInt("forgetDelay"), 30, "delay on the card");

                    b.bus.importSettings(SettingsFrom.MEMORY_CARD, settings, null);
                    h.assertTrue(b.bus.getMemory().contains(SAND), "a card without memory wiped b's memory");
                    h.assertValueEqual(b.bus.getMemory().delaySeconds(), 30, "delay not pasted");
                    h.assertTrue(b.bus.isExcluded(GRAVEL), "exclusion not pasted");
                })
                .thenSucceed();
    }
}
