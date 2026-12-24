package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A career played through its pages: started, looked at, and carried on.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CareerPagesTest {

    @LocalServerPort
    int port;

    private final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager())
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private String get(String path) throws IOException, InterruptedException {
        HttpResponse<String> response = send(request(path));
        assertEquals(200, response.statusCode(), response::body);
        return response.body();
    }

    private HttpResponse<String> post(String path, String form) throws IOException, InterruptedException {
        return send(request(path).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)));
    }

    /**
     * Confirms the side on the fixture's team sheet as it opens, with the button for the action.
     */
    private HttpResponse<String> confirm(String fixtureId, String action) throws IOException, InterruptedException {
        return post("/career/squad/pick", TeamSheets.form(get("/career/squad/pick?fixtureId=" + fixtureId), fixtureId,
                action));
    }

    @Test
    void aCareerIsStartedLookedAtAndCarriedOn() throws Exception {
        String menu = get("/");
        assertTrue(menu.contains("href=\"/career/menu\""), "the menu links to careers");
        assertFalse(menu.contains("href=\"/teams\""), "single matches are only offered under their profile");
        assertFalse(menu.contains("Continue a match"), "there are no matches to list");
        assertEquals(404, send(request("/teams")).statusCode());
        assertEquals(404, post("/teams", "team1=1&team2=2&type=TWENTY_OVER").statusCode());
        assertEquals(404, post("/selectXI", "team1=1&team2=2&type=TWENTY_OVER").statusCode());

        // Without a career, every page sends the browser to start one
        for (String page : new String[]{"/career/menu", "/career", "/career/tables", "/career/fixtures", "/career/cup",
                "/career/scorecard?fixtureId=1"}) {
            assertTrue(get(page).contains("Start a career"), page);
        }
        String picker = get("/career/new");
        assertTrue(picker.contains("An unknown manager"));
        assertTrue(picker.contains("data-about=\"A first-class county in the") && picker.contains("It plays at "),
                "each club says what it's like");
        assertTrue(get("/career/new?seed=42").contains("value=\"42\""), "the picker is for the seed asked about");
        assertEquals(400, post("/career/new", "name=&club=unknown&seed=1").statusCode());
        assertEquals(400, post("/career/new", "name=Sam&club=999&seed=1").statusCode());
        assertEquals(400, post("/career/new", "name=Sam&club=abc&seed=1").statusCode());

        assertFalse(menu.contains("href=\"/resume\""), "there's nothing yet to resume");
        assertEquals(URI.create("http://localhost:" + port + "/"), send(request("/resume")).uri());

        HttpResponse<String> started = post("/career/new", "name=Sam&club=18&seed=42");
        assertEquals(200, started.statusCode(), started.body());
        String withCareer = get("/");
        assertTrue(withCareer.contains("href=\"/resume\"") && withCareer.contains("Kent · Pre-season"), withCareer);
        assertTrue(withCareer.contains("Your career") && !withCareer.contains("href=\"/career/menu\"")
                && withCareer.contains("href=\"/career/new\""), "the career has one card, which can start another");
        assertTrue(get("/resume").contains("You are the new manager of"), "Resume carries on with the career");
        assertTrue(started.body().contains("Continue"), started.body());
        assertTrue(started.body().contains("You are the new manager of"));
        assertTrue(started.body().contains("id=\"firstSteps\""), "the first pre-season explains the career");
        assertTrue(started.body().contains("Not started"), "no place in the table before a match is played");
        assertFalse(started.body().contains("Resign"), "resigning is on the board's page, not the hub");

        String tables = get("/career/tables");
        assertTrue(tables.contains("County Championship"), tables);
        assertTrue(tables.contains("Scoring system") && tables.contains("Can't be drawn"), tables);
        assertTrue(get("/career/tables?division=NATIONAL_NORTH").contains("National"));
        assertEquals(400, send(request("/career/tables?division=NOPE")).statusCode());
        assertTrue(tables.contains("id=\"formats\""), "a table for each format");
        assertTrue(get("/career/tables?division=ONE&format=T20").contains("T20 matches only"));
        assertEquals(400, send(request("/career/tables?division=ONE&format=NOPE")).statusCode());
        assertTrue(tables.contains("id=\"categories\"") && tables.contains("Women&#39;s")
                || tables.contains("Women's"), "a tab for the women's tables");
        String womens = get("/career/tables?division=WOMEN_CHAMPIONSHIP");
        assertTrue(womens.contains("Women's Championship") || womens.contains("Women&#39;s Championship"), womens);
        // Which sides they are is the Women's League's history's for the seed
        assertTrue(womens.split(" Women<", -1).length > 10, womens);
        String womensHonours = get("/career/honours?category=WOMEN");
        assertTrue(womensHonours.contains("Most Women&#39;s Cups") || womensHonours.contains("Most Women's Cups"),
                womensHonours);
        assertTrue(womensHonours.contains("1926"), "the Women's League's first season");
        assertFalse(womens.contains("id=\"prizes\""), "the women aren't paid prizes yet");
        assertTrue(get("/career/fixtures").contains("Week 1"));
        assertTrue(tables.contains("<a href=\"/career/clubs/"), "the tables lead to the clubs' pages");
        assertTrue(get("/career/fixtures").contains("<a href=\"/career/clubs/"), "and the fixtures do");
        assertTrue(get("/career/fixtures?week=24").contains("Week 24"));
        assertTrue(get("/career/fixtures?week=17").contains("Day-night, pink ball"), "the day-night round is marked");
        assertFalse(get("/career/fixtures").contains("Day-night, pink ball"), "and no other week");
        assertTrue(get("/career/cup").contains("hasn't been drawn"));
        String womensCup = get("/career/cup?category=WOMEN");
        assertTrue(womensCup.contains("The Women&#39;s Cup") || womensCup.contains("The Women's Cup"), womensCup);
        assertFalse(womensCup.contains("id=\"cupPrizes\""), "the women aren't paid prizes yet");

        String next = post("/career/continue", "").body();
        assertTrue(next.contains("Your fixture"), next);
        assertTrue(next.contains("id=\"fixtureDetail\"") && next.contains("id=\"hubTable\""),
                "the hub says where the fixture is and shows the table around the club");
        String id = TeamSheets.fixtureId(next);
        // Somebody else's fixture; which one is the user's depends on the world the seed makes
        String other = "1".equals(id) ? "2" : "1";
        assertEquals(404, send(request("/career/scorecard?fixtureId=" + id)).statusCode(), "it isn't played yet");
        assertEquals(409, post("/career/play", "fixtureId=" + other).statusCode());
        assertEquals(409, post("/career/simulate", "fixtureId=" + other).statusCode());
        assertEquals(400, post("/career/job", "action=dance").statusCode());
        assertEquals(409, post("/career/job", "action=accept&clubId=1").statusCode());
        assertEquals(409, post("/career/job", "action=apply&clubId=999").statusCode());

        assertFalse(next.contains("id=\"latestResults\""), "nothing has been played yet");
        String simulated = confirm(id, "simulate").body();
        assertTrue(simulated.contains("Continue") || simulated.contains("Your fixture"), simulated);
        // The club may have another fixture the same week, which holds the week up until it's decided too
        // Every fixtureId on the hub is the one fixture's, so it doesn't matter which the pattern finds
        for (int more = 0; !simulated.contains("id=\"latestResults\"") && more < 3; more++) {
            simulated = confirm(TeamSheets.fixtureId(simulated), "simulate").body();
        }
        // Then the week is played at once, and the hub says how the club's matches went
        assertTrue(simulated.contains("id=\"latestResults\"") && simulated.contains("(week 1)"), simulated);
        assertTrue(simulated.matches("(?s).*class=\"badge [^\"]+ me-1\">(Won|Lost|Tied|Drawn|No result|Abandoned)</span>.*"),
                simulated);
        String season = get("/career/fixtures?club=mine");
        assertTrue(season.contains("href=\"/career/scorecard?fixtureId=" + id + "\""),
                "the club's season has the result and its scorecard");
        assertTrue(season.contains("Week 2, April."), "and the fixtures still to come");
        assertTrue(season.contains("href=\"/career/fixtures\" id=\"back\""), "with a way back");
        assertTrue(get("/career/fixtures").contains("href=\"/career/fixtures?club=mine\""), "and a way there");
        assertTrue(simulated.contains("href=\"/career/scorecard?fixtureId=" + id + "\""), "the hub leads to its scorecard");
        String scorecard = get("/career/scorecard?fixtureId=" + id);
        assertTrue(scorecard.contains("id=\"scorecardSummary\""), scorecard);
        // Unless rain stopped it before it began, it was kept with its batting and bowling
        assertTrue(scorecard.contains("Batting") || scorecard.contains("abandoned"), scorecard);
        assertEquals(404, send(request("/career/scorecard?fixtureId=999999999")).statusCode());
        assertTrue(get("/career/cup").contains("Round") || get("/career/cup").contains("hasn't"));
    }

    @Test
    void startingAnotherCareerNeedsConfirmingBecauseItReplacesTheFirst() throws Exception {
        get("/");
        assertFalse(get("/career/new").contains("name=\"replace\""));
        assertEquals(200, post("/career/new", "name=Sam&club=18&seed=11").statusCode());
        assertTrue(get("/career/new").contains("name=\"replace\""));
        String choice = get("/career/menu");
        assertTrue(choice.contains("href=\"/career\"") && choice.contains("href=\"/career/new\""),
                "the main menu's way into careers offers carrying on or starting again, not the career itself");
        assertTrue(choice.contains("Pre-season"), choice);
        assertEquals(409, post("/career/new", "name=Sam&club=18&seed=12").statusCode());
        assertEquals(200, post("/career/new", "name=Sam&club=18&seed=12&replace=yes").statusCode());
    }

    @Test
    void anUnknownManagerStartsWithoutAChosenClub() throws Exception {
        get("/");
        HttpResponse<String> started = post("/career/new", "name=Nobody&club=unknown&seed=3");
        assertEquals(200, started.statusCode(), started.body());
        assertTrue(started.body().contains("National"), started.body());
    }

    @Test
    void aCareerCanBePlayedAsARealMatch() throws Exception {
        get("/");
        post("/career/new", "name=Sam&club=18&seed=7");
        String next = post("/career/continue", "").body();
        assertFalse(next.contains("id=\"firstSteps\""), "once the season starts the help is gone");
        HttpResponse<String> played = confirm(TeamSheets.fixtureId(next), "play");
        assertEquals(200, played.statusCode(), played.body());
        assertTrue(played.body().contains("id=\"careerHub\" class=\"btn btn-sm theme-toggle main-menu me-2\" href=\"/career\""),
                "the match's pages lead back to the career's hub");
        String hub = get("/career");
        assertTrue(hub.contains("Back to the match"), hub);
        // Leaving a match for the hub plays the rest of its week only once it's over, and never for another match
        String matchId = played.uri().toString().replaceAll(".*matchId=(\\d+).*", "$1");
        assertTrue(post("/career/afterMatch", "matchId=" + matchId).body().contains("Back to the match"));
        HttpResponse<String> stranger = post("/career/afterMatch", "matchId=999999");
        assertTrue(stranger.uri().getPath().endsWith("/career") && stranger.body().contains("Back to the match"));
        String menu = get("/");
        assertTrue(menu.contains("Your match: "), "the menu says Resume goes to the career's match");
        assertTrue(menu.contains("Continue a match"), "a career's matches are listed without single matches");
        HttpResponse<String> resumed = send(request("/resume"));
        assertTrue(resumed.uri().toString().contains("/match?matchId="), "Resume goes to the match the career awaits");
        assertTrue(post("/career/continue", "").body().contains("Back to the match"));

        // Played out, the match's end leads to the hub, which plays the rest of its week once, however often it's asked
        String toss = post("/toss", "matchId=" + matchId + "&call=tails").body();
        // The coin falls as the career's seed has it, heads for this one, so the opposition chooses
        assertTrue(toss.contains("\"won\":false"), toss);
        String batting = toss.replaceAll(".*\"battingTeamId\":(\\d+).*", "$1");
        String bowling = toss.replaceAll(".*\"bowlingTeamId\":(\\d+).*", "$1");
        HttpResponse<String> innings = post("/startInnings", "matchId=" + matchId + "&battingTeamId=" + batting
                + "&bowlingTeamId=" + bowling);
        assertEquals(200, innings.statusCode());
        assertTrue(innings.body().contains("id=\"careerContext\" class=\"label mb-1\">"),
                "the scoreboard says what the match is in the career");
        String end = post("/playOut", "matchId=" + matchId).body();
        assertTrue(end.contains("action=\"/career/afterMatch\"") && !end.contains("New match"), end);
        String week = "Season 2027, week ";
        String after = post("/career/afterMatch", "matchId=" + matchId).body();
        // The club's other fixture of the week, if it has one, holds the week up until it's simulated too
        if (after.contains("id=\"pickFirst\"")) {
            after = confirm(TeamSheets.fixtureId(after), "simulate").body();
        }
        assertTrue(after.contains("id=\"latestResults\""), after);
        String weekAfter = after.replaceAll("(?s).*" + week + "(\\d+).*", "$1");
        // Once the week is played the match is no longer the career's, so an end page left open can't move it on
        assertFalse(get("/afterInnings?matchId=" + matchId).contains("action=\"/career/afterMatch\""));
        assertTrue(post("/career/afterMatch", "matchId=" + matchId).body().matches("(?s).*" + week + weekAfter + "\\D.*"),
                "asking again doesn't move the career on");
    }
}
