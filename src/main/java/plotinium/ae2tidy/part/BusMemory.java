package plotinium.ae2tidy.part;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.core.definitions.AEItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * The accepted list of a bus: the keys it lets into the chest, with the state used to forget them. Keys are stored
 * as given; with the fuzzy card every entry is a base key, without its secondary data (one entry per item or fluid):
 * see {@link #group}.
 */
public final class BusMemory {

    public enum AddResult {
        ADDED, KNOWN, FULL,
        /** Not allowed: the bus forgets by itself, the key is excluded or of a kind the bus does not hold. */
        REFUSED
    }

    /** What the screen shows of an entry. */
    public record View(AEKey key, boolean present) {
    }

    private static final class Entry {
        final int bytes;
        boolean present;
        /** Absent since the chest was (re)connected: not forgotten until seen in the chest again. */
        boolean held;
        int absentTicks;

        Entry(int bytes) {
            this.bytes = bytes;
        }
    }

    private final LinkedHashMap<AEKey, Entry> entries = new LinkedHashMap<>();
    private long totalBytes;
    /** An add was refused for the caps since the last removal. */
    private boolean rejected;
    /** Changes whenever what {@link #views()} returns changes. */
    private int version;

    private ForgetMode mode = ForgetMode.NEVER;
    private int delaySeconds = ForgetMode.DEFAULT_DELAY;

    public static int sizeOf(AEKey key, HolderLookup.Provider registries) {
        return key.toTagGeneric(registries).sizeInBytes();
    }

    public int size() {
        return entries.size();
    }

    public long bytes() {
        return totalBytes;
    }

    public int version() {
        return version;
    }

    public ForgetMode mode() {
        return mode;
    }

    public int delaySeconds() {
        return delaySeconds;
    }

    public void setMode(ForgetMode mode) {
        this.mode = mode;
    }

    public void setDelaySeconds(int seconds) {
        if (ForgetMode.isValidDelay(seconds)) {
            this.delaySeconds = seconds;
        }
    }

    public boolean isFull(int maxEntries) {
        return rejected || entries.size() >= maxEntries;
    }

    public boolean contains(AEKey key) {
        return entries.containsKey(key);
    }

    public boolean isHeld(AEKey key) {
        var e = entries.get(key);
        return e != null && e.held;
    }

    public boolean isPresent(AEKey key) {
        var e = entries.get(key);
        return e != null && e.present;
    }

    /** The key an entry is stored as: with the fuzzy card, the base key, except AE2's missing content. */
    private static AEKey grouped(AEKey key, boolean fuzzy) {
        // Missing content keeps the unreadable saved data in its secondary data: dropping it would destroy it.
        return fuzzy && !(key instanceof AEItemKey item && item.is(AEItems.MISSING_CONTENT)) ? key.dropSecondary()
                : key;
    }

    /** Whether the bus lets this key in. */
    public boolean accepts(AEKey what, boolean fuzzy) {
        return entries.containsKey(grouped(what, fuzzy));
    }

    /** Adds a key learned from the chest: with the fuzzy card, as one entry per item or fluid. */
    public AddResult learn(AEKey what, boolean fuzzy, HolderLookup.Provider registries, int maxEntries,
            long maxBytes) {
        if (accepts(what, fuzzy)) {
            return AddResult.KNOWN;
        }
        return add(grouped(what, fuzzy), registries, maxEntries, maxBytes);
    }

    /**
     * For the fuzzy card: merges the variants of each item or fluid into one entry, its base key, which is then
     * present if any variant was, held if any was, and absent for the shortest time. Variants are not restored when the
     * card is removed.
     */
    public void group(HolderLookup.Provider registries) {
        if (entries.keySet().stream().allMatch(k -> grouped(k, true).equals(k))) {
            return;
        }
        var old = new ArrayList<>(entries.entrySet());
        entries.clear();
        totalBytes = 0;
        for (var me : old) {
            var key = grouped(me.getKey(), true);
            var e = me.getValue();
            var into = entries.get(key);
            if (into == null) {
                into = key.equals(me.getKey()) ? e : new Entry(sizeOf(key, registries));
                if (into != e) {
                    into.present = e.present;
                    into.held = e.held;
                    into.absentTicks = e.absentTicks;
                }
                entries.put(key, into);
                totalBytes += into.bytes;
            } else {
                into.present |= e.present;
                into.held |= e.held;
                into.absentTicks = Math.min(into.absentTicks, e.absentTicks);
            }
        }
        rejected = false;
        version++;
    }

    public AddResult add(AEKey key, HolderLookup.Provider registries, int maxEntries, long maxBytes) {
        if (entries.containsKey(key)) {
            return AddResult.KNOWN;
        }
        // The count first: measuring a key serialises it.
        if (entries.size() >= maxEntries) {
            rejected = true;
            return AddResult.FULL;
        }
        int bytes = sizeOf(key, registries);
        if (totalBytes + bytes > maxBytes) {
            rejected = true;
            return AddResult.FULL;
        }
        put(key, new Entry(bytes));
        return AddResult.ADDED;
    }

    private void put(AEKey key, Entry entry) {
        entries.put(key, entry);
        totalBytes += entry.bytes;
        version++;
    }

    public boolean remove(AEKey key) {
        var e = entries.remove(key);
        if (e == null) {
            return false;
        }
        forget(e);
        return true;
    }

    private void forget(Entry e) {
        totalBytes -= e.bytes;
        rejected = false;
        version++;
    }

    public int removeIf(Predicate<AEKey> test) {
        int removed = 0;
        for (Iterator<Map.Entry<AEKey, Entry>> it = entries.entrySet().iterator(); it.hasNext();) {
            var me = it.next();
            if (test.test(me.getKey())) {
                it.remove();
                forget(me.getValue());
                removed++;
            }
        }
        return removed;
    }

    public void clear() {
        removeIf(k -> true);
    }

    /** Entries not in the chest, the held ones included. */
    public int absentCount() {
        int n = 0;
        for (var e : entries.values()) {
            if (!e.present) {
                n++;
            }
        }
        return n;
    }

    public void releaseHeld() {
        for (var e : entries.values()) {
            e.held = false;
            e.absentTicks = 0;
        }
    }

    /** The chest is gone or not ticking: nothing is in it as far as the screen is concerned. */
    public void markDisconnected() {
        for (var e : entries.values()) {
            if (e.present) {
                e.present = false;
                version++;
            }
        }
    }

    /**
     * Updates what is in the chest and forgets according to the mode. Call only while the chest is connected and
     * ticking.
     *
     * @param inChest     the keys in the chest, as they are
     * @param fuzzy       whether the fuzzy card is installed
     * @param holdAbsent  first scan since the chest was (re)connected: hold the absent entries
     * @param elapsed     ticks since the previous scan, already clamped
     * @return whether anything to save changed
     */
    public boolean scan(Set<AEKey> inChest, boolean fuzzy, boolean holdAbsent, int elapsed) {
        Set<AEKey> dropped = Collections.emptySet();
        if (fuzzy) {
            dropped = new java.util.HashSet<>();
            for (var k : inChest) {
                dropped.add(grouped(k, true));
            }
        }
        boolean changed = false;
        long delayTicks = delaySeconds * 20L;
        for (Iterator<Map.Entry<AEKey, Entry>> it = entries.entrySet().iterator(); it.hasNext();) {
            var me = it.next();
            var e = me.getValue();
            boolean present = fuzzy ? dropped.contains(me.getKey()) : inChest.contains(me.getKey());
            if (present != e.present) {
                e.present = present;
                version++;
            }
            if (present) {
                changed |= e.held;
                e.held = false;
                e.absentTicks = 0;
                continue;
            }
            if (holdAbsent) {
                changed |= !e.held;
                e.held = true;
                e.absentTicks = 0;
                continue;
            }
            if (e.held || mode == ForgetMode.NEVER) {
                continue;
            }
            if (mode == ForgetMode.AFTER_TIME) {
                e.absentTicks += elapsed;
                if (e.absentTicks < delayTicks) {
                    continue;
                }
            }
            it.remove();
            forget(e);
            changed = true;
        }
        return changed;
    }

    public List<View> views() {
        var list = new ArrayList<View>(entries.size());
        entries.forEach((k, e) -> list.add(new View(k, e.present)));
        return list;
    }

    /** The settings, without the entries. */
    public void writeSettings(CompoundTag tag) {
        tag.putString("forget", mode.name());
        tag.putInt("forgetDelay", delaySeconds);
    }

    public void readSettings(CompoundTag tag) {
        mode = ForgetMode.NEVER;
        try {
            if (tag.contains("forget", Tag.TAG_STRING)) {
                mode = ForgetMode.valueOf(tag.getString("forget"));
            }
        } catch (IllegalArgumentException ignored) {
            // Unknown mode: keep the safe default, which forgets nothing.
        }
        delaySeconds = ForgetMode.DEFAULT_DELAY;
        setDelaySeconds(tag.getInt("forgetDelay"));
    }

    public ListTag writeEntries(HolderLookup.Provider registries, boolean withHeld) {
        var list = new ListTag();
        entries.forEach((k, e) -> {
            var t = new CompoundTag();
            t.put("k", k.toTagGeneric(registries));
            if (withHeld && e.held) {
                t.putBoolean("h", true);
            }
            list.add(t);
        });
        return list;
    }

    /**
     * Reads entries written by {@link #writeEntries}. A key AE2 cannot read (a removed mod, corrupt data) comes back
     * as AE2's missing content, which saves the original data back unchanged; an entry with no key is skipped. No cap
     * applies: saved entries are never dropped on load.
     */
    public void readEntries(ListTag list, HolderLookup.Provider registries) {
        clear();
        for (int i = 0; i < list.size(); i++) {
            var t = list.getCompound(i);
            AEKey key = t.contains("k", Tag.TAG_COMPOUND) ? AEKey.fromTagGeneric(registries, t.getCompound("k"))
                    : null;
            if (key == null || entries.containsKey(key)) {
                continue;
            }
            var e = new Entry(sizeOf(key, registries));
            e.held = t.getBoolean("h");
            put(key, e);
        }
        rejected = false;
    }

    /** Parses entries for a paste, skipping unreadable keys. */
    public static List<AEKey> readKeys(ListTag list, HolderLookup.Provider registries) {
        var keys = new ArrayList<AEKey>(list.size());
        for (int i = 0; i < list.size(); i++) {
            var t = list.getCompound(i);
            if (t.contains("k", Tag.TAG_COMPOUND)) {
                var key = AEKey.fromTagGeneric(registries, t.getCompound("k"));
                if (key != null) {
                    keys.add(key);
                }
            }
        }
        return keys;
    }
}
