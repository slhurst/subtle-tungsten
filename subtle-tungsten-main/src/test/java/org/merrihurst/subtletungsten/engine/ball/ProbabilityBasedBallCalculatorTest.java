package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ProbabilityBasedBallCalculatorTest {

    private static final int BALLS = 100_000;

    private static Player player(String name, int batting, int bowling) {
        return new Player(name, new BattingAttributes(batting), new BowlingAttributes(bowling));
    }

    private record Totals(int wickets, int runs) {
    }

    private static Totals bowl(Player bowler, Player batter) {
        ProbabilityBasedBallCalculator calculator = new ProbabilityBasedBallCalculator(42);
        int wickets = 0;
        int runs = 0;
        for (int i = 0; i < BALLS; i++) {
            BallResult ball = calculator.calculateBall(bowler, batter, MatchType.TWENTY_OVER, BattingAggression.NEUTRAL,
                    PitchAttributes.MIDWAY);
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
}
