package org.merrihurst.subtletungsten.league.motorsport;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.function.IntFunction;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;

import org.merrihurst.subtletungsten.league.competition.CompetitionStructure;
import org.merrihurst.subtletungsten.league.competition.CupRoundDraw;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.Rivalries;
import org.merrihurst.subtletungsten.league.competition.SeasonMovement;
import org.merrihurst.subtletungsten.league.finance.GroundRequirement;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.Rivalry;

/**
 * The motorsport's competitions: a calendar of races at circuits of their own, with every team of a series in each, no
 * cup, and no team moving between series.
 */
final class RaceCalendar implements CompetitionStructure {

    static final RaceCalendar INSTANCE = new RaceCalendar();

    /**
     * Races in a season, one a week from the first.
     */
    static final int ROUNDS = 10;

    @Override
    public int cupRounds() {
        return 0;
    }

    @Override
    public String cupRoundLabel(int round) {
        throw new IllegalArgumentException("A motorsport has no cup");
    }

    @Override
    public CupRoundDraw drawCup(Category category, int round, int season, List<Integer> through,
                                List<Integer> outside, Map<Division, List<Integer>> members, long firstFixtureId,
                                RandomGenerator random) {
        throw new UnsupportedOperationException("A motorsport has no cup");
    }

    @Override
    public List<Fixture> schedule(Category category, int season, Map<Division, List<Integer>> members,
                                  List<Rivalry> rivalries, List<Fixture> lastFourDay, List<Fixture> alongside,
                                  long firstFixtureId, RandomGenerator random) {
        List<Fixture> fixtures = new ArrayList<>();
        long id = firstFixtureId;
        for (int round = 1; round <= ROUNDS; round++) {
            for (Division series : Ladder.PYRAMID.of(category)) {
                List<Integer> teams = members.getOrDefault(series, List.of()).stream().sorted().toList();
                if (teams.size() >= 2) {
                    fixtures.add(new Fixture(id++, season, round, Ladder.GRAND_PRIX, series, 0, teams, true));
                }
            }
        }
        return fixtures;
    }

    @Override
    public SeasonMovement settle(Category category, Map<Division, LeagueTable> tables, Map<Integer, Club> clubs,
                                 Map<Integer, Ground> grounds, ToDoubleFunction<Club> northing) {
        // Teams keep their series: it's drivers who climb the ladder, which is the market's business
        Map<Division, List<Integer>> divisions = new java.util.HashMap<>();
        tables.forEach((series, table) -> divisions.put(series, table.clubIds().stream().sorted().toList()));
        return new SeasonMovement(divisions, List.of(), List.of());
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

    /**
     * A race is at a circuit of the calendar's, which belongs to no team.
     */
    @Override
    public OptionalInt host(Fixture fixture) {
        return OptionalInt.empty();
    }

    @Override
    public String billing(Fixture fixture, IntFunction<String> names) {
        return "Round " + fixture.week() + ", a field of " + fixture.entrants().size();
    }
}
