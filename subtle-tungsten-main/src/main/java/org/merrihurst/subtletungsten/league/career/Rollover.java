package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.cricket.Matchmaking;
import org.merrihurst.subtletungsten.league.records.Records;
import org.merrihurst.subtletungsten.league.board.SeasonOutcome;
import org.merrihurst.subtletungsten.league.coaches.Coaching;
import org.merrihurst.subtletungsten.league.competition.ClubMove;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.SeasonMovement;
import org.merrihurst.subtletungsten.league.cricket.SeasonAwards;
import org.merrihurst.subtletungsten.league.cricket.SeasonReview;
import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.league.squad.PlayerModel;
import org.merrihurst.subtletungsten.league.competition.Rivalries;
import org.merrihurst.subtletungsten.league.world.YoungPlayers;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The turn of the year. {@link #roll} ends a season: the last of the money, promotion and relegation, the boards'
 * verdicts, the winter's development and retirements, contracts running out and the youth intake. {@link #begin} starts
 * one, and is what a new career starts with too: the fixture list, the boards' targets, sponsors and the pre-season
 * transfer window.
 * <p>
 * This class holds only the order things happen in, which is also the order of their news. The end of a season is in
 * the {@code Rollover*} classes, whose parts need things from one another, and the start of one in
 * {@link PreSeasonStep}s, which need only the career.
 */
final class Rollover {

    /**
     * How many rounds of business the pre-season window has, before the season starts.
     */
    static final int PRE_SEASON_ROUNDS = 3;
    /** The most works a club starts on its ground in a pre-season, which only one with money to spare reaches. */
    static final int MOST_WORKS_STARTED = 4;

    /**
     * The weeks of the money year after the season, which {@link RolloverMoney#offSeason} also counts.
     */
    static final int WINTER_WEEKS = Ledger.WEEKS - Weekly.SEASON_WEEKS;

    private final ClubRepository repository;
    private final YoungPlayers players;
    private final PlayerModel model;
    private final RolloverMoney money;
    private final RolloverDivisions clubDivisions;
    private final RolloverWinter winter;

    /** What starts a season, in the order it happens. */
    private final List<PreSeasonStep> preSeason;

    Rollover(ClubRepository repository, YoungPlayers players, PlayerModel model, Weekly weekly,
             Matchmaking.ClubChoicesFor choices) {
        this.repository = repository;
        this.players = players;
        this.model = model;
        this.money = new RolloverMoney(repository, weekly);
        this.clubDivisions = new RolloverDivisions(repository);
        this.winter = new RolloverWinter(repository, players);
        // Sponsors come before the targets, so the boards' idea of what a club takes in counts them
        this.preSeason = List.of(new PreSeasonFixtures(repository),
                (career, _) -> WomensSeason.begin(career, repository),
                new PreSeasonSponsors(repository, choices),
                new PreSeasonTargets(repository),
                new PreSeasonTickets(repository, choices),
                new PreSeasonBuilding(choices),
                new PreSeasonMarket(repository, players),
                (career, _) -> WomensWinter.preSeason(career, repository, players));
    }

    record Rolled(Career career, List<Decision> arrivals) {
    }

    // The end of a season

    /**
     * Ends the season of a career whose last week has been played, and starts the next.
     */
    Rolled roll(Career ended) {
        // The women's players are coached by the sides they ended the season with, judged against the divisions they
        // played in, before their season ends
        Map<Integer, Coaching> womensCoaching = CoachingStaff.coaching(ended, ended.women().divisions());
        Career start = WomensSeason.end(ended, repository);
        int season = start.season();
        List<NewsItem> news = new ArrayList<>();
        List<Decision> arrivals = new ArrayList<>();
        // Judged on the season as it was played, with those who played it at the ages they were
        List<SeasonReview.DivisionAwards> awards = SeasonAwards.of(ended);
        Clubs before = new Clubs(repository, start);

        Map<Division, LeagueTable> tables = Tables.all(start);
        Map<Integer, Club> pyramid = repository.clubs().stream()
                .collect(Collectors.toMap(Club::id, c -> c));
        Map<Integer, Ground> grounds = new HashMap<>();
        start.competition().divisions().keySet().forEach(id -> grounds.put(id, before.ground(id)));
        SeasonMovement movement = start.sport().structure().settle(Category.MEN, tables, pyramid, grounds,
                repository.northing());
        Map<Integer, Division> divisions = new HashMap<>();
        movement.divisions().forEach((division, members) -> members.forEach(id -> divisions.put(id, division)));
        Set<Integer> promoted = RolloverDivisions.moved(movement, ClubMove.Reason.PROMOTED);
        Set<Integer> relegated = RolloverDivisions.moved(movement, ClubMove.Reason.RELEGATED);
        CupState cup = start.competition().cup();

        // The season's prize money is banked before the winter's bills, which a club may need it to pay. The sponsors'
        // deals only change afterwards, as they pay through the winter as they stood.
        Career career = RolloverMoney.dividends(money.offSeason(money.season(start, before, tables, divisions,
                promoted, cup.winner(), news), news));
        Clubs clubs = new Clubs(repository, career);
        // Players are coached by the clubs they ended the season with, judged against the divisions they played in
        Map<Integer, Coaching> coaching = CoachingStaff.coaching(start);
        career = money.sponsorDeals(career, tables, divisions, cup.winner());
        career = RolloverDivisions.change(career, clubs, movement, divisions, news);
        // Players a sport's ladder moves up go with their contracts, judged on the season as it finished
        career = PlayerMoves.climb(career, start.competition().members(start.sport().pyramid()), clubs, news);
        Map<Division, Integer> champions = new TreeMap<>();
        tables.forEach((division, table) -> champions.put(division, table.clubIds().getFirst()));
        career = RolloverMoney.honoured(career, champions.values(), cup.winner());
        champions.forEach((division, club) -> news.add(new NewsItem(season, 24, clubs.club(club).name()
                + " are champions of " + division.inSentence())));
        if (cup.winner() != 0) {
            news.add(new NewsItem(season, 24, clubs.club(cup.winner()).name() + " won the "
                    + career.sport().structure().cupName(Category.MEN)));
        }
        RolloverDivisions.refusals(movement, clubs, season, career.userClub(), news);

        List<SeasonOutcome> outcomes = RolloverVerdicts.outcomes(ended, start, tables, awards, promoted, relegated);
        career = RolloverVerdicts.judge(career, ended, start, clubs, outcomes, divisions, news, arrivals);

        SeasonReview review = SeasonReview.of(start, tables)
                .withDivisionAwards(SeasonAwards.of(awards, Category.MEN));
        // From here on the clubs are in the divisions they'll play in next season
        career = career.withCompetition(career.competition().withDivisions(divisions));
        career = RolloverWinter.building(career);
        RolloverWinter.Developed developed = RolloverWinter.develop(career, clubs, coaching, model);
        Honour honour = new Honour(season, champions, cup.winner(), movement.moves(),
                review.withRetirements(SeasonReview.retirements(start, developed.retired())));
        career = developed.career();
        career = Groundspeople.winter(career, news);
        career = CoachingStaff.winter(career, news);
        career = Academies.winter(career, divisions, repository, players, model);
        // Before the contracts, whose wages the season's awards raise
        career = SeasonAwards.honour(career, awards);
        if (career.userClub().isPresent()) {
            news.addAll(SeasonAwards.news(awards, career.userClub().getAsInt(), season));
        }
        career = winter.contracts(career, news);
        career = Academies.leave(career, news);
        career = WomensWinter.winter(career, womensCoaching, repository, players, model, news);
        // Added after the rest of the winter's, as the latest news is what's read first
        news.addAll(developed.news());

        List<Fixture> followed = start.sport().structure().carriedOver(career.competition().fixtures());
        List<SeasonDeduction> carried = career.competition().deductions().stream()
                .filter(d -> d.season() > season).toList();
        List<Honour> honours = new ArrayList<>(career.competition().honours());
        honours.add(honour);
        Rivalries rivalries = start.sport().structure().afterSeason(start.competition().rivalries(),
                repository.rivalries(), tables.values(), start.competition().fixtures(),
                start.competition().results(), divisions);
        clubDivisions.rivalryNews(start, career, rivalries, news);
        Competition competition = new Competition(divisions, List.of(), List.of(), carried, CupState.start(),
                followed, career.competition().nextFixtureId(), honours, rivalries);
        career = career.withCompetition(competition).withOwn(List.of()).at(season + 1, 0);
        career = RolloverWinter.freshConditions(career);
        career = career.withNews(news);
        Rolled begun = begin(Records.remembering(start, career));
        arrivals.add(new Decision.NewSeason(season + 1));
        return new Rolled(begun.career(), arrivals);
    }

    // The start of a season

    /**
     * Starts the season the career is in the off-season of: makes the fixture list, sets the boards' targets, takes
     * the clubs' memberships, sponsors and building decisions, and runs the pre-season transfer window.
     */
    Rolled begin(Career start) {
        List<NewsItem> news = new ArrayList<>();
        Career career = start;
        for (PreSeasonStep step : preSeason) {
            career = step.apply(career, news);
        }
        // The winter's retirements and expired contracts, and the window's sales, take captains with them. One of
        // DressingRooms.forgetLeavers' three callers, with ClubService.act and DressingRooms.afterWeek
        career = DressingRooms.forgetLeavers(career, WomensSeason.forUser(career));
        career = career.withNews(List.of(new NewsItem(start.season(), 0, "The " + start.season()
                        + " season is about to start")))
                .withNews(news);
        return new Rolled(career, List.of());
    }
}
