package org.merrihurst.subtletungsten.simulate.des;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.engine.ball.Delivery;
import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.engine.ball.Landing;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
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
            Delivery delivery = Delivery.of(BOWLER, BATTER, MatchType.TEST).withBallsFaced(i % 40)
                    .withBallAge(i % 90).withFatigue(i % 3);
            assertEquals(direct.calculateBall(delivery), des.calculateBall(delivery));
        }
    }

    @Test
    void usesTheGivenOutcomeCalculator() {
        BallResult dot = new BallResult(0, false, BATTER, null);
        BallCalculator alwaysDot = d -> dot;
        DesBallCalculator des = new DesBallCalculator(alwaysDot);
        assertSame(alwaysDot, des.getOutcomeCalculator());
        assertSame(dot, des.calculateBall(Delivery.of(BOWLER, BATTER, MatchType.TEST)));
    }

    @Test
    void passesTheWholeDeliveryToTheOutcomeCalculator() {
        Delivery[] seen = new Delivery[1];
        DesBallCalculator des = new DesBallCalculator(d -> {
            seen[0] = d;
            return new BallResult(0, false, d.batter(), null);
        });
        Delivery delivery = new Delivery(BOWLER, BATTER, MatchType.TWENTY_OVER, BattingAggression.ATTACK,
                PitchAttributes.WORN, new BatterState(30, 4, 25), 63, 2.5, 85, new Pressure(7, 12),
                new Weather(Weather.Sky.OVERCAST, true), InningsPhase.POWERPLAY, BOWLER, Landing.NEUTRAL,
                FieldEffect.STANDARD, null);
        des.calculateBall(delivery);
        assertSame(delivery, seen[0]);
        assertSame(delivery, des.getCurrentDelivery());
    }
}
