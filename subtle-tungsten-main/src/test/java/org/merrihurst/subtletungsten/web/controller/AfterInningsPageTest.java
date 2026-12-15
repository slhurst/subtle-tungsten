package org.merrihurst.subtletungsten.web.controller;

import com.google.common.collect.ImmutableList;
import com.samskivert.mustache.Mustache;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class AfterInningsPageTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);

    private static Team team(String name, long id) {
        return new Team(IntStream.rangeClosed(1, 11)
                .mapToObj(i -> new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50), i == 1))
                .collect(ImmutableList.toImmutableList()), name, id);
    }

    private Match match(MatchType type, Innings... innings) {
        return new Match(1, ImmutableList.copyOf(innings), you, them, type);
    }

    /**
     * A page with nothing but the headline, whose model is the headline's.
     */
    private record Holder(PageModel.Part headline) {
    }

    @Test
    void aFourthInningsSaysWhatItWasChasing() {
        Match match = match(MatchType.TEST,
                innings(you, them, 300), innings(them, you, 200), innings(you, them, 150), innings(them, you, 120));
        List<String> leads = MainController.scorecardsWithLeads(match.inningses(), true).stream()
                .map(Scorecard::lead).toList();
        assertEquals(List.of("", "You lead by 100", "You lead by 250", "Target 251"), leads);
    }

    private static Innings innings(Team batting, Team bowling, int runs) {
        return InningsFixtures.innings(batting, bowling, MatchType.TEST).runs(runs).wickets(10).overs(90).build();
    }

    private static Map<String, Object> breakPage(Match match) {
        return new HashMap<>(PageModel.of(new Holder(AfterInningsPage.breakOf(match,
                MainController.scorecardsWithLeads(match.inningses(), false)))));
    }

    private static Map<String, Object> resultPage(Match match) {
        return new HashMap<>(PageModel.of(new Holder(AfterInningsPage.result(match, match.result(),
                MainController.scorecardsWithLeads(match.inningses(), false)))));
    }

    /**
     * @return the result page as it renders, which it must do without the values only a win has
     */
    private static String render(Match match) {
        return render(match, false, true);
    }

    private static String render(Match match, boolean careerMatch, boolean singleMatch) {
        Map<String, Object> model = resultPage(match);
        model.put("careerMatch", careerMatch);
        model.put("singleMatch", singleMatch);
        model.put("matchId", 1L);
        model.put("innings", MainController.scorecardsWithLeads(match.inningses(), false));
        Mustache.Compiler compiler = Mustache.compiler().withLoader(AfterInningsPageTest::template);
        return compiler.loadTemplate("endMatch").execute(model);
    }

    private static Reader template(String name) {
        InputStream in = Objects.requireNonNull(
                AfterInningsPageTest.class.getResourceAsStream("/templates/" + name + ".mustache"), name);
        return new InputStreamReader(in, StandardCharsets.UTF_8);
    }

    private static Innings twenty(Team batting, Team bowling, int runs, int wickets) {
        return InningsFixtures.innings(batting, bowling, MatchType.TWENTY_OVER).runs(runs).wickets(wickets).overs(20)
                .build();
    }

    private static Innings declared(Team batting, Team bowling) {
        return InningsFixtures.innings(batting, bowling, MatchType.TEST).runs(100).wickets(2).overs(120).declared()
                .build();
    }

    @Test
    void aCareerMatchEndsWithOnlyTheWayBackToTheHub() {
        String page = render(match(MatchType.TWENTY_OVER, twenty(you, them, 159, 6), twenty(them, you, 100, 10)),
                true, true);
        assertTrue(page.contains("id=\"backToCareer\"") && page.contains("action=\"/career/afterMatch\""), page);
        assertFalse(page.contains("New match"), "a career's next match is its next fixture");
        assertFalse(page.contains("Back to main menu"));
    }

    @Test
    void aFriendlyEndsWithAnotherOrTheMenu() {
        String page = render(match(MatchType.TWENTY_OVER, twenty(you, them, 159, 6), twenty(them, you, 100, 10)));
        assertTrue(page.contains("New match") && page.contains("Back to main menu"), page);
        assertFalse(page.contains("backToCareer"));
    }

    @Test
    void withoutSingleMatchesAnotherIsNotOffered() {
        String page = render(match(MatchType.TWENTY_OVER, twenty(you, them, 159, 6), twenty(them, you, 100, 10)),
                false, false);
        assertFalse(page.contains("id=\"endMatch\""), "there's no page to start one on");
        assertTrue(page.contains("btn btn-primary btn-lg px-4\" href=\"/\">Back to main menu"), page);
    }

    @Test
    void theBreakBeforeAChaseShowsTheTarget() {
        Map<String, Object> model = breakPage(match(MatchType.TWENTY_OVER, twenty(you, them, 159, 6)));
        assertEquals("159/6", model.get("latestScore"));
        assertEquals(new AfterInningsPage.Target(160, 20, "8.00"), model.get("target"));
        assertEquals(true, model.get("anyBatters"));
        assertEquals(true, model.get("anyBowlers"));
    }

    @Test
    void thereIsNoTargetUntilTheLastInningsIsNext() {
        Map<String, Object> model = breakPage(match(MatchType.TEST,
                InningsFixtures.innings(you, them, MatchType.TEST).runs(300).wickets(10).build()));
        assertNull(model.get("target"));
        assertEquals("300", model.get("latestScore"), "all out needs no wickets");
    }

    @Test
    void aTestChaseHasTheOversLeftInTheMatch() {
        Match match = match(MatchType.TEST, declared(you, them), declared(them, you), declared(you, them));
        AfterInningsPage.Target target = (AfterInningsPage.Target) breakPage(match).get("target");
        assertEquals(101, target.runs());
        assertEquals(match.maxOversForNextInnings(), target.overs());
    }

    @Test
    void aChaseAfterAFollowOnIsByTheSideThatBattedFirst() {
        Map<String, Object> model = breakPage(match(MatchType.TEST,
                declared(them, you), declared(you, them),
                InningsFixtures.innings(you, them, MatchType.TEST).runs(50).wickets(10).overs(30).build()));
        // They scored 100; you followed on and now lead by 50
        assertEquals(51, ((AfterInningsPage.Target) model.get("target")).runs());
    }

    @Test
    void aWinListsTheSidesInTheOrderTheyBatted() {
        Map<String, Object> model = resultPage(match(MatchType.TWENTY_OVER,
                twenty(them, you, 120, 10), twenty(you, them, 121, 3)));
        assertEquals("You won by 7 wickets!", model.get("headline"));
        assertEquals(true, model.get("won"));
        assertEquals(List.of(new AfterInningsPage.TeamScore("Them", "120", false),
                new AfterInningsPage.TeamScore("You", "121/3", true)), model.get("teamScores"));
    }

    @Test
    void aDecidedMatchShowsNoLeadAfterTheLastInnings() {
        Match match = match(MatchType.TEST, declared(you, them), declared(them, you), declared(you, them));
        assertEquals("You lead by 100", MainController.scorecardsWithLeads(match.inningses(), false).getLast().lead());
        List<Scorecard> decided = MainController.scorecardsWithLeads(match.inningses(), true);
        assertEquals("", decided.getLast().lead());
        assertEquals("Scores are level", decided.get(1).lead(), "earlier innings keep theirs");
    }

    @Test
    void aDefeatSaysSo() {
        Map<String, Object> model = resultPage(match(MatchType.TWENTY_OVER,
                twenty(you, them, 120, 10), twenty(them, you, 121, 3)));
        assertEquals(false, model.get("won"));
        assertTrue(model.get("headline").toString().endsWith("."), "a defeat isn't cheered");
        assertEquals("Your side was beaten.", model.get("detail"));
    }

    @Test
    void aTieHasNoWinner() {
        Match match = match(MatchType.TWENTY_OVER, twenty(you, them, 120, 8), twenty(them, you, 120, 9));
        Map<String, Object> model = resultPage(match);
        assertTrue(render(match).contains("It&#39;s a tie!"));
        assertFalse(render(match).contains(">winner</span>"));
        assertEquals("It's a tie!", model.get("headline"));
        assertNull(model.get("won"));
    }

    @Test
    void aDrawSaysTimeRanOut() {
        Match match = match(MatchType.TEST,
                declared(you, them), declared(them, you), declared(you, them), declared(them, you));
        Map<String, Object> model = resultPage(match);
        assertTrue(render(match).contains("Match drawn"));
        assertEquals("Match drawn", model.get("headline"));
        assertEquals("Time ran out after 5 days.", model.get("detail"));
        assertEquals(new AfterInningsPage.TeamScore("You", "100/2 dec & 100/2 dec", false),
                ((List<?>) model.get("teamScores")).getFirst());
    }
}
