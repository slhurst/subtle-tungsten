package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.cricket.records.Records;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.WomensSeason;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.cricket.records.PlayerOfTheMatch;
import org.merrihurst.subtletungsten.league.cricket.CupRound;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.model.league.Classification;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A played fixture's summary scorecard, as television shows one: each innings' total with its best batting and
 * bowling. Any of the season's fixtures has one, whoever played it.
 */
@Controller
public class CareerScorecardController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;

    public CareerScorecardController(ClientSession clientSession, CareerService careers, ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
    }

    /**
     * @param href    the player's page, or {@code null} if they have none
     * @param figures e.g. {@code 78* (64)} for a batter or {@code 3/24 (10 ov)} for a bowler
     */
    record Figure(String name, String href, String figures) {
    }

    /**
     * @param heading e.g. {@code Kent, first innings}: the side and then {@code which}
     * @param href    the side's page, or {@code null} if it has none
     * @param total   e.g. {@code 245/6 dec (88.2 ov)}
     * @param target  the runs a fourth innings needed to win, or {@code null} for any other innings
     */
    record InningsCard(String heading, String club, String which, String href, String total, List<Figure> batters, List<Figure> bowlers, boolean anyBatters,
                       boolean anyBowlers, Integer target) {
    }

    /**
     * @param noFigures whether the inningses were kept without their batting and bowling, so only the totals show
     * @param noInnings whether none of the fixture's inningses were kept, as for one saved before they were. A match
     *                  abandoned without a ball had none to keep
     */
    record ScorecardPage(CareerPages.Menu menu, String home, String homeHref, String away, String awayHref, String competition, int week,
                         String score, String summary, Figure playerOfMatch, List<InningsCard> innings,
                         boolean noFigures, boolean noInnings) {
    }

    @GetMapping("/career/scorecard")
    public ModelAndView scorecard(@RequestParam("fixtureId") long fixtureId, HttpServletRequest request,
                                  HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        // A women's fixture is the women's competition's
        Career career = WomensSeason.isWomens(fixtureId) ? WomensSeason.view(visit.career().get())
                : visit.career().get();
        Fixture fixture = career.competition().fixtures().stream().filter(f -> f.id() == fixtureId).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No fixture " + fixtureId));
        FixtureResult kept = career.competition().results().stream().filter(r -> r.fixtureId() == fixtureId)
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Not played yet"));
        // The career keeps only the totals; the batting and bowling are with the full result
        FixtureResult result = careers.fullResult(visit.clientId(), fixtureId)
                .filter(full -> !ScoreSummary.of(full).innings().isEmpty()).orElse(kept);
        Clubs names = new Clubs(clubs, career);
        return PageModel.view("careerScorecard", page(CareerPages.menu(CareerPages.Page.FIXTURES, career), fixture,
                result, names, NameLinks.of(career, names, "scorecard-" + fixture.id()), Records.names(career)));
    }

    static ScorecardPage page(CareerPages.Menu menu, Fixture fixture, FixtureResult result, Clubs names,
                              NameLinks players, Map<Integer, String> playerNames) {
        String competition = fixture.isCup() ? CupRound.of(fixture.cupRound()).label()
                : fixture.division().label() + ", " + fixture.format().name().replace('_', ' ').toLowerCase();
        boolean limited = FixtureScores.isLimitedOvers(fixture);
        // What the clubs' pages lead back to
        String from = "scorecard-" + fixture.id();
        Map<Integer, Integer> battedBefore = new HashMap<>();
        List<InningsCard> cards = new ArrayList<>();
        for (InningsScore innings : ScoreSummary.of(result).innings()) {
            // One more than the other side has scored beyond what the chasers already have
            Integer target = cards.size() == 3 ? ScoreSummary.of(result).innings().subList(0, 3).stream()
                    .mapToInt(i -> i.clubId() == innings.clubId() ? -i.runs() : i.runs()).sum() + 1 : null;
            int nth = battedBefore.merge(innings.clubId(), 1, Integer::sum);
            String name = names.club(innings.clubId()).name();
            cards.add(card(name, limited ? "" : ", " + (nth == 1 ? "first" : "second") + " innings",
                    ClubPages.href(names, innings.clubId(), from), innings, target, players));
        }
        boolean noFigures = !cards.isEmpty() && ScoreSummary.of(result).innings().stream()
                .allMatch(i -> i.batters().isEmpty() && i.bowlers().isEmpty());
        return new ScorecardPage(menu, names.club(Sides.home(fixture)).name(),
                ClubPages.href(names, Sides.home(fixture), from), names.club(Sides.away(fixture)).name(),
                ClubPages.href(names, Sides.away(fixture), from), competition, fixture.week(), FixtureScores.of(fixture, result), result.summary(),
                playerOfMatch(fixture, result, names, players, playerNames), cards, noFigures,
                cards.isEmpty() && result.classification().status() != Classification.Status.NOT_STARTED);
    }

    /**
     * @return the player of the match and his side, or {@code null} without the players' figures to judge by
     */
    private static Figure playerOfMatch(Fixture fixture, FixtureResult result, Clubs names, NameLinks players,
                                        Map<Integer, String> playerNames) {
        return PlayerOfTheMatch.of(fixture, result).filter(p -> playerNames.containsKey(p.playerId())).map(p -> {
            String name = playerNames.get(p.playerId());
            return new Figure(name, players.href(name), names.club(p.clubId()).name());
        }).orElse(null);
    }

    private static InningsCard card(String club, String which, String href, InningsScore innings,
                                    Integer target, NameLinks players) {
        List<Figure> batters = innings.batters().stream().map(b -> new Figure(b.name(), players.href(b.name()),
                b.runs() + (b.notOut() ? "*" : "") + " (" + b.balls() + ")")).toList();
        List<Figure> bowlers = innings.bowlers().stream().map(b -> new Figure(b.name(), players.href(b.name()),
                b.wickets() + "/" + b.runs() + " (" + Scorecard.formatOvers(b.balls()) + " ov)")).toList();
        // Every innings has a total; the overs it took are worth saying even without a limit
        String total = FixtureScores.innings(innings, true);
        return new InningsCard(club + which, club, which, href, total, batters, bowlers, !batters.isEmpty(), !bowlers.isEmpty(), target);
    }
}
