package org.merrihurst.subtletungsten.web.controller;

import com.samskivert.mustache.Mustache;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.Highlight;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.match.CoinToss;
import org.merrihurst.subtletungsten.match.Highlights;
import org.merrihurst.subtletungsten.match.MatchPlayer;
import org.merrihurst.subtletungsten.match.MatchSaver;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.match.MatchSetup;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The end page's highlights: the panel it comes with, and what it asks for afterwards.
 */
class HighlightsControllerTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);
    private final MatchRepository matchRepository = new MatchRepository(MatchStore.NONE);
    /** Each side hits its first ball for six and loses a wicket to its second. After that only Them score. */
    private final int[] bowled = {0, 0};
    private final MatchService service = new MatchService(matchRepository, new InningsCalculator(new OverCalculator(
            d -> {
                boolean yours = d.batter().name().startsWith("You");
                int ball = bowled[yours ? 0 : 1]++;
                return ball == 1 ? new BallResult(0, true, d.batter(), WicketType.BOWLED)
                        : new BallResult(ball == 0 || !yours ? 6 : 0, false, d.batter(), null);
            })),
            new RulebookCaptain(), new MatchSaver(MatchStore.NONE, 1, Runnable::run));
    /**
     * The coin lands as the user calls it, so they bat first, and it never rains, as a shortened match would change
     * the balls a chase is told it has left.
     */
    private final MatchSetup setup = new MatchSetup(service, matchRepository, new CoinToss() {
        @Override
        public Toss.Coin flip() {
            return Toss.Coin.HEADS;
        }
    }, new RainForecast() {
        @Override
        public MatchWeather addTo(MatchWeather weather, MatchType type, TimeOfYear time, RandomGenerator random) {
            return weather;
        }
    });
    private final Highlights highlights = new Highlights(service);
    private final ClientSession clientSession = new ClientSession();
    private final HighlightsController controller = new HighlightsController(clientSession, highlights);
    private final MainController pages = new MainController(clientSession, null, service, setup, highlights, null, null, null, null);
    private final UUID client = UUID.randomUUID();

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name, (i, b) -> b.keeper(i == 1));
    }

    private static MockHttpServletRequest browser(UUID client) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/");
        request.setCookies(new Cookie(ClientSession.CLIENT_ID_COOKIE, client.toString()));
        return request;
    }

    private long tossed() {
        long id = setup.createMatch(client, you, them, MatchType.TWENTY_OVER).id();
        setup.toss(client, id, Toss.Coin.HEADS);
        return id;
    }

    /** A T20 that You lose by nine wickets: 6 for 1, passed with a six, a wicket and the winning six. */
    private long played() {
        long id = tossed();
        MatchPlayer.playOut(service, setup, client, id, MomentThreshold.OFF);
        return id;
    }

    private static HttpStatus refused(Supplier<?> request) {
        return HttpStatus.valueOf(assertThrows(ResponseStatusException.class, request::get).getStatusCode().value());
    }

    private static Reader template(String name) {
        InputStream in = Objects.requireNonNull(
                HighlightsControllerTest.class.getResourceAsStream("/templates/" + name + ".mustache"), name);
        return new InputStreamReader(in, StandardCharsets.UTF_8);
    }

    private String endPage(long id) {
        Map<String, Object> model = new HashMap<>();
        assertEquals("endMatch", pages.showAfterInnings(id, false, browser(client), new MockHttpServletResponse(), model)
                .getViewName());
        return Mustache.compiler().withLoader(HighlightsControllerTest::template).loadTemplate("endMatch")
                .execute(model);
    }

    @Test
    void theReelComesWithoutScriptsAndEachIsAskedForByItsBall() {
        long id = played();
        HighlightsController.Reel whole = controller.reel(id, "EVERY_WICKET_AND_SIX", null, null, null, null, browser(client),
                new MockHttpServletResponse());
        assertEquals(68, whole.stage().setting().ground().boundaryM(), "a match outside a career is at a plain ground");
        List<Highlight> reel = whole.highlights();
        assertEquals(List.of("SIX", "WICKET", "SIX", "WICKET", "RESULT"), reel.stream().map(h -> h.moment().kind()).toList());
        assertTrue(reel.stream().allMatch(h -> h.moment().script() == null));

        Highlight last = reel.getLast();
        Highlight scripted = controller.one(id, last.innings(), last.over(), last.delivery(), browser(client),
                new MockHttpServletResponse());
        assertNotNull(scripted.moment().script());
        assertEquals(last, scripted.withoutScript());
    }

    @Test
    void aSettingTheServerDoesNotKnowGetsTheDefaultReel() {
        long id = played();
        List<Highlight> standard = controller.reel(id, null, null, null, null, null, browser(client), new MockHttpServletResponse())
                .highlights();
        assertEquals(standard, controller.reel(id, "BIG_MOMENTS", null, null, null, null, browser(client), new MockHttpServletResponse())
                .highlights());
        assertEquals(standard, controller.reel(id, "everything", null, null, null, null, browser(client), new MockHttpServletResponse())
                .highlights());
        assertEquals(Highlights.FEWEST, standard.size(), "only the result is big, so the heaviest few are shown");
    }

    @Test
    void anotherBrowsersMatchIsNotFound() {
        long id = played();
        MockHttpServletRequest stranger = browser(UUID.randomUUID());
        assertEquals(HttpStatus.NOT_FOUND, refused(() -> controller.reel(id, null, null, null, null, null, stranger,
                new MockHttpServletResponse())));
        assertEquals(HttpStatus.NOT_FOUND, refused(() -> controller.one(id, 2, 1, 1, stranger,
                new MockHttpServletResponse())));
        assertEquals(HttpStatus.NOT_FOUND, refused(() -> controller.reel(id + 1, null, null, null, null, null, browser(client),
                new MockHttpServletResponse())));
    }

    @Test
    void aMatchStillBeingPlayedHasNoHighlights() {
        long id = tossed();
        assertEquals(HttpStatus.CONFLICT, refused(() -> controller.reel(id, null, null, null, null, null, browser(client),
                new MockHttpServletResponse())));
        assertEquals(HttpStatus.CONFLICT, refused(() -> controller.one(id, 1, 1, 1, browser(client),
                new MockHttpServletResponse())));
    }

    @Test
    void aBallThatIsNotAMomentIsNotFound() {
        long id = played();
        assertEquals(HttpStatus.NOT_FOUND, refused(() -> controller.one(id, 1, 1, 3, browser(client),
                new MockHttpServletResponse())));
    }

    @Test
    void theEndPageOffersTheReelInWords() {
        String page = endPage(played());
        assertTrue(page.contains("id=\"highlights\""));
        assertTrue(page.contains("data-setting=\"BIG_MOMENTS\""));
        assertTrue(page.contains("id=\"watchHighlights\""));
        assertTrue(page.contains("src=\"/highlights.js\""));
        assertTrue(page.contains("id=\"momentOverlay\""), "the reel plays on the innings page's stage");
        assertTrue(page.contains(" to Them1: WICKET! Them1 b You"));
        assertTrue(page.contains("data-innings=\"2\" data-over=\"1\" data-delivery=\"2\""));
        assertTrue(page.contains("data-scripted=\"true\""));
        assertTrue(page.contains(">Them 6/1</span>"), "a side of a T20 bats once, so its innings needs no number");
        assertTrue(page.contains("data-score-before=\"Them 6/1 (0.2 ov), need 1 run from 118 balls\""),
                "the score at the winning ball is told as it stood before it");
        assertTrue(page.contains("data-score-after=\"Them 12/1 (0.3 ov)\""));
    }

    @Test
    void theEndPageOffersAChoiceOfHighlights() {
        String page = endPage(played());
        assertTrue(page.contains("<option value=\"BIG_MOMENTS\" selected>Big moments</option>"));
        assertTrue(page.contains("<option value=\"EVERY_WICKET_AND_SIX\">Every wicket and six</option>"));
        assertFalse(page.contains("value=\"OFF\""), "a reel is only played when it's asked for");
        assertTrue(page.contains("<option value=\"ALL\" selected>Everything</option>"));
        assertTrue(page.contains("<option value=\"WICKETS\">Wickets and chances</option>"));
        assertTrue(page.contains("<option value=\"\" selected>Every innings</option>"));
        assertTrue(page.contains("<option value=\"1\">You</option>"));
        assertTrue(page.contains("<option value=\"2\">Them</option>"));
        assertTrue(page.contains("<option value=\"BIGGEST\">Only the biggest</option>"));
        assertTrue(page.contains("<option value=\"TURNING_POINTS\">Turning points and the result</option>"));
        assertTrue(page.contains("<option value=\"\" selected>Everyone</option>"));
        assertTrue(page.contains("<optgroup label=\"Them\">"));
        assertTrue(page.contains("<option value=\"Them1\">Them1</option>"), "who was bowled has a moment");
        assertTrue(page.contains("<option value=\"STANDARD\" selected>Up to 12</option>"));
        assertTrue(page.contains("<option value=\"LONG\">Up to 30</option>"));
    }

    @Test
    void theReelIsWhatTheUserChose() {
        long id = played();
        List<Highlight> wickets = controller.reel(id, "EVERY_WICKET_AND_SIX", "WICKETS", null, null, null, browser(client),
                new MockHttpServletResponse()).highlights();
        assertEquals(List.of("1:0.2", "2:0.2"), wickets.stream().map(h -> h.innings() + ":" + h.ball()).toList(),
                "only the wickets, though there are fewer of them than a reel would otherwise be padded to");
        List<Highlight> theirs = controller.reel(id, "EVERY_WICKET_AND_SIX", null, "2", null, null, browser(client),
                new MockHttpServletResponse()).highlights();
        assertTrue(theirs.stream().allMatch(h -> h.innings() == 2));
        assertEquals(List.of("SIX", "WICKET", "RESULT"), theirs.stream().map(h -> h.moment().kind()).toList());
        List<Highlight> them1 = controller.reel(id, "EVERY_WICKET_AND_SIX", null, null, "Them1", null, browser(client),
                new MockHttpServletResponse()).highlights();
        assertTrue(!them1.isEmpty() && them1.stream().allMatch(h -> h.batter().equals("Them1")
                || h.bowler().equals("Them1")));
        assertEquals(controller.reel(id, null, null, null, null, null, browser(client), new MockHttpServletResponse())
                .highlights(), controller.reel(id, null, "nonsense", "x", "", "huge", browser(client),
                new MockHttpServletResponse()).highlights(), "a choice the server can't read is the default");
    }

    @Test
    void theEndPageOfAMatchWithoutMomentsHasNoPanel() {
        assertNull(MainController.HighlightsPanel.of(new Highlights.Offer(List.of(), List.of()), null));
        Map<String, Object> model = new HashMap<>();
        pages.showAfterInnings(played(), false, browser(client), new MockHttpServletResponse(), model);
        model.remove("reel");
        String page = Mustache.compiler().withLoader(HighlightsControllerTest::template).loadTemplate("endMatch")
                .execute(model);
        assertFalse(page.contains("id=\"highlights\""));
        assertFalse(page.contains("highlights.js"));
        assertFalse(page.contains("momentOverlay"));
        assertTrue(page.contains("Scorecards"));
    }
}
