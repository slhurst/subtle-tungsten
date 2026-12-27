package org.merrihurst.subtletungsten.web;

import org.jooq.DSLContext;
import org.jooq.exception.DataAccessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchState;
import org.merrihurst.subtletungsten.api.dto.toserver.BatterAggression;
import org.merrihurst.subtletungsten.api.dto.toserver.FieldChoice;
import org.merrihurst.subtletungsten.api.dto.toserver.FieldKeeping;
import org.merrihurst.subtletungsten.api.dto.toserver.MatchAction;
import org.merrihurst.subtletungsten.api.dto.toserver.NextBatter;
import org.merrihurst.subtletungsten.api.dto.toserver.NextOver;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.match.CoinToss;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;
import org.merrihurst.subtletungsten.repository.PlayerRepository;
import org.merrihurst.subtletungsten.web.controller.SingleMatchMode;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import jakarta.websocket.ContainerProvider;
import jakarta.websocket.WebSocketContainer;
import java.io.IOException;
import java.lang.reflect.Type;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.random.RandomGenerator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.merrihurst.subtletungsten.jooq.Tables.PLAYER;

/**
 * Drives a match end to end against a running server, the way the browser pages do: HTML form posts over HTTP,
 * then bowling overs as STOMP messages over a WebSocket that sends the same cookies.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
// Single matches are only offered under their profile
@ActiveProfiles(SingleMatchMode.PROFILE)
class MatchFlowIntegrationTest {

    /**
     * The coin always lands heads, so a browser that calls heads wins the toss and can bat or bowl as the test needs.
     * It never rains, so the overs and breaks are the format's, unless a test asks for a washout.
     */
    @TestConfiguration
    static class HeadsEveryTime {
        @Bean
        @Primary
        RainForecast dry() {
            return new RainForecast() {
                @Override
                public MatchWeather addTo(MatchWeather weather, MatchType type, TimeOfYear time, RandomGenerator random) {
                    return washout ? weather.withStoppages(List.of(
                            new Stoppage(Stoppage.Cause.RAIN, 0, type.getMaxOvers()))) : weather;
                }
            };
        }

        @Bean
        @Primary
        CoinToss heads() {
            return new CoinToss() {
                @Override
                public Toss.Coin flip() {
                    return Toss.Coin.HEADS;
                }
            };
        }
    }

    private static volatile boolean washout;

    private static final Pattern BOWLER_OPTION = Pattern.compile("name=\"bowler\" value=\"([^\"]+)\"");
    private static final Pattern BOWLERS_WICKETS =
            Pattern.compile("<td class=\"text-end fw-semibold\">[1-9]\\d*</td>\\s*"
                    + "<td class=\"text-end\">[\\d.-]+</td>\\s*</tr>");

    @LocalServerPort
    int port;

    @Autowired
    PlayerRepository playerRepository;

    @Autowired
    DSLContext db;

    private final List<StompSession> stompSessions = new ArrayList<>();

    @AfterEach
    void disconnect() {
        stompSessions.forEach(StompSession::disconnect);
        washout = false;
    }

    @Test
    void loadsBowlingTypesFromTheDatabase() {
        BowlingAttributes elgar = playerRepository.getPlayerByName("D Elgar").bowlingAttributes();
        assertEquals(BowlingArm.LEFT, elgar.arm());
        assertEquals(BowlingStyle.FINGER_SPIN, elgar.style());
        assertEquals(BowlingStyle.FINGER_SPIN.typicalSpeedInMph(), elgar.speedInMph());
        assertEquals(BowlingStyle.WRIST_SPIN, playerRepository.getPlayerByName("F du Plessis").bowlingAttributes().style());
    }

    @Test
    void loadsRegularBowlersSpeedsFromTheDatabase() {
        assertEquals(89, playerRepository.getPlayerByName("DW Steyn").speedInMph());
        assertEquals(78, playerRepository.getPlayerByName("VD Philander").speedInMph());
        assertEquals(51, playerRepository.getPlayerByName("AU Rashid").speedInMph());
    }

    @Test
    void loadsFieldingAndKeepingFromTheDatabase() {
        assertEquals(new FieldingAttributes(85, 85, 85), playerRepository.getPlayerByName("Q de Kock").fielding());
        assertEquals(new FieldingAttributes(60, 0, 60), playerRepository.getPlayerByName("DL Piedt").fielding());
        assertEquals(new FieldingAttributes(80, 0, 60, 90, 55), playerRepository.getPlayerByName("AN Cook").fielding());
        // Catching and speed not rated, so average, but rated close in
        assertEquals(new FieldingAttributes(FieldingAttributes.AVERAGE_RATING, 0, FieldingAttributes.AVERAGE_RATING, 78,
                FieldingAttributes.AVERAGE_RATING), playerRepository.getPlayerByName("MM Ali").fielding());
        // Not rated at all, so average in the field
        assertEquals(new FieldingAttributes(FieldingAttributes.AVERAGE_RATING, 0),
                playerRepository.getPlayerByName("S van Zyl").fielding());
    }

    @Test
    void theStaticDataCantBeChanged() {
        assertThrows(DataAccessException.class, () -> db.update(PLAYER).set(PLAYER.BATTING_ABILITY, 0).execute());
        assertEquals(BattingHand.LEFT, playerRepository.getPlayerByName("AN Cook").battingAttributes().hand());
    }

    @Test
    void loadsBattingHandsFromTheDatabase() {
        assertEquals(BattingHand.LEFT, playerRepository.getPlayerByName("AN Cook").battingAttributes().hand());
        assertEquals(BattingHand.RIGHT, playerRepository.getPlayerByName("JE Root").battingAttributes().hand());
    }

    @Test
    void aWashedOutMatchSaysSoAndOffersNoToss() throws Exception {
        washout = true;

        Browser browser = new Browser();
        browser.get("/teams");

        String page = browser.startMatch("TWENTY_OVER").body();

        assertTrue(page.contains("Rain has washed the match out without a ball bowled."), page);
        assertTrue(page.contains("One innings a side of 20 overs"), page);
        assertFalse(page.contains("Call the toss"), page);
    }

    @Test
    void playsAnInningsAndKeepsSessionsApart() throws Exception {
        Browser alice = new Browser();
        Browser bob = new Browser();

        assertEquals(200, alice.get("/").statusCode());
        assertFalse(alice.get("/").body().contains("href=\"/resume\""), "there's nothing yet to resume");
        assertTrue(alice.get("/teams").body().contains("<option value=\"1\">"), "teams page should list teams");

        HttpResponse<String> newMatch = alice.startMatch("TWENTY_OVER");
        assertEquals(200, newMatch.statusCode());
        assertTrue(newMatch.body().contains("startInnings(1, 1, 2)"), "new match page should offer to start match 1");
        assertTrue(newMatch.body().contains("One innings a side of 20 overs"));
        assertTrue(newMatch.body().contains("JM Bairstow <abbr title=\"Wicketkeeper\">(wk)</abbr>"),
                "both XIs should be listed");
        String home = alice.get("/").body();
        assertTrue(home.contains("England 2016") && home.contains("South Africa 2016"), "home page should name the teams in match 1");
        assertTrue(home.contains("T20 · Toss to come"), "home page should say what format match 1 is and how far it's got");
        assertTrue(home.contains("<span class=\"visually-hidden\">Theme: </span><span class=\"st-words\">Dark</span>"),
                "the theme toggle is named after the word it shows");
        assertTrue(home.contains("<h3 id=\"inProgress\"") && !home.contains("<h3 id=\"finished\""), home);
        assertTrue(home.contains("<a class=\"st-match\" href=\"/match?matchId=1\"><span class=\"st-match-teams\">"
                + "England 2016 v South Africa 2016</span>"), "the match is a link that needs no script");
        assertTrue(home.contains("href=\"/resume\""), home);
        assertEquals("matchId=1", alice.get("/resume").uri().getQuery(),
                "without a career, Resume carries on with the match in progress");
        assertEquals(409, alice.post("/startInnings", "matchId=1&bowlingTeamId=1&battingTeamId=2").statusCode(),
                "the coin must be tossed first");

        HttpResponse<String> toss = alice.toss(1, "heads");
        assertEquals(200, toss.statusCode());
        assertTrue(toss.body().contains("\"won\":true") && toss.body().contains("You won the toss!"), toss.body());
        assertTrue(alice.get("/").body().contains("T20 · England 2016 won the toss"), "home page should say who won the toss");

        HttpResponse<String> innings = alice.post("/startInnings", "matchId=1&bowlingTeamId=1&battingTeamId=2");
        assertEquals(200, innings.statusCode());
        assertTrue(innings.body().contains("data-match-id=\"1\""));
        assertTrue(innings.body().contains("<span id=\"rpo\" class=\"hidden\">")
                && innings.body().contains("<span id=\"requiredRpo\" class=\"hidden\">"),
                "a first innings has no rate before a ball, and nothing required");
        assertFalse(innings.body().contains("careerContext"), "a match outside a career has no career to describe");
        List<String> bowlers = bowlerNames(innings.body());
        assertTrue(bowlers.size() >= 2, "innings page should list the bowling side");
        assertTrue(innings.body().contains("<span class=\"bowler-type\">Right-arm fast-medium</span>"),
                "bowler options should show bowling types");
        assertTrue(innings.body().contains("<span id=\"strikerHand\" class=\"small text-body-secondary\">Left-handed</span>"),
                "the opening striker (S van Zyl) should be shown as left-handed");
        assertTrue(innings.body().contains("<span id=\"nonStrikerHand\" class=\"small text-body-secondary\">Left-handed</span>"),
                "the opening non-striker (D Elgar) should be shown as left-handed");
        assertTrue(innings.body().contains("<span id=\"strikerBalls\" class=\"small text-body-secondary\">(0)</span>"),
                "the opening striker shouldn't have faced a ball yet");
        assertTrue(innings.body().contains("<title>") && innings.body().contains(" 0/0 · Subtle Tungsten</title>"),
                "the tab title should show the score");
        assertTrue(innings.body().contains("<div class=\"label\">T20</div>"), "the scoreboard should show the format");
        assertTrue(innings.body().contains("<option value=\"OFF\" data-weight=\"101\">Off</option>")
                && innings.body().contains("<option value=\"BIG_MOMENTS\" data-weight=\"70\" selected>Big moments</option>")
                && innings.body().contains(
                        "<option value=\"EVERY_WICKET_AND_SIX\" data-weight=\"40\">Every wicket and six</option>"),
                "the page should offer each choice of 3D moments, with the default chosen");
        assertTrue(innings.body().contains("id=\"momentOverlay\" class=\"moment-overlay hidden\""),
                "the 3D picture should start out of sight");
        assertTrue(innings.body().contains("id=\"wormPane\"") && innings.body().contains("id=\"insight\""),
                "the page should have somewhere to put the insight");
        assertTrue(innings.body().contains("id=\"sides\"")
                        && innings.body().contains("<section class=\"player-card\" data-player=\"" + bowlers.getFirst() + "\">"),
                "the page should describe each player of both sides, for the user to look up mid-match");

        Stomp aliceStomp = alice.connectStomp();

        MatchState firstOver = aliceStomp.bowl(1L, bowlers.get(0));
        assertNull(firstOver.error());
        assertEquals(1, firstOver.overs());
        assertEquals(1, firstOver.insight().recentOvers().size(), "the page is told how the innings is going");
        // Now and then the first over's ball is knocked out of shape or lost, and its replacement plays differently
        String ball = firstOver.insight().conditions().ballDetail();
        assertTrue(ball.equals("1 over old. Helping the seamers, a little less as it ages.")
                || ball.startsWith("1 over old, but a replacement that plays as if "), ball);
        assertNotNull(firstOver.strikerHand(), "batting hands should be sent with each over");
        assertNotNull(firstOver.nonStrikerHand());
        assertFalse(firstOver.inningsComplete());
        assertEquals(firstOver.thisOver(), firstOver.balls().stream().map(MatchState.Ball::symbol).toList(),
                "each ball is sent for the page to replay");
        assertEquals(firstOver.runs(), firstOver.balls().getLast().runs());
        assertEquals(firstOver.balls(), aliceStomp.state(1L).balls(), "the page needs them to know what it has seen");
        String firstLine = firstOver.balls().getFirst().commentary().text();
        String refreshedPage = alice.post("/startInnings", "matchId=1&bowlingTeamId=1&battingTeamId=2").body();
        assertTrue(refreshedPage.contains("<li data-over=\"1\" data-delivery=\"1\">"), "a refresh keeps the commentary");
        assertTrue(firstLine.contains(" to "), firstLine);

        MatchState sameBowlerAgain = aliceStomp.bowl(1L, bowlers.get(0));
        assertNotNull(sameBowlerAgain.error(), "a bowler can't bowl consecutive overs");

        assertNotNull(aliceStomp.bowl(1L, "Nobody").error(), "unknown bowlers are rejected");

        // Bob is a different session, so Alice's match 1 doesn't exist for him
        bob.get("/");
        Stomp bobStomp = bob.connectStomp();
        assertNotNull(bobStomp.bowl(1L, bowlers.get(1)).error());
        assertNotNull(bobStomp.nextOver(1L).error());
        assertNotNull(aliceStomp.nextOver(1L).error(), "Alice's side is bowling, so she must choose the bowler");
        assertNotNull(aliceStomp.nextBatter(1L, "AN Cook").error(), "nor choose batters");
        assertNotNull(aliceStomp.declare(1L).error(), "nor declare");
        MatchState fieldSet = aliceStomp.field(1L, FieldPreset.STANDARD, bowlers.get(1));
        assertNull(fieldSet.error());
        assertEquals(FieldPreset.STANDARD, fieldSet.fieldControls().bowlers().get(bowlers.get(1)).current(),
                "the page is told the field");
        List<org.merrihurst.subtletungsten.model.field.Position> moved = FieldPreset.STANDARD.field(InningsPhase.NONE, BowlingStyle.FAST)
                .move(org.merrihurst.subtletungsten.model.field.Position.GULLY,
                        org.merrihurst.subtletungsten.model.field.Position.SILLY_POINT).positions();
        MatchState custom = aliceStomp.customField(1L, moved, FieldPreset.STANDARD, bowlers.get(1));
        assertNull(custom.error());
        assertNull(custom.fieldControls().bowlers().get(bowlers.get(1)).current(), "it's been adjusted");
        MatchState kept = aliceStomp.keepField(1L, bowlers.get(1), true);
        assertTrue(kept.fieldControls().bowlers().get(bowlers.get(1)).kept());
        assertEquals("Your side isn't batting", aliceStomp.aggression(1L, "AN Cook", BattingAggression.ATTACK).error(),
                "nor tell batters how to play");
        assertEquals(1, aliceStomp.state(1L).overs(), "asking where play has got to changes nothing");
        assertNotNull(bobStomp.state(1L).error(), "Bob can't see Alice's match");
        assertEquals(404, bob.post("/afterInnings", "matchId=1").statusCode());
        assertEquals(404, bob.toss(1, "heads").statusCode(), "Bob can't toss in Alice's match");

        // A T20 innings ends within 20 overs, whoever is out. Five bowlers share them, as each may only bowl four
        MatchState state = firstOver;
        for (int over = 2; over <= 20 && !state.inningsComplete(); over++) {
            state = aliceStomp.bowl(1L, bowlers.get((over - 1) % 5));
            assertNull(state.error(), "over " + over);
        }
        assertTrue(state.inningsComplete());
        assertEquals(1L, state.matchId());
        assertFalse(state.balls().isEmpty(), "the last over is sent for the page to replay");
        assertEquals(List.of(), aliceStomp.state(1L).balls(), "but not again to a page that asks later");
        assertEquals(200, alice.get("/afterInnings?matchId=1").statusCode(), "a refresh during that replay");
        String notice = "Another tab has been playing this match";
        assertFalse(alice.get("/afterInnings?matchId=1").body().contains(notice));
        HttpResponse<String> sentOn = alice.get("/match?matchId=1&elsewhere=true");
        assertTrue(sentOn.body().contains(notice), "the notice survives the redirect to the end of the innings");
        assertEquals(404, bob.get("/afterInnings?matchId=1").statusCode());

        HttpResponse<String> afterInnings = alice.post("/afterInnings", "matchId=1");
        assertEquals(200, afterInnings.statusCode());
        assertTrue(afterInnings.body().contains("Innings end"));
        assertTrue(afterInnings.body().contains("to win"), "the chasing side should be told what it needs");
        assertTrue(afterInnings.body().contains("Required R.P.O."));
        // Now and then no bowler takes a wicket all innings, and then there's no best bowling to list
        assertEquals(showsABowlersWicket(afterInnings.body()), afterInnings.body().contains("Top bowling"));

        // The player's side then bats against bowlers chosen for the opposition, over by over
        HttpResponse<String> batting = alice.post("/startInnings", "matchId=1&bowlingTeamId=2&battingTeamId=1");
        assertEquals(200, batting.statusCode());
        assertTrue(batting.body().contains("id=\"nextBowler\""), "the batting page should say who bowls next");
        assertTrue(batting.body().contains("<span id=\"rpo\" class=\"hidden\">")
                && batting.body().contains("<span id=\"requiredRpo\"><span class=\"rpo-sep\">"),
                "a chase shows what's required before its first ball");
        assertFalse(batting.body().contains("name=\"bowler\""), "the user doesn't choose the opposition's bowlers");
        assertFalse(batting.body().contains("id=\"declare\""), "a T20 innings can't be declared, so has no button for it");
        assertNotNull(aliceStomp.bowl(1L, "KJ Abbott").error(), "the user can't choose the opposition's bowler");
        assertNotNull(aliceStomp.declare(1L).error());
        state = batInnings(aliceStomp, 1L);
        assertTrue(state.inningsComplete());

        HttpResponse<String> result = alice.post("/afterInnings", "matchId=1");
        assertTrue(result.body().contains("Match end"), "the match should be over");
        assertTrue(result.body().contains("won by") || result.body().contains("tie"), "the result should be shown");
        assertTrue(result.body().contains("Top batting"), "the best batters should be shown");
        // Play is random, so now and then no bowler takes a wicket in either innings, and then there's no best
        // bowling to list. The scorecards on the same page say whether one did
        assertEquals(showsABowlersWicket(result.body()), result.body().contains("Top bowling"),
                "the best bowlers should be shown");
        String menu = alice.get("/").body();
        assertTrue(menu.contains("<h3 id=\"finished\"") && !menu.contains("<h3 id=\"inProgress\"")
                        && menu.contains("<a class=\"st-match\" href=\"/match?matchId=1\">"),
                "a finished match can be looked back at");
        assertFalse(menu.contains(">Main menu</span></a>"), "the main menu needn't link to itself");
        String reopened = alice.get("/match?matchId=1").body();
        assertTrue(reopened.contains("Match end") && reopened.contains(">Main menu</span></a>"));
        assertFalse(reopened.contains("Career hub"), "a friendly has no career to go back to");
        assertTrue(result.body().indexOf("New match") < result.body().indexOf("<details"),
                "the result should come before the scorecards");
        assertTrue(afterInnings.body().contains("Batter") && afterInnings.body().contains("Bowler"), "scorecard should be shown");
        HttpResponse<String> refused = alice.post("/startInnings", "matchId=1&bowlingTeamId=1&battingTeamId=2");
        assertEquals(409, refused.statusCode(), "a finished match can't have another innings");
        assertTrue(refused.body().contains("Back to the start"), "the refusal should be shown on the app's own error page");
        assertFalse(refused.body().contains("Something went wrong"), "the error page should give the reason for the refusal");
        HttpResponse<String> notFound = alice.get("/nowhere");
        assertEquals(404, notFound.statusCode());
        assertTrue(notFound.body().contains("Something went wrong (404)."),
                "an error the app didn't raise on purpose shouldn't show its message");
    }

    /**
     * Whether a scorecard on the page credits a bowler with a wicket. A bowler's wickets are the last cell in their
     * row, so a bold count ending a row is one, unlike a batter's runs or the extras. It reads the markup of
     * {@code partials/inningsSummary.mustache}, so a change to that table's cells or classes must change this too.
     * The model can't be asked instead, as the scorecard is gone from the match state once the innings is complete.
     */
    private static boolean showsABowlersWicket(String page) {
        return BOWLERS_WICKETS.matcher(page).find();
    }

    /**
     * Bats out the user's innings, sending in the first batter offered at each wicket.
     *
     * @param breaks collects the breaks in play, if not {@code null}
     * @return the last reply, which says the innings is over
     */
    private static MatchState batInnings(Stomp stomp, long matchId, List<String> breaks) throws InterruptedException {
        MatchState state = stomp.nextOver(matchId);
        while (!state.inningsComplete()) {
            assertNull(state.error());
            if (state.needsBatter()) {
                assertTrue(state.striker() == null ^ state.nonStriker() == null,
                        "the batter out has gone, leaving the other in");
                assertFalse(state.batterChoices().isEmpty());
                state = stomp.nextBatter(matchId, state.batterChoices().getFirst().name());
            } else {
                assertNotNull(state.nextBowler(), "the user should be told who bowls next");
                recordBreak(state, breaks);
                state = stomp.nextOver(matchId);
            }
        }
        return state;
    }

    private static MatchState batInnings(Stomp stomp, long matchId) throws InterruptedException {
        return batInnings(stomp, matchId, null);
    }

    /**
     * Bowls out the opposition's innings, alternating between the first two bowlers.
     */
    private static MatchState bowlInnings(Stomp stomp, long matchId, List<String> bowlers, List<String> breaks) throws InterruptedException {
        MatchState state;
        int over = 0;
        do {
            state = stomp.bowl(matchId, bowlers.get(over++ % 2));
            assertNull(state.error());
            recordBreak(state, breaks);
        } while (!state.inningsComplete());
        return state;
    }

    private static void recordBreak(MatchState state, List<String> breaks) {
        if (breaks != null && state.intervalTitle() != null) {
            breaks.add(state.intervalTitle());
            String resume = state.intervalTitle().startsWith("Stumps") ? "Start day " + state.day() : "Resume play";
            assertEquals(resume, state.resumeLabel(), state.intervalTitle());
        }
    }

    private static int count(String text, String part) {
        return (text.length() - text.replace(part, "").length()) / part.length();
    }

    private static final Pattern NEXT_INNINGS = Pattern.compile("startInnings\\((\\d+), (\\d+), (\\d+)\\)");

    // This plays a whole five-day Test over by over, so it's slow. MatchTest covers the sessions themselves quickly;
    // this checks that the pages show them.
    @Test
    @Slow
    void testMatchBreaksForLunchTeaAndStumpsEach30Overs() throws Exception {
        Browser carol = new Browser();
        carol.get("/");
        assertTrue(carol.startMatchAndWinToss("TEST").body()
                .contains("Two innings a side over 5 days of 90 overs"));
        Stomp stomp = carol.connectStomp();

        // Carol bats first, then the sides take turns until the match is over
        List<String> breaks = new ArrayList<>();
        Pattern interval = Pattern.compile("(Lunch|Tea|Stumps) on day (\\d+)");
        HttpResponse<String> page = carol.post("/startInnings", "matchId=1&bowlingTeamId=2&battingTeamId=1");
        while (true) {
            assertEquals(200, page.statusCode());
            if (page.body().contains("id=\"batting\"")) {
                batInnings(stomp, 1L, breaks);
            } else {
                bowlInnings(stomp, 1L, bowlerNames(page.body()), breaks);
            }
            page = carol.post("/afterInnings", "matchId=1");
            if (page.body().contains("Match end")) {
                break;
            }
            // A break that falls at the end of an innings is shown before the next innings starts
            Matcher shown = interval.matcher(page.body());
            if (shown.find()) {
                breaks.add(shown.group());
            }
            Matcher next = NEXT_INNINGS.matcher(page.body());
            assertTrue(next.find());
            page = carol.post("/startInnings", "matchId=" + next.group(1) + "&bowlingTeamId=" + next.group(2)
                    + "&battingTeamId=" + next.group(3));
        }
        assertFalse(breaks.isEmpty(), "a Test should last past lunch on the first day");
        List<String> kinds = List.of("Lunch", "Tea", "Stumps");
        for (int i = 0; i < breaks.size(); i++) {
            assertEquals(kinds.get(i % 3) + " on day " + (i / 3 + 1), breaks.get(i), "breaks come in order, once each");
        }
        assertTrue(breaks.size() <= 14, "play ends at the close of the fifth day, with no stumps");
        assertTrue(page.body().contains("won by") || page.body().contains("tie") || page.body().contains("Match drawn"));
        int inningsShown = count(page.body(), "<details class=\"card mb-4 innings-card\">");
        assertEquals(inningsShown, count(page.body(), "ov, R.P.O. "), "every innings shows its R.P.O.");
    }

    @Test
    void theBattingSideChoosesItsBattersAndCanDeclare() throws Exception {
        Browser jo = new Browser();
        jo.get("/");
        jo.startMatchAndWinToss("TEST");
        String page = jo.post("/startInnings", "matchId=1&bowlingTeamId=2&battingTeamId=1").body();
        assertTrue(page.contains("id=\"declare\" class=\"btn btn-outline-danger\""), "a Test innings can be declared");
        Stomp stomp = jo.connectStomp();
        assertNotNull(stomp.nextBatter(1L, "JE Root").error(), "nobody is out yet");
        assertEquals("There's no decision waiting", stomp.captain(1L).error());

        // Each batter at the crease can be told how to play; it lasts until changed
        MatchState opening = stomp.state(1L);
        assertEquals(BattingAggression.NEUTRAL, opening.strikerAggression());
        MatchState told = stomp.aggression(1L, opening.striker(), BattingAggression.ATTACK);
        assertNull(told.error());
        assertEquals(BattingAggression.ATTACK, told.strikerAggression());
        assertEquals(BattingAggression.NEUTRAL, told.nonStrikerAggression());
        assertEquals(BattingAggression.DEFEND,
                stomp.aggression(1L, opening.nonStriker(), BattingAggression.DEFEND).nonStrikerAggression());
        assertEquals("JE Root isn't at the crease", stomp.aggression(1L, "JE Root", BattingAggression.ATTACK).error());
        assertEquals("HM Amla isn't at the crease", stomp.aggression(1L, "HM Amla", BattingAggression.ATTACK).error());
        assertNotNull(stomp.aggression(1L, opening.striker(), null).error());
        assertEquals(BattingAggression.ATTACK, stomp.state(1L).strikerAggression(), "a refused change keeps what was set");

        // Bowl until a wicket falls, then send in the last batter offered rather than the next in the order
        MatchState state = stomp.nextOver(1L);
        while (!state.needsBatter()) {
            assertNull(state.error());
            assertTrue(state.canDeclare());
            // Wides and no-balls, e.g. "1wd" or "5nb", are bowled again, so don't count
            long legal = state.thisOver().stream().filter(b -> !b.endsWith("wd") && !b.endsWith("nb")).count();
            assertEquals(6, legal, "a whole over is bowled when nobody is out");
            state = stomp.nextOver(1L);
        }
        assertFalse(state.canDeclare(), "not in the middle of an over");
        // A run out's symbol starts with any runs completed before it, e.g. "2W"
        assertTrue(state.thisOver().getLast().endsWith("W"), "the over stops at the wicket");
        assertNotNull(stomp.nextOver(1L).error(), "the next batter must come in first");

        // A page that lost the reply catches up when it connects again, or when it's refreshed
        MatchState caughtUp = jo.connectStomp().state(1L);
        assertTrue(caughtUp.needsBatter());
        assertEquals(state.wicket(), caughtUp.wicket());
        assertEquals(state.runs(), caughtUp.runs());
        HttpResponse<String> refreshed = jo.post("/startInnings", "matchId=1&bowlingTeamId=2&battingTeamId=1");
        assertEquals(200, refreshed.statusCode(), "refreshing the page posts the form again");
        assertTrue(refreshed.body().contains("<span id=\"wickets\">1</span>"), "it shows the innings so far");
        // Usually the striker's end, but a run out can be the non-striker's
        assertTrue(refreshed.body().contains("id=\"striker\" class=\"player-link fw-semibold\" data-side=\"batting\">New batter<")
                || refreshed.body().contains("id=\"nonStriker\" class=\"player-link\" data-side=\"batting\">New batter<"), refreshed::body);
        assertNotNull(stomp.declare(1L).error(), "nor can the side declare");
        List<String> outAlready = state.scorecard().batters().stream()
                .filter(b -> !b.dismissal().equals("not out")).map(Scorecard.Batter::name).toList();
        assertEquals(1, outAlready.size());
        assertTrue(state.wicket().startsWith(outAlready.getFirst() + " "), state.wicket());
        assertTrue(state.batterChoices().stream().noneMatch(c -> c.name().equals(outAlready.getFirst())));
        assertNotNull(stomp.nextBatter(1L, outAlready.getFirst()).error(), "the batter out can't come back");
        assertEquals("Nobody isn't in the England 2016 XI! Please choose someone still to bat",
                stomp.nextBatter(1L, "Nobody").error());
        assertEquals("HM Amla isn't in the England 2016 XI! Please choose someone still to bat",
                stomp.nextBatter(1L, "HM Amla").error(), "an opposition player can't bat");

        String chosen = state.batterChoices().getLast().name();
        state = stomp.nextBatter(1L, chosen, BattingAggression.DEFEND);
        assertNull(state.error());
        // The new batter plays as chosen, if still in after the rest of the over
        if (chosen.equals(state.striker())) {
            assertEquals(BattingAggression.DEFEND, state.strikerAggression());
        } else if (chosen.equals(state.nonStriker())) {
            assertEquals(BattingAggression.DEFEND, state.nonStrikerAggression());
        }
        // The captain chooses for the user if asked
        while (state.needsBatter()) {
            state = stomp.captain(1L);
            assertNull(state.error());
        }
        assertTrue(state.scorecard().batters().stream().anyMatch(b -> b.name().equals(chosen)),
                chosen + " should have come in");

        MatchState declared = stomp.declare(1L);
        assertTrue(declared.inningsComplete());
        assertEquals(List.of(), declared.balls(), "declaring bowls nothing to replay");
        String after = jo.post("/afterInnings", "matchId=1").body();
        assertTrue(after.contains(" dec</span>"), "the scorecard should show the declaration");
        assertTrue(after.contains("startInnings(1, 1, 2)"), "the opposition bats next");
        assertEquals(409, jo.post("/startInnings", "matchId=1&bowlingTeamId=2&battingTeamId=1").statusCode(),
                "England batted last, so can't bat again");
        assertEquals(200, jo.post("/startInnings", "matchId=1&bowlingTeamId=1&battingTeamId=2").statusCode());
    }

    @Test
    void rejectsRequestsThatDontFitTheStateOfPlay() throws Exception {
        Browser erin = new Browser();
        erin.get("/");
        erin.startMatchAndWinToss("TWENTY_OVER");
        assertEquals(409, erin.post("/afterInnings", "matchId=1").statusCode(), "no innings has been played yet");

        erin.post("/startInnings", "matchId=1&bowlingTeamId=1&battingTeamId=2");
        assertEquals(409, erin.post("/afterInnings", "matchId=1").statusCode(), "the innings is still in progress");
        assertEquals(409, erin.get("/afterInnings?matchId=1").statusCode(), "nor by its address");
        assertEquals(404, erin.get("/afterInnings?matchId=99").statusCode(), "no such match");
        assertEquals(409, erin.post("/startInnings", "matchId=1&bowlingTeamId=2&battingTeamId=1").statusCode(),
                "one innings at a time");
    }

    @Test
    void theOppositionChoosesWhenTheUserLosesTheToss() throws Exception {
        Browser kim = new Browser();
        kim.get("/teams");
        kim.startMatch("TWENTY_OVER");
        assertEquals(400, kim.toss(1, "edge").statusCode(), "the call must be heads or tails");

        String lost = kim.toss(1, "tails").body();
        // The pitch and the sky are drawn for the match, and they decide whether the opposition bats or bowls
        boolean theyBat = lost.contains("\"battingTeamId\":2");
        String chosen = theyBat ? "\"battingTeamId\":2,\"bowlingTeamId\":1" : "\"battingTeamId\":1,\"bowlingTeamId\":2";
        assertTrue(lost.contains("\"won\":false") && lost.contains(chosen), lost);
        assertTrue(lost.contains("It's heads. South Africa 2016 won the toss and chose to " + (theyBat ? "bat" : "bowl")
                + " first."), lost);
        assertEquals(lost, kim.toss(1, "heads").body(), "the coin is only tossed once");

        String asChosen = theyBat ? "matchId=1&bowlingTeamId=1&battingTeamId=2" : "matchId=1&bowlingTeamId=2&battingTeamId=1";
        String theOther = theyBat ? "matchId=1&bowlingTeamId=2&battingTeamId=1" : "matchId=1&bowlingTeamId=1&battingTeamId=2";
        assertEquals(409, kim.post("/startInnings", theOther).statusCode(), "the opposition has chosen");
        assertEquals(200, kim.post("/startInnings", asChosen).statusCode());
    }

    private static final Pattern PICKED =Pattern.compile("name=\"players\" value=\"([^\"]+)\"[^>]*data-selected>");
    private static final Pattern SQUAD_MEMBER = Pattern.compile("name=\"players\" value=\"([^\"]+)\"");

    private static List<String> picked(String html) {
        return PICKED.matcher(html).results().map(m -> m.group(1)).toList();
    }

    private static String xiForm(String type, List<String> players) {
        return "team1=1&team2=2&type=" + type + players.stream()
                .map(p -> "&players=" + URLEncoder.encode(p, StandardCharsets.UTF_8))
                .collect(Collectors.joining());
    }

    private static final Pattern FORECAST = Pattern.compile("Forecast: [^.]*\\.");

    @Test
    void theXiIsPickedKnowingThePitchAndWeatherTheMatchStartsIn() throws Exception {
        Browser ivy = new Browser();
        ivy.get("/");
        String selection = ivy.post("/teams", "team1=1&team2=2&type=FOUR_DAY").body();
        assertFalse(selection.contains("id=\"seasonReport\""), "a match outside a career has no time of year");
        assertTrue(selection.contains("id=\"pitchReport\">A ") && selection.contains("Expect "), selection);
        Matcher forecast = FORECAST.matcher(selection);
        assertTrue(forecast.find(), selection);
        assertTrue(forecast.group().contains("day 4 "), "a four-day match has a forecast for each day");
        String token = token(selection);
        String pitch = first(Pattern.compile("id=\"pitchReport\">([^<]+)<"), selection);

        String form = xiForm("FOUR_DAY", picked(selection)) + token;
        String refused = ivy.post("/selectXI", form.replace("&players=JM+Bairstow", "")).body();
        assertTrue(refused.contains("Pick 11 players"), refused);
        assertEquals(token, token(refused), "a refused XI is picked again on the same form");
        assertTrue(refused.contains(pitch) && refused.contains(forecast.group()), "in the same conditions");

        assertTrue(ivy.post("/selectXI", form).body().contains(forecast.group()), "the match has the forecast shown");
    }

    @Test
    void aMatchCanBePlayedAtAClubsGround() throws Exception {
        Browser una = new Browser();
        una.get("/");
        String teams = una.get("/teams").body();
        assertTrue(teams.contains("<option value=\"\">Neutral ground (68 m boundary)</option>"), teams);
        assertTrue(teams.contains("<option value=\"4\">Fenside, "), teams);

        String selection = una.post("/teams", "team1=1&team2=2&type=FOUR_DAY&ground=4").body();
        assertTrue(selection.contains("id=\"groundReport\">Fenside, with a boundary of 66 m<"), selection);
        assertTrue(selection.contains("name=\"ground\" value=\"4\""), "the XI form sends the ground on");

        String match = una.post("/selectXI", xiForm("FOUR_DAY", picked(selection)) + "&ground=4" + token(selection))
                .body();
        assertTrue(match.contains("Two innings a side over 4 days of 96 overs, at Fenside"), match);

        assertEquals(400, una.post("/teams", "team1=1&team2=2&type=FOUR_DAY&ground=Lords").statusCode());
    }

    @Test
    void aTestCanBeADayNightMatchAndSaysSo() throws Exception {
        Browser gil = new Browser();
        gil.get("/");
        assertTrue(gil.get("/teams").body().contains("name=\"dayNight\""));
        String selection = gil.post("/teams", "team1=1&team2=2&type=TEST&dayNight=true").body();
        assertTrue(selection.contains("name=\"dayNight\" value=\"true\""), "the XI form sends it on");
        assertTrue(selection.contains("a day-night match with a pink ball"), selection);

        String match = gil.post("/selectXI", xiForm("TEST", picked(selection)) + "&dayNight=true" + token(selection))
                .body();
        assertTrue(match.contains("Test, day-night"), match);
        assertTrue(match.contains("a day-night match with a pink ball"), match);

        String t20 = gil.post("/teams", "team1=1&team2=2&type=TWENTY_OVER&dayNight=true").body();
        assertFalse(t20.contains("name=\"dayNight\""), "it means nothing for a limited-overs match");
        assertFalse(t20.contains("pink ball"), t20);
    }

    @Test
    void theComputersCaptainCanBeMadeEasyUntilTheToss() throws Exception {
        Browser ed = new Browser();
        ed.get("/");
        String selection = ed.post("/teams", "team1=1&team2=2&type=TWENTY_OVER&difficulty=EASY").body();
        assertTrue(selection.contains("name=\"difficulty\" value=\"EASY\""), selection);
        String form = xiForm("TWENTY_OVER", picked(selection)) + token(selection);

        ed.post("/selectXI", form + "&difficulty=EASY");
        ed.toss(1, "heads");

        assertEquals("matchId=1", ed.post("/selectXI", form + "&difficulty=EASY").uri().getQuery());
        assertEquals("matchId=1&kept=true", ed.post("/selectXI", form).uri().getQuery());
        assertEquals(400, ed.post("/teams", "team1=1&team2=2&type=TWENTY_OVER&difficulty=NONE").statusCode());
    }

    @Test
    void theUserCanSetTheOvers() throws Exception {
        Browser ola = new Browser();
        ola.get("/");
        String selection = ola.post("/teams", "team1=1&team2=2&type=OVERS&overs=15").body();
        assertTrue(selection.contains("name=\"type\" value=\"OVERS_15\""), selection);

        String match = ola.post("/selectXI", xiForm("OVERS_15", picked(selection)) + token(selection)).body();
        assertTrue(match.contains("One innings a side of 15 overs"), match);

        assertEquals(400, ola.post("/teams", "team1=1&team2=2&type=OVERS&overs=500").statusCode());
        assertEquals(400, ola.post("/teams", "team1=1&team2=2&type=OVERS").statusCode());
    }

    @Test
    void theHundredIsCountedInBalls() throws Exception {
        Browser hal = new Browser();
        hal.get("/");
        String selection = hal.post("/teams", "team1=1&team2=2&type=HUNDRED").body();
        String match = hal.post("/selectXI", xiForm("HUNDRED", picked(selection)) + token(selection)).body();
        assertTrue(match.contains("One innings a side of 100 balls"), match);
    }

    @Test
    void aWomensMatchIsBetweenEachCountrysWomen() throws Exception {
        Browser wyn = new Browser();
        wyn.get("/");
        assertTrue(wyn.get("/teams").body().contains("<option value=\"WOMEN\">Women's</option>"));

        String selection = wyn.post("/teams", "team1=1&team2=2&type=TWENTY_OVER&ground=4&category=WOMEN").body();
        assertTrue(selection.contains("England 2016 Women"), selection);
        assertTrue(selection.contains("name=\"category\" value=\"WOMEN\""), "the XI form sends the game on");
        assertTrue(selection.contains("id=\"groundReport\">Fenside, with a boundary of 58 m<"),
                "the rope is brought in for women");
        List<String> xi = picked(selection);
        assertEquals(11, xi.size());
        assertTrue(xi.stream().noneMatch(name -> name.equals("JE Root")), xi::toString);

        String match = wyn.post("/selectXI", xiForm("TWENTY_OVER", xi) + "&ground=4&category=WOMEN"
                + token(selection)).body();
        assertTrue(match.contains("South Africa 2016 Women"), match);

        assertEquals(400, wyn.post("/teams", "team1=1&team2=2&type=TWENTY_OVER&category=MIXED").statusCode());
    }

    private static String first(Pattern pattern, String page) {
        Matcher matcher = pattern.matcher(page);
        assertTrue(matcher.find(), page);
        return matcher.group(1);
    }

    @Test
    void picksAnXiFromTheSquad() throws Exception {
        Browser frank = new Browser();
        frank.get("/");
        String selection = frank.post("/teams", "team1=1&team2=2&type=TWENTY_OVER").body();
        assertTrue(selection.contains("Pick your XI"));
        List<String> squad = SQUAD_MEMBER.matcher(selection).results().map(m -> m.group(1)).toList();
        assertEquals(16, squad.size(), "the whole England squad should be offered");
        assertTrue(selection.contains("Right-arm fast-medium") && selection.contains("Left-handed"),
                "batting and bowling attributes should be shown");
        List<String> defaultXi = picked(selection);
        assertEquals(11, defaultXi.size(), "the default XI should be ticked");
        assertTrue(defaultXi.contains("ST Finn") && !defaultXi.contains("JM Anderson"));

        // Not enough players, or no wicketkeeper, and the page comes back with the reason
        String tooFew = frank.post("/selectXI", xiForm("TWENTY_OVER", defaultXi.subList(0, 10))).body();
        assertTrue(tooFew.contains("Pick 11 players, not 10"));
        assertEquals(defaultXi.subList(0, 10), picked(tooFew), "the selection should be kept");
        List<String> noKeeper = new ArrayList<>(defaultXi);
        noKeeper.set(noKeeper.indexOf("JM Bairstow"), "SR Patel");
        assertTrue(frank.post("/selectXI", xiForm("TWENTY_OVER", noKeeper)).body().contains("Pick a wicketkeeper"));
        assertFalse(frank.get("/").body().contains("England 2016"), "no match should have been started");

        // Anderson in for Finn, Buttler keeping instead of Bairstow
        List<String> xi = new ArrayList<>(defaultXi);
        xi.set(xi.indexOf("ST Finn"), "JM Anderson");
        xi.set(xi.indexOf("JM Bairstow"), "JC Buttler");
        assertTrue(frank.post("/selectXI", xiForm("TWENTY_OVER", xi)).body().contains("startInnings(1, 1, 2)"));
        frank.toss(1, "heads");
        List<String> bowlers = bowlerNames(frank.post("/startInnings",
                "matchId=1&bowlingTeamId=1&battingTeamId=2").body());
        assertTrue(bowlers.contains("JM Anderson"), "the picked XI should take the field");
        assertFalse(bowlers.contains("ST Finn"), "a dropped player shouldn't bowl");
        assertFalse(bowlers.contains("JC Buttler"), "the wicketkeeper doesn't bowl");
        Stomp stomp = frank.connectStomp();
        assertEquals("ST Finn isn't in the England 2016 XI! Please choose someone else", stomp.bowl(1L, "ST Finn").error(),
                "a dropped player can't be sent on to bowl");
        assertEquals("HM Amla isn't in the England 2016 XI! Please choose someone else", stomp.bowl(1L, "HM Amla").error(),
                "nor can a batting-side player");
        assertNull(stomp.bowl(1L, "JM Anderson").error());
    }

    /**
     * @return the default England XI with Buttler, a second keeper, last in the order in place of Taylor
     */
    private static List<String> twoKeepers(String selection) {
        List<String> xi = new ArrayList<>(picked(selection));
        xi.remove("JWA Taylor");
        xi.add("JC Buttler");
        return xi;
    }

    @Test
    void onlyTheKeeperOfTwoPickedKeepersCantBowl() throws Exception {
        Browser hal = new Browser();
        hal.get("/teams");
        List<String> xi = twoKeepers(hal.post("/teams", "team1=1&team2=2&type=TWENTY_OVER").body());
        hal.post("/selectXI", xiForm("TWENTY_OVER", xi) + "&keeper=JC+Buttler");
        hal.toss(1, "heads");
        List<String> bowlers = bowlerNames(hal.post("/startInnings",
                "matchId=1&bowlingTeamId=1&battingTeamId=2").body());
        assertTrue(bowlers.contains("JM Bairstow"), "Bairstow plays as a batter, so can bowl");
        assertFalse(bowlers.contains("JC Buttler"), "Buttler was chosen to keep, though lower in the order");
    }

    @Test
    void theFirstKeeperInTheOrderKeepsUnlessAnotherIsChosen() throws Exception {
        Browser hal = new Browser();
        hal.get("/teams");
        List<String> xi = twoKeepers(hal.post("/teams", "team1=1&team2=2&type=TWENTY_OVER").body());
        hal.post("/selectXI", xiForm("TWENTY_OVER", xi));
        hal.toss(1, "heads");
        List<String> bowlers = bowlerNames(hal.post("/startInnings",
                "matchId=1&bowlingTeamId=1&battingTeamId=2").body());
        assertFalse(bowlers.contains("JM Bairstow"), "Bairstow is higher in the order, so keeps");
        assertTrue(bowlers.contains("JC Buttler"));
    }

    @Test
    void theKeeperMustBeAKeeperInTheXi() throws Exception {
        Browser hal = new Browser();
        hal.get("/teams");
        String selection = hal.post("/teams", "team1=1&team2=2&type=TWENTY_OVER").body();
        for (String keeper : List.of("JC+Buttler", "JE+Root")) {
            assertTrue(hal.post("/selectXI", xiForm("TWENTY_OVER", picked(selection)) + "&keeper=" + keeper).body()
                    .contains("Your wicketkeeper must be a keeper in your XI"), keeper);
        }
        List<String> tooFew = twoKeepers(selection).subList(1, 11);
        String refused = hal.post("/selectXI", xiForm("TWENTY_OVER", tooFew) + "&keeper=JC+Buttler").body();
        assertTrue(refused.contains("value=\"JC Buttler\" checked"), "the choice of keeper should be kept");
    }

    private static final Pattern TOKEN = Pattern.compile("name=\"token\" value=\"([^\"]+)\"");

    private static String token(String selection) {
        Matcher matcher = TOKEN.matcher(selection);
        assertTrue(matcher.find(), "the selection form should carry a token");
        return "&token=" + matcher.group(1);
    }

    @Test
    void resubmittingTheXiDoesntStartASecondMatch() throws Exception {
        Browser liz = new Browser();
        liz.get("/teams");
        String selection = liz.post("/teams", "team1=1&team2=2&type=TWENTY_OVER").body();
        String form = xiForm("TWENTY_OVER", picked(selection)) + token(selection);

        HttpResponse<String> first = liz.post("/selectXI", form);
        assertEquals("/match", first.uri().getPath(), "the browser is sent on, so a refresh doesn't post the form");
        assertEquals("matchId=1", first.uri().getQuery());
        assertEquals("matchId=1", liz.post("/selectXI", form).uri().getQuery());
        assertEquals(404, liz.get("/match?matchId=2").statusCode(), "only one match was started");
        assertEquals(404, new Browser().get("/match?matchId=1").statusCode(), "it belongs to this session");

        assertEquals(400, liz.post("/selectXI", xiForm("TWENTY_OVER", picked(selection)) + "&token=nonsense").statusCode());
        assertFalse(liz.get("/match?matchId=1&kept=true").body().contains("it keeps the XI"),
                "nothing is kept before the toss");

        // Changed before the toss, the match takes the new XI
        List<String> changed = new ArrayList<>(picked(selection));
        changed.set(changed.indexOf("ST Finn"), "JM Anderson");
        String changedForm = xiForm("TWENTY_OVER", changed) + token(selection);
        assertEquals("matchId=1", liz.post("/selectXI", changedForm).uri().getQuery());

        liz.toss(1, "heads");
        String tossed = liz.get("/match?matchId=1").body();
        assertTrue(tossed.contains("You won the toss!") && tossed.contains("startInnings(1, 1, 2)"),
                "a refresh after the toss shows how it went");

        // Once tossed, it keeps the XI it has
        HttpResponse<String> late = liz.post("/selectXI", form);
        assertEquals("matchId=1&kept=true", late.uri().getQuery());
        assertTrue(late.body().contains("it keeps the XI, format and ground you confirmed first"));
        assertEquals("matchId=1", liz.post("/selectXI", changedForm).uri().getQuery());

        List<String> bowlers = bowlerNames(liz.post("/startInnings", "matchId=1&bowlingTeamId=1&battingTeamId=2").body());
        assertTrue(bowlers.contains("JM Anderson") && !bowlers.contains("ST Finn"));
        assertTrue(liz.get("/match?matchId=1").body().contains("data-match-id=\"1\""), "the innings in play is shown");

        // A form filled in afresh starts another match
        String again = liz.post("/teams", "team1=1&team2=2&type=TWENTY_OVER").body();
        assertEquals("matchId=2", liz.post("/selectXI", xiForm("TWENTY_OVER", picked(again)) + token(again))
                .uri().getQuery());
    }

    @Test
    void aMatchOpensWhereverItHasGotTo() throws Exception {
        Browser max = new Browser();
        max.get("/teams");
        max.startMatch("TWENTY_OVER");
        assertEquals(200, max.toss(1, "heads").statusCode());
        String won = max.get("/match?matchId=1").body();
        assertTrue(won.contains("startInnings(1, 2, 1)"), won);
        assertTrue(max.post("/startInnings", "matchId=1&bowlingTeamId=2&battingTeamId=1").body().contains("id=\"batting\""));
        batInnings(max.connectStomp(), 1L);
        HttpResponse<String> after = max.get("/match?matchId=1");
        assertEquals("/afterInnings", after.uri().getPath());
        assertTrue(after.body().contains("Innings end"));
    }

    @Test
    void theSubmittedBattingOrderIsKept() throws Exception {
        Browser ivy = new Browser();
        ivy.get("/teams");
        List<String> xi = new ArrayList<>(picked(ivy.post("/teams", "team1=1&team2=2&type=TWENTY_OVER").body()));
        Collections.reverse(xi);
        String body = ivy.post("/selectXI", xiForm("TWENTY_OVER", xi)).body();
        assertTrue(body.contains("startInnings("), "the reordered XI should be accepted");
        ivy.toss(1, "heads");
        String batting = ivy.post("/startInnings", "matchId=1&bowlingTeamId=2&battingTeamId=1").body();
        assertTrue(batting.contains("id=\"striker\" class=\"player-link fw-semibold\" data-side=\"batting\">" + xi.get(0) + "<"), "the first in the new order should open");
    }

    @Test
    void aReconnectingTabIsRecognisedByItsCookieAlone() throws Exception {
        Browser nia = new Browser();
        nia.get("/teams");
        nia.startMatchAndWinToss("TWENTY_OVER");
        nia.post("/startInnings", "matchId=1&bowlingTeamId=1&battingTeamId=2");

        // Only the long-lived cookie is carried over, and the WebSocket connects before any page is asked for
        Browser reopened = new Browser();
        reopened.keepCookie(nia.clientCookie().getValue());
        MatchState state = reopened.connectStomp().state(1L);
        assertNull(state.error());
        assertEquals(0, state.overs());
        assertEquals(200, reopened.get("/match?matchId=1").statusCode());
        assertEquals(nia.clientCookie().getValue(), reopened.clientCookie().getValue());
    }

    @Test
    void eachPageRenewsTheCookie() throws Exception {
        Browser oli = new Browser();
        HttpResponse<String> first = oli.get("/");
        List<String> cookies = first.headers().allValues("Set-Cookie");
        assertEquals(1, cookies.size(), "there's no session cookie as well: " + cookies);
        assertTrue(cookies.getFirst().contains("Max-Age=31536000") && cookies.getFirst().contains("HttpOnly")
                && cookies.getFirst().contains("SameSite=Lax"), cookies.getFirst());

        for (HttpResponse<String> later : List.of(oli.get("/"), oli.get("/teams"),
                oli.post("/teams", "team1=1&team2=2&type=TWENTY_OVER"))) {
            assertEquals(cookies.getFirst().split(";")[0],
                    later.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0]);
        }
    }

    @Test
    void aMalformedCookieIsReplaced() throws Exception {
        Browser pat = new Browser();
        pat.keepCookie("nonsense");
        assertNotNull(pat.connectStomp().state(1L).error(), "it identifies nobody");

        pat.get("/teams");
        assertEquals(200, pat.startMatch("TWENTY_OVER").statusCode());
        assertDoesNotThrow(() -> UUID.fromString(pat.clientCookie().getValue()));
        assertEquals(200, pat.get("/match?matchId=1").statusCode());
    }

    @Test
    void aPostWithoutTheCookieDoesntReplaceIt() throws Exception {
        // As a form posted from another site arrives, the cookie being SameSite=Lax
        Browser quin = new Browser();
        HttpResponse<String> picking = quin.post("/teams", "team1=1&team2=2&type=TWENTY_OVER");
        assertEquals(200, picking.statusCode(), "picking a side doesn't need to know who's asking");
        assertEquals(List.of(), picking.headers().allValues("Set-Cookie"));

        HttpResponse<String> confirmed = quin.post("/selectXI", xiForm("TWENTY_OVER", picked(picking.body())));
        assertTrue(confirmed.body().contains("send this app"), "the error page should say why");
        for (HttpResponse<String> response : List.of(confirmed, quin.toss(1, "heads"),
                quin.post("/afterInnings", "matchId=1"), quin.post("/playOut", "matchId=1"),
                quin.post("/startInnings", "matchId=1&bowlingTeamId=1&battingTeamId=2"))) {
            assertEquals(403, response.statusCode());
            assertEquals(List.of(), response.headers().allValues("Set-Cookie"));
        }
    }

    @Test
    void theRestOfAMatchCanBeSimulated() throws Exception {
        Browser sid = new Browser();
        Browser tom = new Browser();
        sid.get("/");
        sid.startMatch("TWENTY_OVER");
        sid.toss(1, "heads");
        sid.post("/startInnings", "matchId=1&bowlingTeamId=2&battingTeamId=1");
        tom.get("/");
        assertEquals(404, tom.post("/playOut", "matchId=1").statusCode(), "Tom can't play out Sid's match");

        HttpResponse<String> end = sid.post("/playOut", "matchId=1");
        assertEquals(200, end.statusCode());
        assertTrue(end.uri().toString().endsWith("/afterInnings?matchId=1"), "a refresh shouldn't post it again");
        assertTrue(end.body().contains("Match end"), end::body);
        assertEquals(200, sid.post("/playOut", "matchId=1").statusCode(), "a finished match isn't played on");
    }

    @Test
    void aWebSocketFromAnotherOriginIsRefused() throws Exception {
        Browser rae = new Browser();
        rae.get("/");
        assertThrows(ExecutionException.class, () -> rae.connectStomp("http://elsewhere.localhost:" + port));
        assertNotNull(rae.connectStomp("http://localhost:" + port));
    }

    @Test
    void rejectsATeamPlayingItself() throws Exception {
        Browser gina = new Browser();
        assertEquals(400, gina.post("/teams", "team1=1&team2=1&type=TEST").statusCode());
    }

    @Test
    void rejectsBadMatchFormsAsBadRequests() throws Exception {
        Browser ivy = new Browser();
        for (String path : List.of("/teams", "/selectXI")) {
            for (String form : List.of("team2=2&type=TEST", "team1=1&type=TEST", "team1=x&team2=2&type=TEST",
                    "team1=1&team2=99&type=TEST", "team1=1&team2=2&type=CRICKET", "team1=1&team2=2")) {
                assertEquals(400, ivy.post(path, form).statusCode(), path + " " + form);
            }
        }
    }

    private static List<String> bowlerNames(String html) {
        Matcher matcher = BOWLER_OPTION.matcher(html);
        return matcher.results().map(m -> m.group(1)).collect(Collectors.toList());
    }

    /** An HTTP client with its own cookie jar, i.e. its own client as far as the server can tell. */
    private class Browser {
        // Asks for pages as a browser does, so an error comes back as the error page rather than as JSON
        private static final String HTML = "text/html";

        private final CookieManager cookies = new CookieManager();
        private final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies)
                .followRedirects(HttpClient.Redirect.NORMAL).build();

        HttpResponse<String> get(String path) throws IOException, InterruptedException {
            return http.send(HttpRequest.newBuilder(uri(path)).header("Accept", HTML).build(),
                    HttpResponse.BodyHandlers.ofString());
        }

        /** Chooses England against South Africa and plays the default XI. */
        HttpResponse<String> startMatch(String type) throws IOException, InterruptedException {
            HttpResponse<String> selection = post("/teams", "team1=1&team2=2&type=" + type);
            assertEquals(200, selection.statusCode());
            return post("/selectXI", xiForm(type, picked(selection.body())));
        }

        /** Chooses England against South Africa, then wins the toss so either side may bat first. */
        HttpResponse<String> startMatchAndWinToss(String type) throws IOException, InterruptedException {
            HttpResponse<String> page = startMatch(type);
            assertEquals(200, toss(1, "heads").statusCode());
            return page;
        }

        /** Calls the toss as the match start page does, in the background. */
        HttpResponse<String> toss(long matchId, String call) throws IOException, InterruptedException {
            HttpRequest request = HttpRequest.newBuilder(uri("/toss"))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("matchId=" + matchId + "&call=" + call))
                    .build();
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<String> post(String path, String form) throws IOException, InterruptedException {
            HttpRequest request = HttpRequest.newBuilder(uri(path))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .header("Accept", HTML)
                    .POST(HttpRequest.BodyPublishers.ofString(form))
                    .build();
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        }

        HttpCookie clientCookie() {
            return cookies.getCookieStore().getCookies().stream()
                    .filter(c -> c.getName().equals(ClientSession.CLIENT_ID_COOKIE))
                    .findFirst().orElseThrow();
        }

        /** Gives the browser a client cookie, as if it had kept it from an earlier visit. */
        void keepCookie(String value) {
            HttpCookie cookie = new HttpCookie(ClientSession.CLIENT_ID_COOKIE, value);
            cookie.setPath("/");
            // As the cookie jar records the server's own, so that a replacement takes this one's place
            cookie.setDomain("localhost.local");
            cookie.setVersion(0);
            cookies.getCookieStore().add(uri("/"), cookie);
        }

        Stomp connectStomp() throws Exception {
            return connectStomp(null);
        }

        /**
         * @param origin the origin the handshake says its page came from, or {@code null} to say nothing
         */
        Stomp connectStomp(String origin) throws Exception {
            // A browser takes replies of any size, but this client stops at 8 KB unless told otherwise, and a reply
            // carries the whole match's progress for the charts
            WebSocketContainer container = ContainerProvider.getWebSocketContainer();
            container.setDefaultMaxTextMessageBufferSize(1 << 20);
            WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient(container));
            client.setMessageConverter(new JacksonJsonMessageConverter());
            client.setInboundMessageSizeLimit(1 << 20);

            WebSocketHttpHeaders handshakeHeaders = new WebSocketHttpHeaders();
            handshakeHeaders.add("Cookie", cookies.getCookieStore().getCookies().stream()
                    .map(HttpCookie::toString)
                    .collect(Collectors.joining("; ")));

            if (origin != null) {
                handshakeHeaders.setOrigin(origin);
            }

            StompSession session = client.connectAsync("ws://localhost:" + port + "/match-websocket", handshakeHeaders,
                    new StompSessionHandlerAdapter() {
                    }).get(5, TimeUnit.SECONDS);
            stompSessions.add(session);
            return new Stomp(session);
        }

        private URI uri(String path) {
            return URI.create("http://localhost:" + port + path);
        }
    }

    private static class Stomp {
        private final StompSession session;
        private final BlockingQueue<MatchState> replies = new LinkedBlockingQueue<>();

        Stomp(StompSession session) {
            this.session = session;
            session.subscribe("/user/queue/state", new StompFrameHandler() {
                @Override
                public Type getPayloadType(StompHeaders headers) {
                    return MatchState.class;
                }

                @Override
                public void handleFrame(StompHeaders headers, Object payload) {
                    replies.add((MatchState) payload);
                }
            });
        }

        MatchState bowl(Long matchId, String bowlerName) throws InterruptedException {
            NextOver nextOver = new NextOver();
            nextOver.matchId = matchId;
            nextOver.bowlerName = bowlerName;
            nextOver.position = position(matchId);
            return send("/match/bowler", nextOver);
        }

        MatchState state(Long matchId) throws InterruptedException {
            return send("/match/state", action(matchId, null));
        }

        MatchState nextOver(Long matchId) throws InterruptedException {
            return send("/match/nextOver", action(matchId, position(matchId)));
        }

        MatchState captain(Long matchId) throws InterruptedException {
            return send("/match/captain", action(matchId, position(matchId)));
        }

        MatchState declare(Long matchId) throws InterruptedException {
            return send("/match/declare", action(matchId, position(matchId)));
        }

        MatchState nextBatter(Long matchId, String batterName) throws InterruptedException {
            return nextBatter(matchId, batterName, null);
        }

        MatchState nextBatter(Long matchId, String batterName, BattingAggression aggression) throws InterruptedException {
            NextBatter nextBatter = new NextBatter();
            nextBatter.matchId = matchId;
            nextBatter.batterName = batterName;
            nextBatter.aggression = aggression;
            nextBatter.position = position(matchId);
            return send("/match/nextBatter", nextBatter);
        }

        MatchState field(Long matchId, FieldPreset preset, String bowlerName) throws InterruptedException {
            FieldChoice request = new FieldChoice();
            request.matchId = matchId;
            request.preset = preset;
            request.bowlerName = bowlerName;
            request.position = position(matchId);
            return send("/match/field", request);
        }

        MatchState customField(Long matchId, List<org.merrihurst.subtletungsten.model.field.Position> positions, FieldPreset preset, String bowlerName)
                throws InterruptedException {
            FieldChoice request = new FieldChoice();
            request.matchId = matchId;
            request.positions = positions;
            request.preset = preset;
            request.bowlerName = bowlerName;
            request.position = position(matchId);
            return send("/match/field", request);
        }

        MatchState keepField(Long matchId, String bowlerName, boolean keep) throws InterruptedException {
            FieldKeeping request = new FieldKeeping();
            request.matchId = matchId;
            request.bowlerName = bowlerName;
            request.keep = keep;
            request.position = position(matchId);
            return send("/match/keepField", request);
        }

        MatchState aggression(Long matchId, String batterName, BattingAggression aggression) throws InterruptedException {
            BatterAggression request = new BatterAggression();
            request.matchId = matchId;
            request.batterName = batterName;
            request.aggression = aggression;
            request.position = position(matchId);
            return send("/match/aggression", request);
        }

        /**
         * @return what an up-to-date page would be showing, or {@code null} if there's no innings in progress
         */
        private Position position(Long matchId) throws InterruptedException {
            return state(matchId).position();
        }

        private static MatchAction action(Long matchId, Position position) {
            MatchAction action = new MatchAction();
            action.matchId = matchId;
            action.position = position;
            return action;
        }

        private MatchState send(String destination, Object payload) throws InterruptedException {
            session.send(destination, payload);
            MatchState reply = replies.poll(5, TimeUnit.SECONDS);
            assertNotNull(reply, "no reply to " + destination);
            return reply;
        }
    }
}
