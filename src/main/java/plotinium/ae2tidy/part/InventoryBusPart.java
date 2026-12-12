/*
 * This file is part of AE2 Tidy.
 * Adapted from appeng.parts.storagebus.StorageBusPart of Applied Energistics 2,
 * Copyright (c) 2013 - 2015, AlgorithmX2. Modified for AE2 Tidy in 2026: its own filter and memory, in place of
 * the partition list, inverter, void card and storage filter settings; it keeps ticking while connected to learn.
 *
 * Licensed under the GNU Lesser General Public License version 3 or later, see LICENSE.
 */
package plotinium.ae2tidy.part;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import appeng.api.AECapabilities;
import appeng.api.behaviors.ExternalStorageStrategy;
import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.config.Setting;
import appeng.api.config.Settings;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.parts.IPartCollisionHelper;
import appeng.api.parts.IPartItem;
import appeng.api.parts.IPartModel;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.IStorageMounts;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.MEStorage;
import appeng.api.util.AECableType;
import appeng.api.util.IConfigManager;
import appeng.api.util.IConfigManagerBuilder;
import appeng.core.AppEng;
import appeng.core.definitions.AEItems;
import appeng.core.settings.TickRates;
import appeng.helpers.IPriorityHost;
import appeng.me.storage.CompositeStorage;
import appeng.me.storage.ITickingMonitor;
import appeng.me.storage.NullInventory;
import appeng.menu.ISubMenu;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import appeng.parts.PartAdjacentApi;
import appeng.parts.PartModel;
import appeng.parts.automation.StackWorldBehaviors;
import appeng.parts.automation.UpgradeablePart;
import appeng.util.ConfigInventory;
import appeng.util.Platform;
import appeng.util.SettingsFrom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.ICapabilityInvalidationListener;
import plotinium.ae2tidy.Ae2Tidy;
import plotinium.ae2tidy.Ae2TidyConfig;
import plotinium.ae2tidy.menu.InventoryBusMenu;

