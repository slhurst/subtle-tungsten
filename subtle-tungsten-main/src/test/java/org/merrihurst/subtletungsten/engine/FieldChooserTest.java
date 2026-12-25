package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.field.Zone;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.engine.ball.GroundEffect;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldRestrictions;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.WideLines;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures.innings;

class FieldChooserTest {

    private static final int OLD_BALL = 50;

    private final Team batting = team("Bat", 1);
    private final Team bowling = team("Bowl", 2);
    private final Player seamer = bowler(BowlingStyle.FAST);
    private final Player spinner = bowler(BowlingStyle.FINGER_SPIN);

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name, (i, b) -> b.bowling(40 + i).keeper(i == 1));
    }

    private static Player bowler(BowlingStyle style) {
        return Players.named(style.name()).batting(20).bowling(60, BowlingArm.RIGHT, style).build();
    }

    private Innings after(MatchType type, int overs) {
        return innings(batting, bowling, type).overs(overs).inProgress().build();
    }

    /** The over after {@code faced} dot balls to the striker. */
    private static PartOver over(Innings innings, Player bowler, Player striker, int faced) {
        List<BallResult> balls = Collections.nCopies(faced, new BallResult(0, false, striker, null));
        return new PartOver(bowler, ImmutableList.copyOf(balls), striker, innings.nextNonStriker());
    }

    private static Player newcomer() {
        return Players.named("New").bowling(20).build();
    }

    private static FieldPreset choose(Innings innings, PartOver over, MatchStage stage, int ballAge) {
        FieldSetting setting = FieldChooser.choose(innings, over, stage, ballAge);
        BowlingStyle style = over.bowler().bowlingAttributes().style();
        assertEquals(setting.preset().field(innings.phase(), style), setting.field());
        assertTrue(FieldRestrictions.check(setting.field(), innings.getMatchType(), innings.phase()).isEmpty());
        assertEquals(setting, FieldChooser.choose(innings, over, stage, ballAge));
        return setting.preset();
    }

    private static FieldPreset choose(Innings innings, Player bowler, int faced, int ballAge) {
        return choose(innings, over(innings, bowler, newcomer(), faced), MatchStage.NO_MATCH, ballAge);
    }

    @Test
    void attacksANewBatterAndDefendsASetOne() {
        Innings test = after(MatchType.TEST, 40);

        assertEquals(FieldPreset.ATTACKING, choose(test, seamer, 0, OLD_BALL));
        assertEquals(FieldPreset.SPIN_ATTACKING, choose(test, spinner, 0, OLD_BALL));
        assertEquals(FieldPreset.STANDARD, choose(test, seamer, 30, OLD_BALL));
        assertEquals(FieldPreset.DEFENSIVE, choose(test, seamer, FieldChooser.SET_IN_MULTI_DAY, OLD_BALL));
        assertEquals(FieldPreset.SPIN_DEFENSIVE, choose(test, spinner, FieldChooser.SET_IN_MULTI_DAY, OLD_BALL));
    }

    @Test
    void keepsTheCatchersForTheNewBallAndTheFirstMorning() {
        Innings test = after(MatchType.TEST, 20);

        assertEquals(FieldPreset.ATTACKING, choose(test, seamer, 30, 2));
        assertEquals(FieldPreset.ATTACKING,
                choose(test, over(test, seamer, newcomer(), 30), new MatchStage(0, true), 20));
    }

    @Test
    void setsATrapForABatterWeakToTheShortBall() {
        Innings test = after(MatchType.TEST, 40);

        assertEquals(FieldPreset.SHORT_BALL_TRAP,
                choose(test, over(test, seamer, weakToTheShortBall(), 30), MatchStage.NO_MATCH, OLD_BALL));
    }

    private static Player weakToTheShortBall() {
        return Players.named("Weak").batting(50).shortBall(30).bowling(20).build();
    }

    @Test
    void crowdsTheBatWhenASpinnerCanHitTheRoughUntilTheBatterIsSet() {
        Innings test = after(MatchType.TEST, 40);
        // A left-arm seamer over the wicket from the end opposite marks the rough outside a right-hander's off stump
        Footmarks rough = null;
        for (BowlingArm arm : BowlingArm.values()) {
            Footmarks marks = Footmarks.of(Collections.nCopies(2000, new Footmarks.FollowThrough(
                    End.of(40).opposite(), arm, Angle.OVER_THE_WICKET, 90)));
            if (TargetChooser.worthAimingAt(marks.patches().getFirst(), BattingHand.RIGHT, WideLines.TEST)) {
                rough = marks;
            }
        }

        assertEquals(FieldPreset.SPIN_ATTACKING, choose(test, over(test, spinner, newcomer(), 30),
                MatchStage.NO_MATCH.withFootmarks(rough), OLD_BALL));
        assertEquals(FieldPreset.SPIN_DEFENSIVE, choose(test,
                over(test, spinner, newcomer(), FieldChooser.SET_IN_MULTI_DAY), MatchStage.NO_MATCH.withFootmarks(rough),
                OLD_BALL));
    }

    @Test
    void followsThePhaseOfALimitedOversInnings() {
        Innings powerplay = after(MatchType.TWENTY_OVER, 2);
        Innings middle = after(MatchType.TWENTY_OVER, 10);
        Innings death = after(MatchType.TWENTY_OVER, 18);

        assertEquals(FieldPreset.STANDARD, choose(powerplay, seamer, 0, 2));
        assertEquals(FieldPreset.POWERPLAY, choose(powerplay, seamer, FieldChooser.SET_IN_LIMITED_OVERS, 2));
        assertEquals(FieldPreset.STANDARD, choose(middle, seamer, 0, 10));
        assertEquals(FieldPreset.DEFENSIVE, choose(middle, seamer, FieldChooser.SET_IN_LIMITED_OVERS, 10));
        assertEquals(FieldPreset.DEATH, choose(death, spinner, 0, 18));
    }

    @Test
    void attacksANewBatterInTheMiddleOfALongerLimitedOversInnings() {
        Innings middle = after(MatchType.FIFTY_OVER, 20);

        assertEquals(FieldPreset.ATTACKING, choose(middle, seamer, 0, 20));
    }

    @Test
    void keepsTheNewBallsCatchersRatherThanSettingATrap() {
        Innings test = after(MatchType.TEST, 20);

        assertEquals(FieldPreset.ATTACKING, choose(test, over(test, seamer, weakToTheShortBall(), 30),
                MatchStage.NO_MATCH, 2));
        assertEquals(FieldPreset.ATTACKING, choose(test, over(test, seamer, weakToTheShortBall(), 30),
                new MatchStage(0, true), 20));
    }

    @Test
    void defendsAgainstAnAttackerInThePowerplay() {
        Innings powerplay = after(MatchType.TWENTY_OVER, 2);
        PartOver over = over(powerplay, seamer, powerplay.nextStriker(), 0);
        powerplay.setAggression(over.striker(), BattingAggression.ATTACK);

        assertEquals(FieldPreset.POWERPLAY, choose(powerplay, over, MatchStage.NO_MATCH, 2));
    }

    @Test
    void savesTheSingleWhenARunOrTwoWouldWin() {
        Innings chase = after(MatchType.TEST, 40);
        chase.setRunsToWin(chase.getRuns() + 2);

        assertEquals(FieldPreset.SAVE_THE_SINGLE, choose(chase, seamer, 0, OLD_BALL));
    }

    @Test
    void savesTheSingleInTheLastOverOfACloseChase() {
        Innings chase = after(MatchType.TWENTY_OVER, 19);
        chase.setRunsToWin(chase.getRuns() + 5);

        assertEquals(FieldPreset.SAVE_THE_SINGLE, choose(chase, seamer, 0, 19));
    }

    @Test
    void defendsASmallTargetAndAttacksAHopelessChaseLate() {
        Innings chase = after(MatchType.TEST, 40);
        chase.setRunsToWin(chase.getRuns() + FieldChooser.RUNS_TO_DEFEND);
        assertEquals(FieldPreset.DEFENSIVE, choose(chase, seamer, 0, OLD_BALL));

        chase.setRunsToWin(chase.getRuns() + FieldChooser.OUT_OF_REACH);
        assertEquals(FieldPreset.ATTACKING, choose(chase,
                over(chase, seamer, newcomer(), FieldChooser.SET_IN_MULTI_DAY), new MatchStage(0.9, false), OLD_BALL));
    }

    @Test
    void doesNotGiveUpOnALateChaseTheBattersAreStillGoingFor() {
        Innings chase = after(MatchType.TEST, 40);
        chase.setRunsToWin(chase.getRuns() + FieldChooser.OUT_OF_REACH);
        Player striker = newcomer();
        chase.setAggression(striker, BattingAggression.ATTACK);
        assertEquals(FieldPreset.DEFENSIVE, choose(chase,
                over(chase, seamer, striker, FieldChooser.SET_IN_MULTI_DAY), new MatchStage(0.9, false), OLD_BALL));
    }

    @Test
    void crowdsASideBlockingOnTheLastDay() {
        Innings test = after(MatchType.TEST, 100);
        test.setMaxOvers(100 + MatchType.TEST.getOversPerDay() + 1);
        Player striker = newcomer();
        PartOver set = over(test, seamer, striker, FieldChooser.SET_IN_MULTI_DAY);
        test.setAggression(striker, BattingAggression.DEFEND);
        assertEquals(FieldPreset.DEFENSIVE, choose(test, set, MatchStage.NO_MATCH, OLD_BALL), "not yet the last day");

        test.setMaxOvers(100 + MatchType.TEST.getOversPerDay());
        assertEquals(FieldPreset.ATTACKING, choose(test, set, MatchStage.NO_MATCH, OLD_BALL));
        assertEquals(FieldPreset.SPIN_ATTACKING, choose(test,
                over(test, spinner, striker, FieldChooser.SET_IN_MULTI_DAY), MatchStage.NO_MATCH, OLD_BALL));
        // However many runs a chase needs, when the side is batting for the draw
        test.setRunsToWin(test.getRuns() + FieldChooser.RUNS_TO_DEFEND);
        assertEquals(FieldPreset.ATTACKING, choose(test, set, MatchStage.NO_MATCH, OLD_BALL));
        test.setRunsToWin(test.getRuns() + 2);
        assertEquals(FieldPreset.SAVE_THE_SINGLE, choose(test, set, MatchStage.NO_MATCH, OLD_BALL),
                "a run or two would win it");
        test.setRunsToWin(null);

        test.setAggression(striker, BattingAggression.NEUTRAL);
        assertEquals(FieldPreset.DEFENSIVE, choose(test, set, MatchStage.NO_MATCH, OLD_BALL), "not blocking");
        // A four-day match's day is 96 overs
        Innings fourDay = after(MatchType.FOUR_DAY, 100);
        fourDay.setAggression(striker, BattingAggression.DEFEND);
        fourDay.setMaxOvers(100 + MatchType.FOUR_DAY.getOversPerDay() + 1);
        assertEquals(FieldPreset.DEFENSIVE, choose(fourDay, over(fourDay, seamer, striker,
                FieldChooser.SET_IN_MULTI_DAY), MatchStage.NO_MATCH, OLD_BALL), "not yet the last day");
        fourDay.setMaxOvers(100 + MatchType.FOUR_DAY.getOversPerDay());
        assertEquals(FieldPreset.ATTACKING, choose(fourDay, over(fourDay, seamer, striker,
                FieldChooser.SET_IN_MULTI_DAY), MatchStage.NO_MATCH, OLD_BALL));
    }

    private static final Field ONE_DEEP_ON_THE_LEG_SIDE = Field.of(Position.FIRST_SLIP, Position.SECOND_SLIP,
            Position.GULLY, Position.POINT, Position.COVER, Position.MID_OFF, Position.MID_ON, Position.MIDWICKET,
            Position.DEEP_SQUARE_LEG);

    @Test
    void onARoundGroundNobodyMovesToTheShortSide() {
        assertEquals(ONE_DEEP_ON_THE_LEG_SIDE, FieldChooser.towardsTheShortSide(ONE_DEEP_ON_THE_LEG_SIDE,
                new GroundEffect(Boundary.round(62)), BattingHand.RIGHT, MatchType.TEST, InningsPhase.NONE));
    }

    @Test
    void aDeepFielderOnTheLongSideMovesAcrossToTheShortOne() {
        // Bearing 90 is 66 metres away and 270 is 74: bowled towards A, a right-hander's leg side is the long one
        Boundary offset = Boundary.shaped(70, 70, 8);
        Field moved = FieldChooser.towardsTheShortSide(ONE_DEEP_ON_THE_LEG_SIDE,
                new GroundEffect(offset, End.A), BattingHand.RIGHT, MatchType.TEST, InningsPhase.NONE);
        assertTrue(moved.has(Position.DEEP_POINT) && !moved.has(Position.DEEP_SQUARE_LEG), moved.toString());
        // Bowled towards B the leg side is the short one already, and so it is for a left-hander towards A
        assertEquals(ONE_DEEP_ON_THE_LEG_SIDE, FieldChooser.towardsTheShortSide(ONE_DEEP_ON_THE_LEG_SIDE,
                new GroundEffect(offset, End.B), BattingHand.RIGHT, MatchType.TEST, InningsPhase.NONE));
        assertEquals(ONE_DEEP_ON_THE_LEG_SIDE, FieldChooser.towardsTheShortSide(ONE_DEEP_ON_THE_LEG_SIDE,
                new GroundEffect(offset, End.A), BattingHand.LEFT, MatchType.TEST, InningsPhase.NONE));
    }

    @Test
    void aMoveThatWouldBreakTheRestrictionsIsntMade() {
        // In limited-overs cricket five on the leg side is as many as may be, so the deep fielder on the long off
        // side can't cross to it
        Field legSide = Field.of(Position.LEG_SLIP, Position.POINT, Position.COVER, Position.MID_OFF,
                Position.MID_ON, Position.MIDWICKET, Position.SQUARE_LEG, Position.SHORT_FINE_LEG,
                Position.DEEP_POINT);
        Boundary legShort = Boundary.shaped(70, 70, 8);
        Field after = FieldChooser.towardsTheShortSide(legSide, new GroundEffect(legShort, End.B),
                BattingHand.RIGHT, MatchType.TWENTY_OVER, InningsPhase.MIDDLE_OVERS);
        assertTrue(FieldRestrictions.check(legSide, MatchType.TWENTY_OVER, InningsPhase.MIDDLE_OVERS).isEmpty());
        assertTrue(FieldChooser.towardsTheShortSide(legSide, new GroundEffect(legShort, End.B), BattingHand.RIGHT,
                MatchType.TEST, InningsPhase.NONE).has(Position.DEEP_SQUARE_LEG));
        assertEquals(legSide, after);
    }

    @Test
    void aDeepFielderStaysWhenTheOtherSideIsCoveredOrHardlyShorter() {
        Field bothSides = ONE_DEEP_ON_THE_LEG_SIDE.move(Position.POINT, Position.DEEP_POINT);
        assertEquals(bothSides, FieldChooser.towardsTheShortSide(bothSides,
                new GroundEffect(Boundary.shaped(70, 70, 8), End.A), BattingHand.RIGHT, MatchType.TEST,
                InningsPhase.NONE));
        // Only a metre shorter on the off side, which isn't worth the move
        assertEquals(ONE_DEEP_ON_THE_LEG_SIDE, FieldChooser.towardsTheShortSide(ONE_DEEP_ON_THE_LEG_SIDE,
                new GroundEffect(Boundary.shaped(70, 70, 1), End.A), BattingHand.RIGHT, MatchType.TEST,
                InningsPhase.NONE));
    }

    @Test
    void everyDeepPositionMovesAcrossToItsMirror() {
        // Each deep position, alone in the deep on a ground long on its side, moves to the other side
        for (Position deep : Position.values()) {
            if (deep.depth() != Depth.DEEP) {
                continue;
            }
            Field field = ONE_DEEP_ON_THE_LEG_SIDE.move(Position.DEEP_SQUARE_LEG, deep);
            // Bearing 90 is the short side: towards A that's a right-hander's off side, and towards B their leg side
            Boundary shortOnTheOtherSide = Boundary.shaped(70, 70, 10);
            End end = deep.isLegSide() ? End.A : End.B;
            Field moved = FieldChooser.towardsTheShortSide(field, new GroundEffect(shortOnTheOtherSide, end),
                    BattingHand.RIGHT, MatchType.TEST, InningsPhase.NONE);
            Position to = moved.positions().stream().filter(p -> p.depth() == Depth.DEEP).findFirst().orElseThrow();
            assertTrue(to.isLegSide() != deep.isLegSide(), deep + " went to " + to);
            assertTrue(Math.abs(to.angle() + deep.angle()) <= 25, deep + " went to " + to);
        }
    }

    @Test
    void aWindMakesTheSideItBlowsTowardsTheShortOne() {
        // Bowled towards A, a right-hander's off side is towards bearing 90
        GroundEffect round = new GroundEffect(Boundary.REFERENCE, End.A);
        assertTrue(FieldChooser.towardsTheShortSide(ONE_DEEP_ON_THE_LEG_SIDE, round, new Wind(12, 90),
                BattingHand.RIGHT, MatchType.TEST, InningsPhase.NONE, null).has(Position.DEEP_POINT));
        for (Wind wind : List.of(Wind.CALM, new Wind(4, 90), new Wind(12, 270))) {
            assertEquals(ONE_DEEP_ON_THE_LEG_SIDE, FieldChooser.towardsTheShortSide(ONE_DEEP_ON_THE_LEG_SIDE, round,
                    wind, BattingHand.RIGHT, MatchType.TEST, InningsPhase.NONE, null), wind.toString());
        }
    }

    @Test
    void theWindMovesTheOthersButNotWhoeverGuardsAgainstAnUnorthodoxShot() {
        Innings innings = after(MatchType.TWENTY_OVER, 10);
        Player ramper = Players.named("Ramper").batting(80).bowling(20).build();
        int moved = 0;
        for (Player bowler : List.of(seamer, spinner)) {
            for (int angle : new int[]{-140, 140, 90}) {
                ShotKind kind = bowler == seamer ? ShotKind.RAMP : ShotKind.REVERSE_SWEEP;
                BallResult four = new BallResult(4, false, ramper, null)
                        .withShot(new Shot(angle, 100, true, null, kind));
                PartOver over = new PartOver(bowler, ImmutableList.of(four), ramper, innings.nextNonStriker());
                Zone zone = Zone.at(angle);
                Field calm = FieldChooser.choose(innings, over, MatchStage.NO_MATCH, OLD_BALL).field();
                assertTrue(calm.count(zone, Depth.RING) + calm.count(zone, Depth.DEEP) > 0, kind + " to " + zone);
                for (int towards = 0; towards < 360; towards += 15) {
                    Field windy = FieldChooser.choose(innings, over, MatchStage.NO_MATCH.withWeather(
                            Weather.NEUTRAL.withWind(new Wind(20, towards))), OLD_BALL).field();
                    assertTrue(FieldRestrictions.check(windy, MatchType.TWENTY_OVER, innings.phase()).isEmpty());
                    assertTrue(windy.count(zone, Depth.RING) >= calm.count(zone, Depth.RING)
                            && windy.count(zone, Depth.DEEP) >= calm.count(zone, Depth.DEEP), kind + " to " + zone
                            + " with the wind towards " + towards + ": " + windy + " rather than " + calm);
                    moved += windy.equals(calm) ? 0 : 1;
                }
            }
        }
        assertTrue(moved > 0, "somebody else still goes downwind");
    }
}
