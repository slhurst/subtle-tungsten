package org.merrihurst.subtletungsten.engine.mind;

import com.google.common.collect.ImmutableList;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.engine.BattingOrderCaptain;
import org.merrihurst.subtletungsten.engine.DeclarationRule;
import org.merrihurst.subtletungsten.engine.FollowOnRule;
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

import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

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

        assertTrue(DeclarationRule.forNextInnings(match, bowling).apply(big));
        assertTrue(captain.declare(match, bowling).apply(big), "the computer declares on a big total");
        // The user's side has a UserCaptain, who never declares, so the computer declares for whichever it's asked
        assertTrue(captain.declare(match, batting).apply(big));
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
                    for (boolean critical : new boolean[]{false, true}) {
                        assertEquals(Decision.made(ReviewRule.reviews(doubt, left, lastWicket)),
                                captain.review(batting, appeal, left, lastWicket,
                                        new Captaincy.Juncture(critical, doubt * 7L + left)),
                                doubt + " " + left + " " + lastWicket);
                    }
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

    /**
     * A side captained by its third player, who has the tactics given and handles pressure as their composure, beside
     * batting of 50, says.
     */
    private static Team captained(String name, long id, int tactics, int composure) {
        Team team = Teams.numbered(name, id, name, (i, b) -> b.bowling(40 + i).keeper(i == 1).batting(50)
                .composure(i == 3 ? composure : 50).captaincy(60, i == 3 ? tactics : 50));
        return team.captainedBy(team.players().get(2));
    }

    private static final Appeal WORTH_REVIEWING = Appeal.pending(WicketType.LBW, null, true, false, 90);

    private static boolean reviews(Captain captain, Team side, boolean critical, long situation) {
        return captain.review(side, WORTH_REVIEWING, 2, false, new Captaincy.Juncture(critical, situation))
                .equals(Decision.made(true));
    }

    @Test
    void aRattledPoorTacticianLetsSomeDecisionsStandAtACriticalMomentThatTheyWouldOtherwiseReview() {
        Team rattled = captained("Bat", 1, 0, 30);
        RulebookCaptain captain = new RulebookCaptain();
        int ordinarily = 0;
        int critically = 0;
        int onlyCritically = 0;
        for (long situation = 0; situation < 400; situation++) {
            boolean missed = !reviews(captain, rattled, false, situation);
            boolean missedCritically = !reviews(captain, rattled, true, situation);
            ordinarily += missed ? 1 : 0;
            critically += missedCritically ? 1 : 0;
            onlyCritically += missedCritically && !missed ? 1 : 0;
            // Pressure only ever adds to what a captain misses
            assertTrue(missedCritically || !missed, "situation " + situation);
        }
        // A quarter ordinarily, and half when it's critical, as their composure is well below their batting
        assertTrue(ordinarily > 60 && ordinarily < 140, ordinarily + " of 400");
        assertTrue(critically > 150 && critically < 250, critically + " of 400");
        assertTrue(onlyCritically > 0);
    }

    @Test
    void aSteadyCaptainNeverMissesAReviewAtACriticalMoment() {
        Team steady = captained("Bat", 1, 0, 70);
        RulebookCaptain captain = new RulebookCaptain();
        int ordinarily = 0;
        for (long situation = 0; situation < 200; situation++) {
            assertTrue(reviews(captain, steady, true, situation), "situation " + situation);
            ordinarily += reviews(captain, steady, false, situation) ? 0 : 1;
        }
        assertTrue(ordinarily > 0, "but they miss some when it isn't");
    }

    @Test
    void aPoorTacticianSometimesWastesAReviewOnAHopelessAppeal() {
        Team poor = captained("Bowl", 2, 0, 50);
        RulebookCaptain captain = new RulebookCaptain();
        Appeal hopeless = Appeal.pending(WicketType.LBW, null, false, false, 0);
        int wasted = 0;
        for (long situation = 0; situation < 200; situation++) {
            Captaincy.Juncture juncture = new Captaincy.Juncture(false, situation);
            wasted += captain.review(poor, hopeless, 2, false, juncture).equals(Decision.made(true)) ? 1 : 0;
            assertEquals(Decision.made(false), captain.review(poor, hopeless, 0, false, juncture),
                    "nor with none left");
        }
        assertTrue(wasted > 0 && wasted < 100, wasted + " of 200");
    }

    @Test
    void theBestTacticianReviewsAsTheRuleDoes() {
        Team perfect = captained("Bat", 1, 100, 30);
        RulebookCaptain captain = new RulebookCaptain();
        for (long situation = 0; situation < 200; situation++) {
            assertTrue(reviews(captain, perfect, true, situation));
        }
    }

    /**
     * The overs of a first innings of {@code runs} in 130 overs, which the rule declares on, ending in a collapse if
     * asked: the last over brings two wickets and no runs.
     */
    private ImmutableList<Over> bigTotal(Team side, int runs, boolean collapsing) {
        ImmutableList<Over> overs = innings(side, bowling, MatchType.TEST).overs(130).runs(runs).inProgress().build()
                .getOvers();
        if (!collapsing) {
            return overs;
        }
        Player batter = side.players().getFirst();
        ImmutableList<BallResult> balls = ImmutableList.of(new BallResult(0, false, batter, null),
                new BallResult(0, false, batter, null), new BallResult(0, false, batter, null),
                new BallResult(0, false, batter, null), new BallResult(0, true, batter, WicketType.BOWLED),
                new BallResult(0, true, batter, WicketType.BOWLED));
        return ImmutableList.<Over>builder().addAll(overs.subList(0, overs.size() - 1))
                .add(new Over(bowling.players().get(5), balls, batter, side.players().get(1))).build();
    }

    @Test
    void aSideWithNoCaptainDeclaresAsTheRuleDoes() {
        Match match = new Match(1, ImmutableList.of(), batting, bowling, MatchType.TEST);
        for (int runs = 600; runs < 720; runs += 3) {
            for (boolean collapsing : new boolean[]{false, true}) {
                ImmutableList<Over> overs = bigTotal(batting, runs, collapsing);
                assertEquals(DeclarationRule.forNextInnings(match, batting).apply(overs),
                        new RulebookCaptain().declare(match, batting).apply(overs), runs + " " + collapsing);
            }
        }
    }

    @Test
    void aPoorTacticianSometimesBatsOnPastTheDeclarationButNeverDeclaresEarly() {
        Team poor = captained("Bat", 1, 0, 50);
        Match match = new Match(1, ImmutableList.of(), poor, bowling, MatchType.TEST);
        Function<ImmutableList<Over>, Boolean> declares = new RulebookCaptain().declare(match, poor);
        int battedOn = 0;
        for (int runs = 700; runs < 900; runs++) {
            ImmutableList<Over> overs = bigTotal(poor, runs, false);
            assertTrue(DeclarationRule.forNextInnings(match, poor).apply(overs));
            boolean declared = declares.apply(overs);
            assertEquals(declared, declares.apply(overs), "asked again");
            battedOn += declared ? 0 : 1;
        }
        assertTrue(battedOn > 0 && battedOn < 100, battedOn + " of 200");
        for (int overs = 1; overs < 100; overs++) {
            assertFalse(declares.apply(innings(poor, bowling, MatchType.TEST).overs(overs).runs(overs * 3)
                    .inProgress().build().getOvers()), overs + " overs");
        }
    }

    @Test
    void aSteadyCaptainNeverBatsOnPastTheDeclarationInACollapseButARattledOneMoreOften() {
        Team steady = captained("Bat", 1, 0, 70);
        Team rattled = captained("Bat", 1, 0, 30);
        RulebookCaptain captain = new RulebookCaptain();
        Match steadyMatch = new Match(1, ImmutableList.of(), steady, bowling, MatchType.TEST);
        Match rattledMatch = new Match(1, ImmutableList.of(), rattled, bowling, MatchType.TEST);
        int ordinarily = 0;
        int inACollapse = 0;
        for (int runs = 700; runs < 900; runs++) {
            ImmutableList<Over> collapse = bigTotal(steady, runs, true);
            assertTrue(DeclarationRule.forNextInnings(steadyMatch, steady).apply(collapse));
            assertTrue(captain.declare(steadyMatch, steady).apply(collapse), runs + " runs");
            ordinarily += captain.declare(rattledMatch, rattled).apply(bigTotal(rattled, runs, false)) ? 0 : 1;
            inACollapse += captain.declare(rattledMatch, rattled).apply(collapse) ? 0 : 1;
        }
        assertTrue(inACollapse > ordinarily, inACollapse + " in a collapse, " + ordinarily + " otherwise");
    }

    @Test
    void aHardCaptainNeverMissesADeclarationOrAReview() {
        Team poor = captained("Bat", 1, 0, 30);
        Match match = new Match(1, ImmutableList.of(), poor, bowling, MatchType.TEST);
        Captain hard = new RulebookCaptain().at(Difficulty.HARD);
        for (int runs = 700; runs < 800; runs++) {
            assertTrue(hard.declare(match, poor).apply(bigTotal(poor, runs, true)));
            assertTrue(reviews(hard, poor, true, runs));
        }
    }

    @Test
    void aPoorTacticianSometimesSendsForTheWrongRoller() {
        Team poor = captained("Bat", 1, 0, 50);
        RulebookCaptain captain = new RulebookCaptain();
        int light = 0;
        for (int runs = 200; runs < 260; runs++) {
            Match match = new Match(1, ImmutableList.of(
                    innings(bowling, poor, MatchType.TEST).overs(150).runs(runs).wickets(10).build(),
                    innings(poor, bowling, MatchType.TEST).overs(30).runs(runs / 2).wickets(3).inProgress().build()
                            .offerRollers()), poor, bowling, MatchType.TEST);
            assertTrue(match.isRollerOnOffer());
            Roller chosen = captain.chooseRoller(match);
            assertEquals(chosen, captain.chooseRoller(match), "asked again");
            assertEquals(Roller.HEAVY, captain.at(Difficulty.HARD).chooseRoller(match));
            light += chosen == Roller.LIGHT ? 1 : 0;
        }
        assertTrue(light > 0 && light < 40, "misjudged " + light);
    }

    @Test
    void aRollerIsChosenOnceWhenOneIsOnOffer() {
        Match match = new Match(1, ImmutableList.of(
                innings(bowling, batting, MatchType.TEST).overs(150).runs(200).wickets(10).build(),
                innings(batting, bowling, MatchType.TEST).overs(30).runs(80).inProgress().build().offerRollers()),
                batting, bowling, MatchType.TEST);
        Innings latest = match.getLatestInnings();
        latest.roll(Roller.NONE, match.oversElapsed());
        new RulebookCaptain().rollIfDue(match);
        assertEquals(Optional.of(Roller.NONE), latest.getRollerForNextOver(), "the user's own choice stands");

        latest.addOver(latest.getOvers().getFirst());
        new RulebookCaptain().rollIfDue(match);
        assertEquals(1, latest.getRollings().size(), "play has begun");
    }

    @Test
    void aPoorTacticianSometimesMisjudgesTheNewBallButNeverKeepsOnePastTheOldest() {
        Team poor = captained("Bowl", 2, 0, 50);
        RulebookCaptain captain = new RulebookCaptain();
        int misjudged = 0;
        for (int overs = 80; overs < 140; overs++) {
            Innings ruled = innings(batting, bowling, MatchType.TEST).overs(overs).runs(overs * 3).wickets(3)
                    .inProgress().build();
            Innings captaining = innings(batting, poor, MatchType.TEST).overs(overs).runs(overs * 3).wickets(3)
                    .inProgress().build();
            NewBallRule.BallInUse taken = captain.takeNewBall(captaining);
            misjudged += taken.equals(captain.takeNewBall(ruled)) ? 0 : 1;
            assertEquals(taken, captain.takeNewBall(captaining), "asked again");
            assertTrue(taken.age() <= 100, overs + " overs");
        }
        assertTrue(misjudged > 0, "misjudged " + misjudged);
    }

    @Test
    void aCaptainFollowingTheInningsJudgesTheNewBallAsAnyOther() {
        Team poor = captained("Bowl", 2, 0, 30);
        Captain following = RulebookCaptain.followingTheInnings();
        Innings whole = innings(batting, poor, MatchType.TEST).overs(250).runs(700).wickets(6).inProgress().build();
        Innings innings = new Innings(poor, batting, _ -> false, MatchType.TEST);
        for (Over over : whole.getOvers()) {
            innings.addOver(over);
            assertEquals(new RulebookCaptain().takeNewBall(innings), following.takeNewBall(innings),
                    innings.getOvers().size() + " overs");
        }
    }

    @Test
    void aCaptainFollowingTheInningsStartsAgainWhenSomeoneElseCaptains() {
        // As when a concussed captain hands over: the same side and the same overs, but another captain's calls
        Team poor = captained("Bowl", 2, 0, 30);
        Team handedOver = poor.captainedBy(poor.players().get(4));
        Captain following = RulebookCaptain.followingTheInnings();
        Innings whole = innings(batting, poor, MatchType.TEST).overs(200).runs(600).wickets(5).inProgress().build();
        Innings before = new Innings(poor, batting, _ -> false, MatchType.TEST);
        Innings after = new Innings(handedOver, batting, _ -> false, MatchType.TEST);
        int differ = 0;
        for (Over over : whole.getOvers()) {
            before.addOver(over);
            after.addOver(over);
            NewBallRule.BallInUse first = following.takeNewBall(before);
            assertEquals(new RulebookCaptain().takeNewBall(before), first);
            NewBallRule.BallInUse second = following.takeNewBall(after);
            assertEquals(new RulebookCaptain().takeNewBall(after), second, after.getOvers().size() + " overs");
            differ += first.equals(second) ? 0 : 1;
        }
        assertTrue(differ > 0, "the two captains judge the new ball differently");
    }

    @Test
    void theNewBallIsJudgedAlikeOverAfterOverUntilSomeoneElseCaptains() {
        Team poor = captained("Bowl", 2, 0, 30);
        RulebookCaptain captain = new RulebookCaptain();
        Innings innings = innings(batting, poor, MatchType.TEST).overs(85).runs(250).wickets(4).inProgress().build();
        NewBallRule.Judgement judgement = captain.judgingTheNewBall(innings);

        // Made afresh before each over, it must equal the last, or a captain following the innings starts again
        assertEquals(judgement, captain.judgingTheNewBall(innings));
        assertEquals(judgement, captain.judgingTheNewBall(innings(batting, poor, MatchType.TEST).overs(90).runs(270)
                .wickets(5).inProgress().build()));
        Innings handedOver = innings(batting, poor.captainedBy(poor.players().get(4)), MatchType.TEST).overs(85)
                .runs(250).wickets(4).inProgress().build();
        assertNotEquals(judgement, captain.judgingTheNewBall(handedOver), "a new captain judges it afresh");
        assertNotEquals(judgement, captain.at(Difficulty.EASY).judgingTheNewBall(innings), "as does another level");
        assertEquals(NewBallRule.Judgement.RULEBOOK, captain.judgingTheNewBall(
                innings(batting, bowling, MatchType.TEST).overs(85).inProgress().build()), "nobody captains");
        assertEquals(NewBallRule.Judgement.RULEBOOK, captain.judgingTheNewBall(
                innings(batting, poor, MatchType.FIFTY_OVER).overs(30).inProgress().build()), "no new ball to take");
    }

    @Test
    void anEasyGameMisjudgesSomeReviewsOfASideWithNoCaptainButNotAll() {
        // Two sides with nobody captaining, so only the easy game's lapses can miss a call
        Captain easy = new RulebookCaptain().at(Difficulty.EASY);
        Player bowler = bowling.players().get(5);
        int missed = 0;
        int appeals = 0;
        for (int overs = 10; overs < 60; overs++) {
            Innings innings = innings(batting, bowling, MatchType.TEST).overs(overs).runs(overs * 3).wickets(overs / 10)
                    .inProgress().build();
            // The same appeal, on the first ball of an over each time, as an appeal's ball alone doesn't vary it
            PartOver appealed = new PartOver(bowler, ImmutableList.of(new BallResult(0, true,
                    innings.nextStriker(), WicketType.LBW)), null, innings.nextNonStriker());
            Captaincy.Juncture juncture = Captaincy.juncture(innings, appealed);
            missed += reviews(easy, batting, juncture.critical(), juncture.situation()) ? 0 : 1;
            appeals++;
        }
        assertTrue(missed > 0 && missed < appeals, missed + " of " + appeals);
    }

    @Test
    void theNewBallIsJudgedWithoutAnOversLimitAsAMultiDayChaseNeverGoesByOne() {
        // Wickets down decide a multi-day chase's critical moment, whatever its overs limit, so none is kept
        Team poor = captained("Bowl", 2, 0, 30);
        Innings chasing = innings(batting, poor, MatchType.TEST).overs(85).runs(150).wickets(8).inProgress().build();
        chasing.setRunsToWin(300);
        Innings shortened = innings(batting, poor, MatchType.TEST).overs(85).runs(150).wickets(8).inProgress().build();
        shortened.setRunsToWin(300);
        shortened.setMaxOvers(90);

        assertEquals(new RulebookCaptain().judgingTheNewBall(chasing),
                new RulebookCaptain().judgingTheNewBall(shortened));
        assertTrue(Captaincy.critical(MatchType.TEST, chasing.getOvers(), 150, 8, 300, 0));
    }

    /**
     * @return a Test in which {@code side} batted first and leads by enough to make the other follow on
     */
    private Match followOnAvailable(Team side, int lead, int secondRuns) {
        return new Match(1, ImmutableList.of(
                innings(side, bowling, MatchType.TEST).runs(secondRuns + lead).wickets(10).overs(130).build(),
                innings(bowling, side, MatchType.TEST).runs(secondRuns).wickets(10).overs(60).build()), side, bowling,
                MatchType.TEST);
    }

    @Test
    void aSideWithNoCaptainDecidesOnTheFollowOnAsTheRuleDoes() {
        for (int lead = 200; lead < 500; lead += 7) {
            Match match = followOnAvailable(batting, lead, 150);
            assertEquals(FollowOnRule.judge(match), new RulebookCaptain().followOn(match), "a lead of " + lead);
        }
    }

    @Test
    void aPoorTacticianSometimesMisjudgesTheFollowOnAndAHardOneNeverDoes() {
        Team poor = captained("Bat", 1, 0, 50);
        Captain easy = new RulebookCaptain().at(Difficulty.EASY);
        Captain hard = new RulebookCaptain().at(Difficulty.HARD);
        int missed = 0;
        int missedOnEasy = 0;
        for (int runs = 10; runs < 310; runs++) {
            Match match = followOnAvailable(poor, 200 + runs % 100, runs);
            FollowOnRule.Judgement right = FollowOnRule.judge(match);
            FollowOnRule.Judgement made = new RulebookCaptain().followOn(match);
            assertEquals(made, new RulebookCaptain().followOn(match), "asked again");
            assertTrue(made.equals(right) || made.equals(right.missed()));
            missed += made.equals(right) ? 0 : 1;
            missedOnEasy += easy.followOn(match).equals(right) ? 0 : 1;
            assertEquals(right, hard.followOn(match));
        }
        assertTrue(missed > 30 && missed < 120, missed + " of 300");
        assertTrue(missedOnEasy > missed, missedOnEasy + " on easy, " + missed + " ordinarily");
    }
}
