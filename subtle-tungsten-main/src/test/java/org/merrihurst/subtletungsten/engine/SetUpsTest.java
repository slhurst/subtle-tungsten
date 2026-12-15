package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Line;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SetUpsTest {

    private static final Player SEAMER = bowler(BowlingStyle.FAST);
    private static final Player MEDIUM = bowler(BowlingStyle.MEDIUM);
    private static final Player SPINNER = bowler(BowlingStyle.FINGER_SPIN);
    private static final Player BATTER = Players.named("Batter").batting(60).bowling(10).build();

    private static Player bowler(BowlingStyle style) {
        return Players.named("Bowler").batting(20).bowling(70, BowlingArm.RIGHT, style).build();
    }

    private static PitchSpot aim(Player bowler, Length length, Line line) {
        return PitchSpot.forBatter(length.middleM(bowler.speedInMph()), line.middleOffsideCm(), BattingHand.RIGHT);
    }

    private static SetUp.Kind next(Player bowler, int ballAge, PitchSpot... aimedAt) {
        return SetUps.next(BowlingSituation.of(bowler, BATTER).withBallAge(ballAge).withAimedAt(List.of(aimedAt)));
    }

    @Test
    void twoAwayFromTheBatterSetUpTheOneThatComesBack() {
        PitchSpot channel = aim(SEAMER, Length.GOOD, Line.OFF_CHANNEL);
        assertEquals(SetUp.Kind.NONE, next(SEAMER, 0));
        assertEquals(SetUp.Kind.NONE, next(SEAMER, 0, channel));
        assertEquals(SetUp.Kind.THE_OTHER_WAY, next(SEAMER, 0, channel, channel));
        // Once sprung, it's done for the run of balls to this batter
        assertEquals(SetUp.Kind.NONE, next(SEAMER, 0, channel, channel, channel));
    }

    @Test
    void onlyABallThatSwingsCanComeBack() {
        PitchSpot channel = aim(SEAMER, Length.GOOD, Line.OFF_CHANNEL);
        int old = AttributeBasedBallCalculator.NEW_BALL_OVERS + 5;
        int reversing = AttributeBasedBallCalculator.REVERSE_SWING_FROM + 5;
        assertEquals(SetUp.Kind.NONE, next(SEAMER, old, channel, channel));
        assertEquals(SetUp.Kind.THE_OTHER_WAY, next(SEAMER, reversing, channel, channel));
        assertEquals(SetUp.Kind.NONE, next(MEDIUM, reversing, channel, channel));
    }

    @Test
    void ballsAtTheStumpsSetNothingUp() {
        PitchSpot stumps = aim(SEAMER, Length.GOOD, Line.STUMPS);
        PitchSpot channel = aim(SEAMER, Length.GOOD, Line.OFF_CHANNEL);
        assertEquals(SetUp.Kind.NONE, next(SEAMER, 0, stumps, channel));
    }

    @Test
    void aShortBallSetsUpTheYorker() {
        PitchSpot bouncer = aim(SEAMER, Length.SHORT, Line.STUMPS);
        assertEquals(SetUp.Kind.FULL_AFTER_SHORT, next(SEAMER, 30, bouncer));
        assertEquals(SetUp.Kind.NONE, next(SEAMER, 30, bouncer, aim(SEAMER, Length.YORKER, Line.STUMPS)));

        BowlingPlan stock = new BowlingPlan(Angle.OVER_THE_WICKET, aim(SEAMER, Length.GOOD, Line.OFF_CHANNEL));
        BowlingPlan yorker = SetUps.plan(SetUp.Kind.FULL_AFTER_SHORT, stock, BowlingSituation.of(SEAMER, BATTER));
        assertEquals(Length.YORKER, Length.of(yorker.target(), SEAMER.speedInMph()));
        assertEquals(Line.STUMPS, Line.of(yorker.target(), BattingHand.RIGHT));
        assertEquals(SetUp.Kind.FULL_AFTER_SHORT, yorker.setUp());
    }

    @Test
    void twoThatTurnSetUpTheOneThatGoesStraightOn() {
        PitchSpot stock = aim(SPINNER, Length.GOOD, Line.OFF_CHANNEL);
        assertEquals(SetUp.Kind.NONE, next(SPINNER, 30, stock));
        assertEquals(SetUp.Kind.STRAIGHT_ON, next(SPINNER, 30, stock, stock));
        assertEquals(SetUp.Kind.NONE, next(SPINNER, 30, stock, stock, stock));
    }

    @Test
    void theBallThatWasSetUpIsAimedWhereTheStockBallWouldBe() {
        BowlingPlan stock = new BowlingPlan(Angle.WIDE_ROUND_THE_WICKET, aim(SPINNER, Length.GOOD, Line.STUMPS));
        assertEquals(new BowlingPlan(stock.angle(), stock.target(), SetUp.Kind.STRAIGHT_ON),
                SetUps.plan(SetUp.Kind.STRAIGHT_ON, stock, BowlingSituation.of(SPINNER, BATTER)));
        assertThrows(IllegalArgumentException.class,
                () -> SetUps.plan(SetUp.Kind.NONE, stock, BowlingSituation.of(SPINNER, BATTER)));
    }
}
