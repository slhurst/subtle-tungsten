package org.merrihurst.subtletungsten.engine.mind;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.NewBallRule;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.DEFEND;
import static org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures.innings;

class UserCaptainTest {

    private final Team batting = team("Bat", 1);
    private final Team bowling = team("Bowl", 2);

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name, (i, b) -> b.bowling(40 + i).keeper(i == 1));
    }

    private static Appeal appeal(int doubt) {
        return Appeal.pending(WicketType.LBW, null, true, false, doubt);
    }

    @Test
    void asksTheUserWhoGoesInNext() {
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(20).wickets(2).inProgress().build();
        PartOver stopped = new PartOver(bowling.players().get(5),
                ImmutableList.of(new BallResult(0, true, innings.nextStriker(), WicketType.BOWLED)), null,
                innings.nextNonStriker());

        assertEquals(Decision.askUser(), new UserCaptain().nextBatter(innings, stopped, Workload.NONE));
    }

    @Test
    void asksTheUserWhetherToReviewWhileTheyHaveReviewsLeft() {
        UserCaptain captain = new UserCaptain();

        assertEquals(Decision.askUser(), captain.review(batting, appeal(0), 1, false, Captaincy.Juncture.NONE));
        assertEquals(Decision.askUser(), captain.review(batting, appeal(100), 2, true, Captaincy.Juncture.NONE));
    }

    @Test
    void neverReviewsWithNoReviewsLeft() {
        UserCaptain captain = new UserCaptain();

        assertEquals(Decision.made(false), captain.review(batting, appeal(100), 0, true, Captaincy.Juncture.NONE));
        assertEquals(Decision.made(false), captain.review(batting, appeal(100), -1, false, Captaincy.Juncture.NONE));
    }

    @Test
    void neverDeclaresForTheUser() {
        Match match = new Match(1, ImmutableList.of(), batting, bowling, MatchType.TEST);
        ImmutableList<Over> big = innings(bowling, batting, MatchType.TEST).overs(130).runs(650).inProgress().build()
                .getOvers();
        UserCaptain captain = new UserCaptain();

        assertFalse(captain.declare(match, bowling).apply(big));
        assertFalse(captain.declare(MatchType.TEST).apply(big));
    }

    @Test
    void leavesTheUsersInstructionsToTheirBatters() {
        Innings innings = innings(batting, bowling, MatchType.FIFTY_OVER).overs(45).inProgress().build();
        batting.players().forEach(batter -> innings.setAggression(batter, DEFEND));
        // The death overs, when its adviser would have them attack
        UserCaptain captain = new UserCaptain();

        captain.instructBatters(innings);
        captain.instructBatters(innings, -500);

        batting.players().forEach(batter -> assertEquals(DEFEND, innings.getAggression(batter), batter.name()));
    }

    @Test
    void suggestsTheBowlerItsAdviserWould() {
        Innings innings = innings(batting, bowling, MatchType.FIFTY_OVER).overs(10).inProgress().build();

        assertEquals(new RulebookCaptain().chooseBowler(innings, MatchStage.NO_MATCH),
                new UserCaptain().chooseBowler(innings, MatchStage.NO_MATCH));
    }

    @Test
    void advisesOnTheTossAsItsAdviserWould() {
        RulebookCaptain adviser = new RulebookCaptain();
        UserCaptain captain = new UserCaptain(adviser);

        for (MatchType type : MatchType.values()) {
            Match match = new Match(1, ImmutableList.of(), batting, bowling, type);
            assertEquals(adviser.batFirst(match, bowling), captain.batFirst(match, bowling), type.name());
        }
    }

    @Test
    void takesTheNewBallByTheSameRuleAsTheComputer() {
        Innings innings = innings(bowling, batting, MatchType.TEST).overs(85).inProgress().build();

        assertEquals(NewBallRule.ballFor(innings), new UserCaptain().takeNewBall(innings));
    }

    private FieldSetting fieldAfterAnOverStarts(FieldSetting set) {
        Innings innings = innings(bowling, batting, MatchType.TWENTY_OVER).inProgress().build();
        PartOver over = PartOver.start(bowling.players().get(5), batting.players().get(0), batting.players().get(1));
        innings.setField(set, over);
        new UserCaptain().setField(innings, over, null);
        return innings.fieldAt(0).orElseThrow();
    }

    private static FieldSetting preset(FieldPreset preset, InningsPhase phase, BowlingStyle style) {
        return new FieldSetting(preset.field(phase, style), preset);
    }

    @Test
    void theStandardFieldFollowsThePhaseAndBowler() {
        BowlingStyle style = bowling.players().get(5).bowlingAttributes().style();

        assertEquals(preset(FieldPreset.STANDARD, InningsPhase.POWERPLAY, style),
                fieldAfterAnOverStarts(preset(FieldPreset.STANDARD, InningsPhase.DEATH_OVERS, BowlingStyle.FINGER_SPIN)));
    }

    @Test
    void anIllegalFieldFallsBackToTheStandardOne() {
        BowlingStyle style = bowling.players().get(5).bowlingAttributes().style();

        assertEquals(preset(FieldPreset.STANDARD, InningsPhase.POWERPLAY, style),
                fieldAfterAnOverStarts(preset(FieldPreset.DEATH, InningsPhase.DEATH_OVERS, style)));
    }

    @Test
    void keepsALegalFieldTheUserHasAdjusted() {
        FieldSetting adjusted = new FieldSetting(
                FieldPreset.SPIN_ATTACKING.field(InningsPhase.NONE, BowlingStyle.FINGER_SPIN), FieldPreset.STANDARD);

        assertEquals(adjusted, fieldAfterAnOverStarts(adjusted));
        FieldSetting fromNone = new FieldSetting(adjusted.field(), null);
        assertEquals(fromNone, fieldAfterAnOverStarts(fromNone));
    }

    @Test
    void aFieldKeptForTheBowlerComesBackAtTheStartOfTheirOverOnly() {
        Innings innings = innings(bowling, batting, MatchType.TEST).inProgress().build();
        Player bowler = bowling.players().get(5);
        PartOver over = PartOver.start(bowler, batting.players().get(0), batting.players().get(1));
        BowlingStyle style = bowler.bowlingAttributes().style();
        FieldSetting kept = new FieldSetting(
                preset(FieldPreset.STANDARD, InningsPhase.NONE, style).field(), FieldPreset.STANDARD, true);
        FieldSetting other = preset(FieldPreset.SAVE_THE_SINGLE, InningsPhase.NONE, style);
        innings.keepField(bowler, kept);

        new UserCaptain().setField(innings, over, null);
        assertEquals(kept, innings.fieldAt(0).orElseThrow());

        PartOver afterWicket = new PartOver(bowler, ImmutableList.of(
                new BallResult(0, true, batting.players().get(0), WicketType.BOWLED)),
                batting.players().get(2), batting.players().get(1));
        innings.setField(other, afterWicket);
        new UserCaptain().setField(innings, afterWicket, null);
        assertEquals(other, innings.fieldAt(1).orElseThrow(), "a change during the over isn't undone");
    }

    @Test
    void needsAnAdviser() {
        assertThrows(NullPointerException.class, () -> new UserCaptain(null));
    }

    @Test
    void advisesOnTheFollowOnAsItsAdviserWould() {
        for (int runs : new int[]{400, 600}) {
            Match match = new Match(1, ImmutableList.of(
                    innings(batting, bowling, MatchType.TEST).runs(runs).wickets(10).build(),
                    innings(bowling, batting, MatchType.TEST).runs(200).wickets(10).build()), batting, bowling,
                    MatchType.TEST);

            assertEquals(new RulebookCaptain().followOn(match), new UserCaptain().followOn(match), runs + " runs");
        }
    }
}
