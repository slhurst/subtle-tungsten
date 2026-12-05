package org.merrihurst.subtletungsten.match;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class InningsViewTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50), i == 1));
        }
        return new Team(players.build(), name, id);
    }

    private static Innings innings(Team batting, Team bowling) {
        return new Innings(bowling, batting, overs -> false, MatchType.TEST);
    }

    /**
     * @param complete whether the side declares on that score, or is still batting
     */
    private static Innings innings(Team batting, Team bowling, int runs, boolean complete) {
        InningsFixtures.Builder innings = InningsFixtures.innings(batting, bowling, MatchType.TEST).runs(runs);
        return complete ? innings.declared().build() : innings.inProgress().build();
    }

    private Match match(Innings... inningses) {
        return new Match(1, ImmutableList.copyOf(inningses), you, them, MatchType.TEST);
    }

    private static BallResult ball(int runs, Player batter) {
        return new BallResult(runs, false, batter, null);
    }

    @Test
    void noWarningWhenLevelOrAhead() {
        assertNull(InningsView.declareWarning(match(innings(you, them, 120, false))),
                "nobody has a lead in the first innings of the match");
        assertNull(InningsView.declareWarning(match(innings(them, you, 300, true), innings(you, them, 300, false))));
        assertNull(InningsView.declareWarning(match(innings(them, you, 300, true), innings(you, them, 301, false))));
    }

    @Test
    void behindOnFirstInningsHandsTheOtherSideALead() {
        String warning = InningsView.declareWarning(match(innings(them, you, 300, true), innings(you, them, 299, false)));
        assertEquals("You're 1 run behind on first innings. If you declare now, Them will start their second innings 1 run ahead.",
                warning);
    }

    @Test
    void farEnoughBehindOnFirstInningsRisksTheFollowOn() {
        assertEquals("You're 200 runs behind on first innings. If you declare now, Them can make you follow on.",
                InningsView.declareWarning(match(innings(them, you, 400, true), innings(you, them, 200, false))));
        assertEquals("You're 199 runs behind on first innings. If you declare now, Them will start their second innings 199 runs ahead.",
                InningsView.declareWarning(match(innings(them, you, 400, true), innings(you, them, 201, false))));
    }

    @Test
    void declaringBehindWhileFollowingOnLosesByAnInnings() {
        String warning = InningsView.declareWarning(match(
                innings(them, you, 400, true), innings(you, them, 150, true), innings(you, them, 100, false)));
        assertEquals("You're 150 runs behind. Declaring now loses the match: Them win by an innings and 150 runs.", warning);
    }

    @Test
    void behindInTheSecondInningsLosesByAnInnings() {
        String warning = InningsView.declareWarning(match(
                innings(you, them, 200, true), innings(them, you, 400, true), innings(you, them, 150, false)));
        assertEquals("You're 50 runs behind. Declaring now loses the match: Them win by an innings and 50 runs.", warning);
    }

    @Test
    void countsEachBattersRunsIncludingAnOverStoppedPartWay() {
        Innings innings = innings(you, them);
        Player first = you.players().get(0);
        Player second = you.players().get(1);
        Player bowler = them.players().get(10);
        innings.addOver(new Over(bowler, ImmutableList.of(ball(1, first), ball(4, second), ball(2, second), ball(1, second),
                ball(0, first), ball(1, first)), first, second));
        innings.setPartOver(new PartOver(them.players().get(9), ImmutableList.of(ball(3, first),
                new BallResult(0, true, second, WicketType.BOWLED)), null, first));
        assertEquals(5, InningsView.runsScored(innings, first), "1, 0 and 1, then 3 in the over stopped for a batter");
        assertEquals(7, InningsView.runsScored(innings, second));
        assertEquals(0, InningsView.runsScored(innings, you.players().get(10)), "batters yet to bat are on 0");
    }

    @Test
    void extrasAreShownInTheOverButArentTheBattersRuns() {
        Innings innings = innings(you, them);
        Player first = you.players().get(0);
        Player second = you.players().get(1);
        innings.addOver(new Over(them.players().get(10), ImmutableList.of(BallResult.extra(Extra.WIDE, 1, first),
                BallResult.extra(Extra.NO_BALL, 5, first), BallResult.extra(Extra.LEG_BYE, 1, first), ball(0, second),
                ball(0, second), ball(0, second), ball(0, second), ball(4, second)), second, first));
        InningsView view = InningsView.of(match(innings), new BasedOnPreviousSpellBowlerChooser());
        assertEquals(List.of("1wd", "5nb", "1lb", ".", ".", ".", ".", "4"), view.thisOver());
        assertEquals(4, InningsView.runsScored(innings, first), "only the four off the no-ball");
        assertEquals(11, view.runs());
        assertEquals(new Scorecard.Extras(3, "lb 1, w 1, nb 1"), view.toMatchState().scorecard().extras());
    }

    @Test
    void aWicketThatStopsTheOverOffersTheBattersStillToCome() {
        Innings innings = innings(you, them);
        Player out = you.players().get(0);
        Player bowler = them.players().get(10);
        innings.setPartOver(new PartOver(bowler, ImmutableList.of(ball(4, out), new BallResult(0, true, out, WicketType.BOWLED)),
                null, you.players().get(1)));
        InningsView view = InningsView.of(match(innings), new BasedOnPreviousSpellBowlerChooser());
        assertNull(view.striker());
        assertEquals(bowler, view.nextBowler(), "the bowler finishes the over");
        assertEquals(List.of("4", "W"), view.thisOver());

        MatchState state = view.toMatchState();
        assertTrue(state.needsBatter());
        assertNull(state.striker());
        assertEquals("You1 b Them11 4", state.wicket());
        assertEquals(9, state.batterChoices().size());
        assertEquals(new MatchState.Candidate("You3", "Right-handed"), state.batterChoices().getFirst());
        assertFalse(state.canDeclare(), "not mid-over");
        assertNull(state.declareWarning());
    }

    @Test
    void aRunOutCanLeaveTheNonStrikersEndEmpty() {
        Innings innings = innings(you, them);
        Player striker = you.players().get(0);
        Player nonStriker = you.players().get(1);
        Player bowler = them.players().get(10);
        // The non-striker is run out going for a second run, after the batters had crossed for the first
        innings.setPartOver(new PartOver(bowler, ImmutableList.of(BallResult.runOut(1, striker, true)
                .withNonStriker(nonStriker).withFielder(bowler)), striker, null));
        InningsView view = InningsView.of(match(innings), new BasedOnPreviousSpellBowlerChooser());
        assertEquals(List.of("1W"), view.thisOver(), "the completed run is shown with the wicket");

        MatchState state = view.toMatchState();
        assertTrue(state.needsBatter());
        assertEquals(striker.name(), state.striker());
        assertNull(state.nonStriker());
        assertEquals("You2 run out (Them11) 0", state.wicket());
        assertEquals(9, state.batterChoices().size(), "the non-striker out has batted");
    }

    @Test
    void whenTheUserIsBowlingTheyChooseFromEveryoneButTheKeeper() {
        Innings innings = innings(them, you);
        InningsView view = InningsView.of(match(innings), new BasedOnPreviousSpellBowlerChooser());
        assertFalse(view.playerBatting());
        assertNull(view.nextBowler());
        assertNull(view.defaultBowler(), "nobody has bowled from this end yet");
        assertEquals(10, view.bowlers().size());
        assertFalse(view.bowlers().contains(you.wicketkeeper()));
        assertNull(view.toMatchState().nextBowler());
    }

    @Test
    void aBowlerWhoHasBowledOutIsNotOfferedFirst() {
        Innings innings = new Innings(you, them, overs -> false, MatchType.TWENTY_OVER);
        Player first = them.players().get(0);
        Player second = them.players().get(1);
        for (int i = 0; i < 8; i++) {
            Player bowler = you.players().get(i % 2 == 0 ? 10 : 9);
            innings.addOver(new Over(bowler, ImmutableList.of(ball(0, first), ball(0, first), ball(0, first),
                    ball(0, first), ball(0, first), ball(0, first)), second, first));
            Player twoOversAgo = innings.bowlerTwoOversAgo();
            InningsView view = InningsView.of(new Match(1, ImmutableList.of(innings), you, them, MatchType.TWENTY_OVER),
                    new BasedOnPreviousSpellBowlerChooser());
            // The eighth over is the first bowler's fourth, which is all they get in a T20
            assertEquals(i < 7 ? twoOversAgo : null, view.defaultBowler(), "after " + (i + 1) + " overs");
        }
    }

    @Test
    void theReplyCarriesTheRequiredRateWhileChasing() {
        Match match = new Match(1, ImmutableList.of(
                InningsFixtures.innings(you, them, MatchType.TWENTY_OVER).runs(150).wickets(6).build(),
                InningsFixtures.innings(them, you, MatchType.TWENTY_OVER).runs(50).wickets(1).overs(10).inProgress().build()),
                you, them, MatchType.TWENTY_OVER);
        // 101 needed from the 10 overs left: 10.10 an over
        MatchState state = InningsView.of(match, new BasedOnPreviousSpellBowlerChooser()).toMatchState();
        assertEquals("10.10", state.requiredRunRate());

        JsonNode json = JsonMapper.builder().build().valueToTree(state);
        assertEquals("10.10", json.get("requiredRunRate").asString());
    }

    /** The keys app.js reads from each reply. Their order doesn't matter, but they must all be there */
    @Test
    void theReplyHasEveryKeyThePageReads() {
        Innings innings = innings(you, them);
        JsonNode json = JsonMapper.builder().build()
                .valueToTree(InningsView.of(match(innings), new BasedOnPreviousSpellBowlerChooser()).toMatchState());
        Set<String> keys = new HashSet<>(json.propertyNames());
        assertTrue(keys.containsAll(Set.of("batterChoices", "canDeclare", "day", "declareWarning", "defaultBowler", "error",
                "inningsComplete", "intervalTitle", "matchId", "needsBatter", "nextBowler", "nextBowlerType", "nextBreak",
                "nonStriker", "nonStrikerAggression", "nonStrikerHand", "nonStrikerScore", "overs", "resumeLabel", "runs",
                "scorecard", "striker", "strikerAggression", "strikerHand", "strikerScore", "summary", "thisOver", "wicket",
                "wickets")), keys::toString);
    }
}
