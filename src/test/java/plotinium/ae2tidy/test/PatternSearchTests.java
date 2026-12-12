package plotinium.ae2tidy.test;

import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import plotinium.ae2tidy.Ae2Tidy;
import plotinium.ae2tidy.patterns.PatternSearch;

@GameTestHolder(Ae2Tidy.ID)
@PrefixGameTestTemplate(false)
public final class PatternSearchTests {
    @GameTest(template = "empty")
    public static void wordsAreFoundInAnyOrder(GameTestHelper h) {
        String text = "molecular assembler\nOak Planks\n";
        h.assertTrue(PatternSearch.matches(text, "planks oak", true), "words out of order");
        h.assertTrue(PatternSearch.matches(text, "lank", true), "part of a word");
        h.assertTrue(PatternSearch.matches(text, "assembler oak", true), "provider name and product together");
        h.assertTrue(!PatternSearch.matches(text, "planks birch", true), "one word is not there");
        h.assertTrue(PatternSearch.matches(text, "oak planks", false), "the text as typed");
        h.assertTrue(!PatternSearch.matches(text, "planks oak", false), "words off: order counts");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void keptSlotsAreCutIntoRows(GameTestHelper h) {
        // Two providers of 9 slots; the even ones of the first and all of the second are kept.
        var rows = PatternSearch.rows(List.of("a", "b"), p -> 9, (p, slot) -> p.equals("b") || slot % 2 == 0);
        h.assertValueEqual(rows.stream().map(List::size).toList(), List.of(9, 5), "row sizes");
        h.assertValueEqual(rows.get(0).get(4), new PatternSearch.Cell<>("a", 8), "last of the first provider");
        h.assertValueEqual(rows.get(0).get(5), new PatternSearch.Cell<>("b", 0), "first of the second, same row");
        h.assertValueEqual(rows.get(1).get(4), new PatternSearch.Cell<>("b", 8), "last");
        h.assertTrue(PatternSearch.rows(List.of("a"), p -> 9, (p, slot) -> false).isEmpty(), "nothing kept, no row");
        h.succeed();
    }
}
