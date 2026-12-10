package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.random.RandomGeneratorFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WicketCalculatorsFieldTest {

    private static final int BALLS = 100_000;

    private static final Player BOWLER = new Player("Bowler", new BattingAttributes(10), new BowlingAttributes(60));

    private static Delivery delivery(FieldEffect field) {
        return Delivery.of(BOWLER, new Player("Batter", new BattingAttributes(70), new BowlingAttributes(5)),
                MatchType.TEST).withField(field);
    }

    private static FieldEffect preset(FieldPreset preset) {
        return FieldEffect.of(preset.field(InningsPhase.NONE, BOWLER.bowlingAttributes().style()));
    }

    private record Totals(int wickets, int caught) {
    }

    private static Totals likely(FieldEffect field) {
        WicketLikelyBallCalculator calculator =
                new WicketLikelyBallCalculator(RandomGeneratorFactory.getDefault().create(42));
        int wickets = 0;
        int caught = 0;
        for (int i = 0; i < BALLS; i++) {
            BallResult ball = calculator.calculateBall(delivery(field));
            if (ball.wicket()) wickets++;
            if (ball.wicketType() == WicketType.CAUGHT) caught++;
        }
        return new Totals(wickets, caught);
    }

    @Test
    void mostBallsTakeAWicketToTheStandardField() {
        Totals standard = likely(FieldEffect.STANDARD);
        assertEquals(WicketLikelyBallCalculator.WICKET_CHANCE, standard.wickets() / (double) BALLS, 0.01);
        assertEquals(standard, likely(preset(FieldPreset.STANDARD)));
    }

    @Test
    void anAttackingFieldTakesMoreWicketsAndADefensiveOneFewer() {
        Totals standard = likely(FieldEffect.STANDARD);
        Totals attacking = likely(preset(FieldPreset.ATTACKING));
        Totals defensive = likely(preset(FieldPreset.DEFENSIVE));
        assertTrue(attacking.wickets() > standard.wickets(), "attacking " + attacking + " vs " + standard);
        assertTrue(attacking.caught() > standard.caught(), "attacking " + attacking + " vs " + standard);
        assertTrue(defensive.wickets() < standard.wickets(), "defensive " + defensive + " vs " + standard);
    }

    @Test
    void everyBallIsAWicketWhateverTheField() {
        WicketOnlyBallCalculator calculator = new WicketOnlyBallCalculator();
        assertEquals(WicketType.BOWLED, calculator.calculateBall(delivery(FieldEffect.STANDARD)).wicketType());
        assertEquals(WicketType.BOWLED,
                calculator.calculateBall(delivery(preset(FieldPreset.DEFENSIVE))).wicketType());
        BallResult attacking = calculator.calculateBall(delivery(preset(FieldPreset.ATTACKING)));
        assertTrue(attacking.wicket());
        assertEquals(WicketType.CAUGHT, attacking.wicketType());
    }
}
