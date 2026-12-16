package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProbabilityBasedBallCalculatorTest {

    private static final int BALLS = 100_000;

    private static Player player(String name, int batting, int bowling) {
        return Players.named(name).batting(batting).bowling(bowling).build();
    }

    private record Totals(int wickets, int runs) {
    }

    private static Totals bowl(Player bowler, Player batter) {
        return bowl(bowler, batter, Temperament.BALLS_TO_GET_SET);
    }

    private static Totals bowl(Player bowler, Player batter, int ballsFaced) {
        ProbabilityBasedBallCalculator calculator = new ProbabilityBasedBallCalculator(42);
        int wickets = 0;
        int runs = 0;
        for (int i = 0; i < BALLS; i++) {
            BallResult ball = calculator.calculateBall(
                    Delivery.of(bowler, batter, MatchType.TWENTY_OVER).withBallsFaced(ballsFaced));
            runs += ball.runs();
            if (ball.wicket()) wickets++;
        }
        return new Totals(wickets, runs);
    }

    @Test
    void betterBattersGetOutLessAndScoreMore() {
        Player bowler = player("Bowler", 10, 60);
        Totals good = bowl(bowler, player("Good", 95, 5));
        Totals poor = bowl(bowler, player("Poor", 10, 5));
        assertTrue(good.wickets() < poor.wickets(), "good " + good + " vs poor " + poor);
        assertTrue(good.runs() > poor.runs(), "good " + good + " vs poor " + poor);
    }

    @Test
    void betterBowlersTakeMoreWicketsAndConcedeLess() {
        Player batter = player("Batter", 70, 5);
        Totals good = bowl(player("Good", 5, 95), batter);
        Totals poor = bowl(player("Poor", 5, 10), batter);
        assertTrue(good.wickets() > poor.wickets(), "good " + good + " vs poor " + poor);
        assertTrue(good.runs() < poor.runs(), "good " + good + " vs poor " + poor);
    }

    @Test
    void newBatterIsMoreLikelyToGetOutAndLessLikelyToScore() {
        Player bowler = player("Bowler", 10, 60);
        Player batter = player("Batter", 70, 5);
        Totals fresh = bowl(bowler, batter, 0);
        Totals set = bowl(bowler, batter);
        assertTrue(fresh.wickets() > set.wickets(), "new " + fresh + " vs set " + set);
        assertTrue(fresh.runs() < set.runs(), "new " + fresh + " vs set " + set);
    }

    @Test
    void formCountsLikeTheSameRiseInRating() {
        assertEquals(bowl(player("Bowler", 10, 60), player("Batter", 80, 5)),
                bowl(player("Bowler", 10, 60), player("Batter", 70, 5).withForm(10)));
        assertEquals(bowl(player("Bowler", 10, 70), player("Batter", 70, 5)),
                bowl(player("Bowler", 10, 60).withForm(10), player("Batter", 70, 5)));
    }

    @Test
    void aRunOfDotBallsTakesMoreWickets() {
        Player bowler = player("Bowler", 10, 60);
        Player batter = player("Batter", 70, 5);
        int calm = 0;
        int pressed = 0;
        ProbabilityBasedBallCalculator calmCalculator = new ProbabilityBasedBallCalculator(42);
        ProbabilityBasedBallCalculator pressedCalculator = new ProbabilityBasedBallCalculator(42);
        Delivery set = Delivery.of(bowler, batter, MatchType.TWENTY_OVER).withBallsFaced(Temperament.BALLS_TO_GET_SET);
        for (int i = 0; i < BALLS; i++) {
            if (calmCalculator.calculateBall(set).wicket()) calm++;
            if (pressedCalculator.calculateBall(set.withPressure(new Pressure(10, 0))).wicket()) pressed++;
        }
        assertTrue(pressed > calm, "pressed " + pressed + " vs calm " + calm);
    }

    private record FieldTotals(int wickets, int caught, int runs, int boundaries) {
    }

    /** Balls in a Test to the field, from the same seed, so two fields that change nothing draw alike. */
    private static FieldTotals bowlTo(FieldEffect field) {
        Player bowler = player("Bowler", 10, 60);
        ProbabilityBasedBallCalculator calculator = new ProbabilityBasedBallCalculator(42);
        Delivery delivery = Delivery.of(bowler, player("Batter", 70, 5), MatchType.TEST)
                .withBallsFaced(Temperament.BALLS_TO_GET_SET).withField(field);
        int wickets = 0;
        int caught = 0;
        int runs = 0;
        int boundaries = 0;
        for (int i = 0; i < BALLS; i++) {
            BallResult ball = calculator.calculateBall(delivery);
            runs += ball.runs();
            if (ball.wicket()) wickets++;
            if (ball.wicketType() == WicketType.CAUGHT) caught++;
            if (ball.extra() == null && ball.runs() >= 4) boundaries++;
        }
        return new FieldTotals(wickets, caught, runs, boundaries);
    }

    private static FieldEffect preset(FieldPreset preset) {
        return FieldEffect.of(preset.field(InningsPhase.NONE,
                player("Bowler", 10, 60).bowlingAttributes().style()));
    }

    @Test
    void theStandardFieldChangesNothing() {
        assertEquals(bowlTo(FieldEffect.STANDARD), bowlTo(preset(FieldPreset.STANDARD)));
    }

    @Test
    void anAttackingFieldTakesMoreWicketsWithItsCatchers() {
        FieldTotals standard = bowlTo(FieldEffect.STANDARD);
        FieldTotals attacking = bowlTo(preset(FieldPreset.ATTACKING));
        assertTrue(attacking.wickets() > standard.wickets(), "attacking " + attacking + " vs " + standard);
        assertTrue(attacking.caught() > standard.caught(), "attacking " + attacking + " vs " + standard);
        // The catchers leave gaps elsewhere. This rests on FieldOdds' tuning, so retuning it may need this revisited
        assertTrue(attacking.runs() > standard.runs(), "attacking " + attacking + " vs " + standard);
    }

    @Test
    void aDefensiveFieldSavesBoundaries() {
        FieldTotals standard = bowlTo(FieldEffect.STANDARD);
        FieldTotals defensive = bowlTo(preset(FieldPreset.DEFENSIVE));
        assertTrue(defensive.boundaries() < standard.boundaries(), "defensive " + defensive + " vs " + standard);
    }

    @Test
    void captainsChangeNothingForThisCalculator() {
        Player bowler = player("Bowler", 10, 60);
        Player batter = player("Batter", 60, 10);
        ProbabilityBasedBallCalculator plain = new ProbabilityBasedBallCalculator(42);
        ProbabilityBasedBallCalculator led = new ProbabilityBasedBallCalculator(42);
        for (int i = 0; i < 1000; i++) {
            Delivery delivery = Delivery.of(bowler, batter, MatchType.TWENTY_OVER);
            assertEquals(plain.calculateBall(delivery),
                    led.calculateBall(delivery.withLeadership(new Leadership(3, -3))));
        }
    }
}
