package plotinium.ae2tidy.menu;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import appeng.api.stacks.AEKey;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import plotinium.ae2tidy.Ae2Tidy;
import plotinium.ae2tidy.part.BusMemory;

/**
 * The messages of the bus screen that AE2's client actions cannot carry: the accepted list, sent to the player, and
 * keys added or removed by the player. The server trusts nothing from the client: see {@link #openMenu}.
 */
public final class MemoryPayloads {
    private MemoryPayloads() {
    }

    /** One part of the accepted list; the client starts over on {@code first} and shows it on {@code last}. */
    public record MemoryList(int containerId, boolean first, boolean last, List<BusMemory.View> entries)
            implements CustomPacketPayload {
        public static final Type<MemoryList> TYPE = new Type<>(Ae2Tidy.id("memory_list"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MemoryList> STREAM_CODEC = StreamCodec
                .of(MemoryList::write, MemoryList::read);

        /** Splits the list in parts of about {@code chunkBytes} of keys each; an empty list is one empty part. */
        public static List<MemoryList> split(int containerId, List<BusMemory.View> views,
                HolderLookup.Provider registries, int chunkBytes) {
            var parts = new ArrayList<MemoryList>();
            var chunk = new ArrayList<BusMemory.View>();
            int bytes = 0;
            for (var view : views) {
                chunk.add(view);
                bytes += BusMemory.sizeOf(view.key(), registries);
                if (bytes >= chunkBytes) {
                    parts.add(new MemoryList(containerId, parts.isEmpty(), false, chunk));
                    chunk = new ArrayList<>();
                    bytes = 0;
                }
            }
            parts.add(new MemoryList(containerId, parts.isEmpty(), true, chunk));
            return parts;
        }

        private static void write(RegistryFriendlyByteBuf buf, MemoryList p) {
            buf.writeVarInt(p.containerId);
            buf.writeBoolean(p.first);
            buf.writeBoolean(p.last);
            buf.writeVarInt(p.entries.size());
            for (var e : p.entries) {
                AEKey.writeKey(buf, e.key());
                buf.writeBoolean(e.present());
            }
        }

        private static MemoryList read(RegistryFriendlyByteBuf buf) {
            int id = buf.readVarInt();
            boolean first = buf.readBoolean();
            boolean last = buf.readBoolean();
            int n = buf.readVarInt();
            var entries = new ArrayList<BusMemory.View>(Math.min(n, 4096));
            for (int i = 0; i < n; i++) {
                var key = AEKey.readKey(buf);
                boolean present = buf.readBoolean();
                if (key != null) {
                    entries.add(new BusMemory.View(key, present));
                }
            }
            return new MemoryList(id, first, last, entries);
        }

        @Override
        public Type<MemoryList> type() {
            return TYPE;
        }
    }

    /** A key the player asks to add to, or remove from, the accepted list, or points at to see its amount. */
    public record KeyAction(int containerId, @Nullable Kind kind, @Nullable AEKey key) implements CustomPacketPayload {
        public enum Kind {
            ADD, REMOVE, HOVER
        }

        public static final Type<KeyAction> TYPE = new Type<>(Ae2Tidy.id("memory_key"));
        public static final StreamCodec<RegistryFriendlyByteBuf, KeyAction> STREAM_CODEC = StreamCodec
                .of(KeyAction::write, KeyAction::read);

        private static void write(RegistryFriendlyByteBuf buf, KeyAction p) {
            buf.writeVarInt(p.containerId);
            buf.writeVarInt(p.kind.ordinal());
            AEKey.writeKey(buf, p.key);
        }

        private static KeyAction read(RegistryFriendlyByteBuf buf) {
            int id = buf.readVarInt();
            int kind = buf.readVarInt();
            var kinds = Kind.values();
            return new KeyAction(id, kind >= 0 && kind < kinds.length ? kinds[kind] : null, AEKey.readKey(buf));
        }

        @Override
        public Type<KeyAction> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("2");
        registrar.playToClient(MemoryList.TYPE, MemoryList.STREAM_CODEC, MemoryPayloads::onMemoryList);
        registrar.playToServer(KeyAction.TYPE, KeyAction.STREAM_CODEC, MemoryPayloads::onKeyAction);
    }

    private static void onMemoryList(MemoryList payload, IPayloadContext context) {
        if (context.player().containerMenu instanceof InventoryBusMenu menu
                && menu.containerId == payload.containerId()) {
            menu.receiveMemoryList(payload);
        }
    }

    private static void onKeyAction(KeyAction payload, IPayloadContext context) {
        handleKeyAction(context.player(), payload);
    }

    /** Applies a key action from a player; public for the tests. */
    public static void handleKeyAction(Player player, KeyAction payload) {
        var menu = openMenu(player, payload.containerId());
        if (menu == null || payload.kind() == null || payload.key() == null) {
            return;
        }
        switch (payload.kind()) {
            case ADD -> {
                menu.markListUrgent();
                menu.getHost().addEntry(payload.key());
            }
            case REMOVE -> {
                menu.markListUrgent();
                menu.getHost().removeEntry(payload.key());
            }
            case HOVER -> menu.setHovered(payload.key());
        }
    }

    /** The bus menu the player has open with this id, still valid, on the server; otherwise null. */
    @Nullable
    static InventoryBusMenu openMenu(Player player, int containerId) {
        if (player instanceof ServerPlayer && player.containerMenu instanceof InventoryBusMenu menu
                && menu.containerId == containerId && menu.stillValid(player)) {
            return menu;
        }
        return null;
    }
}