public class InventoryBusPart extends UpgradeablePart
        implements IGridTickable, IStorageProvider, IPriorityHost {

    public static final ResourceLocation MODEL_BASE = Ae2Tidy.id("part/inventory_bus_base");
    private static final IPartModel MODELS_OFF = new PartModel(MODEL_BASE, AppEng.makeId("part/storage_bus_off"));
    private static final IPartModel MODELS_ON = new PartModel(MODEL_BASE, AppEng.makeId("part/storage_bus_on"));
    private static final IPartModel MODELS_HAS_CHANNEL = new PartModel(MODEL_BASE,
            AppEng.makeId("part/storage_bus_has_channel"));

    /** As on AE2's storage bus. */
    public static final int DEFAULT_PRIORITY = 0;

    /** The excluded keys, set by hand only. */
    private final ConfigInventory config = ConfigInventory.configTypes(63).changeListener(this::onConfigurationChanged)
            .build();
    private int priority = DEFAULT_PRIORITY;

    /** What the network sees: the chest through the exclusions and the memory. Lives as long as the part. */
    private final NetworkView handler = new NetworkView();
    /** The chest as AE2's storage bus sees it: only what can be extracted. */
    private MEStorage delegate = NullInventory.of();
    /** The whole chest, unextractable stacks included, for learning and for "is it in the chest". */
    private Collection<MEStorage> scanSources = List.of();
    @Nullable
    private Component handlerDescription;
    private final PartAdjacentApi<MEStorage> adjacentStorageAccessor;
    @Nullable
    private Map<AEKeyType, ExternalStorageStrategy> externalStorageStrategies;
    private boolean wasOnline = false;
    private PendingUpdateStatus updateStatus = PendingUpdateStatus.FAST_UPDATE;
    @Nullable
    private ITickingMonitor monitor = null;

    /** The most bytes of accepted list a memory card takes. */
    public static final int CARD_MEMORY_LIMIT = 65536;

    private final BusMemory memory = new BusMemory();
    private boolean memoryLeftOffCard;
    private Set<AEKey> excluded = Set.of();
    private boolean fuzzy;
    /** The next scan is the first since the chest was (re)connected: absent entries are held, not forgotten. */
    private boolean holdAbsentOnNextScan = true;
    private boolean connected;
    private final KeyCounter inChest = new KeyCounter();
    private List<Long> excludedCounts = List.of();

    // Stored as a field because it will be stored in a WeakReference by the capability invalidation system.
    private final ICapabilityInvalidationListener capabilityListener = () -> {
        if (!PartAdjacentApi.isPartValid(this)) {
            return false;
        }
        this.onCapabilityInvalidation();
        return true;
    };

    public InventoryBusPart(IPartItem<?> partItem) {
        super(partItem);
        this.adjacentStorageAccessor = new PartAdjacentApi<>(this, AECapabilities.ME_STORAGE);
        getMainNode()
                .addService(IStorageProvider.class, this)
                .addService(IGridTickable.class, this);
    }

    @Override
    protected void registerSettings(IConfigManagerBuilder builder) {
        super.registerSettings(builder);
        builder.registerSetting(Settings.ACCESS, AccessRestriction.READ_WRITE);
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        if (getLevel() instanceof ServerLevel serverLevel) {
            serverLevel.registerCapabilityListener(getTargetPos(), this.capabilityListener);
        }
    }

    private BlockPos getTargetPos() {
        return getBlockEntity().getBlockPos().relative(getSide());
    }

    @Override
    protected final void onMainNodeStateChanged(IGridNodeListener.State reason) {
        var currentOnline = this.getMainNode().isOnline();
        if (this.wasOnline != currentOnline) {
            this.wasOnline = currentOnline;
            this.getHost().markForUpdate();
            remountStorage();
        }
    }

    private void remountStorage() {
        IStorageProvider.requestUpdate(getMainNode());
    }

    @Override
    public void onSettingChanged(IConfigManager manager, Setting<?> setting) {
        this.onConfigurationChanged();
        this.getHost().markForSave();
    }

    @Override
    public final void upgradesChanged() {
        super.upgradesChanged();
        this.onConfigurationChanged();
    }

    protected void onConfigurationChanged() {
        applyExclusions(getLevel() == null ? null : getLevel().registryAccess());
        if (getMainNode().isReady()) {
            updateTarget(true);
        }
        if (getHost() != null) {
            getHost().markForSave();
        }
    }

    /**
     * Reads the excluded slots in use and removes what they exclude from the memory. With the fuzzy card, groups the
     * memory; without registries (while loading) it is grouped by the load itself.
     */
    private void applyExclusions(@Nullable HolderLookup.Provider registries) {
        this.fuzzy = isUpgradedWith(AEItems.FUZZY_CARD);
        if (fuzzy && registries != null) {
            memory.group(registries);
        }
        var keys = new HashSet<AEKey>();
        var slotsToUse = 18 + getInstalledUpgrades(AEItems.CAPACITY_CARD) * 9;
        for (var x = 0; x < config.size() && x < slotsToUse; x++) {
            var key = config.getKey(x);
            if (key != null) {
                keys.add(fuzzy ? key.dropSecondary() : key);
            }
        }
        this.excluded = keys;
        memory.removeIf(this::isExcluded);
        countExcluded();
    }

    public boolean isExcluded(AEKey what) {
        return !excluded.isEmpty() && excluded.contains(fuzzy ? what.dropSecondary() : what);
    }

    /** Schedule a re-evaluation of the target inventory on the next tick, waking the device. */
    private void scheduleUpdate() {
        if (isClientSide()) {
            return;
        }
        this.updateStatus = PendingUpdateStatus.FAST_UPDATE;
        getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
    }

    @Override
    public void readFromNBT(CompoundTag data, HolderLookup.Provider registries) {
        super.readFromNBT(data, registries);
        this.priority = data.getInt("priority");
        config.readFromChildTag(data, "config", registries);
        var saved = data.getCompound("memory");
        memory.readSettings(saved);
        memory.readEntries(saved.getList("entries", Tag.TAG_COMPOUND), registries);
        applyExclusions(registries);
    }

    @Override
    public void writeToNBT(CompoundTag data, HolderLookup.Provider registries) {
        super.writeToNBT(data, registries);
        data.putInt("priority", this.priority);
        config.writeToChildTag(data, "config", registries);
        var saved = new CompoundTag();
        memory.writeSettings(saved);
        saved.put("entries", memory.writeEntries(registries, true));
        data.put("memory", saved);
    }

    @Override
    public void exportSettings(SettingsFrom mode, DataComponentMap.Builder builder) {
        super.exportSettings(mode, builder);
        if (mode != SettingsFrom.MEMORY_CARD) {
            return; // Breaking the part loses the memory, as AE2 parts lose their filters.
        }
        var card = new CompoundTag();
        memory.writeSettings(card);
        config.writeToChildTag(card, "excluded", getLevel().registryAccess());
        var entries = memory.writeEntries(getLevel().registryAccess(), false);
        // An item's data goes to every client that sees it: a heavy list stays off the card.
        if (entries.sizeInBytes() <= CARD_MEMORY_LIMIT) {
            card.put("entries", entries);
        } else {
            memoryLeftOffCard = true;
        }
        builder.set(Ae2Tidy.EXPORTED_MEMORY.get(), card);
    }

    @Override
    public void importSettings(SettingsFrom mode, DataComponentMap input, @Nullable Player player) {
        super.importSettings(mode, input, player);
        var card = input.get(Ae2Tidy.EXPORTED_MEMORY.get());
        if (mode != SettingsFrom.MEMORY_CARD || card == null || isClientSide()) {
            return;
        }
        memory.readSettings(card);
        if (card.contains("excluded")) {
            config.readFromChildTag(card, "excluded", getLevel().registryAccess());
        }
        applyExclusions(getLevel().registryAccess());
        if (card.contains("entries", Tag.TAG_LIST)) {
            var registries = getLevel().registryAccess();
            memory.clear();
            int skipped = 0;
            for (var key : BusMemory.readKeys(card.getList("entries", Tag.TAG_COMPOUND), registries)) {
                if (isExcluded(key) || !handlesKeyType(key.getType())) {
                    continue;
                }
                if (memory.learn(key, fuzzy, registries, Ae2TidyConfig.maxEntries(),
                        Ae2TidyConfig.maxBytes()) == BusMemory.AddResult.FULL) {
                    skipped++;
                }
            }
            if (skipped > 0 && player != null) {
                player.displayClientMessage(Component.translatable("message.ae2tidy.memory_partly_pasted", skipped),
                        false);
            }
        }
        // Pasted entries the chest does not have are held, like after a chest change.
        holdAbsentOnNextScan = true;
        getHost().markForSave();
    }

    @Override
    public boolean onUseItemOn(ItemStack heldItem, Player player, InteractionHand hand, Vec3 pos) {
        memoryLeftOffCard = false;
        var used = super.onUseItemOn(heldItem, player, hand, pos);
        if (memoryLeftOffCard && !isClientSide()) {
            player.displayClientMessage(Component.translatable("message.ae2tidy.memory_not_copied"), false);
        }
        memoryLeftOffCard = false;
        return used;
    }

    @Override
    public boolean onUseWithoutItem(Player player, Vec3 pos) {
        if (!isClientSide()) {
            MenuOpener.open(InventoryBusMenu.TYPE, player, MenuLocators.forPart(this));
        }
        return true;
    }

    @Override
    public void returnToMainMenu(Player player, ISubMenu subMenu) {
        MenuOpener.returnTo(InventoryBusMenu.TYPE, player, MenuLocators.forPart(this));
    }

    @Override
    public ItemStack getMainMenuIcon() {
        return new ItemStack(getPartItem());
    }

    @Override
    public void getBoxes(IPartCollisionHelper bch) {
        bch.addBox(3, 3, 15, 13, 13, 16);
        bch.addBox(2, 2, 14, 14, 14, 15);
        bch.addBox(5, 5, 12, 11, 11, 14);
    }

    /** One more than the storage bus: 5 capacity cards and a fuzzy card. */
    @Override
    protected int getUpgradeSlots() {
        return 6;
    }

    @Override
    public float getCableConnectionLength(AECableType cable) {
        return 4;
    }

    @Override
    public void onNeighborChanged(BlockGetter level, BlockPos pos, BlockPos neighbor) {
        if (pos.relative(getSide()).equals(neighbor) && !isClientSide()) {
            getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
        }
    }

    @Override
    public TickingRequest getTickingRequest(IGridNode node) {
        return new TickingRequest(TickRates.StorageBus, false);
    }

    @Override
    public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
        if (this.updateStatus != PendingUpdateStatus.NO_UPDATE) {
            this.updateTarget(false);
        }

        var rate = this.monitor != null ? this.monitor.onTick() : null;
        scanChest(Math.min(Math.max(ticksSinceLastCall, 0), TickRates.StorageBus.getMax()));

        if (rate != null) {
            return rate;
        }
        if (isConnected()) {
            return TickRateModulation.SLOWER;
        }
        return this.updateStatus == PendingUpdateStatus.SLOW_UPDATE ? TickRateModulation.IDLE
                : TickRateModulation.SLEEP;
    }

    /** Connected to a chest whose chunk is ticking: only then the bus learns and forgets. */
    public boolean isConnected() {
        return !(delegate instanceof NullInventory) && Platform.areBlockEntitiesTicking(getLevel(), getTargetPos());
    }

    /**
     * Reads the whole chest, learns what is in it and forgets what is gone, as the mode says. Nothing is forgotten
     * while the chest is not connected, and the first scan after a (re)connection holds the absent entries.
     */
    private void scanChest(int elapsed) {
        if (!isConnected()) {
            if (connected) {
                connected = false;
                memory.markDisconnected();
                inChest.clear();
                countExcluded();
            }
            holdAbsentOnNextScan = true;
            return;
        }
        connected = true;
        inChest.clear();
        for (var source : scanSources) {
            source.getAvailableStacks(inChest);
        }
        inChest.removeZeros();

        var registries = getLevel().registryAccess();
        int maxEntries = Ae2TidyConfig.maxEntries();
        int maxBytes = Ae2TidyConfig.maxBytes();
        int before = memory.version();
        // A full list learns nothing: skipping here spares a lookup per key of a big network every scan.
        for (var it = inChest.iterator(); memory.size() < maxEntries && it.hasNext();) {
            var key = it.next().getKey();
            if (!isExcluded(key)) {
                memory.learn(key, fuzzy, registries, maxEntries, maxBytes);
            }
        }
        boolean changed = memory.version() != before;
        changed |= memory.scan(inChest.keySet(), fuzzy, holdAbsentOnNextScan, elapsed);
        holdAbsentOnNextScan = false;
        countExcluded();
        if (changed) {
            getHost().markForSave();
        }
    }

    public BusMemory getMemory() {
        return memory;
    }

    /** Entries not in the chest: what switching to forget immediately would remove. 0 while not connected. */
    public int getAbsentCount() {
        return connected && isConnected() ? memory.absentCount() : 0;
    }

    /**
     * Sets the forget mode chosen by the player, and releases the held entries. Switching to forget immediately while
     * entries are absent is refused: that needs {@link #confirmForgetImmediately()}.
     *
     * @return whether the mode changed
     */
    public boolean setForgetMode(ForgetMode mode) {
        if (mode == memory.mode()) {
            return false;
        }
        if (mode == ForgetMode.IMMEDIATELY) {
            rescan();
            if (getAbsentCount() > 0) {
                return false;
            }
        }
        // Held entries stay held: only the confirmed switch to forget immediately removes them.
        memory.setMode(mode);
        getHost().markForSave();
        return true;
    }

    /** Switches to forget immediately, confirmed by the player: absent entries are removed now. */
    public void confirmForgetImmediately() {
        memory.setMode(ForgetMode.IMMEDIATELY);
        memory.releaseHeld();
        rescan();
        getHost().markForSave();
    }

    public boolean setForgetDelay(int seconds) {
        if (!ForgetMode.isValidDelay(seconds)) {
            return false;
        }
        memory.setDelaySeconds(seconds);
        getHost().markForSave();
        return true;
    }

    /** Removes the entries not in the chest. Only in the never forget mode, and only while connected. */
    public int prune() {
        if (memory.mode() != ForgetMode.NEVER) {
            return 0;
        }
        rescan();
        if (!connected) {
            return 0;
        }
        int removed = memory.removeIf(k -> !memory.isPresent(k));
        if (removed > 0) {
            getHost().markForSave();
        }
        return removed;
    }

    /** Removes one entry, unless it is in the chest: it would come back at once. */
    public boolean removeEntry(AEKey key) {
        rescan();
        if (memory.isPresent(key) || !memory.remove(key)) {
            return false;
        }
        getHost().markForSave();
        return true;
    }

    /** Adds an entry by hand. Only in the never forget mode, never an excluded key, within the caps. */
    public BusMemory.AddResult addEntry(AEKey key) {
        if (memory.mode() != ForgetMode.NEVER || isExcluded(key) || !handlesKeyType(key.getType())) {
            return BusMemory.AddResult.REFUSED;
        }
        var result = memory.learn(key, fuzzy, getLevel().registryAccess(), Ae2TidyConfig.maxEntries(),
                Ae2TidyConfig.maxBytes());
        if (result == BusMemory.AddResult.ADDED) {
            rescan();
            getHost().markForSave();
        }
        return result;
    }

    /** Reads the chest now, so that a player action sees what is in it. */
    private void rescan() {
        if (!isClientSide()) {
            scanChest(0);
        }
    }

    public boolean isFuzzy() {
        return fuzzy;
    }

    public boolean isMemoryFull() {
        return memory.isFull(Ae2TidyConfig.maxEntries());
    }

    /** For each excluded slot in use, how much of it is in the chest. Counted at each scan of the chest. */
    public List<Long> getExcludedCounts() {
        return excludedCounts;
    }

    private void countExcluded() {
        Map<AEKey, Long> fuzzySums = new HashMap<>();
        if (fuzzy && !excluded.isEmpty()) {
            for (var e : inChest) {
                var d = e.getKey().dropSecondary();
                if (excluded.contains(d)) {
                    fuzzySums.merge(d, e.getLongValue(), Long::sum);
                }
            }
        }
        var counts = new ArrayList<Long>();
        var slotsToUse = 18 + getInstalledUpgrades(AEItems.CAPACITY_CARD) * 9;
        for (var x = 0; x < config.size() && x < slotsToUse; x++) {
            var key = config.getKey(x);
            long n = key == null ? 0 : fuzzy ? fuzzySums.getOrDefault(key.dropSecondary(), 0L) : inChest.get(key);
            counts.add(n);
        }
        this.excludedCounts = List.copyOf(counts);
    }

    /** How much of a key is in the chest, every variant with the fuzzy card. Known only while connected. */
    public long getAmountInChest(AEKey key) {
        if (!fuzzy) {
            return inChest.get(key);
        }
        var target = key.dropSecondary();
        long n = 0;
        for (var e : inChest) {
            if (e.getKey().dropSecondary().equals(target)) {
                n += e.getLongValue();
            }
        }
        return n;
    }

    @Nullable
    public Component getConnectedToDescription() {
        return handlerDescription;
    }

    private void onCapabilityInvalidation() {
        // Immediately replace the inventory by a null inventory to avoid any further operations on the old inventory.
        this.delegate = NullInventory.of();
        this.scanSources = List.of();
        // Whatever is connected next may be another chest, or an empty one: hold what it does not have.
        this.holdAbsentOnNextScan = true;
        this.scheduleUpdate();
    }

    private void updateTarget(boolean forceFullUpdate) {
        if (isClientSide()) {
            return; // Part is not part of level yet or its client-side
        }

        MEStorage foundMonitor = null;
        Map<AEKeyType, MEStorage> foundExternalApi = Collections.emptyMap();
        Map<AEKeyType, MEStorage> foundScan = Collections.emptyMap();

        // If the target position is not ticking, don't search for a target.
        if (Platform.areBlockEntitiesTicking(getLevel(), getTargetPos())) {
            this.updateStatus = PendingUpdateStatus.NO_UPDATE;
            // Prioritize a handler to directly link to another ME network
            foundMonitor = adjacentStorageAccessor.find();
            if (foundMonitor == null) {
                foundExternalApi = new IdentityHashMap<>(2);
                foundScan = new IdentityHashMap<>(2);
                findExternalStorages(foundExternalApi, foundScan);
            }
        } else {
            this.updateStatus = PendingUpdateStatus.SLOW_UPDATE;
        }

        if (!forceFullUpdate && this.delegate instanceof CompositeStorage compositeStorage
                && !foundExternalApi.isEmpty()) {
            // Just update the inventory reference, the ticking monitor will take care of the rest.
            compositeStorage.setStorages(foundExternalApi);
            this.scanSources = foundScan.values();
            handlerDescription = compositeStorage.getDescription();
            return;
        } else if (!forceFullUpdate && foundMonitor == this.delegate) {
            // Monitor didn't change, nothing to do!
            return;
        }

        var wasTicking = shouldTick();
        var wasRegistered = this.hasRegisteredCellToNetwork();

        MEStorage newInventory;
        if (foundMonitor != null) {
            newInventory = foundMonitor;
            this.scanSources = List.of(foundMonitor);
        } else if (!foundExternalApi.isEmpty()) {
            newInventory = new CompositeStorage(foundExternalApi);
            this.scanSources = foundScan.values();
        } else {
            newInventory = NullInventory.of();
            this.scanSources = List.of();
        }
        handlerDescription = newInventory instanceof NullInventory ? null : newInventory.getDescription();
        this.delegate = newInventory;
        this.monitor = newInventory instanceof ITickingMonitor tickingMonitor ? tickingMonitor : null;

        if (wasTicking != shouldTick()) {
            getMainNode().ifPresent((grid, node) -> {
                var tm = grid.getTickManager();
                if (shouldTick()) {
                    tm.wakeDevice(node);
                } else {
                    tm.sleepDevice(node);
                }
            });
        }

        if (wasRegistered != this.hasRegisteredCellToNetwork()) {
            remountStorage();
        }
    }

    /** Ticks while connected to anything, also a direct ME storage, to learn from it. */
    private boolean shouldTick() {
        return this.monitor != null || !(this.delegate instanceof NullInventory);
    }

    private boolean hasRegisteredCellToNetwork() {
        return getMainNode().isOnline() && !(this.delegate instanceof NullInventory);
    }

    /** Only the kinds AE2's storage bus handles; {@code foundScan} sees the unextractable stacks too. */
    private void findExternalStorages(Map<AEKeyType, MEStorage> storages, Map<AEKeyType, MEStorage> foundScan) {
        for (var entry : getExternalStorageStrategies().entrySet()) {
            var wrapper = entry.getValue().createWrapper(true, this::invalidateOnExternalStorageChange);
            var whole = entry.getValue().createWrapper(false, () -> {
            });
            if (wrapper != null && whole != null) {
                storages.put(entry.getKey(), wrapper);
                foundScan.put(entry.getKey(), whole);
            }
        }
    }

    /** Whether the bus can hold this kind of key at all. */
    public boolean handlesKeyType(AEKeyType type) {
        return getExternalStorageStrategies().containsKey(type);
    }

    private void invalidateOnExternalStorageChange() {
        getMainNode().ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
    }

    @Override
    public void mountInventories(IStorageMounts mounts) {
        if (this.hasRegisteredCellToNetwork()) {
            mounts.mount(this.handler, priority);
        }
    }

    @Override
    public int getPriority() {
        return this.priority;
    }

    @Override
    public void setPriority(int newValue) {
        this.priority = newValue;
        getHost().markForSave();
        remountStorage();
    }

    /**
     * The excluded slots. Not an AE2 config inventory host on purpose: AE2's memory card would copy them to and from
     * AE2's storage buses, where the same slots are a whitelist. They travel in this mod's own card data.
     */
    public ConfigInventory getConfig() {
        return this.config;
    }

    @Override
    public IPartModel getStaticModels() {
        if (this.isActive() && this.isPowered()) {
            return MODELS_HAS_CHANNEL;
        } else if (this.isPowered()) {
            return MODELS_ON;
        }
        return MODELS_OFF;
    }

    private Map<AEKeyType, ExternalStorageStrategy> getExternalStorageStrategies() {
        if (externalStorageStrategies == null) {
            var host = getHost().getBlockEntity();
            this.externalStorageStrategies = StackWorldBehaviors.createExternalStorageStrategies(
                    (ServerLevel) host.getLevel(), host.getBlockPos().relative(getSide()), getSide().getOpposite());
        }
        return externalStorageStrategies;
    }

    /**
     * The chest as the network sees it. Excluded keys first: they do not go in, do not come out and are not listed,
     * even if they are already in the chest. Then the memory, for insertion only: an empty memory accepts nothing.
     * The access setting applies as on AE2's storage bus.
     */
    private final class NetworkView implements MEStorage {
        private boolean gettingAvailableContent;

        private AccessRestriction access() {
            return getConfigManager().getSetting(Settings.ACCESS);
        }

        private boolean canInsert(AEKey what) {
            return access().isAllowInsertion() && !isExcluded(what) && memory.accepts(what, fuzzy);
        }

        @Override
        public boolean isPreferredStorageFor(AEKey what, IActionSource source) {
            return canInsert(what);
        }

        @Override
        public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
            return canInsert(what) ? delegate.insert(what, amount, mode, source) : 0;
        }

        @Override
        public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
            if (!access().isAllowExtraction() || isExcluded(what)) {
                return 0;
            }
            return delegate.extract(what, amount, mode, source);
        }

        @Override
        public void getAvailableStacks(KeyCounter out) {
            // Prevent recursion if the storage behind somehow asks the network again.
            if (gettingAvailableContent || !access().isAllowExtraction()) {
                return;
            }
            gettingAvailableContent = true;
            try {
                for (var entry : delegate.getAvailableStacks()) {
                    if (!isExcluded(entry.getKey())) {
                        out.add(entry.getKey(), entry.getLongValue());
                    }
                }
            } finally {
                gettingAvailableContent = false;
            }
        }

        @Override
        public Component getDescription() {
            return delegate.getDescription();
        }
    }

    private enum PendingUpdateStatus {
        /** Re-evaluate the attached block on the next tick. */
        FAST_UPDATE,
        /** The attached block is in a chunk that is not ticking: try again later. */
        SLOW_UPDATE,
        /** Nothing to do. */
        NO_UPDATE
    }
}
