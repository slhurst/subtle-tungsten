package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.honours.Honour;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Contract;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.SeasonReview;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.records.Bests;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A season's figures once it has been played: its leaders on the review page and a player's season on his own.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CareerSeasonStatsPageTest {

    @LocalServerPort
    int port;

    @Autowired
    CareerRepository careers;

    private final HttpClient http = HttpClient.newHttpClient();

    private String get(UUID client, String path) throws IOException, InterruptedException {
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Cookie", ClientSession.CLIENT_ID_COOKIE + "=" + client).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response::body);
        return response.body();
    }

    @Test
    void theReviewNamesEachCompetitionsLeadersAndAPlayerHasHisSeason() throws Exception {
        Career career = Worlds.afterFirstSeason();
        int season = career.season() - 1;
        int club = career.userClub().orElseThrow();
        SeasonReview review = SeasonReview.of(career.competition().honours().getLast());
        assertEquals(CountyPyramid.PYRAMID.of(Category.MEN).size() + 1, review.leaders().size(), "every division and the cup");
        assertTrue(review.leaders().stream().allMatch(l -> l.runs().size() == SeasonReview.LEADERS));
        assertFalse(review.awards().isEmpty());

        UUID client = UUID.randomUUID();
        careers.start(client, career);
        String page = get(client, "/career/review?season=" + season);
        assertTrue(page.contains("id=\"leaders\""), page);
        assertTrue(page.contains("<h3 class=\"h6 mt-3\">County Championship</h3>"), page);
        assertTrue(page.contains("<h3 class=\"h6 mt-3\">Challenge Cup</h3>"), page);
        assertTrue(page.contains("Top run-scorer"), page);

        int player = career.market().contracts().stream().filter(c -> c.clubId() == club).mapToInt(Contract::playerId)
                .filter(id -> !career.squads().records().getOrDefault(id,
                        org.merrihurst.career.squad.CareerRecord.NONE).of(season).isEmpty())
                .findFirst().orElseThrow();
        String figures = get(client, "/career/squad/player?id=" + player);
        assertTrue(figures.contains("Season by season"), figures);
        assertTrue(figures.contains("<tr><td>" + season + "</td>"), figures);
    }

    @Test
    void aLeaderWithoutAnAverageOrAClubIsShownWithoutThem() throws Exception {
        Career career = Worlds.afterFirstSeason();
        int club = career.userClub().orElseThrow();
        List<Honour> honours = new ArrayList<>(career.competition().honours());
        Honour last = honours.removeLast();
        SeasonReview.Leaders leaders = new SeasonReview.Leaders(CountyPyramid.ONE,
                List.of(new SeasonReview.Leader(1, "Never Out", club, 3, 140, null)), List.of(),
                List.of(new SeasonReview.Leader(2, "Long Gone", 0, 3, 9, null)));
        honours.add(new Honour(last.season(), last.champions(), last.cupWinner(), last.moves(),
                new SeasonReview(SeasonReview.of(last).tables(), List.of(), List.of(leaders), List.of())));
        UUID client = UUID.randomUUID();
        careers.start(client, career.withCompetition(career.competition().withHonours(honours)));

        String page = get(client, "/career/review");
        assertTrue(page.contains("<li class=\"fw-semibold\">Never Out ("), page);
        assertTrue(page.contains("): 140</li>"), page);
        assertTrue(page.contains("<li>Long Gone: 9</li>"), page);
        assertTrue(page.contains("<p class=\"small mb-0\">None.</p>"), "nobody took a wicket");
    }

    @Test
    void theSeasonsAndTheUsersSidesBestsAreShownOnTheReview() throws Exception {
        Career career = Worlds.afterFirstSeason();
        int club = career.userClub().orElseThrow();
        List<Honour> honours = new ArrayList<>(career.competition().honours());
        Honour last = honours.removeLast();
        int other = career.competition().divisions().keySet().stream().filter(c -> c != club).findFirst()
                .orElseThrow();
        SeasonReview review = SeasonReview.of(last).withBests(List.of(
                new SeasonReview.BestList(Bests.Kind.PARTNERSHIP, CricketFormats.T20, 0,
                        List.of(new SeasonReview.Best("Ann and Bea", 140, 1, 4, club, other, 6))),
                new SeasonReview.BestList(Bests.Kind.FIGURES, CricketFormats.FOUR_DAY, club,
                        List.of(new SeasonReview.Best("Cat", 7, 41, 0, club, other, 3)))));
        honours.add(new Honour(last.season(), last.champions(), last.cupWinner(), last.moves(), review));
        UUID client = UUID.randomUUID();
        careers.start(client, career.withCompetition(career.competition().withHonours(honours)));

        String page = get(client, "/career/review");
        assertTrue(page.contains("id=\"seasonBests\""), page);
        assertTrue(page.contains("<tr class=\"fw-semibold\"><td class=\"text-end text-nowrap\">140*</td><td>Ann and Bea</td>"),
                page);
        assertTrue(page.contains("4th wicket, "), page);
        assertTrue(page.contains("id=\"clubBests\""), page);
        assertTrue(page.contains("<td class=\"text-end text-nowrap\">7 for 41</td><td>Cat</td>"), page);
    }
}
