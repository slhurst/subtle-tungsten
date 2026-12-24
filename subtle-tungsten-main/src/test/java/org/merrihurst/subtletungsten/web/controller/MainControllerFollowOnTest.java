package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.model.Toss;
import com.samskivert.mustache.Mustache;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.model.BreakInPlay;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.match.CoinToss;
import org.merrihurst.subtletungsten.match.MatchSaver;
import org.merrihurst.subtletungsten.match.Highlights;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.match.MatchSetup;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.web.ClientSession;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The pages shown after a Test innings: between innings the follow-on is offered to the user's side, or the computer is
 * said to have enforced it or batted again, and a drawn match still shows who led.
 */
class MainControllerFollowOnTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);
    private final UUID client = UUID.randomUUID();
    private final MatchRepository matchRepository = new MatchRepository(MatchStore.NONE);
    private final MatchService service = new MatchService(matchRepository, new InningsCalculator(new OverCalculator(
            d -> new BallResult(0, false, d.batter(), null))),
            new RulebookCaptain(), new MatchSaver(MatchStore.NONE, 1, Runnable::run));
    private final MainController controller = new MainController(new ClientSession(), null, service,
            new MatchSetup(service, matchRepository, new CoinToss()), new Highlights(service), null, null, null, null);

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name, (i, b) -> b.keeper(i == 1));
    }

    private Map<String, Object> afterFirstInningses(Team first, int firstRuns, int secondRuns) {
        long id = matchRepository.createMatch(client, you, them, MatchType.TEST).id();
        Team second = first.equals(you) ? them : you;
        matchRepository.update(client, id, match -> match
                .withInnings(InningsFixtures.innings(first, second, MatchType.TEST).runs(firstRuns).wickets(10).build())
                .withInnings(InningsFixtures.innings(second, first, MatchType.TEST).runs(secondRuns).wickets(10).build()));
        Map<String, Object> model = new HashMap<>();
        assertEquals("betweenInnings", controller.afterInnings(id, client, false, model).getViewName());
        return model;
    }

    @Test
    void aDrawnMatchKeepsTheLeadAfterItsLastInnings() {
        long id = matchRepository.createMatch(client, you, them, MatchType.TEST).id();
        matchRepository.update(client, id, match -> match.withInnings(declared(you, them, 100))
                .withInnings(declared(them, you, 100)).withInnings(declared(you, them, 100))
                .withInnings(declared(them, you, 60)));
        Map<String, Object> model = new HashMap<>();
        assertEquals("endMatch", controller.afterInnings(id, client, false, model).getViewName());
        assertEquals("Target 101. You lead by 40", ((List<?>) model.get("innings")).stream()
                .map(card -> ((Scorecard) card).lead()).reduce((_, last) -> last).orElseThrow());
    }

    private static Innings declared(Team batting, Team bowling, int runs) {
        return InningsFixtures.innings(batting, bowling, MatchType.TEST).runs(runs).wickets(2).overs(120).declared()
                .build();
    }

    @Test
    void usersSideIsOfferedTheFollowOn() {
        Map<String, Object> model = afterFirstInningses(you, 400, 200);
        assertEquals(true, model.get("followOnChoice"));
        assertEquals(1L, model.get("playerTeamId"));
        assertEquals(2L, model.get("oppositionTeamId"));
        assertEquals("You lead Them by 200. You can enforce the follow-on", model.get("summary"));
        assertEquals("Your captain would bat again: a lead of 200 could still leave a chase in the last innings.",
                model.get("followOnReason"));
    }

    @Test
    void usersSideChoosesARollerWhenItMayBatNext() {
        assertNotNull(afterFirstInningses(you, 400, 200).get("roller"), "it may bat again rather than enforce");
        assertNotNull(afterFirstInningses(them, 600, 200).get("roller"), "it's following on");
        assertNull(afterFirstInningses(them, 400, 200).get("roller"), "the computer's side bats again");
        assertNull(afterFirstInningses(them, 399, 200).get("roller"), "the computer's side bats");
        assertTrue(render(afterFirstInningses(you, 400, 200)).contains("Roller if you bat again"));
        assertTrue(render(afterFirstInningses(them, 600, 200)).contains("Roller before your innings"));
    }

    @Test
    void thePageOffersBothARollerAndForfeiting() {
        long id = matchRepository.createMatch(client, you, them, MatchType.TEST).id();
        matchRepository.update(client, id, match -> match.withInnings(declared(them, you, 300)));
        Map<String, Object> model = new HashMap<>();
        controller.afterInnings(id, client, false, model);
        String page = render(model);

        assertTrue(page.contains("id=\"rollerHEAVY\"") && page.contains("id=\"forfeit\""), page);
        // The roller isn't in the form that forfeits, so choosing one first makes no difference to it
        assertFalse(page.substring(page.indexOf("<form id=\"forfeitForm\"")).contains("name=\"roller\""));
    }

    @Test
    void computerEnforcesTheFollowOn() {
        Map<String, Object> model = afterFirstInningses(them, 600, 200);
        assertNull(model.get("followOnChoice"));
        assertEquals(1L, model.get("nextBattingTeamId"));
        assertEquals(2L, model.get("nextBowlingTeamId"));
        assertEquals("Them lead You by 400. Them enforce the follow-on", model.get("summary"));
        assertEquals("Their captain's thinking: a lead of 400 could win it without batting again.",
                model.get("followOnReason"));
    }

    @Test
    void computerSaysSoWhenItBatsAgain() {
        Map<String, Object> model = afterFirstInningses(them, 400, 200);
        assertNull(model.get("followOnChoice"));
        assertEquals(2L, model.get("nextBattingTeamId"));
        assertEquals(1L, model.get("nextBowlingTeamId"));
        assertEquals("Them lead You by 200. Them choose to bat again, not enforce the follow-on",
                model.get("summary"));
        assertEquals("Their captain's thinking: a lead of 200 could still leave a chase in the last innings.",
                model.get("followOnReason"));
    }

    @Test
    void sidesTakeTurnsWithoutAFollowOn() {
        Map<String, Object> model = afterFirstInningses(them, 399, 200);
        assertNull(model.get("followOnChoice"));
        assertEquals(2L, model.get("nextBattingTeamId"));
        assertEquals(1L, model.get("nextBowlingTeamId"));
        assertEquals("Them lead You by 199", model.get("summary"));
        assertNull(model.get("followOnReason"));
    }

    private long rainedOn(MatchType type, Stoppage stoppage) {
        return matchRepository.createMatch(client, you, them, type,
                MatchWeather.NEUTRAL.withStoppages(List.of(stoppage))).id();
    }

    @Test
    void theTossPageSaysRainHasDelayedTheStart() {
        TossPage.Page limited = TossPage.of(matchRepository.getMatch(client, rainedOn(MatchType.TWENTY_OVER,
                new Stoppage(Stoppage.Cause.RAIN, 0, 6))), false, null, false);
        assertEquals("Rain has delayed the start: each side has lost 6 overs.", limited.delay());
        assertEquals("One innings a side of 14 overs", limited.formatDetail());

        TossPage.Page test = TossPage.of(matchRepository.getMatch(client, rainedOn(MatchType.TEST,
                new Stoppage(Stoppage.Cause.RAIN, 0, 1))), false, null, false);
        assertEquals("Rain has delayed the start: the match has lost 1 over.", test.delay());
    }

    @Test
    void thePageBetweenInningsShowsAStoppage() {
        long id = rainedOn(MatchType.TEST, new Stoppage(Stoppage.Cause.RAIN, 100, 15));
        matchRepository.update(client, id, match -> match
                .withInnings(InningsFixtures.innings(you, them, MatchType.TEST).runs(300).wickets(10).overs(100).build()));
        Map<String, Object> model = new HashMap<>();

        controller.afterInnings(id, client, false, model);

        assertEquals("Rain stopped play", ((BreakInPlay) model.get("interval")).title());
        assertEquals("13 overs lost to rain.", model.get("breakDetail"));
    }

    @Test
    void aDrawSaysWhatTheWeatherCost() {
        long id = rainedOn(MatchType.TEST, new Stoppage(Stoppage.Cause.RAIN, 100, 350));
        matchRepository.update(client, id, match -> match
                .withInnings(InningsFixtures.innings(you, them, MatchType.TEST).runs(300).wickets(10).overs(100).build()));
        Map<String, Object> model = new HashMap<>();

        assertEquals("endMatch", controller.afterInnings(id, client, false, model).getViewName());
        assertEquals("Time ran out after 5 days. The weather cost 350 overs.", model.get("detail"));
    }

    @Test
    void theUsersSideIsOfferedToForfeitWithWhatItWouldDo() {
        String consequence = consequence(afterFirstInningses(you, 300, 250));
        assertTrue(consequence.matches("Them will need 51 to win, with at most \\d+ overs left in the match\\."), consequence);
        assertNull(afterFirstInningses(them, 300, 250).get("forfeit"), "Them bat next");
        assertNull(afterFirstInningses(you, 250, 300).get("forfeit"), "it would concede the match");
    }

    private static String consequence(Map<String, Object> model) {
        return ((AfterInningsPage.Forfeit) model.get("forfeit")).consequence();
    }

    private Map<String, Object> afterTheirFirst(int runs) {
        long id = matchRepository.createMatch(client, you, them, MatchType.TEST).id();
        matchRepository.update(client, id, match -> match.withInnings(
                InningsFixtures.innings(them, you, MatchType.TEST).runs(runs).wickets(10).build()));
        Map<String, Object> model = new HashMap<>();
        controller.afterInnings(id, client, false, model);
        return model;
    }

    @Test
    void forfeitingTheFirstInningsWarnsOfTheFollowOn() {
        assertEquals("Them will lead by 300, and can make your side follow on.", consequence(afterTheirFirst(300)));
        assertNull(afterFirstInningses(you, 400, 200).get("forfeit"), "enforcing the follow-on puts Them in next too");
        assertEquals("Them will bat again at once, leading by 150.", consequence(afterTheirFirst(150)));
    }

    @Test
    void forfeitingGoesBackToThePageBetweenInnings() {
        long id = matchRepository.createMatch(client, you, them, MatchType.TEST).id();
        MatchSetup setup = new MatchSetup(service, matchRepository, new CoinToss());
        setup.toss(client, id, Toss.Coin.HEADS);
        matchRepository.update(client, id, match -> match
                .withInnings(InningsFixtures.innings(you, them, MatchType.TEST).runs(300).wickets(10).build())
                .withInnings(InningsFixtures.innings(them, you, MatchType.TEST).runs(250).wickets(10).build()));
        setup.forfeit(client, id);
        Map<String, Object> model = new HashMap<>();

        assertEquals("betweenInnings", controller.afterInnings(id, client, false, model).getViewName());

        assertEquals("forfeited", model.get("latestScore"));
        assertNull(model.get("forfeit"));
        String page = render(model);
        assertTrue(page.contains("Innings forfeited"), page);
        assertFalse(page.contains("0/0"), page);
        assertFalse(page.contains("forfeitDialog"), page);
        assertEquals(51, ((AfterInningsPage.Target) model.get("target")).runs());
    }

    @Test
    void thePageAsksBeforeForfeiting() {
        String page = render(afterFirstInningses(you, 300, 250));
        assertTrue(page.contains("Innings end"), page);
        assertTrue(page.contains("Forfeit your next innings?"), page);
        assertTrue(page.contains("Them will need 51 to win"), page);
        assertFalse(render(afterFirstInningses(you, 250, 300)).contains("forfeit"), "it can't be forfeited");
    }

    /**
     * @return the page between innings as it renders
     */
    private static String render(Map<String, Object> model) {
        return Mustache.compiler().withLoader(name -> new InputStreamReader(Objects.requireNonNull(
                MainControllerFollowOnTest.class.getResourceAsStream("/templates/" + name + ".mustache"), name),
                StandardCharsets.UTF_8)).defaultValue("").loadTemplate("betweenInnings").execute(model);
    }

    @Test
    void thePageShowsTheReasonOnlyWhenThereIsAFollowOn() {
        String advised = render(afterFirstInningses(you, 400, 200));
        assertTrue(advised.contains("id=\"followOnReason\"") && advised.contains("Your captain would bat again: "),
                advised);
        assertTrue(advised.contains("id=\"enforceFollowOn\"") && advised.contains("id=\"batAgain\""));

        assertFalse(render(afterFirstInningses(them, 399, 200)).contains("followOnReason"));
    }
}
