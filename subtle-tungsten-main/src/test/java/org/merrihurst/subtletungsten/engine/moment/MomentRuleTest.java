package org.merrihurst.subtletungsten.engine.moment;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.match.HighlightChoice;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MomentRuleTest {

    @Test
    void onlyTheBiggestMomentsOfAReelStartAtAFiveWicketHaul() {
        assertEquals(MomentRule.FIVE_WICKETS, HighlightChoice.Size.BIGGEST.weight());
    }

    private final Team batting = Teams.numbered("Batting", 1, "Bat");
    private final Team bowling = Teams.numbered("Bowling", 2, "Bowl");
    private final Player striker = batting.players().get(0);
    private final Player partner = batting.players().get(1);
    private final Player bowler = bowling.players().get(10);
    private final Player otherBowler = bowling.players().get(9);
    private final Player keeper = bowling.players().get(6);

    private Innings innings(MatchType type) {
        return new Innings(bowling, batting, _ -> false, type);
    }

    private Match match(MatchType type, Innings... inningses) {
        return new Match(1, ImmutableList.copyOf(inningses), batting, bowling, type);
    }

    private BallResult runs(int runs) {
        return new BallResult(runs, false, striker, null).withNonStriker(partner);
    }

    private BallResult dot() {
        return runs(0);
    }

    /**
     * Runs that are nobody's, so that an innings can be built up without anybody nearing a fifty.
     */
    private BallResult byes(int runs) {
        return BallResult.extra(Extra.BYE, runs, striker).withNonStriker(partner);
    }

    private BallResult bowled(Player batter) {
        return new BallResult(0, true, batter, WicketType.BOWLED).withNonStriker(partner);
    }

    private void over(Innings innings, Player bowledBy, BallResult... balls) {
        innings.addOver(new Over(bowledBy, ImmutableList.copyOf(balls), partner, striker));
    }

    /**
     * Bowls overs of six byes each, from alternate ends.
     */
    private void oversOfByes(Innings innings, int overs, int runsAnOver) {
        for (int i = 0; i < overs; i++) {
            over(innings, i % 2 == 0 ? otherBowler : bowler, byes(runsAnOver), dot(), dot(), dot(), dot(), dot());
        }
    }

    /**
     * @return what the balls come to when bowled as one over of an innings with nothing else in it
     */
    private List<Optional<Moment>> momentsOf(MatchType type, BallResult... balls) {
        Innings innings = innings(type);
        over(innings, bowler, balls);
        return MomentRule.of(match(type, innings), innings, Stakes.NONE).getLast();
    }

    private Optional<Moment> lastMoment(MatchType type, Innings innings) {
        return MomentRule.of(match(type, innings), innings, Stakes.NONE).getLast().getLast();
    }

    private static Optional<Moment> moment(Moment.Kind kind, int weight) {
        return Optional.of(new Moment(kind, weight));
    }

    private static Optional<Moment> moment(Moment.Kind kind, int weight, Moment.Celebration celebration) {
        return Optional.of(new Moment(kind, weight, celebration));
    }

    @Test
    void anOrdinaryBallIsNoMoment() {
        assertEquals(List.of(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()),
                momentsOf(MatchType.TWENTY_OVER, dot(), runs(1), runs(3), BallResult.extra(Extra.WIDE, 1, striker)));
    }

    @Test
    void anInningsWithNothingBowledHasNoMoments() {
        Innings innings = innings(MatchType.TEST);

        assertEquals(List.of(), MomentRule.of(match(MatchType.TEST, innings), innings, Stakes.NONE));
    }

    @Test
    void anyDismissalIsAWicket() {
        List<Optional<Moment>> moments = momentsOf(MatchType.TWENTY_OVER, bowled(striker),
                BallResult.runOut(1, striker, true).withNonStriker(partner));

        assertEquals(List.of(moment(Moment.Kind.WICKET, MomentRule.WICKET), moment(Moment.Kind.WICKET, MomentRule.WICKET)),
                moments);
    }

    @Test
    void boundariesOffTheBatAreSixesAndFours() {
        List<Optional<Moment>> moments = momentsOf(MatchType.TWENTY_OVER, runs(6), runs(4),
                BallResult.extra(Extra.NO_BALL, 7, striker), BallResult.extra(Extra.NO_BALL, 5, striker));

        assertEquals(List.of(moment(Moment.Kind.SIX, MomentRule.SIX), moment(Moment.Kind.FOUR, MomentRule.FOUR),
                moment(Moment.Kind.SIX, MomentRule.SIX), moment(Moment.Kind.FOUR, MomentRule.FOUR)), moments);
    }

    @Test
    void extrasThatReachTheRopeAreNotOffTheBat() {
        List<Optional<Moment>> moments = momentsOf(MatchType.TWENTY_OVER, BallResult.extra(Extra.WIDE, 5, striker),
                BallResult.extra(Extra.WIDE, 4, striker), byes(4), BallResult.extra(Extra.LEG_BYE, 4, striker),
                BallResult.extra(Extra.NO_BALL, 4, striker), BallResult.extra(Extra.NO_BALL, 6, striker));

        assertTrue(moments.stream().allMatch(Optional::isEmpty), moments::toString);
    }

    @Test
    void aFiftyIsTheRunThatBringsItUpAndNotTheOnesAfter() {
        List<Optional<Moment>> moments = momentsOf(MatchType.TWENTY_OVER, runs(6), runs(6), runs(6), runs(6), runs(6),
                runs(6), runs(6), runs(6), runs(1), runs(1), runs(1), runs(4));

        assertEquals(Optional.empty(), moments.get(8), "49 isn't a fifty");
        assertEquals(moment(Moment.Kind.MILESTONE, MomentRule.FIFTY, Moment.Celebration.BATTING_MILESTONE),
                moments.get(9));
        assertEquals(Optional.empty(), moments.get(10));
        assertEquals(moment(Moment.Kind.FOUR, MomentRule.FOUR), moments.get(11));
    }

    @Test
    void aFiftyIsOnlyTheBattersOwnRuns() {
        // 48 off the bat, then two no-balls hit for a single each: the penalties aren't the batter's
        List<Optional<Moment>> moments = momentsOf(MatchType.TWENTY_OVER, runs(6), runs(6), runs(6), runs(6), runs(6),
                runs(6), runs(6), runs(6), byes(2), BallResult.extra(Extra.NO_BALL, 2, striker),
                BallResult.extra(Extra.NO_BALL, 2, striker));

        assertEquals(Optional.empty(), moments.get(8));
        assertEquals(Optional.empty(), moments.get(9));
        assertEquals(moment(Moment.Kind.MILESTONE, MomentRule.FIFTY, Moment.Celebration.BATTING_MILESTONE),
                moments.get(10));
    }

    @Test
    void aBoundaryThatBringsUpAFiftyIsAMilestone() {
        List<Optional<Moment>> moments = momentsOf(MatchType.TWENTY_OVER, runs(6), runs(6), runs(6), runs(6), runs(6),
                runs(6), runs(6), runs(6), runs(6));

        assertEquals(moment(Moment.Kind.MILESTONE, MomentRule.FIFTY, Moment.Celebration.BATTING_MILESTONE),
                moments.getLast());
    }

    @Test
    void aFiftyThatWinsTheMatchIsCelebratedAsTheWin() {
        Innings chase = innings(MatchType.TWENTY_OVER);
        chase.setRunsToWin(54);
        chase.setPartOver(new PartOver(bowler, ImmutableList.of(runs(6), runs(6), runs(6), runs(6), runs(6), runs(6),
                runs(6), runs(6), runs(6)), striker, partner));
        List<Optional<Moment>> moments = MomentRule.of(match(MatchType.TWENTY_OVER, chase), chase, Stakes.NONE)
                .getLast();

        assertEquals(moment(Moment.Kind.RESULT, MomentRule.RESULT, Moment.Celebration.BATTING_WIN),
                moments.getLast());
    }

    @Test
    void aFiftyMattersLessInAMatchWithTimeForHundreds() {
        List<Optional<Moment>> moments = momentsOf(MatchType.FOUR_DAY, runs(6), runs(6), runs(6), runs(6), runs(6),
                runs(6), runs(6), runs(6), runs(2));

        assertEquals(moment(Moment.Kind.MILESTONE, MomentRule.MULTI_DAY_FIFTY, Moment.Celebration.BATTING_MILESTONE),
                moments.getLast());
        assertFalse(MomentThreshold.DEFAULT.lets(moments.getLast().orElseThrow()));
        assertTrue(MomentThreshold.DEFAULT.lets(new Moment(Moment.Kind.MILESTONE, MomentRule.FIFTY)));
    }

    @Test
    void everyHundredIsAMilestone() {
        BallResult[] sixes = Collections.nCopies(33, runs(6)).toArray(BallResult[]::new);
        Innings innings = innings(MatchType.TEST);
        over(innings, bowler, sixes);
        over(innings, otherBowler, runs(1), runs(1), runs(1), runs(1));
        List<List<Optional<Moment>>> moments = MomentRule.of(match(MatchType.TEST, innings), innings, Stakes.NONE);

        assertEquals(moment(Moment.Kind.SIX, MomentRule.SIX), moments.getFirst().get(15), "96");
        assertEquals(moment(Moment.Kind.MILESTONE, MomentRule.HUNDRED, Moment.Celebration.BATTING_MILESTONE),
                moments.getFirst().get(16), "102");
        assertEquals(moment(Moment.Kind.SIX, MomentRule.SIX), moments.getFirst().get(17), "108");
        assertEquals(moment(Moment.Kind.SIX, MomentRule.SIX), moments.getFirst().get(24), "150 isn't one");
        assertEquals(List.of(Optional.empty(),
                moment(Moment.Kind.MILESTONE, MomentRule.HUNDRED, Moment.Celebration.BATTING_MILESTONE),
                Optional.empty(), Optional.empty()), moments.getLast(), "198, 200, 201, 202");
    }

    @Test
    void aBowlersFifthWicketIsAMilestone() {
        List<Player> order = batting.players();
        Innings innings = innings(MatchType.TEST);
        // The dots keep the wickets from running into a hat-trick
        over(innings, bowler, bowled(order.get(0)), dot(), bowled(order.get(2)), dot(), bowled(order.get(3)), dot());
        over(innings, otherBowler, bowled(order.get(4)), dot(), dot(), dot(), dot(), dot());
        over(innings, bowler, BallResult.runOut(0, order.get(5), false).withNonStriker(partner), dot(),
                bowled(order.get(6)), dot(), bowled(order.get(7)), dot(), bowled(order.get(8)));
        List<Optional<Moment>> moments = MomentRule.of(match(MatchType.TEST, innings), innings, Stakes.NONE).getLast();

        assertEquals(moment(Moment.Kind.WICKET, MomentRule.WICKET), moments.get(0), "a run out isn't the bowler's");
        assertEquals(moment(Moment.Kind.WICKET, MomentRule.WICKET), moments.get(2), "the fourth");
        assertEquals(moment(Moment.Kind.MILESTONE, MomentRule.FIVE_WICKETS, Moment.Celebration.BOWLING_MILESTONE),
                moments.get(4));
        assertEquals(moment(Moment.Kind.WICKET, MomentRule.WICKET), moments.get(6), "the sixth");
    }

    @Test
    void theThirdWicketInThreeBallsIsAHatTrick() {
        List<Player> order = batting.players();
        Innings innings = innings(MatchType.TEST);
        over(innings, bowler, dot(), dot(), dot(), dot(), bowled(order.get(0)), bowled(order.get(2)));
        // Somebody else's over doesn't come between a bowler's own deliveries, and nor does a wide
        over(innings, otherBowler, bowled(order.get(3)), dot(), dot(), dot(), dot(), dot());
        over(innings, bowler, BallResult.extra(Extra.WIDE, 1, order.get(4)), bowled(order.get(4)),
                bowled(order.get(5)), dot(), bowled(order.get(6)));
        List<Optional<Moment>> moments = MomentRule.of(match(MatchType.TEST, innings), innings, Stakes.NONE).getLast();

        assertEquals(moment(Moment.Kind.WICKET, MomentRule.HAT_TRICK), moments.get(1));
        assertEquals(moment(Moment.Kind.WICKET, MomentRule.HAT_TRICK), moments.get(2), "four in four");
        assertEquals(moment(Moment.Kind.MILESTONE, MomentRule.FIVE_WICKETS, Moment.Celebration.BOWLING_MILESTONE),
                moments.get(4),
                "a dot ball ends the run, so the next wicket is only the bowler's fifth");
    }

    @Test
    void aRunOutIsNoPartOfAHatTrick() {
        List<Player> order = batting.players();
        List<Optional<Moment>> moments = momentsOf(MatchType.TEST, bowled(order.get(0)), bowled(order.get(2)),
                BallResult.runOut(0, order.get(3), false).withNonStriker(partner), bowled(order.get(4)));

        assertEquals(moment(Moment.Kind.WICKET, MomentRule.WICKET), moments.get(2));
        assertEquals(moment(Moment.Kind.WICKET, MomentRule.WICKET), moments.get(3));
    }

    @Test
    void theWicketOfASetBatterWeighsMore() {
        List<Optional<Moment>> moments = momentsOf(MatchType.TWENTY_OVER, runs(6), runs(6), runs(6), runs(2),
                bowled(striker));
        List<Optional<Moment>> inATest = momentsOf(MatchType.TEST, runs(6), runs(6), runs(6), runs(2),
                bowled(striker));

        assertEquals(moment(Moment.Kind.WICKET, MomentRule.SET_BATTER_WICKET), moments.getLast());
        assertTrue(MomentThreshold.DEFAULT.lets(moments.getLast().orElseThrow()));
        assertEquals(moment(Moment.Kind.WICKET, MomentRule.WICKET), inATest.getLast(), "20 is only a start in a Test");
        assertTrue(MomentRule.setBatterRuns(MatchType.TWENTY_OVER) < MomentRule.setBatterRuns(MatchType.FIFTY_OVER));
        assertTrue(MomentRule.setBatterRuns(MatchType.FIFTY_OVER) < MomentRule.setBatterRuns(MatchType.FOUR_DAY));
    }

    @Test
    void aWomensSixIsABiggerMomentThanAMens() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        over(innings, bowler, runs(6));
        Match womens = match(MatchType.TWENTY_OVER, innings).withCategory(Category.WOMEN);

        assertEquals(moment(Moment.Kind.SIX, MomentRule.WOMENS_SIX), MomentRule.of(womens, innings, Stakes.NONE)
                .getLast().getLast());
        assertTrue(MomentRule.WOMENS_SIX > MomentRule.SIX);
        assertFalse(MomentThreshold.DEFAULT.lets(new Moment(Moment.Kind.SIX, MomentRule.WOMENS_SIX)),
                "only on the line or with something riding on it");
    }

    @Test
    void aWomanIsSetSoonerThanAMan() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        over(innings, bowler, runs(6), runs(6), runs(4), bowled(striker));
        Match womens = match(MatchType.TWENTY_OVER, innings).withCategory(Category.WOMEN);

        assertEquals(moment(Moment.Kind.WICKET, MomentRule.SET_BATTER_WICKET),
                MomentRule.of(womens, innings, Stakes.NONE).getLast().getLast());
        assertEquals(moment(Moment.Kind.WICKET, MomentRule.WICKET), lastMoment(MatchType.TWENTY_OVER, innings),
                "16 isn't set in a men's T20");
        for (MatchType type : MatchType.values()) {
            assertTrue(MomentRule.setBatterRuns(type, Category.WOMEN) < MomentRule.setBatterRuns(type), type::name);
            assertEquals(MomentRule.setBatterRuns(type), MomentRule.setBatterRuns(type, Category.MEN), type::name);
        }
    }

    @Test
    void aSetNonStrikerRunOutWeighsMoreToo() {
        // The partner makes 24, then is run out backing up while the striker has nothing
        BallResult partners = new BallResult(6, false, partner, null).withNonStriker(striker);
        List<Optional<Moment>> moments = momentsOf(MatchType.TWENTY_OVER, partners, partners, partners, partners,
                BallResult.runOut(0, striker, true).withNonStriker(partner));

        assertEquals(moment(Moment.Kind.WICKET, MomentRule.SET_BATTER_WICKET), moments.getLast());
    }

    @Test
    void aChanceLetGoIsDropped() {
        List<Optional<Moment>> moments = momentsOf(MatchType.TWENTY_OVER,
                BallResult.missedChance(striker, new MissedChance(WicketType.CAUGHT, keeper)),
                BallResult.missedChance(striker, new MissedChance(WicketType.STUMPED, keeper)));

        assertEquals(List.of(moment(Moment.Kind.DROPPED, MomentRule.DROPPED),
                moment(Moment.Kind.DROPPED, MomentRule.DROPPED)), moments);
    }

    private BallResult appeal(boolean givenOut, boolean out, Boolean review) {
        BallResult pending = dot().withAppeal(Appeal.pending(WicketType.LBW, null, givenOut, out, 50));
        return review == null ? pending : pending.decideReview(review);
    }

    @Test
    void aReviewIsAMomentWhateverComesOfIt() {
        List<Optional<Moment>> moments = momentsOf(MatchType.TWENTY_OVER, appeal(true, true, true),
                appeal(true, false, true), appeal(false, true, true), appeal(false, false, true));

        assertEquals(Collections.nCopies(4, moment(Moment.Kind.REVIEW, MomentRule.REVIEW)), moments);
    }

    @Test
    void aBallThatHurtsTheBatterIsAMoment() {
        BallResult blow = runs(1).withRetired(new RetiredHurt(RetiredHurt.Injury.CONCUSSION));
        List<Optional<Moment>> moments = momentsOf(MatchType.TWENTY_OVER, dot(), blow);

        assertEquals(List.of(Optional.empty(), moment(Moment.Kind.INJURY, MomentRule.RETIRED_HURT)), moments);
        assertTrue(MomentRule.RETIRED_HURT >= MomentThreshold.BIG_MOMENTS.weight());
    }

    @Test
    void aChanceLetGoThatHurtTheBatterIsTheInjury() {
        // The 3D shows the chance, and the moment is still that the batter went off
        BallResult blow = BallResult.missedChance(striker, new MissedChance(WicketType.CAUGHT, keeper))
                .withRetired(new RetiredHurt(RetiredHurt.Injury.KNOCK));

        assertEquals(moment(Moment.Kind.INJURY, MomentRule.RETIRED_HURT),
                momentsOf(MatchType.TWENTY_OVER, blow).getLast());
    }

    @Test
    void anAppealNobodyReviewedIsOnlyWhatTheUmpireGave() {
        List<Optional<Moment>> moments = momentsOf(MatchType.TWENTY_OVER, appeal(false, true, false),
                appeal(false, true, null), appeal(true, true, false), appeal(true, true, null));

        assertEquals(List.of(Optional.empty(), Optional.empty(), moment(Moment.Kind.WICKET, MomentRule.WICKET),
                moment(Moment.Kind.WICKET, MomentRule.WICKET)), moments);
    }

    @Test
    void theWinningRunsAreTheResult() {
        Innings chase = innings(MatchType.TWENTY_OVER);
        chase.setRunsToWin(8);
        chase.setPartOver(new PartOver(bowler, ImmutableList.of(runs(4), runs(3), runs(6)), striker, partner));
        List<Optional<Moment>> moments = MomentRule.of(match(MatchType.TWENTY_OVER, chase), chase, Stakes.NONE)
                .getLast();

        assertEquals(Moment.Kind.FOUR, moments.get(0).orElseThrow().kind());
        assertEquals(Optional.empty(), moments.get(1), "scores level isn't won");
        assertEquals(moment(Moment.Kind.RESULT, MomentRule.RESULT, Moment.Celebration.BATTING_WIN),
                moments.get(2), "a six to win is the result first");
    }

    @Test
    void theFinalWicketOfTheMatchIsTheResult() {
        Innings first = InningsFixtures.innings(bowling, batting, MatchType.TWENTY_OVER).runs(100).build();
        Innings chase = InningsFixtures.innings(batting, bowling, MatchType.TWENTY_OVER).runs(20).wickets(10).build();
        chase.setRunsToWin(101);
        Match match = match(MatchType.TWENTY_OVER, first, chase);
        List<Optional<Moment>> lastOver = MomentRule.of(match, chase, Stakes.NONE).getLast();

        assertEquals(moment(Moment.Kind.RESULT, MomentRule.RESULT, Moment.Celebration.FIELDING_WIN),
                lastOver.getLast());
        assertTrue(lastOver.get(lastOver.size() - 2).orElseThrow().kind() != Moment.Kind.RESULT, "the ninth wicket");
    }

    @Test
    void theLastWicketOfAnInningsThatLeavesTheMatchGoingIsOnlyAWicket() {
        Innings first = InningsFixtures.innings(batting, bowling, MatchType.TWENTY_OVER).runs(20).wickets(10).build();
        Match unfinished = match(MatchType.TWENTY_OVER, first);
        Innings reply = InningsFixtures.innings(bowling, batting, MatchType.TWENTY_OVER).runs(21).build();
        Match finished = match(MatchType.TWENTY_OVER, first, reply);

        assertEquals(Moment.Kind.WICKET,
                MomentRule.of(unfinished, first, Stakes.NONE).getLast().getLast().orElseThrow().kind());
        assertEquals(Moment.Kind.WICKET,
                MomentRule.of(finished, first, Stakes.NONE).getLast().getLast().orElseThrow().kind(),
                "the match ended in the other innings");
    }

    @Test
    void theLastBallOfAMatchWonInTheFieldIsTheResult() {
        Innings first = InningsFixtures.innings(bowling, batting, MatchType.TWENTY_OVER).runs(100).build();
        Innings chase = InningsFixtures.innings(batting, bowling, MatchType.TWENTY_OVER).runs(49).overs(20).build();
        chase.setRunsToWin(101);
        Match match = match(MatchType.TWENTY_OVER, first, chase);

        assertEquals(moment(Moment.Kind.RESULT, MomentRule.RESULT, Moment.Celebration.FIELDING_WIN),
                MomentRule.of(match, chase, Stakes.NONE).getLast().getLast());
    }

    @Test
    void theLastBallOfATiedMatchIsAResultThatNobodyCelebrates() {
        Innings first = InningsFixtures.innings(bowling, batting, MatchType.TWENTY_OVER).runs(100).build();
        Innings chase = InningsFixtures.innings(batting, bowling, MatchType.TWENTY_OVER).runs(100).overs(20).build();
        chase.setRunsToWin(101);
        Match match = match(MatchType.TWENTY_OVER, first, chase);

        assertEquals(moment(Moment.Kind.RESULT, MomentRule.RESULT),
                MomentRule.of(match, chase, Stakes.NONE).getLast().getLast());
    }

    @Test
    void aMatchThatEndsWithADeclarationOrADrawHasNoResultBall() {
        Innings declared = InningsFixtures.innings(batting, bowling, MatchType.TEST).runs(7).declared().build();
        Innings unfinished = InningsFixtures.innings(batting, bowling, MatchType.TEST).runs(7).inProgress().build();
        Match noInningses = match(MatchType.TEST);

        assertEquals(Optional.empty(), lastMoment(MatchType.TEST, declared));
        assertEquals(Optional.empty(), lastMoment(MatchType.TEST, unfinished));
        assertEquals(Optional.empty(), MomentRule.of(noInningses, unfinished, Stakes.NONE).getLast().getLast());
    }

    /**
     * @return a T20 chase of 141 that has made {@code runs} in {@code overs} overs, with nobody out
     */
    private Innings chase(int overs, int runs) {
        Innings chase = innings(MatchType.TWENTY_OVER);
        chase.setRunsToWin(141);
        oversOfByes(chase, overs - 1, 0);
        oversOfByes(chase, 1, runs);
        return chase;
    }

    private Moment nextBall(Innings chase, BallResult ball) {
        chase.setPartOver(new PartOver(bowler, ImmutableList.of(ball), striker, partner));
        return lastMoment(MatchType.TWENTY_OVER, chase).orElseThrow();
    }

    @Test
    void momentsWeighMoreInTheLastOversOfACloseChase() {
        Moment four = nextBall(chase(18, 121), runs(4));
        Moment six = nextBall(chase(18, 121), runs(6));
        Moment wicket = nextBall(chase(18, 121), bowled(striker));

        assertEquals(new Moment(Moment.Kind.FOUR, MomentRule.FOUR + MomentRule.ON_THE_LINE), four);
        assertTrue(MomentThreshold.EVERY_WICKET_AND_SIX.lets(four));
        assertFalse(MomentThreshold.BIG_MOMENTS.lets(four));
        assertTrue(MomentThreshold.BIG_MOMENTS.lets(six));
        assertTrue(MomentThreshold.BIG_MOMENTS.lets(wicket));
        assertEquals(new Moment(Moment.Kind.FOUR, MomentRule.FOUR + MomentRule.ON_THE_LINE),
                nextBall(chase(15, 100), runs(4)), "41 off the last five overs");
    }

    @Test
    void aChaseIsNotOnTheLineEarlyOrOnceItIsSettled() {
        Moment plain = new Moment(Moment.Kind.FOUR, MomentRule.FOUR);

        assertEquals(plain, nextBall(chase(14, 121), runs(4)), "20 off 36 balls isn't the last overs yet");
        assertEquals(plain, nextBall(chase(18, 40), runs(4)), "101 off 12 balls is out of reach");
        assertEquals(plain, nextBall(chase(18, 136), runs(4)), "5 off 12 balls is a stroll");
        Innings settingATarget = innings(MatchType.TWENTY_OVER);
        oversOfByes(settingATarget, 18, 1);
        assertEquals(plain, nextBall(settingATarget, runs(4)), "nobody is chasing");
    }

    @Test
    void aChaseDownToItsLastWicketsWithFewToGetIsOnTheLine() {
        List<Player> order = batting.players();
        Innings chase = innings(MatchType.TEST);
        chase.setRunsToWin(200);
        over(chase, bowler, byes(170), bowled(order.get(2)), dot(), bowled(order.get(3)), dot(), bowled(order.get(4)),
                dot(), bowled(order.get(5)), dot(), bowled(order.get(6)), dot(), bowled(order.get(7)), dot(),
                bowled(order.get(8)), dot());
        chase.setPartOver(new PartOver(otherBowler, ImmutableList.of(runs(4), bowled(order.get(9)), runs(4)), striker,
                partner));
        List<Optional<Moment>> moments = MomentRule.of(match(MatchType.TEST, chase), chase, Stakes.NONE).getLast();

        assertEquals(moment(Moment.Kind.FOUR, MomentRule.FOUR), moments.get(0), "three wickets in hand");
        assertEquals(moment(Moment.Kind.WICKET, MomentRule.WICKET), moments.get(1));
        assertEquals(moment(Moment.Kind.FOUR, MomentRule.FOUR + MomentRule.ON_THE_LINE), moments.get(2),
                "22 to get with two wickets in hand");
    }

    @Test
    void aChaseWithItsLastWicketsButALongWayToGoIsNotOnTheLine() {
        List<Player> order = batting.players();
        Innings chase = innings(MatchType.TEST);
        chase.setRunsToWin(200);
        chase.setPartOver(new PartOver(bowler, ImmutableList.of(bowled(order.get(2)), dot(), bowled(order.get(3)), dot(),
                bowled(order.get(4)), dot(), bowled(order.get(5)), dot(), bowled(order.get(6)), dot(),
                bowled(order.get(7)), dot(), bowled(order.get(8)), dot(), bowled(order.get(9)), dot(), runs(4)),
                striker, partner));

        assertEquals(moment(Moment.Kind.FOUR, MomentRule.FOUR), lastMoment(MatchType.TEST, chase));
    }

    @Test
    void whatRidesOnTheMatchLiftsEveryMomentButNeverPastTheTop() {
        Innings chase = innings(MatchType.TWENTY_OVER);
        chase.setRunsToWin(5);
        chase.setPartOver(new PartOver(bowler, ImmutableList.of(runs(4), dot(), runs(1)), striker, partner));
        List<Optional<Moment>> moments = MomentRule.of(match(MatchType.TWENTY_OVER, chase), chase, new Stakes(15))
                .getLast();

        assertEquals(moment(Moment.Kind.FOUR, MomentRule.FOUR + 15), moments.get(0));
        assertEquals(Optional.empty(), moments.get(1), "an ordinary ball is still no moment");
        assertEquals(moment(Moment.Kind.RESULT, Moment.MAX_WEIGHT, Moment.Celebration.BATTING_WIN), moments.get(2));
    }

    @Test
    void aBallCanBeAskedAboutByItsPlaceInTheInnings() {
        Innings innings = innings(MatchType.TEST);
        over(innings, bowler, dot(), runs(6), dot(), dot(), dot(), dot());
        innings.setPartOver(new PartOver(otherBowler, ImmutableList.of(runs(4)), striker, partner));
        Match match = match(MatchType.TEST, innings);

        assertEquals(moment(Moment.Kind.SIX, MomentRule.SIX), MomentRule.of(match, innings, 0, 1, Stakes.NONE));
        assertEquals(Optional.empty(), MomentRule.of(match, innings, 0, 2, Stakes.NONE));
        assertEquals(moment(Moment.Kind.FOUR, MomentRule.FOUR), MomentRule.of(match, innings, 1, 0, Stakes.NONE));
        assertThrows(IndexOutOfBoundsException.class, () -> MomentRule.of(match, innings, 1, 1, Stakes.NONE));
    }

    @Test
    void theThresholdsLetThroughWhatTheirNamesSay() {
        Moment four = new Moment(Moment.Kind.FOUR, MomentRule.FOUR);
        Moment six = new Moment(Moment.Kind.SIX, MomentRule.SIX);
        Moment dropped = new Moment(Moment.Kind.DROPPED, MomentRule.DROPPED);
        Moment wicket = new Moment(Moment.Kind.WICKET, MomentRule.WICKET);
        List<Moment> big = List.of(new Moment(Moment.Kind.WICKET, MomentRule.SET_BATTER_WICKET),
                new Moment(Moment.Kind.REVIEW, MomentRule.REVIEW), new Moment(Moment.Kind.MILESTONE, MomentRule.FIFTY),
                new Moment(Moment.Kind.MILESTONE, MomentRule.FIVE_WICKETS),
                new Moment(Moment.Kind.MILESTONE, MomentRule.HUNDRED), new Moment(Moment.Kind.WICKET, MomentRule.HAT_TRICK),
                new Moment(Moment.Kind.RESULT, MomentRule.RESULT));

        assertEquals(MomentThreshold.BIG_MOMENTS, MomentThreshold.DEFAULT);
        assertTrue(big.stream().allMatch(MomentThreshold.BIG_MOMENTS::lets));
        assertTrue(big.stream().noneMatch(MomentThreshold.OFF::lets));
        for (Moment ordinary : List.of(six, dropped, wicket)) {
            assertFalse(MomentThreshold.BIG_MOMENTS.lets(ordinary), ordinary::toString);
            assertTrue(MomentThreshold.EVERY_WICKET_AND_SIX.lets(ordinary), ordinary::toString);
        }
        assertFalse(MomentThreshold.EVERY_WICKET_AND_SIX.lets(four));
        assertTrue(MomentThreshold.OFF.weight() > Moment.MAX_WEIGHT);
    }

    @Test
    void weightsAndLiftsOutOfRangeAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new Moment(Moment.Kind.SIX, -1));
        assertThrows(IllegalArgumentException.class, () -> new Moment(Moment.Kind.SIX, 101));
        assertThrows(NullPointerException.class, () -> new Moment(null, 50));
        assertThrows(IllegalArgumentException.class, () -> new Stakes(-1));
        assertThrows(IllegalArgumentException.class, () -> new Stakes(101));
        assertEquals(0, Stakes.NONE.lift());
    }

    @Test
    void aMomentIsWorthScriptingIfSomeSettingShowsIt() {
        assertFalse(MomentThreshold.anyLets(MomentRule.FOUR));
        assertTrue(MomentThreshold.anyLets(MomentRule.FOUR + MomentRule.ON_THE_LINE));
        assertTrue(MomentThreshold.anyLets(MomentRule.SIX));
        assertFalse(MomentThreshold.OFF.lets(Moment.MAX_WEIGHT));
    }

    @Test
    void theSettingIsReadFromItsNameAndNothingElse() {
        for (MomentThreshold threshold : MomentThreshold.values()) {
            assertEquals(threshold, MomentThreshold.parse(threshold.name()));
        }
        assertEquals(MomentThreshold.DEFAULT, MomentThreshold.parse(null));
        assertEquals(MomentThreshold.DEFAULT, MomentThreshold.parse("off"));
        assertEquals(MomentThreshold.DEFAULT, MomentThreshold.parse(""));
    }

    private static RecordBars bars(int score, int wickets, int runs, List<Integer> partnerships, int total) {
        return new RecordBars(score, wickets, runs, partnerships, total);
    }

    private List<Optional<Moment>> momentsAgainst(RecordBars records, BallResult... balls) {
        Innings innings = innings(MatchType.TWENTY_OVER);
        over(innings, bowler, balls);
        return MomentRule.of(match(MatchType.TWENTY_OVER, innings), innings, Stakes.NONE, records).getLast();
    }

    private static Optional<Moment> battingRecord() {
        return moment(Moment.Kind.RECORD, MomentRule.RECORD, Moment.Celebration.BATTING_RECORD);
    }

    @Test
    void theBallThatGoesPastTheHighestScoreIsARecordAndTheNextIsNot() {
        List<Optional<Moment>> moments = momentsAgainst(bars(7, 0, 0, List.of(), 0),
                runs(6), runs(1), runs(1), runs(1));

        assertEquals(Optional.empty(), moments.get(1));
        assertEquals(battingRecord(), moments.get(2));
        assertEquals(Optional.empty(), moments.get(3));
    }

    @Test
    void aPartnershipAndATotalAreRecordsToo() {
        assertEquals(battingRecord(), momentsAgainst(bars(0, 0, 0, List.of(5), 0), byes(4), byes(2)).get(1));
        assertEquals(battingRecord(), momentsAgainst(bars(0, 0, 0, List.of(), 5), byes(4), byes(2)).get(1));
        // The second wicket's partnership starts from nothing
        assertEquals(Optional.empty(),
                momentsAgainst(bars(0, 0, 0, List.of(100, 5), 0), byes(4), bowled(striker), byes(4)).get(2)
                        .filter(m -> m.kind() == Moment.Kind.RECORD));
    }

    @Test
    void theWicketThatBettersTheBestFiguresIsARecordAndTheNextIsNot() {
        List<Optional<Moment>> moments = momentsAgainst(bars(0, 1, 0, List.of(), 0),
                bowled(striker), bowled(striker), bowled(striker));

        assertEquals(Moment.Celebration.NONE, moments.get(0).orElseThrow().celebration());
        assertEquals(Moment.Celebration.BOWLING_RECORD, moments.get(1).orElseThrow().celebration());
        assertEquals(Moment.Kind.RECORD, moments.get(1).orElseThrow().kind());
        assertFalse(moments.get(2).orElseThrow().kind() == Moment.Kind.RECORD);
    }

    @Test
    void asManyWicketsForFewerRunsIsBetter() {
        assertEquals(Moment.Kind.RECORD,
                momentsAgainst(bars(0, 1, 9, List.of(), 0), bowled(striker)).getFirst().orElseThrow().kind());
    }

    @Test
    void aRecordAlreadyBrokenEarlierInTheMatchHasToBeBeatenAgain() {
        Innings first = innings(MatchType.TEST);
        over(first, bowler, runs(6), runs(4), dot(), dot(), dot(), dot());
        Innings second = innings(MatchType.TEST);
        over(second, bowler, runs(6), runs(2), runs(4), dot(), dot(), dot());
        Match match = match(MatchType.TEST, first, second);
        RecordBars records = bars(7, 0, 0, List.of(), 0);

        List<Optional<Moment>> moments = MomentRule.of(match, second, Stakes.NONE, records).getLast();

        assertFalse(moments.get(1).isPresent());
        assertEquals(Moment.Kind.RECORD, moments.get(2).orElseThrow().kind());
    }

    @Test
    void thereIsNothingToBreakWithoutARecord() {
        assertEquals(momentsOf(MatchType.TWENTY_OVER, runs(6), bowled(striker)),
                momentsAgainst(RecordBars.NONE, runs(6), bowled(striker)));
    }

    @Test
    void aBallThatSwungAChaseIsAMomentEvenIfItWasADot() {
        Innings first = innings(MatchType.TWENTY_OVER);
        first.setRunsToWin(null);
        Innings chase = innings(MatchType.TWENTY_OVER);
        chase.setRunsToWin(100);
        chase.setMaxOvers(2);
        over(chase, bowler, dot(), dot(), dot(), dot(), dot(), dot());

        List<List<Optional<Moment>>> moments = MomentRule.of(match(MatchType.TWENTY_OVER, first, chase), chase,
                Stakes.NONE, (over, ball) -> ball == 2);

        assertEquals(moment(Moment.Kind.SWING, MomentRule.SWING), moments.getFirst().get(2));
        assertEquals(Optional.empty(), moments.getFirst().get(1));
    }

    @Test
    void aSwingIsOnlyAskedAboutInAChase() {
        Innings innings = innings(MatchType.TWENTY_OVER);
        over(innings, bowler, runs(6), bowled(striker), dot(), dot(), dot(), dot());

        MomentRule.of(match(MatchType.TWENTY_OVER, innings), innings, Stakes.NONE, (over, ball) -> {
            throw new AssertionError("asked about a first innings");
        });
    }
}
