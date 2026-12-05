package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProbabilityBasedBallCalculatorTest {

    private static final int BALLS = 100_000;

    private static Player player(String name, int batting, int bowling) {
        return new Player(name, new BattingAttributes(batting), new BowlingAttributes(bowling));
    }

    private record Totals(int wickets, int runs) {
    }

    private static Totals bowl(Player bowler, Player batter) {
        return bowl(bowler, batter, BallOdds.BALLS_TO_GET_SET);
    }

    private static Totals bowl(Player bowler, Player batter, int ballsFaced) {
        ProbabilityBasedBallCalculator calculator = new ProbabilityBasedBallCalculator(42);
        int wickets = 0;
        int runs = 0;
        for (int i = 0; i < BALLS; i++) {
            BallResult ball = calculator.calculateBall(bowler, batter, MatchType.TWENTY_OVER, BattingAggression.NEUTRAL,
                    PitchAttributes.MIDWAY, ballsFaced);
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
        for (int i = 0; i < BALLS; i++) {
            if (calmCalculator.calculateBall(bowler, batter, MatchType.TWENTY_OVER, BattingAggression.NEUTRAL,
                    PitchAttributes.MIDWAY, BallOdds.BALLS_TO_GET_SET).wicket()) calm++;
            if (pressedCalculator.calculateBall(bowler, batter, MatchType.TWENTY_OVER, BattingAggression.NEUTRAL,
                    PitchAttributes.MIDWAY, BatterState.faced(BallOdds.BALLS_TO_GET_SET), 0, 0, FieldingAttributes.AVERAGE_RATING,
                    new Pressure(10, 0)).wicket()) pressed++;
        }
        assertTrue(pressed > calm, "pressed " + pressed + " vs calm " + calm);
    }
}
