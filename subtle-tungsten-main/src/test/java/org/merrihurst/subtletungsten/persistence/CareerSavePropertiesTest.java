package org.merrihurst.subtletungsten.persistence;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.Properties;
import org.merrihurst.subtletungsten.league.career.UserEvents;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.league.career.Advance;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Decision;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.Optional;
import java.util.OptionalInt;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A career loads as it was saved wherever it has got to, and plays on from the loaded copy. The seasons are played
 * with stand-ins for the cricket, as these are properties of what's saved.
 */
@Slow
class CareerSavePropertiesTest {

    private static final int CAREERS = 2;
    /** Stops of Continue: enough to play a first season and go into the next. */
    private static final int STOPS = 60;

    @Test
    void aCareerLoadsAsItWasWhereverItHasGotTo() {
        Properties.forAll(CAREERS, seed -> {
            SplittableRandom random = new SplittableRandom(seed);
            Career career = Worlds.QUICK.found("Player " + seed, OptionalInt.of(1 + random.nextInt(18)),
                    random.nextLong());
            int firstSeason = career.season();
            for (int stop = 0; stop < STOPS; stop++) {
                Advance advance = Worlds.QUICK.advance(career, UserEvents.NONE);
                career = advance.career();
                for (Advance.Result result : advance.played()) {
                    checkResult(career, result.result());
                }
                // Coding a whole world takes a while, so only some stops are checked
                if (random.nextInt(3) == 0) {
                    Career loaded = CareerMapper.decode(CareerMapper.encode(career));
                    assertEquals(career, loaded.withId(career.id()), "after " + stop + " stops");
                    // And now and then play carries on from the copy, as after a restart
                    if (random.nextBoolean()) {
                        career = loaded;
                    }
                }
                if (advance.decision() instanceof Decision.OwnFixture own) {
                    career = Worlds.QUICK.simulateOwn(career, own.fixture().id());
                }
            }
            assertTrue(career.season() > firstSeason, "the season has rolled over");
        });
    }

    private static void checkResult(Career career, FixtureResult result) {
        assertEquals(result,
                CareerMapper.decode(CareerMapper.encode(career.season(), career.week(), result)));
    }
}
