package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.engine.mind.UserCaptain;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Overs and inningses played with appeals in them.
 */
class ReviewPlayTest {

    private final Team batting = team("Bat", 1);
    private final Team bowling = team("Bowl", 2);
    private final Player bowler = bowling.players().get(5);

    /** The appeals to raise, by which ball of those bowled, counting from 1. Every ball is a dot otherwise. */
    private final Map<Integer, Appeal> appeals = new HashMap<>();
    private int bowled;

    private final BallCalculator dots = d -> new BallResult(0, false, d.batter(), null);

    private final Umpiring scripted = (ball, _, _) -> {
        Appeal appeal = appeals.get(++bowled);
        return appeal == null ? ball : ball.withAppeal(appeal);
    };

    private final InningsCalculator calculator = new InningsCalculator(
            new OverCalculator(dots, Fielding.seeded(new SplittableRandom(1)), scripted));

    private static Team team(String name, long id) {
        List<Player> players = IntStream.rangeClosed(1, 11)
                .mapToObj(i -> new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50), i == 1))
                .toList();
        return new Team(players, name, id);
    }

    private static Appeal lbw(boolean givenOut, boolean out, int doubt) {
        return Appeal.pending(WicketType.LBW, null, givenOut, out, doubt);
    }

    private Innings fresh() {
        return new Innings(bowling, batting, _ -> false, MatchType.TWENTY_OVER);
    }

    private OverOutcome bowl(Innings innings, Appeal.Side userSide) {
        return calculator.calculateNextOver(innings, bowler, TestCaptains.userOn(userSide), PitchAttributes.MIDWAY,
                Workload.NONE, Weather.NEUTRAL);
    }

    private OverOutcome decide(Innings innings, boolean review, Appeal.Side userSide) {
        return calculator.decideReview(innings, review, TestCaptains.userOn(userSide), PitchAttributes.MIDWAY,
                Workload.NONE, Weather.NEUTRAL);
    }

    private static List<BallResult> latestOver(Innings innings) {
        return innings.getOvers().getLast().ballResults();
    }

    @Test
    void theOverStopsForTheUserWhoseSideIsGivenOut() {
        appeals.put(2, lbw(true, false, 90));
        Innings innings = fresh();

        assertInstanceOf(OverOutcome.NeedsReview.class, bowl(innings, Appeal.Side.BATTING));

        PartOver waiting = innings.getPartOver();
        assertTrue(waiting.awaitingReview());
        assertEquals(1, innings.getWickets());
        assertNull(waiting.striker());
        assertInstanceOf(OverOutcome.Rejected.class, bowl(innings, Appeal.Side.BATTING));
        assertInstanceOf(OverOutcome.Rejected.class, calculator.sendInBatter(innings, batting.players().get(2), null,
                TestCaptains.USER_BATTING, PitchAttributes.MIDWAY, Workload.NONE, Weather.NEUTRAL));
        assertInstanceOf(OverOutcome.Bowled.class, decide(innings, true, Appeal.Side.BATTING));
        assertEquals(0, innings.getWickets());
        assertEquals(6, latestOver(innings).size());
        assertEquals(2, innings.reviewsLeft(Appeal.Side.BATTING), "a successful review is kept");
    }

    @Test
    void acceptingADecisionLeavesTheUserToChooseABatter() {
        appeals.put(2, lbw(true, false, 90));
        Innings innings = fresh();
        bowl(innings, Appeal.Side.BATTING);

        assertInstanceOf(OverOutcome.NeedsBatter.class, decide(innings, false, Appeal.Side.BATTING));

        assertEquals(1, innings.getWickets());
        assertTrue(innings.getPartOver().needsBatter());
        assertInstanceOf(OverOutcome.Rejected.class, decide(innings, true, Appeal.Side.BATTING));
    }

    @Test
    void aSuccessfulReviewByTheFieldingUserSendsInTheNextBatter() {
        appeals.put(6, lbw(false, true, 90));
        Innings innings = fresh();
        assertInstanceOf(OverOutcome.NeedsReview.class, bowl(innings, Appeal.Side.BOWLING));
        assertEquals(0, innings.getOvers().size());

        assertInstanceOf(OverOutcome.Bowled.class, decide(innings, true, Appeal.Side.BOWLING));

        assertEquals(1, innings.getWickets());
        assertEquals(1, innings.getOvers().size());
        assertEquals(batting.players().get(1), innings.nextStriker(), "the batters change ends for the next over");
        assertEquals(batting.players().get(2), innings.nextNonStriker());
    }

    @Test
    void anUnsuccessfulReviewIsLost() {
        appeals.put(1, lbw(false, false, 90));
        Innings innings = fresh();
        bowl(innings, Appeal.Side.BOWLING);

        decide(innings, true, Appeal.Side.BOWLING);

        assertEquals(0, innings.getWickets());
        assertEquals(1, innings.reviewsLeft(Appeal.Side.BOWLING));
    }

    @Test
    void theComputerDecidesForItsOwnSideWithoutStopping() {
        appeals.put(1, lbw(false, true, 90));
        appeals.put(2, lbw(false, true, 10));
        Innings innings = fresh();

        assertInstanceOf(OverOutcome.Bowled.class, bowl(innings, null));

        assertEquals(Appeal.Status.OVERTURNED, latestOver(innings).get(0).appeal().status());
        assertEquals(Appeal.Status.NOT_REVIEWED, latestOver(innings).get(1).appeal().status());
        assertEquals(1, innings.getWickets());
    }

    @Test
    void aSideOutOfReviewsIsNotAsked() {
        appeals.put(1, lbw(false, false, 90));
        appeals.put(2, lbw(false, false, 90));
        appeals.put(3, lbw(false, true, 100));
        Innings innings = fresh();

        assertInstanceOf(OverOutcome.Bowled.class, bowl(innings, null));

        // Having lost its two reviews within the over, the computer can't ask for the third
        assertEquals(0, innings.reviewsLeft(Appeal.Side.BOWLING));
        assertEquals(Appeal.Status.NOT_REVIEWED, latestOver(innings).get(2).appeal().status());
        appeals.put(7, lbw(false, true, 100));
        assertInstanceOf(OverOutcome.Bowled.class, calculator.calculateNextOver(innings, bowling.players().get(6),
                TestCaptains.USER_BOWLING, PitchAttributes.MIDWAY, Workload.NONE, Weather.NEUTRAL));
    }

    @Test
    void reviewsLostEarlierInTheOverStillCountOnceItResumes() {
        appeals.put(1, lbw(false, false, 90));
        appeals.put(2, lbw(false, false, 90));
        appeals.put(3, lbw(false, true, 90));
        Innings innings = fresh();
        assertInstanceOf(OverOutcome.NeedsReview.class, bowl(innings, Appeal.Side.BOWLING));
        assertInstanceOf(OverOutcome.NeedsReview.class, decide(innings, true, Appeal.Side.BOWLING));

        // With both lost, the third appeal doesn't stop the over
        assertInstanceOf(OverOutcome.Bowled.class, decide(innings, true, Appeal.Side.BOWLING));

        assertEquals(0, innings.reviewsLeft(Appeal.Side.BOWLING));
        assertEquals(Appeal.Status.NOT_REVIEWED, latestOver(innings).get(2).appeal().status());
    }

    @Test
    void aStandInDecidesOnlyTheReviewWaitingAndTheUserIsAskedTheNext() {
        appeals.put(1, lbw(false, true, 90));
        appeals.put(2, lbw(false, true, 90));
        Innings innings = fresh();
        bowl(innings, Appeal.Side.BOWLING);
        PartOver waiting = innings.getPartOver();

        assertEquals(new OverOutcome.NeedsReview(waiting), calculator.captainDecides(innings,
                TestCaptains.USER_BOWLING, new UserCaptain(), PitchAttributes.MIDWAY, Workload.NONE, Weather.NEUTRAL),
                "a stand-in who asks the user leaves play waiting");
        assertEquals(waiting, innings.getPartOver());

        OverOutcome.NeedsReview next = assertInstanceOf(OverOutcome.NeedsReview.class,
                calculator.captainDecides(innings, TestCaptains.USER_BOWLING, new RulebookCaptain(),
                        PitchAttributes.MIDWAY, Workload.NONE, Weather.NEUTRAL));
        assertEquals(2, next.partOver().balls().size());
        assertEquals(Appeal.Status.OVERTURNED, next.partOver().balls().getFirst().appeal().status());
    }

    private Innings lastPair() {
        return InningsFixtures.innings(batting, bowling, MatchType.TWENTY_OVER).wickets(9).overs(2).inProgress().build();
    }

    @Test
    void theInningsWaitsForAReviewOfTheLastWicket() {
        appeals.put(1, lbw(true, false, 90));
        Innings innings = lastPair();

        assertInstanceOf(OverOutcome.NeedsReview.class, bowl(innings, Appeal.Side.BATTING));
        assertEquals(InningsStatus.IN_PROGRESS, innings.getStatus());

        assertInstanceOf(OverOutcome.Bowled.class, decide(innings, true, Appeal.Side.BATTING));
        assertEquals(9, innings.getWickets());
    }

    @Test
    void acceptingTheLastWicketEndsTheInnings() {
        appeals.put(1, lbw(true, false, 90));
        Innings innings = lastPair();
        bowl(innings, Appeal.Side.BATTING);

        assertEquals(OverOutcome.COMPLETE, decide(innings, false, Appeal.Side.BATTING));

        assertEquals(InningsStatus.COMPLETE, innings.getStatus());
        assertTrue(innings.isAllOut());
        assertEquals(OverOutcome.COMPLETE, decide(innings, true, Appeal.Side.BATTING));
    }

    @Test
    void theComputerAlwaysReviewsItsLastWicket() {
        appeals.put(1, lbw(true, false, 0));
        Innings innings = lastPair();

        assertInstanceOf(OverOutcome.Bowled.class, bowl(innings, null));

        assertEquals(9, innings.getWickets());
    }

    @Test
    void anOverCannotBeBowledOnWhileAReviewWaits() {        appeals.put(1, lbw(false, false, 0));
        Innings innings = fresh();
        bowl(innings, Appeal.Side.BOWLING);
        OverCalculator overCalculator = new OverCalculator(dots);

        assertThrows(IllegalArgumentException.class, () -> overCalculator.bowl(innings.getPartOver(), null));
    }
}
