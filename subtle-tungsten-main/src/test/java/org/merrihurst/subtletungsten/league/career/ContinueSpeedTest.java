package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Continue plays the whole League's matches in real cricket, which once took up to 9 seconds in a busy week. This
 * guards against that coming back, with a limit loose enough for a slow machine: a week's matches were 1 to 2 seconds
 * when it was written, and it was the matches' own work being done over and over (see {@code MatchStage.of}) that
 * had made them slow.
 */
class ContinueSpeedTest {

    /** Far above what a week takes, so that only a real regression, and not a busy build machine, fails it. */
    static final long LONGEST_WEEK_MILLIS = 20_000;

    @Test
    void aWeeksMatchesArePlayedInReasonableTime() {
        Career career = Worlds.founded();
        long slowest = 0;
        int weeksPlayed = 0;
        while (weeksPlayed < 2) {
            long start = System.nanoTime();
            Advance advance = Worlds.ENGINE.advance(career, _ -> Optional.empty());
            long took = (System.nanoTime() - start) / 1_000_000;
            career = advance.career();
            if (!advance.played().isEmpty()) {
                weeksPlayed++;
                slowest = Math.max(slowest, took);
            }
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = Worlds.ENGINE.simulateOwn(career, own.fixture().id());
            }
        }
        assertTrue(slowest < LONGEST_WEEK_MILLIS, "the slowest Continue took " + slowest + " ms");
    }
}
