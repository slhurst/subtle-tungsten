package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingDetail;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BowlerCraftTest {

    private static final int BALLS = 100_000;

    private static final Player BATTER = new Player("Batter", new BattingAttributes(70), new BowlingAttributes(5));

    private static final BowlingAttributes SEAMER = new BowlingAttributes(70, BowlingArm.RIGHT,
            BowlingStyle.FAST_MEDIUM);

    private static final BowlingAttributes QUICK = new BowlingAttributes(70, BowlingArm.RIGHT, BowlingStyle.FAST, 90);

    private static final BowlingAttributes SPINNER = new BowlingAttributes(70, BowlingArm.RIGHT,
            BowlingStyle.FINGER_SPIN);

    private static final PitchAttributes SEAMING = new PitchAttributes(90, PitchAttributes.MIDWAY.unevenBounce(),
            PitchAttributes.MIDWAY.spin());

    private record Totals(int wickets, int runs) {
    }

    private static Player bowler(BowlingAttributes bowling, BowlingDetail detail) {
        return new Player("Bowler", new BattingAttributes(10), bowling.withDetail(detail));
    }

    private static Totals bowl(Player bowler, UnaryOperator<Delivery> change) {
        AttributeBasedBallCalculator calculator = new AttributeBasedBallCalculator(42);
        int wickets = 0;
        int runs = 0;
        for (int i = 0; i < BALLS; i++) {
            BallResult ball = calculator.calculateBall(change.apply(Delivery.of(bowler, BATTER, MatchType.TEST)
                    .withBallsFaced(Temperament.BALLS_TO_GET_SET).withBallAge(AttributeBasedBallCalculator.NEW_BALL_OVERS)));
            runs += ball.runs();
            if (ball.wicket()) {
                wickets++;
            }
        }
        return new Totals(wickets, runs);
    }

    private static Totals bowl(Player bowler) {
        return bowl(bowler, d -> d);
    }

    @Test
    void eachKindIgnoresTheOtherKindsDetail() {
        BowlingDetail spinnersDetail = new BowlingDetail(0, 0, 0, 20, 20, 0);
        BowlingDetail seamersDetail = new BowlingDetail(20, -20, 20, 0, 0, 0);
        UnaryOperator<Delivery> everything = d -> d.withBallAge(0).withPitch(SEAMING)
                .withWeather(new Weather(Weather.Sky.OVERCAST, false));

        assertEquals(bowl(bowler(QUICK, BowlingDetail.NEUTRAL), everything),
                bowl(bowler(QUICK, spinnersDetail), everything));
        assertEquals(bowl(bowler(SPINNER, BowlingDetail.NEUTRAL), everything),
                bowl(bowler(SPINNER, seamersDetail), everything));
    }

    @Test
    void withNoDetailSwingAndSeamAreWorthWhatMovementIs() {
        BowlingAttributes mover = new BowlingAttributes(60, BowlingArm.LEFT, BowlingStyle.FAST, 88, 60, 85);
        assertEquals(AttributeBasedBallCalculator.movementFactor(mover), BowlerCraft.swingFactor(mover));
        assertEquals(AttributeBasedBallCalculator.movementFactor(mover), BowlerCraft.seamFactor(mover));
        assertEquals(1, BowlerCraft.squeeze(mover));
        assertEquals(1, BowlerCraft.calm(mover));
        assertEquals(0, BowlerCraft.bounceEdge(mover, Category.MEN));
        assertEquals(0, BowlerCraft.flightEdge(mover));
    }

    @Test
    void aSwingBowlerMakesMoreOfTheNewBallAndASeamBowlerOfASeamingPitch() {
        Player swinger = bowler(SEAMER, new BowlingDetail(20, -20, 0, 0, 0, 0));
        Player seamer = bowler(SEAMER, new BowlingDetail(-20, 20, 0, 0, 0, 0));

        int swingerNewBall = bowl(swinger, d -> d.withBallAge(0)).wickets() - bowl(swinger).wickets();
        int seamerNewBall = bowl(seamer, d -> d.withBallAge(0)).wickets() - bowl(seamer).wickets();
        assertTrue(swingerNewBall > seamerNewBall, "swinger " + swingerNewBall + ", seamer " + seamerNewBall);

        int swingerPitch = bowl(swinger, d -> d.withPitch(SEAMING)).wickets() - bowl(swinger).wickets();
        int seamerPitch = bowl(seamer, d -> d.withPitch(SEAMING)).wickets() - bowl(seamer).wickets();
        assertTrue(seamerPitch > swingerPitch, "seamer " + seamerPitch + ", swinger " + swingerPitch);
    }

    @Test
    void bounceTakesWicketsForTheQuickOnly() {
        BowlingDetail bouncy = new BowlingDetail(0, 0, 20, 0, 0, 0);
        assertTrue(bowl(bowler(QUICK, bouncy)).wickets() > bowl(bowler(QUICK, BowlingDetail.NEUTRAL)).wickets());

        BowlingAttributes medium = new BowlingAttributes(70, BowlingArm.RIGHT, BowlingStyle.MEDIUM);
        assertEquals(bowl(bowler(medium, BowlingDetail.NEUTRAL)), bowl(bowler(medium, bouncy)));
        assertEquals(20 * BowlerCraft.BOUNCE_WEIGHT, BowlerCraft.bounceEdge(QUICK.withDetail(bouncy), Category.MEN),
                1e-9);
    }

    @Test
    void flightBuysWicketsWithRuns() {
        Totals flighted = bowl(bowler(SPINNER, new BowlingDetail(0, 0, 0, 20, 0, 0)));
        Totals flat = bowl(bowler(SPINNER, new BowlingDetail(0, 0, 0, -20, 0, 0)));

        assertTrue(flighted.wickets() > flat.wickets(), "flighted " + flighted + ", flat " + flat);
        assertTrue(flighted.runs() > flat.runs(), "flighted " + flighted + ", flat " + flat);
    }

    @Test
    void aComposedBowlerKeepsTheSqueezeOn() {
        Player composed = bowler(SEAMER, new BowlingDetail(0, 0, 0, 0, 0, 15));
        Player nervy = bowler(SEAMER, new BowlingDetail(0, 0, 0, 0, 0, -15));
        UnaryOperator<Delivery> dots = d -> d.withPressure(new Pressure(12, 0));

        assertTrue(bowl(composed, dots).wickets() > bowl(nervy, dots).wickets());
        // Without a run of dot balls there's no squeeze to keep on
        assertEquals(bowl(composed), bowl(nervy));
    }

    @Test
    void composureScalesTheSqueezeAndTheNervesOppositeWays() {
        BowlingAttributes composed = SEAMER.withDetail(new BowlingDetail(0, 0, 0, 0, 0, 10));
        assertEquals(1.5, BowlerCraft.squeeze(composed), 1e-9);
        assertEquals(0.5, BowlerCraft.calm(composed), 1e-9);
        BowlingAttributes wreck = SEAMER.withDetail(new BowlingDetail(0, 0, 0, 0, 0, -60));
        assertEquals(0, BowlerCraft.squeeze(wreck));
        assertEquals(2, BowlerCraft.calm(wreck));
    }
}
