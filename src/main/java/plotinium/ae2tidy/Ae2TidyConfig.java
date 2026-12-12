package plotinium.ae2tidy;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server settings, in the world's serverconfig folder. */
public final class Ae2TidyConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.IntValue MAX_ENTRIES;
    private static final ModConfigSpec.IntValue MAX_BYTES;

    static {
        var b = new ModConfigSpec.Builder();
        MAX_ENTRIES = b.comment("Most entries in the accepted list of one ME Inventory Storage Bus.")
                .defineInRange("maxEntries", 2000, 1, 100_000);
        MAX_BYTES = b.comment("Most bytes the accepted list of one bus takes when saved.")
                .defineInRange("maxBytes", 524_288, 1024, 16_777_216);
        SPEC = b.build();
    }

    private Ae2TidyConfig() {
    }

    public static int maxEntries() {
        return SPEC.isLoaded() ? MAX_ENTRIES.get() : MAX_ENTRIES.getDefault();
    }

    public static int maxBytes() {
        return SPEC.isLoaded() ? MAX_BYTES.get() : MAX_BYTES.getDefault();
    }
}
