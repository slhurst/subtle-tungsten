package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.InningsPhase;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Line;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TargetChooserTest {

    private static final Weather OVERCAST = new Weather(Weather.Sky.OVERCAST, false);
    private static final Player SEAMER = bowler(BowlingArm.RIGHT, BowlingStyle.FAST);
    private static final Player BATTER = batter(BattingHand.RIGHT, 60);

    private static Player bowler(BowlingArm arm, BowlingStyle style) {
        return new Player("Bowler", new BattingAttributes(20), new BowlingAttributes(70, arm, style));
    }

    private static Player batter(BattingHand hand, int shortBall) {
        return new Player("Batter", new BattingAttributes(60, 60, 60, 60, 60, hand, 60, 60, shortBall),
                new BowlingAttributes(10));
    }

    private static void assertAim(Length length, Line line, BowlingSituation situation) {
        BowlingPlan plan = TargetChooser.choose(situation);
        assertEquals(length, Length.of(plan.target(), situation.bowler().speedInMph()));
        assertEquals(line, Line.of(plan.target(), situation.batter().battingAttributes().hand()));
    }

    @Test
    void seamersStockBallIsAGoodLengthInTheOffChannel() {
        for (BattingHand hand : BattingHand.values()) {
            assertAim(Length.GOOD, Line.OFF_CHANNEL, BowlingSituation.of(SEAMER, batter(hand, 60)));
        }
    }

    @Test
    void spinnersStockBallIsFullerThanASeamers() {
        Player offSpinner = bowler(BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN);
        assertAim(Length.GOOD, Line.OFF_CHANNEL, BowlingSituation.of(offSpinner, BATTER));
        assertAim(Length.GOOD, Line.STUMPS, BowlingSituation.of(offSpinner, batter(BattingHand.LEFT, 60)));
        assertTrue(TargetChooser.choose(BowlingSituation.of(offSpinner, BATTER)).target().fromStumpsM()
                < TargetChooser.choose(BowlingSituation.of(SEAMER, BATTER)).target().fromStumpsM());
    }

    @Test
    void rightArmSeamersGoRoundTheWicketToLeftHanders() {
        assertEquals(Angle.ROUND_THE_WICKET,
                TargetChooser.choose(BowlingSituation.of(SEAMER, batter(BattingHand.LEFT, 60))).angle());
        assertEquals(Angle.OVER_THE_WICKET, TargetChooser.choose(BowlingSituation.of(SEAMER, BATTER)).angle());
        assertEquals(Angle.OVER_THE_WICKET, TargetChooser.choose(BowlingSituation.of(
                bowler(BowlingArm.LEFT, BowlingStyle.FAST), batter(BattingHand.LEFT, 60))).angle());
    }

    @Test
    void seamersBowlYorkersAtTheDeath() {
        assertAim(Length.YORKER, Line.STUMPS,
                BowlingSituation.of(SEAMER, batter(BattingHand.RIGHT, 30)).withPhase(InningsPhase.DEATH_OVERS));
    }

    @Test
    void quickBowlersGoShortAtABatterWhoStrugglesWithIt() {
        Player weak = batter(BattingHand.RIGHT, 50);
        assertAim(Length.SHORT, Line.STUMPS, BowlingSituation.of(SEAMER, weak));
        assertAim(Length.GOOD, Line.OFF_CHANNEL,
                BowlingSituation.of(bowler(BowlingArm.RIGHT, BowlingStyle.MEDIUM), weak));
    }

    @Test
    void aSwingingNewBallIsPitchedUp() {
        BowlingSituation overcast = BowlingSituation.of(SEAMER, BATTER).withWeather(OVERCAST);
        assertAim(Length.FULL, Line.OFF_CHANNEL, overcast.withBallAge(0));
        assertAim(Length.GOOD, Line.OFF_CHANNEL, overcast.withBallAge(30));
        assertAim(Length.GOOD, Line.OFF_CHANNEL, BowlingSituation.of(SEAMER, BATTER).withBallAge(0));
    }

    @Test
    void situationRejectsNegativeAgeAndFatigue() {
        BowlingSituation situation = BowlingSituation.of(SEAMER, BATTER);
        assertThrows(IllegalArgumentException.class, () -> situation.withBallAge(-1));
        assertThrows(IllegalArgumentException.class, () -> situation.withFatigue(-1));
    }
}
