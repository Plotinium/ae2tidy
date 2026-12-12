package plotinium.ae2tidy.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Settings of each player, in config/ae2tidy-client.toml. */
public final class ClientConfig {
    static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue WORD_SEARCH;

    static {
        var b = new ModConfigSpec.Builder();
        WORD_SEARCH = b.comment("In pattern access terminals, find every typed word, in any order.",
                "false: the terminals search as they do without this mod.")
                .define("wordSearch", true);
        SPEC = b.build();
    }

    private ClientConfig() {
    }

    public static boolean wordSearch() {
        return !SPEC.isLoaded() || WORD_SEARCH.get();
    }
}
