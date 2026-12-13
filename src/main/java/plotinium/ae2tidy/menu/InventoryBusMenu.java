package plotinium.ae2tidy.menu;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Settings;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.util.IConfigManager;
import appeng.core.definitions.AEItems;
import appeng.menu.guisync.GuiSync;
import appeng.menu.guisync.PacketWritable;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.implementations.UpgradeableMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import plotinium.ae2tidy.Ae2Tidy;
import plotinium.ae2tidy.Ae2TidyConfig;
import plotinium.ae2tidy.part.BusMemory;
import plotinium.ae2tidy.part.ForgetMode;
import plotinium.ae2tidy.part.InventoryBusPart;

/**
 * The bus screen's menu. On the client, the getters read what the server synchronised and the request methods ask
 * the server to act; on the server, the same methods act after checking that the menu is still valid. The part
 * enforces every rule itself.
 */
public class InventoryBusMenu extends UpgradeableMenu<InventoryBusPart> {

    public static final MenuType<InventoryBusMenu> TYPE = MenuTypeBuilder
            .create(InventoryBusMenu::new, InventoryBusPart.class)
            .buildUnregistered(Ae2Tidy.id("inventory_bus"));

    private static final String ACTION_PRUNE = "prune";
    private static final String ACTION_FORGET_MODE = "forgetMode";
    private static final String ACTION_CONFIRM_IMMEDIATELY = "confirmForgetImmediately";
    private static final String ACTION_FORGET_DELAY = "forgetDelay";
    private static final String ACTION_SHOW_EXCLUDED = "showExcluded";
    /** Most bytes of keys in one part of the accepted list sent to the client. */
    private static final int LIST_CHUNK_BYTES = 256 * 1024;
    private static final int LIST_RESEND_TICKS = 10;

    @GuiSync(3)
    public AccessRestriction rwMode = AccessRestriction.READ_WRITE;
    @GuiSync(20)
    public ForgetMode forgetMode = ForgetMode.NEVER;
    @GuiSync(21)
    public int forgetDelay = ForgetMode.DEFAULT_DELAY;
    @GuiSync(22)
    public boolean memoryFull;
    @GuiSync(23)
    public int maxEntries;
    @GuiSync(24)
    @Nullable
    public Component connectedTo;
    @GuiSync(25)
    public int absentCount;
    @GuiSync(26)
    public ExcludedCounts excludedCounts = new ExcludedCounts(List.of());
    @GuiSync(27)
    public StoredCount storedCount = new StoredCount(null, 0);

    /** Server: the memory version last sent to this player. */
    private int sentMemoryVersion = -1;
    private int ticksSinceListSent;
    private boolean listUrgent;
    /** Server: whether the screen shows the excluded tab, which decides where a shift-click goes. */
    private boolean excludedShown;
    /** Server: the entry the player points at, whose amount in the chest is synchronised. */
    @Nullable
    private AEKey hovered;
    /** Client: the accepted list, and the parts of it still arriving. */
    private List<BusMemory.View> memoryEntries = List.of();
    @Nullable
    private List<BusMemory.View> incoming;
    private int memoryVersion;

    public InventoryBusMenu(MenuType<InventoryBusMenu> type, int id, Inventory ip, InventoryBusPart host) {
        super(type, id, ip, host);
        registerClientAction(ACTION_PRUNE, this::prune);
        registerClientAction(ACTION_FORGET_MODE, String.class, this::setForgetModeByName);
        registerClientAction(ACTION_CONFIRM_IMMEDIATELY, this::confirmForgetImmediately);
        registerClientAction(ACTION_FORGET_DELAY, Integer.class, this::setForgetDelayFromClient);
        registerClientAction(ACTION_SHOW_EXCLUDED, Boolean.class, this::showExcluded);
    }

    @Override
    protected void setupConfig() {
        addExpandableConfigSlots(getHost().getConfig(), 2, 9, 5);
    }

    @Override
    protected void loadSettingsFromHost(IConfigManager cm) {
        this.rwMode = cm.getSetting(Settings.ACCESS);
    }

