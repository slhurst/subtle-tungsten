package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.Dismissals;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.Line;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.WideLines;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.merrihurst.subtletungsten.model.field.Position.*;

class TargetChooserTest {

    private static final Weather OVERCAST = new Weather(Weather.Sky.OVERCAST, false);
    private static final Player SEAMER = bowler(BowlingArm.RIGHT, BowlingStyle.FAST);
    private static final Player BATTER = batter(BattingHand.RIGHT, 60);

    private static Player bowler(BowlingArm arm, BowlingStyle style) {
        return Players.named("Bowler").batting(20).bowling(70, arm, style).build();
    }

    private static Player batter(BattingHand hand, int shortBall) {
        return Players.named("Batter").batting(60, hand).shortBall(shortBall).bowling(10).build();
    }

    private static void assertAim(Length length, Line line, BowlingSituation situation) {
        BowlingPlan plan = TargetChooser.choose(situation);
        assertEquals(length, Length.of(plan.target(), situation.bowler().speedInMph()));
        assertEquals(line, Line.of(plan.target(), situation.batter().battingAttributes().hand()));
    }

    private static void assertAim(Length length, Line line, BowlingSituation situation, String message) {
        BowlingPlan plan = TargetChooser.choose(situation);
        assertEquals(length, Length.of(plan.target(), situation.bowler().speedInMph()), message);
        assertEquals(line, Line.of(plan.target(), situation.batter().battingAttributes().hand()), message);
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
    void offSpinnersGoRoundTheWicketToLeftHandersButLegSpinnersDoNot() {
        Player lefty = batter(BattingHand.LEFT, 60);
        assertEquals(Angle.ROUND_THE_WICKET, TargetChooser.choose(BowlingSituation.of(
                bowler(BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN), lefty)).angle());
        assertEquals(Angle.OVER_THE_WICKET, TargetChooser.choose(BowlingSituation.of(
                bowler(BowlingArm.RIGHT, BowlingStyle.WRIST_SPIN), lefty)).angle());
        assertEquals(Angle.OVER_THE_WICKET, TargetChooser.choose(BowlingSituation.of(
                bowler(BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN), BATTER)).angle());
    }

    @Test
    void aSetUpBallIsBowledOnceTheBatterIsSetUp() {
        BowlingSituation situation = BowlingSituation.of(SEAMER, BATTER).withBallAge(2);
        PitchSpot stock = TargetChooser.choose(situation).target();

        BowlingPlan plan = TargetChooser.choose(situation.withAimedAt(List.of(stock, stock)));

        assertEquals(new BowlingPlan(Angle.OVER_THE_WICKET, stock, SetUp.Kind.THE_OTHER_WAY), plan);
        assertEquals(SetUp.Kind.NONE, TargetChooser.choose(situation.withAimedAt(List.of(stock))).setUp());
    }

    @Test
    void seamersBowlYorkersAtTheDeath() {
        assertAim(Length.YORKER, Line.STUMPS,
                BowlingSituation.of(SEAMER, batter(BattingHand.RIGHT, 30)).withPhase(InningsPhase.DEATH_OVERS));
    }

    @Test
    void quickBowlersGoShortToAShortBallTrap() {
        FieldEffect trap = FieldEffect.of(FieldPreset.SHORT_BALL_TRAP.field(InningsPhase.NONE, BowlingStyle.FAST));
        assertAim(Length.SHORT, Line.STUMPS, BowlingSituation.of(SEAMER, BATTER).withField(trap));
        // Ahead of the death's yorkers, as a captain who sets a trap then wants it bowled to
        assertAim(Length.SHORT, Line.STUMPS,
                BowlingSituation.of(SEAMER, BATTER).withPhase(InningsPhase.DEATH_OVERS).withField(trap));
        assertAim(Length.GOOD, Line.OFF_CHANNEL,
                BowlingSituation.of(bowler(BowlingArm.RIGHT, BowlingStyle.MEDIUM), BATTER).withField(trap));
    }

    @Test
    void aBowlerWithNoBouncersLeftInTheOverBowlsToTheTrapWithoutOne() {
        FieldEffect trap = FieldEffect.of(FieldPreset.SHORT_BALL_TRAP.field(InningsPhase.NONE, BowlingStyle.FAST));
        BowlingSituation situation = BowlingSituation.of(SEAMER, BATTER).withField(trap);
        assertAim(Length.SHORT, Line.STUMPS, situation.withBouncersLeft(1));
        assertTrue(Length.of(TargetChooser.choose(situation.withBouncersLeft(0)).target(), SEAMER.speedInMph())
                != Length.SHORT);
    }

    @Test
    void quickBowlersBounceTheTailWhateverTheFieldThenPitchItUp() {
        Player tailEnder = Players.named("Tail").batting(25).bowling(70).build();
        BowlingSituation situation = BowlingSituation.of(SEAMER, tailEnder);
        assertAim(Length.SHORT, Line.STUMPS, situation);
        assertAim(Length.FULL, Line.STUMPS, situation.withBouncersLeft(0));
        assertAim(Length.YORKER, Line.STUMPS,
                situation.withBouncersLeft(0).withPhase(InningsPhase.DEATH_OVERS), "the death's yorkers come first");
        assertAim(Length.GOOD, Line.OFF_CHANNEL,
                BowlingSituation.of(bowler(BowlingArm.RIGHT, BowlingStyle.MEDIUM), tailEnder), "too slow to bounce");
        assertAim(Length.GOOD, Line.OFF_CHANNEL,
                BowlingSituation.of(SEAMER, Players.named("Bat").batting(TargetChooser.TAIL_RATING).build()));
    }

    @Test
    void situationRejectsNegativeBouncersLeft() {
        assertThrows(IllegalArgumentException.class,
                () -> BowlingSituation.of(SEAMER, BATTER).withBouncersLeft(-1));
    }

    @Test
    void aBatterWeakToTheShortBallIsNotBouncedWithoutTheFieldForIt() {
        assertAim(Length.GOOD, Line.OFF_CHANNEL, BowlingSituation.of(SEAMER, batter(BattingHand.RIGHT, 30)));
    }

    @Test
    void onlyTheShortBallTrapIsSetForTheShortBall() {
        for (FieldPreset preset : FieldPreset.values()) {
            for (InningsPhase phase : InningsPhase.values()) {
                for (BowlingStyle style : BowlingStyle.values()) {
                    assertEquals(preset == FieldPreset.SHORT_BALL_TRAP,
                            TargetChooser.isSetForTheShortBall(preset.field(phase, style)), preset + " " + phase);
                }
            }
        }
    }

    @Test
    void aShortBallFieldNeedsALegSideCatcherAndTwoOutSquareOrBehind() {
        Field trap = FieldPreset.SHORT_BALL_TRAP.field(InningsPhase.NONE, BowlingStyle.FAST);
        assertTrue(TargetChooser.isSetForTheShortBall(trap));
        // Only one out square or behind
        assertFalse(TargetChooser.isSetForTheShortBall(trap.move(DEEP_SQUARE_LEG, DEEP_MIDWICKET)));
        // The close catchers on the off side instead
        assertFalse(TargetChooser.isSetForTheShortBall(
                trap.move(SHORT_LEG, SILLY_POINT).move(LEG_GULLY, SECOND_SLIP)));
        // One close on the leg side is enough
        assertTrue(TargetChooser.isSetForTheShortBall(trap.move(LEG_GULLY, SECOND_SLIP)));
    }

    @Test
    void everyFielderIsOnOneSideOrTheOther() {
        // So that a field's off side is everyone not on its leg side
        for (Position position : Position.values()) {
            assertTrue(position.angle() != 0, position.label());
        }
    }

    @Test
    void noPresetMovesTheStockLine() {
        for (FieldPreset preset : FieldPreset.values()) {
            for (InningsPhase phase : InningsPhase.values()) {
                for (BowlingStyle style : BowlingStyle.values()) {
                    for (Line stock : List.of(Line.STUMPS, Line.OFF_CHANNEL)) {
                        assertEquals(stock, TargetChooser.towards(preset.field(phase, style), stock),
                                preset + " " + phase);
                    }
                }
            }
        }
    }

    @Test
    void aLegSideFieldBringsTheLineTowardsThePads() {
        FieldEffect legSide = FieldEffect.of(Field.of(FIRST_SLIP, MID_OFF, COVER, SHORT_LEG, LEG_SLIP, MID_ON,
                MIDWICKET, SQUARE_LEG, SHORT_FINE_LEG));
        assertAim(Length.GOOD, Line.STUMPS, BowlingSituation.of(SEAMER, BATTER).withField(legSide));
        Player legSpinner = bowler(BowlingArm.RIGHT, BowlingStyle.WRIST_SPIN);
        assertAim(Length.GOOD, Line.LEG, BowlingSituation.of(legSpinner, BATTER).withField(legSide));
        // A field set relative to the batter mirrors itself for a left-hander
        assertAim(Length.GOOD, Line.STUMPS,
                BowlingSituation.of(SEAMER, batter(BattingHand.LEFT, 60)).withField(legSide));
    }

    @Test
    void anOffSideFieldTakesTheLineWiderOfTheStumps() {
        FieldEffect offSide = FieldEffect.of(Field.of(FIRST_SLIP, SECOND_SLIP, GULLY, POINT, COVER, EXTRA_COVER,
                MID_OFF, MID_ON, LONG_LEG));
        Player legSpinner = bowler(BowlingArm.RIGHT, BowlingStyle.WRIST_SPIN);
        assertAim(Length.GOOD, Line.STUMPS, BowlingSituation.of(legSpinner, BATTER));
        assertAim(Length.GOOD, Line.OFF_CHANNEL, BowlingSituation.of(legSpinner, BATTER).withField(offSide));
        assertAim(Length.GOOD, Line.OFF_CHANNEL, BowlingSituation.of(SEAMER, BATTER).withField(offSide));
    }

    @Test
    void yorkersAndShortBallsKeepTheirLineWhateverTheField() {
        FieldEffect offSide = FieldEffect.of(Field.of(FIRST_SLIP, SECOND_SLIP, GULLY, POINT, COVER, EXTRA_COVER,
                MID_OFF, MID_ON, LONG_LEG));
        assertAim(Length.YORKER, Line.STUMPS,
                BowlingSituation.of(SEAMER, BATTER).withPhase(InningsPhase.DEATH_OVERS).withField(offSide));
    }

    @Test
    void aSwingingNewBallIsPitchedUp() {
        BowlingSituation overcast = BowlingSituation.of(SEAMER, BATTER).withWeather(OVERCAST);
        assertAim(Length.FULL, Line.OFF_CHANNEL, overcast.withBallAge(0));
        assertAim(Length.GOOD, Line.OFF_CHANNEL, overcast.withBallAge(30));
        assertAim(Length.GOOD, Line.OFF_CHANNEL, BowlingSituation.of(SEAMER, BATTER).withBallAge(0));
    }

    @Test
    void situationRejectsANegativeBallAgeButNotAHomeBowlersEdge() {
        BowlingSituation situation = BowlingSituation.of(SEAMER, BATTER);
        assertThrows(IllegalArgumentException.class, () -> situation.withBallAge(-1));
        assertEquals(-1.5, situation.withFatigue(-1.5).fatigue());
    }

    @Test
    void spinnersAimAtRoughOutsideTheOffStumpFromThatSide() {
        // A left-hander's off side is positive, and a right-armer releases there round the wicket
        Footmarks.Rough rough = new Footmarks.Rough(End.B, new PitchSpot(3.5, 40), 0.5);

        BowlingPlan plan = TargetChooser.choose(BowlingSituation.of(
                aimer(BowlingStyle.FINGER_SPIN, 55), facer(BattingHand.LEFT)).withRough(List.of(rough)));

        assertEquals(rough.centre(), plan.target());
        assertEquals(Angle.WIDE_ROUND_THE_WICKET, plan.angle());
    }

    @Test
    void roughOnTheLegSideOrBarelyThereIsLeftAlone() {
        BowlingSituation stock = BowlingSituation.of(aimer(BowlingStyle.FINGER_SPIN, 55), facer(BattingHand.RIGHT));
        BowlingSituation marked = stock.withRough(List.of(
                new Footmarks.Rough(End.B, new PitchSpot(3.5, 40), 0.5),
                new Footmarks.Rough(End.B, new PitchSpot(3.5, -40), 0.05)));

        assertEquals(TargetChooser.choose(stock), TargetChooser.choose(marked));
    }

    @Test
    void spinnersLeaveRoughNearAStrictWideLineAlone() {
        BowlingSituation stock = BowlingSituation.of(aimer(BowlingStyle.FINGER_SPIN, 55), facer(BattingHand.LEFT))
                .withWideLines(WideLines.TWENTY_OVER);
        BowlingSituation marked = stock.withRough(List.of(new Footmarks.Rough(End.B, new PitchSpot(3.5, 40), 0.5)));

        assertEquals(TargetChooser.choose(stock), TargetChooser.choose(marked));
    }

    @Test
    void roughIsWorthAimingAtOnlyWellInsideTheFormatsWideLine() {
        for (WideLines lines : List.of(WideLines.TEST, WideLines.FIFTY_OVER, WideLines.TWENTY_OVER)) {
            double margin = lines.offsideCm() - TargetChooser.ROUGH_CLEAR_OF_WIDE_LINE_CM;
            assertTrue(TargetChooser.worthAimingAt(rough(margin), BattingHand.RIGHT, lines), lines + " inside");
            assertFalse(TargetChooser.worthAimingAt(rough(margin + 1), BattingHand.RIGHT, lines), lines + " outside");
        }
    }

    private static Footmarks.Rough rough(double offsideCm) {
        return new Footmarks.Rough(End.B, PitchSpot.forBatter(3.5, offsideCm, BattingHand.RIGHT), 0.5);
    }

    @Test
    void bowlersHitAnOpenCrackOnAGoodLength() {
        PitchSpot spot = PitchSpot.forBatter(6.5, 0, BattingHand.RIGHT);
        PitchArea crack = new PitchArea(spot, 1, 10);

        assertEquals(spot, TargetChooser.choose(BowlingSituation.of(aimer(BowlingStyle.FAST_MEDIUM, 85),
                facer(BattingHand.RIGHT)).withCracks(List.of(crack))).target());
    }

    @Test
    void aCrackOutOfReachIsIgnored() {
        BowlingSituation stock = BowlingSituation.of(aimer(BowlingStyle.FAST_MEDIUM, 85), facer(BattingHand.RIGHT));
        PitchArea wide = new PitchArea(new PitchSpot(6.5, 90), 1, 10);
        PitchArea short_ = new PitchArea(new PitchSpot(12, 0), 1, 10);

        assertEquals(TargetChooser.choose(stock),
                TargetChooser.choose(stock.withCracks(List.of(wide, short_))));
    }

    private static Player aimer(BowlingStyle style, int mph) {
        return Players.named("Aimer").bowling(60, BowlingArm.RIGHT, style, mph).build();
    }

    private static Player facer(BattingHand hand) {
        return Players.named("Facer").batting(50, hand).bowling(20, BowlingArm.RIGHT, BowlingStyle.MEDIUM, 70).build();
    }

    @Test
    void aKnownPatchIsAimedAtWhenThereIsNoCrack() {
        Player seamer = Players.named("Seamer").batting(20).bowling(60).build();
        BowlingSituation situation = BowlingSituation.of(seamer,
                Players.named("Facing").batting(60).bowling(10).build());
        PitchSpot spot = TargetChooser.choose(situation).target().plus(0.2, 0);

        assertEquals(spot, TargetChooser.choose(situation.withPatches(List.of(new PitchArea(spot, 1, 20)))).target());
    }

    @Test
    void aBatterGotOutAtTheStumpsBeforeIsBowledAtThemAgain() {
        BowlingSituation situation = BowlingSituation.of(SEAMER, BATTER);

        assertAim(Length.GOOD, Line.STUMPS, situation.withHistory(new Dismissals(3, 2)));
        // Once proves nothing, and a batter mostly caught is bowled to as anyone is
        assertAim(Length.GOOD, Line.OFF_CHANNEL, situation.withHistory(new Dismissals(1, 1)));
        assertAim(Length.GOOD, Line.OFF_CHANNEL, situation.withHistory(new Dismissals(3, 1)));
        Player offSpinner = bowler(BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN);
        assertAim(Length.GOOD, Line.STUMPS,
                BowlingSituation.of(offSpinner, BATTER).withHistory(new Dismissals(2, 2)));
    }
}
