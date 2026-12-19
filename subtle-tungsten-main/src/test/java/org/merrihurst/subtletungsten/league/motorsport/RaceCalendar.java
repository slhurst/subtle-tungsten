package org.merrihurst.subtletungsten.league.motorsport;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.function.IntFunction;
import java.util.function.IntUnaryOperator;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;

import org.merrihurst.subtletungsten.league.competition.CompetitionStructure;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.PlayerMove;
import org.merrihurst.subtletungsten.league.competition.Rivalries;
import org.merrihurst.subtletungsten.league.competition.SeasonCalendar;
import org.merrihurst.subtletungsten.league.competition.SeasonMovement;
import org.merrihurst.subtletungsten.league.competition.Standings;
import org.merrihurst.subtletungsten.league.finance.GroundRequirement;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.Rivalry;

/**
 * The motorsport's competitions: a calendar of races at circuits of their own, with every team of a series in each, no
 * cup, which it needn't say anything of, and no team moving between series. Nothing carries over from one season's
 * calendar to the next.
 */
final class RaceCalendar implements CompetitionStructure {

    static final RaceCalendar INSTANCE = new RaceCalendar();

    /**
     * Races in a season, a fortnight apart, the last in the season's last week, so that a season ends with its title
     * decided on the road.
     */
    static final int ROUNDS = 10;
    static final int WEEKS_APART = 2;

    @Override
    public List<Fixture> schedule(Category category, int season, Map<Division, List<Integer>> members,
                                  List<Rivalry> rivalries, List<Fixture> carried, List<Fixture> alongside,
                                  long firstFixtureId, RandomGenerator random) {
        List<Fixture> fixtures = new ArrayList<>();
        long id = firstFixtureId;
        for (int round = 1; round <= ROUNDS; round++) {
            for (Division series : Ladder.PYRAMID.of(category)) {
                List<Integer> teams = members.getOrDefault(series, List.of()).stream().sorted().toList();
                if (teams.size() >= 2) {
                    int week = SeasonCalendar.WEEKS - WEEKS_APART * (ROUNDS - round);
                    fixtures.add(new Fixture(id++, season, week, Ladder.GRAND_PRIX, series, 0, teams, true));
                }
            }
        }
        return fixtures;
    }

    @Override
    public SeasonMovement settle(Category category, Map<Division, LeagueTable> tables, Map<Integer, Club> clubs,
                                 Map<Integer, Ground> grounds, ToDoubleFunction<Club> northing) {
        // Teams keep their series: it's drivers who climb the ladder ({@link #climb})
        Map<Division, List<Integer>> divisions = new java.util.HashMap<>();
        tables.forEach((series, table) -> divisions.put(series, table.clubIds().stream().sorted().toList()));
        return new SeasonMovement(divisions, List.of(), List.of());
    }

    /**
     * The ladder: each series' champion driver takes the seat of the weakest driver at the series above's last team,
     * who drops into theirs. Teams stay in their series.
     */
    @Override
    public List<PlayerMove> climb(Category category, Map<Division, Standings> players,
                                  Map<Division, List<Integer>> members, Map<Integer, List<Integer>> rosters,
                                  IntUnaryOperator ability) {
        Map<Integer, Integer> clubOf = new HashMap<>();
        rosters.forEach((club, drivers) -> drivers.forEach(driver -> clubOf.put(driver, club)));
        List<PlayerMove> moves = new ArrayList<>();
        for (Division series : Ladder.PYRAMID.of(category)) {
            Standings standings = players.get(series);
            if (series.above() == null || standings == null || standings.order().isEmpty()) {
                continue;
            }
            int champion = standings.order().getFirst();
            int topTeam = members.get(series.above()).stream().max(Integer::compare).orElseThrow();
            int replaced = rosters.get(topTeam).stream().min(Comparator.comparingInt(ability::applyAsInt)
                    .thenComparingInt(d -> d)).orElseThrow();
            int championsTeam = clubOf.get(champion);
            moves.add(new PlayerMove(champion, championsTeam, topTeam));
            moves.add(new PlayerMove(replaced, topTeam, championsTeam));
            // Each later series is judged on who's where once this one has moved
            clubOf.put(champion, topTeam);
            clubOf.put(replaced, championsTeam);
            rosters = moved(rosters, champion, championsTeam, topTeam);
            rosters = moved(rosters, replaced, topTeam, championsTeam);
        }
        return moves;
    }

    private static Map<Integer, List<Integer>> moved(Map<Integer, List<Integer>> rosters, int driver, int from,
                                                     int to) {
        Map<Integer, List<Integer>> next = new HashMap<>(rosters);
        next.put(from, rosters.get(from).stream().filter(d -> d != driver).toList());
        List<Integer> joined = new ArrayList<>(rosters.getOrDefault(to, List.of()));
        joined.add(driver);
        next.put(to, joined);
        return next;
    }

    @Override
    public Rivalries afterSeason(Rivalries before, List<Rivalry> geography, Collection<LeagueTable> tables,
                                 List<Fixture> fixtures, Collection<FixtureResult> results,
                                 Map<Integer, Division> next) {
        return before;
    }

    /**
     * A race belongs to the calendar, at a circuit of its own, so no team hosts it.
     */
    @Override
    public OptionalInt host(Fixture fixture) {
        return OptionalInt.empty();
    }

    @Override
    public String billing(Fixture fixture, IntFunction<String> names) {
        return fixture.division().label() + ", round " + fixture.week();
    }

    @Override
    public GroundRequirement requirementOf(Division division) {
        return GroundRequirement.NONE;
    }
}
