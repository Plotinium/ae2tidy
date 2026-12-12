package plotinium.ae2tidy.patterns;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiPredicate;
import java.util.function.ToIntFunction;

/** What the pattern terminal tools decide, apart from any screen. */
public final class PatternSearch {
    /** Slots in one row of a pattern terminal. */
    public static final int COLUMNS = 9;

    /** One slot of one provider. */
    public record Cell<P>(P provider, int slot) {
    }

    private PatternSearch() {
    }

    /** With words, every word of the query is somewhere in the text, in any order; without, the query as typed. */
    public static boolean matches(String text, String query, boolean words) {
        String in = text.toLowerCase(Locale.ROOT);
        String wanted = query.toLowerCase(Locale.ROOT);
        if (!words) {
            return in.contains(wanted);
        }
        for (String word : wanted.split("\\s+")) {
            if (!in.contains(word)) {
                return false;
            }
        }
        return true;
    }

    /** The slots of these providers that are kept, in order, cut into rows. */
    public static <P> List<List<Cell<P>>> rows(List<P> providers, ToIntFunction<P> size, BiPredicate<P, Integer> keep) {
        List<Cell<P>> kept = new ArrayList<>();
        for (P provider : providers) {
            for (int slot = 0; slot < size.applyAsInt(provider); slot++) {
                if (keep.test(provider, slot)) {
                    kept.add(new Cell<>(provider, slot));
                }
            }
        }
        List<List<Cell<P>>> rows = new ArrayList<>();
        for (int from = 0; from < kept.size(); from += COLUMNS) {
            rows.add(List.copyOf(kept.subList(from, Math.min(from + COLUMNS, kept.size()))));
        }
        return rows;
    }
}
