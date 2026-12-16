package org.merrihurst.subtletungsten.engine.mind;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;
import org.merrihurst.subtletungsten.model.Difficulty;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.engine.BattingOrderCaptain;
import org.merrihurst.subtletungsten.engine.DeclarationRule;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.NewBallRule;
import org.merrihurst.subtletungsten.engine.ReviewRule;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.ATTACK;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.DEFEND;
import static org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures.innings;

class RulebookCaptainTest {

    private final Team batting = team("Bat", 1);
    private final Team bowling = team("Bowl", 2);

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name, (i, b) -> b.bowling(40 + i).keeper(i == 1));
    }

    @Test
    void choosesTheBowlerTheAppsChooserWould() {
        Innings innings = innings(batting, bowling, MatchType.FIFTY_OVER).overs(10).inProgress().build();
        Player expected = new BasedOnPreviousSpellBowlerChooser().choose(bowling, innings.getOvers(),
                innings.getMaxOversPerBowler(), MatchStage.NO_MATCH, innings.battersAtTheCrease());

        assertEquals(expected, new RulebookCaptain().chooseBowler(innings, MatchStage.NO_MATCH));
    }

    @Test
    void aCaptainFollowingTheInningsTakesTheNewBallWhenAnyOtherWould() {
        Captain following = RulebookCaptain.followingTheInnings();
        for (int overs : new int[]{70, 85, 170}) {
            Innings innings = innings(batting, bowling, MatchType.TEST).overs(overs).inProgress().build();

            assertEquals(new RulebookCaptain().takeNewBall(innings), following.takeNewBall(innings), overs + " overs");
        }
    }

    @Test
    void choosesTheSameBowlerWhenAskedAgain() {
        // InningsView suggests a bowler and the next over then asks for one, so the two must agree
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(25).inProgress().build();
        RulebookCaptain captain = new RulebookCaptain();

        assertEquals(captain.chooseBowler(innings, MatchStage.NO_MATCH), captain.chooseBowler(innings, MatchStage.NO_MATCH));
    }

    @Test
    void tellsEveryBatterOnTheSideHowToPlay() {
        // The first ball of a T20, when the openers attack the powerplay
        Innings innings = innings(batting, bowling, MatchType.TWENTY_OVER).inProgress().build();

        new RulebookCaptain().instructBatters(innings);

        batting.players().forEach(batter -> assertEquals(ATTACK, innings.getAggression(batter), batter.name()));
    }

    @Test
    void tellsASideThatCanNoLongerWinToBatItOut() {
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(30).inProgress().build();
        innings.setMaxOvers(60);

        new RulebookCaptain().instructBatters(innings, -200);

        batting.players().forEach(batter -> assertEquals(DEFEND, innings.getAggression(batter), batter.name()));
    }

    @Test
    void declaresAsTheDeclarationRuleWould() {
        Match match = new Match(1, ImmutableList.of(), batting, bowling, MatchType.TEST);
        ImmutableList<Over> big = innings(batting, bowling, MatchType.TEST).overs(130).runs(650).inProgress().build()
                .getOvers();
        RulebookCaptain captain = new RulebookCaptain();

        assertFalse(captain.declare(match, batting).apply(big), "the user declares for their own side");
        assertTrue(DeclarationRule.forNextInnings(match, bowling).apply(big));
        assertTrue(captain.declare(match, bowling).apply(big), "the computer declares on a big total");
        assertTrue(captain.declare(MatchType.TEST).apply(big));
        assertFalse(captain.declare(MatchType.TWENTY_OVER).apply(big));
    }

    @Test
    void batsFirstAsTheTossChooserWould() {
        RulebookCaptain captain = new RulebookCaptain();

        assertTrue(captain.batFirst(new Match(1, ImmutableList.of(), batting, bowling, MatchType.TEST), batting));
        assertTrue(captain.batFirst(new Match(1, ImmutableList.of(), batting, bowling, MatchType.TWENTY_OVER), batting));
    }

    @Test
    void takesTheNewBallAsTheNewBallRuleWould() {
        Innings innings = innings(batting, bowling, MatchType.TEST).overs(85).inProgress().build();

        assertEquals(NewBallRule.ballFor(innings), new RulebookCaptain().takeNewBall(innings));
    }

    @Test
    void sendsInTheBatterTheBattingOrderCaptainWould() {
        Innings innings = innings(batting, bowling, MatchType.FIFTY_OVER).overs(48).wickets(3).inProgress().build();
        PartOver stopped = new PartOver(bowling.players().get(5),
                ImmutableList.of(new BallResult(0, true, innings.nextStriker(), WicketType.BOWLED)), null,
                innings.nextNonStriker());

        assertEquals(Decision.made(BattingOrderCaptain.nextBatter(innings, stopped, Workload.NONE)),
                new RulebookCaptain().nextBatter(innings, stopped, Workload.NONE));
    }

    @Test
    void reviewsAsTheReviewRuleWould() {
        RulebookCaptain captain = new RulebookCaptain();

        for (int doubt : new int[]{0, 59, 60, 74, 75, 100}) {
            for (int left = 0; left <= 2; left++) {
                for (boolean lastWicket : new boolean[]{false, true}) {
                    Appeal appeal = Appeal.pending(WicketType.LBW, null, true, false, doubt);
                    assertEquals(Decision.made(ReviewRule.reviews(doubt, left, lastWicket)),
                            captain.review(appeal, left, lastWicket), doubt + " " + left + " " + lastWicket);
                }
            }
        }
    }

    /**
     * The side bowling, captained by its third player, who has the tactics given.
     */
    private static Team captained(String name, long id, int tactics) {
        Team team = Teams.numbered(name, id, name, (i, b) -> b.bowling(40 + i).keeper(i == 1)
                .captaincy(60, i == 3 ? tactics : 50));
        return team.captainedBy(team.players().get(2));
    }

    @Test
    void theBestTacticianMakesEveryCallTheRulesWould() {
        Team perfect = captained("Bowl", 2, 100);
        RulebookCaptain captain = new RulebookCaptain();
        for (int overs = 0; overs < 50; overs++) {
            Innings ruled = innings(batting, bowling, MatchType.FIFTY_OVER).runs(overs * 4).overs(overs).inProgress()
                    .build();
            Innings captaining = innings(batting, perfect, MatchType.FIFTY_OVER).runs(overs * 4).overs(overs)
                    .inProgress().build();
            assertEquals(captain.chooseBowler(ruled, MatchStage.NO_MATCH),
                    captain.chooseBowler(captaining, MatchStage.NO_MATCH), overs + " overs");
        }
    }

    @Test
    void aPoorTacticianSometimesBringsOnTheBowlerTheRulesWouldHaveTurnedToNext() {
        Team poor = captained("Bowl", 2, 0);
        RulebookCaptain captain = new RulebookCaptain();
        int missed = 0;
        for (int overs = 0; overs < 50; overs++) {
            Innings ruled = innings(batting, bowling, MatchType.FIFTY_OVER).runs(overs * 4).overs(overs).inProgress()
                    .build();
            Innings captaining = innings(batting, poor, MatchType.FIFTY_OVER).runs(overs * 4).overs(overs)
                    .inProgress().build();
            Player chosen = captain.chooseBowler(captaining, MatchStage.NO_MATCH);
            assertNotEquals(poor.wicketkeeper(), chosen);
            if (!chosen.equals(captain.chooseBowler(ruled, MatchStage.NO_MATCH))) {
                missed++;
                // Whoever the rules would have chosen next
                Player passedOver = captain.chooseBowler(ruled, MatchStage.NO_MATCH);
                assertEquals(new BasedOnPreviousSpellBowlerChooser().choose(poor, captaining.getOvers(),
                        captaining.getMaxOversPerBowler(), MatchStage.NO_MATCH, captaining.battersAtTheCrease(),
                        Set.of(passedOver)), chosen);
            }
            assertEquals(chosen, captain.chooseBowler(captaining, MatchStage.NO_MATCH), "asked again");
        }
        assertTrue(missed > 0 && missed < 25, missed + " of 50");
    }

    @Test
    void aPoorTacticianSometimesMisjudgesHowTheBattersShouldPlay() {
        Team poor = Teams.numbered("Bat", 1, "Bat", (i, b) -> b.keeper(i == 1).captaincy(60, i == 3 ? 0 : 50));
        Team captainedBatting = poor.captainedBy(poor.players().get(2));
        RulebookCaptain captain = new RulebookCaptain();
        int misjudged = 0;
        for (int overs = 0; overs < 40; overs++) {
            Innings ruled = innings(batting, bowling, MatchType.FIFTY_OVER).runs(overs * 5).overs(overs).inProgress()
                    .build();
            Innings captaining = innings(captainedBatting, bowling, MatchType.FIFTY_OVER).runs(overs * 5)
                    .overs(overs).inProgress().build();
            captain.instructBatters(ruled);
            captain.instructBatters(captaining);
            BattingAggression told = captaining.getAggression(captainedBatting.players().getFirst());
            captainedBatting.players().forEach(p -> assertEquals(told, captaining.getAggression(p)));
            misjudged += told == ruled.getAggression(batting.players().getFirst()) ? 0 : 1;
        }
        assertTrue(misjudged > 0 && misjudged < 20, misjudged + " of 40");
    }

    @Test
    void aPoorTacticianSometimesSetsTheStandardFieldWhenTheSituationAskedForAnother() {
        Team poor = captained("Bowl", 2, 0);
        RulebookCaptain captain = new RulebookCaptain();
        int standard = 0;
        // A new ball in a Test, which the rules attack with
        for (int overs = 1; overs <= 6; overs++) {
            for (int runs = 0; runs < 8; runs++) {
                FieldPreset ruled = field(captain, innings(batting, bowling, MatchType.TEST).runs(runs).overs(overs)
                        .inProgress().build());
                FieldPreset set = field(captain, innings(batting, poor, MatchType.TEST).runs(runs).overs(overs)
                        .inProgress().build());
                assertNotEquals(FieldPreset.STANDARD, ruled);
                assertTrue(set == ruled || set == FieldPreset.STANDARD, set.name());
                standard += set == FieldPreset.STANDARD ? 1 : 0;
            }
        }
        assertTrue(standard > 0 && standard < 24, standard + " of 48");
    }

    private static FieldPreset field(Captain captain, Innings innings) {
        PartOver current = new PartOver(innings.getBowlingTeam().players().get(5), ImmutableList.of(),
                innings.nextStriker(), innings.nextNonStriker());
        captain.setField(innings, current, MatchStage.NO_MATCH);
        return innings.getField().orElseThrow().preset();
    }

    @Test
    void normalDifficultyIsTheCaptainAsBefore() {
        Captain normal = new RulebookCaptain().at(Difficulty.NORMAL);
        for (int overs = 1; overs < 30; overs++) {
            Innings innings = innings(batting, bowling, MatchType.FIFTY_OVER).overs(overs).inProgress().build();

            assertEquals(new RulebookCaptain().chooseBowler(innings, MatchStage.NO_MATCH),
                    normal.chooseBowler(innings, MatchStage.NO_MATCH));
        }
    }

    @Test
    void anEasyCaptainMissesSomeCallsThatAnOrdinaryOneMakes() {
        Captain easy = new RulebookCaptain().at(Difficulty.EASY);
        int missed = 0;
        for (int overs = 1; overs < 40; overs++) {
            Innings innings = innings(batting, bowling, MatchType.FIFTY_OVER).overs(overs).inProgress().build();
            Player chosen = easy.chooseBowler(innings, MatchStage.NO_MATCH);

            // Asking again must give the same answer, as the page suggests a bowler before the over asks for one
            assertEquals(chosen, easy.chooseBowler(innings, MatchStage.NO_MATCH));
            if (!chosen.equals(new RulebookCaptain().chooseBowler(innings, MatchStage.NO_MATCH))) {
                missed++;
            }
        }
        assertTrue(missed > 5 && missed < 30, "missed " + missed);
    }

    @Test
    void aHardCaptainMakesEveryCallHoweverPoorTheirTactics() {
        Player poor = bowling.players().get(2).withCaptaincy(new CaptaincyAttributes(50, 0));
        Team captained = new Team(bowling.players().stream().map(p -> p.equals(poor) ? poor : p).toList(),
                bowling.name(), bowling.id()).captainedBy(poor);
        Captain hard = new RulebookCaptain().at(Difficulty.HARD);
        for (int overs = 1; overs < 40; overs++) {
            Innings innings = innings(batting, captained, MatchType.FIFTY_OVER).overs(overs).inProgress().build();

            assertEquals(new RulebookCaptain().chooseBowler(
                            innings(batting, bowling, MatchType.FIFTY_OVER).overs(overs).inProgress().build(),
                            MatchStage.NO_MATCH),
                    hard.chooseBowler(innings, MatchStage.NO_MATCH));
        }
    }

    @Test
    void oneCaptainCanPlayEachSideAtItsOwnDifficulty() {
        Captain onlyBattingEased = new RulebookCaptain()
                .judging(side -> side.equals(batting) ? Difficulty.EASY : Difficulty.NORMAL);
        for (int overs = 1; overs < 20; overs++) {
            Innings innings = innings(batting, bowling, MatchType.FIFTY_OVER).overs(overs).inProgress().build();

            assertEquals(new RulebookCaptain().chooseBowler(innings, MatchStage.NO_MATCH),
                    onlyBattingEased.chooseBowler(innings, MatchStage.NO_MATCH));
        }
    }
}
