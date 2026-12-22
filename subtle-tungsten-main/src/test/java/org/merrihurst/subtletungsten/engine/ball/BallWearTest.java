package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;

import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BallWearTest {

    @Test
    void onlyAMultiDayBallWears() {
        assertEquals(BallWear.NEUTRAL, BallWear.of(MatchType.FIFTY_OVER, 0));
        assertEquals(BallWear.NEUTRAL, BallWear.of(MatchType.TWENTY_OVER, 10));
        assertTrue(BallWear.NEUTRAL.none());
        assertFalse(BallWear.of(MatchType.TEST, 0).none());
    }

    @Test
    void aBrandNewBallIsWorstForSpinnersAndBestForBoundaries() {
        assertEquals(new BallWear(BallWear.NEW_BALL_SPIN_RATING, BallWear.NEW_BALL_BOUNDARIES),
                BallWear.of(MatchType.TEST, 0));
    }

    @Test
    void theNewBallsEffectsFadeAsTheSeamersHelpDoes() {
        BallWear halfway = BallWear.of(MatchType.TEST, AttributeBasedBallCalculator.NEW_BALL_OVERS / 2);
        assertTrue(halfway.spinRating() < 0 && halfway.spinRating() > BallWear.NEW_BALL_SPIN_RATING, halfway::toString);
        assertTrue(BallWear.of(MatchType.TEST, AttributeBasedBallCalculator.NEW_BALL_OVERS).none());
    }

    @Test
    void anOldBallIsSoftOffTheBatAndGripsForTheSpinners() {
        assertEquals(new BallWear(0, BallWear.SOFT_BALL_BOUNDARIES), BallWear.of(MatchType.TEST, 30));
        BallWear old = BallWear.of(MatchType.TEST, 79);
        assertEquals(BallWear.OLD_BALL_SPIN_RATING, old.spinRating(), 1e-9);
        assertEquals(BallWear.SOFT_BALL_BOUNDARIES, old.boundaryFactor(), 1e-9);
    }

    @Test
    void aBallTakenAsSoonAsEachIsDueGivesAboutAsManyBoundariesAsBefore() {
        double average = IntStream.range(0, 80).mapToDouble(age -> BallWear.of(MatchType.TEST, age).boundaryFactor())
                .average().orElseThrow();
        assertEquals(1, average, 0.005);
    }
}
