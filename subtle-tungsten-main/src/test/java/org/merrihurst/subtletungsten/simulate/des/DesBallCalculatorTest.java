package org.merrihurst.subtletungsten.simulate.des;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BatterState;
import org.merrihurst.subtletungsten.engine.ball.Confidence;
import org.merrihurst.subtletungsten.engine.ball.Delivery;
import org.merrihurst.subtletungsten.engine.ball.Farming;
import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import org.merrihurst.subtletungsten.engine.ball.GroundEffect;
import org.merrihurst.subtletungsten.engine.ball.KeeperStance;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.engine.ball.Landing;
import org.merrihurst.subtletungsten.engine.ball.Leadership;
import org.merrihurst.subtletungsten.engine.ball.Pressure;
import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.field.FieldReading;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

class DesBallCalculatorTest {

    private static final Player BOWLER = Players.named("Bowler").batting(10).bowling(70).build();
    private static final Player BATTER = Players.named("Batter").batting(70).bowling(5).build();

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
                FieldEffect.STANDARD, null, GroundEffect.NEUTRAL, FieldReading.NONE, Category.MEN, 0,
                Farming.NONE, false, KeeperStance.USUAL, SetUp.NONE, 0, Confidence.NONE, Leadership.NONE);
        des.calculateBall(delivery);
        assertSame(delivery, seen[0]);
        assertSame(delivery, des.getCurrentDelivery());
    }
}
