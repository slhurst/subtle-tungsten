package org.merrihurst.subtletungsten.simulate.des;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

class DesBallCalculatorTest {

    private static final Player BOWLER = new Player("Bowler", new BattingAttributes(10), new BowlingAttributes(70));
    private static final Player BATTER = new Player("Batter", new BattingAttributes(70), new BowlingAttributes(5));

    @Test
    void usesTheAttributeBasedCalculatorByDefault() {
        assertInstanceOf(AttributeBasedBallCalculator.class,
                new DesBallCalculator(1).getOutcomeCalculator());
    }

    @Test
    void matchesTheAttributeBasedCalculatorWithTheSameSeed() {
        DesBallCalculator des = new DesBallCalculator(3);
        AttributeBasedBallCalculator direct = new AttributeBasedBallCalculator(3);
        for (int i = 0; i < 1_000; i++) {
            PitchAttributes pitch = PitchAttributes.MIDWAY;
            assertEquals(direct.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, pitch),
                    des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, pitch));
        }
    }

    @Test
    void usesTheGivenOutcomeCalculator() {
        BallResult dot = new BallResult(0, false, BATTER, null);
        BallCalculator alwaysDot = (bowler, batter, matchType, aggression, pitch) -> dot;
        DesBallCalculator des = new DesBallCalculator(alwaysDot);
        assertSame(alwaysDot, des.getOutcomeCalculator());
        assertSame(dot,
                des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY));
    }

    @Test
    void passesTheBattersApproachToTheOutcomeCalculator() {
        BattingAggression[] seen = new BattingAggression[1];
        DesBallCalculator des = new DesBallCalculator((bowler, batter, matchType, aggression, pitch) -> {
            seen[0] = aggression;
            return new BallResult(0, false, batter, null);
        });
        des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.ATTACK, PitchAttributes.MIDWAY);
        assertEquals(BattingAggression.ATTACK, seen[0]);
        des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.DEFEND, PitchAttributes.MIDWAY);
        assertEquals(BattingAggression.DEFEND, seen[0]);
    }

    @Test
    void passesThePitchToTheOutcomeCalculator() {
        PitchAttributes[] seen = new PitchAttributes[1];
        DesBallCalculator des = new DesBallCalculator((bowler, batter, matchType, aggression, pitch) -> {
            seen[0] = pitch;
            return new BallResult(0, false, batter, null);
        });
        des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, PitchAttributes.WORN);
        assertEquals(PitchAttributes.WORN, seen[0]);
    }

    @Test
    void usesTheMatchTypeOfEachBall() {
        MatchType[] seen = new MatchType[1];
        DesBallCalculator des = new DesBallCalculator((bowler, batter, matchType, aggression, pitch) -> {
            seen[0] = matchType;
            return new BallResult(0, false, batter, null);
        });
        des.calculateBall(BOWLER, BATTER, MatchType.TWENTY_OVER, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY);
        assertEquals(MatchType.TWENTY_OVER, seen[0]);
        des.calculateBall(BOWLER, BATTER, MatchType.TEST, BattingAggression.NEUTRAL, PitchAttributes.MIDWAY);
        assertEquals(MatchType.TEST, seen[0]);
    }
}
