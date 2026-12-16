package org.merrihurst.subtletungsten.match;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.api.dto.toclient.CommentaryLine;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.api.dto.toclient.ReviewState;
import org.merrihurst.subtletungsten.api.dto.toserver.MatchAction;
import org.merrihurst.subtletungsten.api.dto.toserver.ReviewDecision;
import org.merrihurst.subtletungsten.engine.Fielding;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.Umpiring;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.merrihurst.subtletungsten.web.stompwebsocket.MatchStateController;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class ReviewServiceTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);
    private final UUID client = UUID.randomUUID();
    private final MatchRepository matchRepository = new MatchRepository(MatchStore.NONE);

    /** What the umpire does with each ball in turn; once these run out, nothing. Every ball is really a dot. */
    private final Deque<Function<Team, Appeal>> appeals = new ArrayDeque<>();

    private final Umpiring umpiring = (ball, fielding, _) -> {
        Function<Team, Appeal> appeal = appeals.poll();
        return appeal == null ? ball : ball.withAppeal(appeal.apply(fielding));
    };

    private final CoinToss coin = new CoinToss() {
        @Override
        public Toss.Coin flip() {
            return Toss.Coin.HEADS;
        }
    };

    private final MatchSaver saver = MatchFixture.unsaved();

    private final MatchService service = new MatchService(matchRepository,
            new InningsCalculator(new OverCalculator(d -> new BallResult(0, false, d.batter(), null),
                    Fielding.seeded(new SplittableRandom(1)), umpiring)),
            new RulebookCaptain(), saver);
    private final MatchSetup setup = new MatchSetup(service, matchRepository, coin);

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50), i == 1));
        }
        return new Team(players.build(), name, id);
    }

    private static Function<Team, Appeal> lbw(boolean givenOut, boolean out, int doubt) {
        return _ -> Appeal.pending(WicketType.LBW, null, givenOut, out, doubt);
    }

    private static Function<Team, Appeal> behind(boolean givenOut, boolean out, int doubt) {
        return fielding -> Appeal.pending(WicketType.CAUGHT, fielding.wicketkeeper(), givenOut, out, doubt);
    }

    private long start(Team batting, Team bowling) {
        long id = matchRepository.createMatch(client, you, them, MatchType.TWENTY_OVER).id();
        setup.toss(client, id, Toss.Coin.HEADS);
        setup.startInnings(client, id, batting.id(), bowling.id());
        return id;
    }

    private Position at(long id) {
        return InningsView.position(matchRepository.getMatch(client, id));
    }

    private static InningsView view(MatchService.Reply reply) {
        return assertInstanceOf(MatchService.Reply.InPlay.class, reply).view();
    }

    private static String refusal(MatchService.Reply reply) {
        return assertInstanceOf(MatchService.Reply.Refused.class, reply).reason();
    }

    private static CommentaryLine line(InningsView view, int delivery) {
        return view.commentary().get(delivery - 1);
    }

    @Test
    void theBattingUserReviewsABatterGivenOut() {
        long id = start(you, them);
        appeals.add(behind(true, false, 95));

        InningsView waiting = view(service.handle(client, id, at(id), new MatchCommand.NextOver()));

        ReviewState reviews = waiting.reviews();
        assertEquals("You1 is given out: c Them1 b " + waiting.nextBowler().name(), reviews.decision());
        assertEquals("You1 is certain the umpire has it wrong", reviews.feeling());
        assertEquals(2, reviews.battingReviews());
        assertNull(reviews.verdict());
        assertTrue(waiting.batterChoices().isEmpty(), "nobody is chosen until it's decided");
        assertNull(waiting.wicket());
        assertFalse(waiting.toMatchState().needsBatter());
        assertEquals("Please decide whether to review first", refusal(service.handle(client, id, at(id), new MatchCommand.NextOver())));
        assertEquals("Please say whether to review", refusal(service.handle(client, id, at(id), new MatchCommand.Review(null))));

        InningsView decided = view(service.handle(client, id, at(id), new MatchCommand.Review(true)));

        assertEquals(0, decided.wickets());
        assertEquals(1, decided.oversBowled());
        assertNull(decided.reviews().decision());
        assertEquals("Review by You: overturned. You1 is not out", decided.reviews().verdict());
        assertTrue(line(decided, 1).text().endsWith("no run, given out a catch behind, but overturned on review"));
        assertEquals(CommentaryLine.Kind.REVIEW, line(decided, 1).callouts().getFirst().kind());
        assertEquals("There's nothing to review at the moment",
                refusal(service.handle(client, id, at(id), new MatchCommand.Review(true))));
    }

    @Test
    void anUpheldDecisionCostsAReviewAndLeavesABatterToChoose() {
        long id = start(you, them);
        appeals.add(lbw(true, true, 50));
        InningsView waiting = view(service.handle(client, id, at(id), new MatchCommand.NextOver()));
        assertEquals("You1 isn't sure", waiting.reviews().feeling());

        InningsView decided = view(service.handle(client, id, at(id), new MatchCommand.Review(true)));

        assertEquals(1, decided.wickets());
        assertFalse(decided.batterChoices().isEmpty());
        assertEquals(1, decided.reviews().battingReviews());
        assertTrue(decided.reviews().verdict().startsWith("Review by You: the decision stands. You1 is out, lbw b "));
        assertTrue(line(decided, 1).text().endsWith("Reviewed, and the decision stands. A golden duck for You1"));

        // The rest of the over can stop for another
        appeals.add(lbw(true, false, 10));
        InningsView again = view(service.handle(client, id, at(id), new MatchCommand.NextBatter("You3", null)));
        assertEquals("You3 thinks the umpire has it right", again.reviews().feeling());
    }

    @Test
    void theFieldingUserReviewsANotOutOverStomp() {
        long id = start(them, you);
        appeals.add(lbw(false, true, 65));
        InningsView waiting = view(service.handle(client, id, at(id), new MatchCommand.Bowl("You5")));
        assertEquals("Not out! The umpire turns down the appeal for lbw against Them1, bowled by You5",
                waiting.reviews().decision());
        assertEquals("You5 thinks the umpire has it wrong", waiting.reviews().feeling());
        assertTrue(line(waiting, 1).text().endsWith("no run, a big appeal for lbw turned down"));
        assertEquals("Please decide whether to review first",
                refusal(service.handle(client, id, at(id), new MatchCommand.Bowl("You6"))));

        SimpMessageHeaderAccessor headers = SimpMessageHeaderAccessor.create();
        headers.setSessionAttributes(new HashMap<>(Map.of(ClientSession.CLIENT_ID_ATTRIBUTE, client)));
        ReviewDecision decision = new ReviewDecision();
        decision.matchId = id;
        decision.position = at(id);
        decision.review = true;
        MatchState state = new MatchStateController(service).review(decision, headers);

        assertEquals(1, state.wickets());
        assertTrue(state.reviews().verdict().startsWith("Review by You: overturned. Them1 is out, lbw b You5"));
    }

    @Test
    void aTurnedDownCatchIsJudgedByTheKeeper() {
        long id = start(them, you);
        appeals.add(behind(false, false, 80));

        InningsView waiting = view(service.handle(client, id, at(id), new MatchCommand.Bowl("You5")));

        assertEquals("You1 is certain the umpire has it wrong", waiting.reviews().feeling());
        InningsView accepted = view(service.handle(client, id, at(id), new MatchCommand.Review(false)));
        assertNull(accepted.reviews().verdict());
        assertTrue(line(accepted, 1).text().endsWith("no run, a big appeal for a catch behind turned down"));
    }

    @Test
    void theComputersReviewsAreReported() {
        long id = start(them, you);
        appeals.add(lbw(true, false, 90));
        appeals.add(lbw(true, true, 90));

        InningsView bowled = view(service.handle(client, id, at(id), new MatchCommand.Bowl("You5")));

        assertEquals(1, bowled.wickets());
        assertEquals(1, bowled.reviews().battingReviews());
        assertTrue(bowled.reviews().verdict().startsWith("Review by Them: the decision stands"));
    }

    @Test
    void theCaptainReviewsForTheBattingUser() {
        long id = start(you, them);
        appeals.add(behind(true, false, 95));
        view(service.handle(client, id, at(id), new MatchCommand.NextOver()));

        InningsView decided = view(service.handle(client, id, at(id), new MatchCommand.CaptainDecides()));

        assertEquals(0, decided.wickets());
        assertEquals(1, decided.oversBowled(), "the rest of the over is bowled");
        assertEquals("Review by You: overturned. You1 is not out", decided.reviews().verdict());
    }

    @Test
    void theCaptainAcceptsADecisionThenSendsInTheNextBatter() {
        long id = start(you, them);
        appeals.add(lbw(true, true, 10));
        view(service.handle(client, id, at(id), new MatchCommand.NextOver()));

        InningsView accepted = view(service.handle(client, id, at(id), new MatchCommand.CaptainDecides()));
        assertEquals(1, accepted.wickets());
        assertEquals(2, accepted.reviews().battingReviews(), "a doubtful decision isn't reviewed");
        assertFalse(accepted.batterChoices().isEmpty(), "the batter is chosen as a separate decision");

        InningsView sentIn = view(service.handle(client, id, at(id), new MatchCommand.CaptainDecides()));
        assertEquals(1, sentIn.oversBowled(), "the rest of the over is bowled");
        assertTrue(sentIn.batterChoices().isEmpty());
        assertTrue(sentIn.scorecard().batters().stream().anyMatch(b -> b.name().equals("You3")),
                "the next in the order goes in");
        assertEquals("There's no decision waiting", refusal(service.handle(client, id, at(id), new MatchCommand.CaptainDecides())));
    }

    @Test
    void theCaptainReviewsTheLastWicketHoweverSureTheBattersAre() {
        long id = start(you, them);
        for (int i = 0; i < 10; i++) {
            appeals.add(lbw(true, true, 10));
        }
        MatchService.Reply reply = service.handle(client, id, at(id), new MatchCommand.NextOver());
        while (reply instanceof MatchService.Reply.InPlay) {
            MatchService.Reply decided = service.handle(client, id, at(id), new MatchCommand.CaptainDecides());
            reply = decided instanceof MatchService.Reply.Refused ? service.handle(client, id, at(id), new MatchCommand.NextOver()) : decided;
        }

        assertInstanceOf(MatchService.Reply.InningsComplete.class, reply);
        Innings innings = matchRepository.getMatch(client, id).getLatestInnings();
        assertEquals(10, innings.getWickets());
        assertEquals(1, innings.reviewsLeft(Appeal.Side.BATTING), "only the last wicket was reviewed");
    }

    @Test
    void theCaptainReviewsForTheFieldingUser() {
        long id = start(them, you);
        appeals.add(lbw(false, true, 65));
        view(service.handle(client, id, at(id), new MatchCommand.Bowl("You5")));

        InningsView decided = view(service.handle(client, id, at(id), new MatchCommand.CaptainDecides()));

        assertEquals(1, decided.wickets());
        assertEquals(1, decided.oversBowled(), "the computer's batter comes in and the over is finished");
        assertTrue(decided.reviews().verdict().startsWith("Review by You: overturned. Them1 is out, lbw b You5"));
    }

    @Test
    void theCaptainHasNothingToDecideWithoutAStoppedOver() {
        long id = start(you, them);
        assertEquals("There's no decision waiting", refusal(service.handle(client, id, at(id), new MatchCommand.CaptainDecides())));
        long bowling = start(them, you);
        assertEquals("There's no decision waiting", refusal(service.handle(client, bowling, at(bowling), new MatchCommand.CaptainDecides())));
    }

    @Test
    void theCaptainWontDecideForAPageThatIsOutOfDate() {
        long id = start(you, them);
        Position before = at(id);
        appeals.add(lbw(true, true, 10));
        view(service.handle(client, id, before, new MatchCommand.NextOver()));

        assertEquals(MatchService.PLAYED_ELSEWHERE, refusal(service.handle(client, id, before, new MatchCommand.CaptainDecides())));
        assertNotNull(view(service.handle(client, id, null, new MatchCommand.State())).reviews().decision(), "the decision is still waiting");
    }

    @Test
    void theCaptainCanBeAskedOverStomp() {
        long id = start(you, them);
        appeals.add(lbw(true, true, 10));
        view(service.handle(client, id, at(id), new MatchCommand.NextOver()));
        SimpMessageHeaderAccessor headers = SimpMessageHeaderAccessor.create();
        headers.setSessionAttributes(new HashMap<>(Map.of(ClientSession.CLIENT_ID_ATTRIBUTE, client)));
        MatchAction action = new MatchAction();
        action.matchId = id;
        action.position = at(id);

        MatchState state = new MatchStateController(service).captain(action, headers);

        assertNull(state.error());
        assertTrue(state.needsBatter());
    }

    @Test
    void anOverturnedNotOutByTheComputerIsCommentatedAsAWicket() {
        long id = start(you, them);
        appeals.add(lbw(false, true, 90));

        InningsView bowled = view(service.handle(client, id, at(id), new MatchCommand.NextOver()));

        assertTrue(line(bowled, 1).text().endsWith("Given not out, but overturned on review. A golden duck for You1"));
        assertEquals(List.of(CommentaryLine.Kind.WICKET, CommentaryLine.Kind.REVIEW),
                line(bowled, 1).callouts().stream().map(CommentaryLine.Callout::kind).toList());
    }

    private static final MomentThreshold EVERY = MomentThreshold.EVERY_WICKET_AND_SIX;

    /** What the page is told of a ball's moment: its kind, and whether it came with a script to play. */
    private static String moment(InningsView view, int delivery) {
        MatchState.Moment moment = view.balls().get(delivery - 1).moment();
        return moment == null ? "none" : moment.kind() + (moment.script() == null ? "" : " scripted");
    }

    @Test
    void aBatterGivenOutIsNotPlayedUntilTheAppealIsSettled() {
        long id = start(you, them);
        appeals.add(lbw(true, false, 95));

        InningsView waiting = view(service.handle(client, id, at(id), new MatchCommand.NextOver(), EVERY));

        assertNotNull(waiting.reviews().decision());
        assertEquals("WICKET", moment(waiting, 1), "a review may yet take the dismissal back");
        assertEquals("WICKET", moment(view(service.handle(client, id, null, new MatchCommand.State(), EVERY)), 1),
                "even to a page that has shown nothing");
    }

    @Test
    void theUsersReviewIsSentToBePlayedThoughItsBallHasBeenShown() {
        long id = start(you, them);
        appeals.add(lbw(true, false, 95));
        service.handle(client, id, at(id), new MatchCommand.NextOver(), EVERY);
        Position shown = at(id);

        InningsView decided = view(service.handle(client, id, shown, new MatchCommand.Review(true), EVERY));

        assertEquals("REVIEW scripted", moment(decided, 1));
        assertEquals(6, decided.balls().size(), "the over went on, as the batter was reprieved");
        assertEquals("REVIEW", moment(view(service.handle(client, id, at(id), new MatchCommand.State(), EVERY)), 1),
                "and it's sent the once");
    }

    @Test
    void aReviewIsABigMoment() {
        long id = start(you, them);
        appeals.add(lbw(true, true, 20));
        service.handle(client, id, at(id), new MatchCommand.NextOver(), MomentThreshold.BIG_MOMENTS);

        InningsView decided = view(service.handle(client, id, at(id), new MatchCommand.Review(true),
                MomentThreshold.BIG_MOMENTS));

        assertEquals("REVIEW scripted", moment(decided, 1));
        assertNotNull(decided.wicket(), "the decision stood, so play waits for the next batter");
    }

    @Test
    void aDecisionLeftToStandIsPlayedAsTheWicketItIs() {
        long id = start(you, them);
        appeals.add(lbw(true, true, 20));
        service.handle(client, id, at(id), new MatchCommand.NextOver(), EVERY);

        InningsView accepted = view(service.handle(client, id, at(id), new MatchCommand.Review(false), EVERY));

        assertEquals("WICKET scripted", moment(accepted, 1));
        assertEquals("WICKET", moment(view(service.handle(client, id, at(id), new MatchCommand.NextBatter("You3", null),
                EVERY)), 1), "the next request finds it shown");
    }

    @Test
    void theFieldingUsersReviewIsSentToBePlayed() {
        long id = start(them, you);
        appeals.add(behind(false, true, 90));
        InningsView waiting = view(service.handle(client, id, at(id), new MatchCommand.Bowl("You11"), EVERY));
        assertEquals("none", moment(waiting, 1), "a not out is no moment until it's reviewed");

        InningsView decided = view(service.handle(client, id, at(id), new MatchCommand.Review(true), EVERY));

        assertEquals("REVIEW scripted", moment(decided, 1));
    }

    @Test
    void aNotOutLeftToStandIsStillNoMoment() {
        long id = start(them, you);
        appeals.add(behind(false, true, 90));
        service.handle(client, id, at(id), new MatchCommand.Bowl("You11"), EVERY);

        InningsView accepted = view(service.handle(client, id, at(id), new MatchCommand.Review(false), EVERY));

        assertEquals("none", moment(accepted, 1));
    }

    @Test
    void theCaptainsReviewIsSentToBePlayedToo() {
        long id = start(you, them);
        appeals.add(behind(true, false, 95));
        service.handle(client, id, at(id), new MatchCommand.NextOver(), EVERY);

        InningsView decided = view(service.handle(client, id, at(id), new MatchCommand.CaptainDecides(), EVERY));

        assertEquals("Review by You: overturned. You1 is not out", decided.reviews().verdict());
        assertEquals("REVIEW scripted", moment(decided, 1));
    }

    @Test
    void aRequestThatSettlesNothingSendsNoScriptAgain() {
        long id = start(you, them);
        appeals.add(lbw(true, true, 20));
        service.handle(client, id, at(id), new MatchCommand.NextOver(), EVERY);
        service.handle(client, id, at(id), new MatchCommand.Review(false), EVERY);

        InningsView same = view(service.handle(client, id, at(id),
                new MatchCommand.SetAggression("You2", BattingAggression.ATTACK), EVERY));

        assertEquals("WICKET", moment(same, 1), "play is waiting for a batter, not on an appeal");
    }

    @Test
    void aPageThatDoesNotSayWhereItIsCannotSettleAnAppeal() {
        long id = start(you, them);
        appeals.add(lbw(true, false, 95));
        service.handle(client, id, at(id), new MatchCommand.NextOver(), EVERY);

        assertEquals(MatchService.PLAYED_ELSEWHERE,
                refusal(service.handle(client, id, null, new MatchCommand.Review(true), EVERY)));
        assertNotNull(view(service.handle(client, id, at(id), new MatchCommand.State(), EVERY)).reviews().decision());
    }

    @Test
    void aPageThatWantsNoMomentsIsSentNoReview() {
        long id = start(you, them);
        appeals.add(lbw(true, false, 95));
        service.handle(client, id, at(id), new MatchCommand.NextOver(), MomentThreshold.OFF);

        InningsView decided = view(service.handle(client, id, at(id), new MatchCommand.Review(true),
                MomentThreshold.OFF));

        assertEquals("REVIEW", moment(decided, 1));
    }
}
