package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.model.MatchType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The Rust port of the engine ({@code subtle-tungsten-native}) checks itself against innings this engine wrote down,
 * and nothing builds it in CI. So this fails when the engine stops playing those innings, which is when to write
 * them again with {@link NativeEngineHarness} and bring the port into line.
 */
class NativeEngineGoldensTest {

    private static final Path GOLDENS = Path.of("..", "subtle-tungsten-native", "tests", "golden");
    /** Enough of each format's innings to notice a change, without playing them all in every build. */
    private static final int SEEDS = 5;

    @Test
    void mensInningsAreTheOnesTheRustPortChecksItselfAgainst() throws IOException {
        assertPlaysAsWritten("rated", Category.MEN);
    }

    @Test
    void womensInningsAreTheOnesTheRustPortChecksItselfAgainst() throws IOException {
        assertPlaysAsWritten("mixed", Category.WOMEN);
    }

    private static void assertPlaysAsWritten(String name, Category category) throws IOException {
        NativeEngineHarness.Sides sides = NativeEngineHarness.sides().get(name).in(category);
        List<String> lines = Files.readAllLines(
                GOLDENS.resolve(name + "_" + category.name().toLowerCase(Locale.ROOT) + ".txt"));
        MatchType type = null;
        int checked = 0;
        for (String line : lines) {
            if (line.startsWith("# ")) {
                // The first comment says what the columns are, and the rest name a format
                String named = line.substring(2);
                type = Arrays.stream(MatchType.values()).filter(format -> format.name().equals(named)).findFirst()
                        .orElse(type);
                continue;
            }
            int seed = Integer.parseInt(line.substring(0, line.indexOf(' ')));
            if (seed <= SEEDS) {
                assertEquals(line, NativeEngineHarness.Played.of(sides, seed, type, category).line(),
                        type.name() + " seed " + seed);
                checked++;
            }
        }
        assertEquals(SEEDS * MatchType.values().length, checked);
    }
}
