package org.merrihurst.subtletungsten.match;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.api.dto.toclient.CommentaryLine;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.api.dto.toclient.ReviewState;
import org.merrihurst.subtletungsten.api.dto.toserver.ReviewDecision;
import org.merrihurst.subtletungsten.engine.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.engine.Fielding;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.SituationalBattingApproachChooser;
import org.merrihurst.subtletungsten.engine.Umpiring;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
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

    private final MatchSaver saver = MatchServiceTest.unsaved();

    private final MatchService service = new MatchService(matchRepository,
            new InningsCalculator(new OverCalculator(d -> new BallResult(0, false, d.batter(), null),
                    Fielding.seeded(new SplittableRandom(1)), umpiring)),
            new BasedOnPreviousSpellBowlerChooser(), new SituationalBattingApproachChooser(), coin, saver);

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
        service.toss(client, id, Toss.Coin.HEADS);
        service.startInnings(client, id, batting.id(), bowling.id());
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

        InningsView waiting = view(service.nextOver(client, id, at(id)));

        ReviewState reviews = waiting.reviews();
        assertEquals("You1 is given out: c Them1 b " + waiting.nextBowler().name(), reviews.decision());
        assertEquals("You1 is certain the umpire has it wrong", reviews.feeling());
        assertEquals(2, reviews.battingReviews());
        assertNull(reviews.verdict());
        assertTrue(waiting.batterChoices().isEmpty(), "nobody is chosen until it's decided");
        assertNull(waiting.wicket());
        assertFalse(waiting.toMatchState().needsBatter());
        assertEquals("Please decide whether to review first", refusal(service.nextOver(client, id, at(id))));
        assertEquals("Please say whether to review", refusal(service.review(client, id, at(id), null)));

        InningsView decided = view(service.review(client, id, at(id), true));

        assertEquals(0, decided.wickets());
        assertEquals(1, decided.oversBowled());
        assertNull(decided.reviews().decision());
        assertEquals("Review by You: overturned. You1 is not out", decided.reviews().verdict());
        assertTrue(line(decided, 1).text().endsWith("no run, given out a catch behind, but overturned on review"));
        assertEquals(CommentaryLine.Kind.REVIEW, line(decided, 1).callouts().getFirst().kind());
        assertEquals("There's nothing to review at the moment",
                refusal(service.review(client, id, at(id), true)));
    }

    @Test
    void anUpheldDecisionCostsAReviewAndLeavesABatterToChoose() {
        long id = start(you, them);
        appeals.add(lbw(true, true, 50));
        InningsView waiting = view(service.nextOver(client, id, at(id)));
        assertEquals("You1 isn't sure", waiting.reviews().feeling());

        InningsView decided = view(service.review(client, id, at(id), true));

        assertEquals(1, decided.wickets());
        assertFalse(decided.batterChoices().isEmpty());
        assertEquals(1, decided.reviews().battingReviews());
        assertTrue(decided.reviews().verdict().startsWith("Review by You: the decision stands. You1 is out, lbw b "));
        assertTrue(line(decided, 1).text().endsWith("Reviewed, and the decision stands"));

        // The rest of the over can stop for another
        appeals.add(lbw(true, false, 10));
        InningsView again = view(service.nextBatter(client, id, at(id), "You3", null));
        assertEquals("You3 thinks the umpire has it right", again.reviews().feeling());
    }

    @Test
    void theFieldingUserReviewsANotOutOverStomp() {
        long id = start(them, you);
        appeals.add(lbw(false, true, 65));
        InningsView waiting = view(service.bowl(client, id, at(id), "You5"));
        assertEquals("Not out! The umpire turns down the appeal for lbw against Them1, bowled by You5",
                waiting.reviews().decision());
        assertEquals("You5 thinks the umpire has it wrong", waiting.reviews().feeling());
        assertTrue(line(waiting, 1).text().endsWith("no run, a big appeal for lbw turned down"));
        assertEquals("Please decide whether to review first",
                refusal(service.bowl(client, id, at(id), "You6")));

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

        InningsView waiting = view(service.bowl(client, id, at(id), "You5"));

        assertEquals("You1 is certain the umpire has it wrong", waiting.reviews().feeling());
        InningsView accepted = view(service.review(client, id, at(id), false));
        assertNull(accepted.reviews().verdict());
        assertTrue(line(accepted, 1).text().endsWith("no run, a big appeal for a catch behind turned down"));
    }

    @Test
    void theComputersReviewsAreReported() {
        long id = start(them, you);
        appeals.add(lbw(true, false, 90));
        appeals.add(lbw(true, true, 90));

        InningsView bowled = view(service.bowl(client, id, at(id), "You5"));

        assertEquals(1, bowled.wickets());
        assertEquals(1, bowled.reviews().battingReviews());
        assertTrue(bowled.reviews().verdict().startsWith("Review by Them: the decision stands"));
    }

    @Test
    void anOverturnedNotOutByTheComputerIsCommentatedAsAWicket() {
        long id = start(you, them);
        appeals.add(lbw(false, true, 90));

        InningsView bowled = view(service.nextOver(client, id, at(id)));

        assertTrue(line(bowled, 1).text().endsWith("Given not out, but overturned on review"));
        assertEquals(List.of(CommentaryLine.Kind.WICKET, CommentaryLine.Kind.REVIEW),
                line(bowled, 1).callouts().stream().map(CommentaryLine.Callout::kind).toList());
    }
}