    @Override
    public boolean isSlotEnabled(int idx) {
        return getUpgrades().getInstalledUpgrades(AEItems.CAPACITY_CARD) > idx;
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide()) {
            readHost();
            var memory = getHost().getMemory();
            // The list goes to the player when the screen opens and when it changes, never otherwise; changes from
            // the chest at most once per LIST_RESEND_TICKS, the player's own actions at once.
            ticksSinceListSent++;
            boolean due = sentMemoryVersion == -1 || listUrgent || ticksSinceListSent >= LIST_RESEND_TICKS;
            if (memory.version() != sentMemoryVersion && due && getPlayer() instanceof ServerPlayer player) {
                sentMemoryVersion = memory.version();
                ticksSinceListSent = 0;
                listUrgent = false;
                for (var payload : MemoryPayloads.MemoryList.split(containerId, memory.views(),
                        player.registryAccess(), LIST_CHUNK_BYTES)) {
                    PacketDistributor.sendToPlayer(player, payload);
                }
            }
        }
        super.broadcastChanges();
    }

    /** Server: copies the part's state into the synchronised fields. Called by {@link #broadcastChanges()}. */
    public void readHost() {
        var part = getHost();
        var memory = part.getMemory();
        this.forgetMode = memory.mode();
        this.forgetDelay = memory.delaySeconds();
        this.memoryFull = part.isMemoryFull();
        this.maxEntries = Ae2TidyConfig.maxEntries();
        this.connectedTo = part.isConnected() ? part.getConnectedToDescription() : null;
        this.absentCount = part.getAbsentCount();
        var counts = part.getExcludedCounts();
        if (!counts.equals(excludedCounts.counts())) {
            this.excludedCounts = new ExcludedCounts(counts);
        }
        var stored = new StoredCount(hovered, hovered == null ? 0 : part.getAmountInChest(hovered));
        if (!stored.equals(storedCount)) {
            this.storedCount = stored;
        }
    }

    /**
     * On the accepted tab, a shift-click from the inventory adds the item to the accepted list (only in the never
     * forget mode) unless an upgrade slot takes it, where AE2 would fill a free excluded slot. On the excluded tab AE2
     * does as usual.
     */
    @Override
    public ItemStack quickMoveStack(Player player, int idx) {
        if (isServerSide() && !excludedShown && idx >= 0 && idx < slots.size()) {
            var slot = slots.get(idx);
            var stack = slot.getItem();
            if (isPlayerSideSlot(slot) && !stack.isEmpty() && slot.mayPickup(player)
                    && getQuickMoveDestinationSlots(stack, true).isEmpty()) {
                getHost().addEntry(AEItemKey.of(stack));
                markListUrgent();
                return ItemStack.EMPTY;
            }
        }
        return super.quickMoveStack(player, idx);
    }

    /** Server: the player points at this entry. */
    void setHovered(AEKey key) {
        this.hovered = key;
    }

    /** Server: the player acted on the list, send the change without waiting. */
    void markListUrgent() {
        listUrgent = true;
    }

    void receiveMemoryList(MemoryPayloads.MemoryList payload) {
        if (payload.first()) {
            incoming = new ArrayList<>();
        }
        if (incoming == null) {
            return;
        }
        incoming.addAll(payload.entries());
        if (payload.last()) {
            memoryEntries = List.copyOf(incoming);
            incoming = null;
            memoryVersion++;
        }
    }

    // Client API for the screen: what the server synchronised.

    /** The accepted list, in the order the entries were added; each entry says whether it is in the chest. */
    public List<BusMemory.View> getMemoryEntries() {
        return memoryEntries;
    }

    /** Changes each time a new accepted list arrives. */
    public int getMemoryVersion() {
        return memoryVersion;
    }

    public ForgetMode getForgetMode() {
        return forgetMode;
    }

    public int getForgetDelaySeconds() {
        return forgetDelay;
    }

    public boolean isMemoryFull() {
        return memoryFull;
    }

    public int getMaxEntries() {
        return maxEntries;
    }

    /** What the bus is connected to, or null when it is not connected to a ticking chest. */
    @Nullable
    public Component getConnectedTo() {
        return connectedTo;
    }

    /** Entries not in the chest: how many switching to forget immediately removes. 0 while not connected. */
    public int getAbsentCount() {
        return absentCount;
    }

    /** How much of the key in excluded slot {@code slot} is in the chest (every variant with the fuzzy card). */
    public long getExcludedCount(int slot) {
        var counts = excludedCounts.counts();
        return slot >= 0 && slot < counts.size() ? counts.get(slot) : 0;
    }

    /** How much of this entry is in the chest, or -1 while the server has not answered for it yet. */
    public long getStoredCount(AEKey key) {
        return key.equals(storedCount.key()) ? storedCount.amount() : -1;
    }

    public boolean hasFuzzyCard() {
        return hasUpgrade(AEItems.FUZZY_CARD);
    }

    // Requests: on the client they go to the server, which applies the part's rules.

    /** Removes the entries not in the chest; only in the never forget mode and while connected. */
    public void prune() {
        if (isClientSide()) {
            sendClientAction(ACTION_PRUNE);
        } else if (stillValid(getPlayer())) {
            getHost().prune();
            markListUrgent();
        }
    }

    /**
     * Sets the forget mode. Forget immediately is refused while entries are absent: ask the player, then call
     * {@link #confirmForgetImmediately()}.
     */
    public void setForgetMode(ForgetMode mode) {
        if (isClientSide()) {
            sendClientAction(ACTION_FORGET_MODE, mode.name());
        } else if (stillValid(getPlayer())) {
            getHost().setForgetMode(mode);
        }
    }

    /** Switches to forget immediately and removes the absent entries now. */
    public void confirmForgetImmediately() {
        if (isClientSide()) {
            sendClientAction(ACTION_CONFIRM_IMMEDIATELY);
        } else if (stillValid(getPlayer())) {
            getHost().confirmForgetImmediately();
            markListUrgent();
        }
    }

    /** One of {@link ForgetMode#DELAYS}, in seconds. */
    public void setForgetDelay(int seconds) {
        if (isClientSide()) {
            sendClientAction(ACTION_FORGET_DELAY, seconds);
        } else {
            setForgetDelayFromClient(seconds);
        }
    }

    /** Adds a key by hand (also one the player does not have). Only in the never forget mode. */
    public void addEntry(AEKey key) {
        sendKeyAction(MemoryPayloads.KeyAction.Kind.ADD, key);
    }

    /** Removes an entry that is not in the chest. */
    public void removeEntry(AEKey key) {
        sendKeyAction(MemoryPayloads.KeyAction.Kind.REMOVE, key);
    }

    /** Asks for the amount in the chest of the entry under the mouse: see {@link #getStoredCount}. */
    public void hover(AEKey key) {
        sendKeyAction(MemoryPayloads.KeyAction.Kind.HOVER, key);
    }

    /** Says which tab the screen shows: a shift-click from the inventory goes to that tab's list. */
    public void showExcluded(@Nullable Boolean shown) {
        if (isClientSide()) {
            sendClientAction(ACTION_SHOW_EXCLUDED, shown);
        } else if (shown != null && stillValid(getPlayer())) {
            excludedShown = shown;
        }
    }

    private void sendKeyAction(MemoryPayloads.KeyAction.Kind kind, AEKey key) {
        var payload = new MemoryPayloads.KeyAction(containerId, kind, key);
        if (isClientSide()) {
            PacketDistributor.sendToServer(payload);
        } else {
            MemoryPayloads.handleKeyAction(getPlayer(), payload);
        }
    }

    private void setForgetModeByName(@Nullable String name) {
        for (var mode : ForgetMode.values()) {
            if (mode.name().equals(name)) {
                setForgetMode(mode);
            }
        }
    }

    private void setForgetDelayFromClient(@Nullable Integer seconds) {
        if (seconds != null && stillValid(getPlayer())) {
            getHost().setForgetDelay(seconds);
        }
    }

    /** How much of one entry is in the chest. */
    public record StoredCount(@Nullable AEKey key, long amount) implements PacketWritable {
        public StoredCount(RegistryFriendlyByteBuf buf) {
            this(AEKey.readOptionalKey(buf), buf.readVarLong());
        }

        @Override
        public void writeToPacket(RegistryFriendlyByteBuf data) {
            AEKey.writeOptionalKey(data, key);
            data.writeVarLong(amount);
        }
    }

    /** For each excluded slot in use, how much of it is in the chest. */
    public record ExcludedCounts(List<Long> counts) implements PacketWritable {
        public ExcludedCounts(RegistryFriendlyByteBuf buf) {
            this(read(buf));
        }

        private static List<Long> read(RegistryFriendlyByteBuf buf) {
            int n = Math.min(buf.readVarInt(), 63);
            var list = new ArrayList<Long>(n);
            for (int i = 0; i < n; i++) {
                list.add(buf.readVarLong());
            }
            return list;
        }

        @Override
        public void writeToPacket(RegistryFriendlyByteBuf data) {
            data.writeVarInt(counts.size());
            counts.forEach(data::writeVarLong);
        }
    }
}
