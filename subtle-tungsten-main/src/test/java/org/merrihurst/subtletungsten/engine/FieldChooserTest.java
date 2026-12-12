package org.merrihurst.subtletungsten.engine;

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
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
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
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(40 + i), i == 1));
        }
        return new Team(players.build(), name, id);
    }

    private static Player bowler(BowlingStyle style) {
        return new Player(style.name(), new BattingAttributes(20),
                new BowlingAttributes(60, BowlingArm.RIGHT, style), false);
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
        return new Player("New", new BattingAttributes(50), new BowlingAttributes(20), false);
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
        return new Player("Weak", new BattingAttributes(50, 50, 50, 50, 50, BattingHand.RIGHT, 50, 50, 30),
                new BowlingAttributes(20), false);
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
}
