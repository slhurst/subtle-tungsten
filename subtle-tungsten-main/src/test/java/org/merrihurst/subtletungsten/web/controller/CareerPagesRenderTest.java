package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.merrihurst.subtletungsten.web.TeamSheets;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Renders every career page, through its controller and the real Mustache views, and looks for the signs of a page
 * that has lost part of itself. Mustache shows a key nobody supplied as blank, so a page put together key by key fails
 * quietly: a heading with no words, a list with no items, a sentence with a gap in it. The pages are found from the
 * career's menu, so a page is checked as soon as it joins it, and the pages they lead to
 * (a player, a club, a scorecard) are found from their links.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CareerPagesRenderTest {

    /**
     * Elements that are never meant to be empty, since each says something or leads somewhere.
     */
    private static final Pattern EMPTY_ELEMENT = Pattern.compile(
            "<(h[1-6]|li|dt|dd|p|strong|th|caption|summary|label|button|a|ul|ol|dl|tbody|thead|tr|option)\\b[^>]*>\\s*</\\1>");

    /**
     * Writing that's left when a key in the middle of a sentence came out blank: "Position  (0 points)", "( )", "for .".
     * A page that means to write a space before a stop or a comma will be caught too, and should be written otherwise.
     */
    private static final Pattern GAP = Pattern.compile("\\(\\s*\\)|\\w\\s+[.,;:](?:\\s|<|$)|£(?![\\d-])|\\{\\{|}}");

    private static final Pattern DEEP_LINK = Pattern.compile(
            "href=\"(/career/(?:squad/player|market/player|clubs/\\d+|scorecard)[^\"]*)\"");

    @LocalServerPort
    int port;

    private final HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager())
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path.replace("&amp;", "&").replace("&#x3D;", "=")));
    }

    private String get(String path) throws IOException, InterruptedException {
        HttpResponse<String> response = send(request(path));
        assertEquals(200, response.statusCode(), () -> path + ": " + response.body());
        return response.body();
    }

    private String post(String path, String form) throws IOException, InterruptedException {
        return send(request(path).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))).body();
    }

    /**
     * Starts a career and plays its first week, so the pages have results, a table and a scorecard to show.
     */
    @BeforeAll
    void playAWeek() throws Exception {
        get("/");
        post("/career/new", "name=Sam&club=" + club() + "&seed=42");
        String hub = post("/career/continue", "");
        Pattern fixtureId = TeamSheets.FIXTURE;
        assertTrue(fixtureId.matcher(hub).find(), hub);
        // The club may have more than one fixture in the week, each of which holds it up until it's decided
        Matcher own = fixtureId.matcher(hub);
        for (int fixtures = 0; fixtures < 4 && own.find(); fixtures++) {
            String id = own.group(1);
            hub = post("/career/squad/pick", TeamSheets.form(get("/career/squad/pick?fixtureId=" + id), id,
                    "simulate"));
            own = fixtureId.matcher(hub);
        }
        assertTrue(hub.contains("id=\"latestResults\""), hub);
    }

    /**
     * @return the side the career is started at
     */
    String club() {
        return "18";
    }

    private static List<String> menuPages() {
        return CareerPages.links(null).stream().map(CareerPages.Link::path).toList();
    }

    @Test
    void everyPageInTheMenusRendersWhole() throws Exception {
        List<String> problems = new ArrayList<>();
        for (String path : menuPages()) {
            String page = get(path);
            problems.addAll(problems(path, page));
            if (!page.contains("class=\"nav-link active\" href=\"" + path + "\"")) {
                problems.add(path + ": the menu doesn't mark it as the page shown");
            }
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void everyPageTheMenusLeadToRendersWhole() throws Exception {
        Set<String> deep = new LinkedHashSet<>();
        for (String path : menuPages()) {
            Matcher links = DEEP_LINK.matcher(get(path));
            while (links.find()) {
                // One of each kind is enough: they share a template
                String link = links.group(1);
                String kind = link.replaceAll("[?\\d].*", "");
                if (deep.stream().noneMatch(d -> d.replaceAll("[?\\d].*", "").equals(kind))) {
                    deep.add(link);
                }
            }
        }
        assertTrue(deep.size() >= 4, () -> "players, market players, clubs and scorecards: " + deep);
        List<String> problems = new ArrayList<>();
        for (String path : deep) {
            problems.addAll(problems(path, get(path)));
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void theTablesPageChartsTheClubsPlaceOnceItHasPlayed() throws Exception {
        String page = get("/career/tables");
        assertTrue(page.contains("id=\"positionChart\""), page);
        assertTrue(page.contains("<title>Week 1: "), page);
        assertTrue(page.contains("id=\"rules\""), "the League's rules are shown");
    }

    @Test
    void theClubsSeasonRendersWholeAndIsLinkedBothWays() throws Exception {
        assertTrue(get("/career/fixtures").contains("href=\"/career/fixtures?club=mine\""));
        String page = get("/career/fixtures?club=mine");
        assertEquals(List.of(), problems("/career/fixtures?club=mine", page));
        assertTrue(page.contains("href=\"/career/fixtures\" id=\"back\""), page);
        assertTrue(page.contains("href=\"/career/scorecard?fixtureId="), "the first week's result is there");
    }

    @Test
    void theHubsMainButtonComesFirstAndIsTheOnlyOneItsKeyPresses() throws Exception {
        String hub = get("/career");
        assertTrue(hub.indexOf("id=\"nextTitle\"") < hub.indexOf("id=\"latestResults\""), hub);
        assertEquals(2, hub.split("aria-keyshortcuts=\"N\"", -1).length, hub);
        assertTrue(hub.contains("id=\"shortcutsDialog\"") && hub.contains("id=\"shortcutsOn\""), hub);
    }

    @Test
    void theHubPreviewsTheNextFixture() throws Exception {
        String hub = get("/career");
        assertTrue(hub.contains("id=\"pressPreview\""), hub);
    }

    @Test
    void theGuardFindsABlankKey() {
        String broken = "<html><head><title> · Subtle Tungsten</title></head><body><main><h1>Squad</h1>"
                + "<p>Position  (0 points from 0)</p><h2 class=\"h5\"></h2><ul></ul></main></body></html>";
        assertEquals(3, problems("/broken", broken).size(), () -> problems("/broken", broken).toString());
        String gap = "<html><head><title>Squad</title></head><body><main><h1>Squad</h1><p>Wage budget £ a year, for .</p></main></body></html>";
        assertEquals(2, problems("/gap", gap).size(), () -> problems("/gap", gap).toString());
    }

    /**
     * @return what's wrong with the page: no heading, an element with nothing in it, or a gap in its writing
     */
    static List<String> problems(String path, String html) {
        List<String> found = new ArrayList<>();
        // A heading may start with a link, as a scorecard's clubs do
        if (!Pattern.compile("<h1\\b[^>]*>\\s*(<a\\b[^>]*>\\s*)?[^<\\s]").matcher(html).find()) {
            found.add(path + ": no heading");
        }
        // Every page's title ends with the app's name, after the page's own, which a blank key would leave out
        if (!Pattern.compile("<title>\\s*[^\\s<·]").matcher(html).find()) {
            found.add(path + ": no title of its own");
        }
        String shown = shown(html);
        Matcher empty = EMPTY_ELEMENT.matcher(shown);
        while (empty.find()) {
            found.add(path + ": empty " + empty.group());
        }
        // Tags go without a trace, as a link in a list ("<a>Alfie</a>, ") is followed by its comma
        String text = shown.replaceAll("<[^>]*>", "");
        Matcher gap = GAP.matcher(text);
        while (gap.find()) {
            int from = Math.max(0, gap.start() - 40);
            found.add(path + ": a gap in \"" + text.substring(from, Math.min(text.length(), gap.end() + 20))
                    .replaceAll("\\s+", " ").strip() + "\"");
        }
        return found;
    }

    /**
     * @return the page without what isn't shown as written: scripts, styles, templates for scripts, and hidden parts
     */
    private static String shown(String html) {
        return html.replaceAll("(?s)<(script|style|template|svg)\\b.*?</\\1>", "")
                .replaceAll("(?s)<head>.*?</head>", "");
    }
}
