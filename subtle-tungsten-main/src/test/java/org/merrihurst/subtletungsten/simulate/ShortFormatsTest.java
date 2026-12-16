package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Plays whole matches of the formats that are only data, to show that the engine keeps to what they say.
 */
class ShortFormatsTest {

    @Test
    void everyShortFormatIsPlayedToItsOwnOversAndBowlerLimit() {
        for (MatchType type : new MatchType[]{MatchType.T10, MatchType.HUNDRED, MatchType.limitedOvers(7)}) {
            for (int seed = 0; seed < 5; seed++) {
                for (Innings innings : InningsSimulator.playMatch(InningsSimulatorDeterminismTest.ENGLAND,
                        InningsSimulatorDeterminismTest.SOUTH_AFRICA,
                        seed, type)) {
                    assertTrue(innings.getOvers().size() <= type.maxOvers());
                    for (Over over : innings.getOvers()) {
                        assertTrue(over.legalBalls() <= type.ballsPerOver());
                        assertTrue(innings.getOvers().stream().filter(o -> o.bowler().equals(over.bowler())).count()
                                <= type.maxOversPerBowler(type.maxOvers()));
                    }
                    int balls = innings.getOvers().stream().mapToInt(Over::legalBalls).sum();
                    assertTrue(balls <= type.maxBalls());
                    assertEquals(Scorecard.formatOvers(balls, type.ballsPerOver()), Scorecard.of(innings).overs());
                }
            }
        }
    }
}
