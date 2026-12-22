package org.merrihurst.career;

import org.merrihurst.career.competition.LeagueTable;
import org.merrihurst.career.competition.PlayerChampionship;
import org.merrihurst.career.competition.PointsDeduction;
import org.merrihurst.career.competition.Standing;
import org.merrihurst.career.competition.Standings;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The season's tables, worked out from the fixtures and results as they stand.
 */
public final class Tables {

    private Tables() {
    }

    public static LeagueTable of(Career career, Division division) {
        return of(career, division, career.competition().results());
    }

    /**
     * Where a club stood once a week's matches were in.
     */
    public record WeekPosition(int week, int position, int points) {
    }

    /**
     * A club's place in its division's league through the season, worked out again from the results so far, so that
     * nothing more is saved. A points deduction isn't dated, so it counts from the first week, which keeps the last
     * place the one the table shows now.
     *
     * @return a place for each week from the club's first league match to the division's latest result, or none before
     * the club has played
     */
    public static List<WeekPosition> byWeek(Career career, Division division, int clubId) {
        Competition competition = career.competition();
        Set<Long> played = competition.results().stream().map(FixtureResult::fixtureId).collect(Collectors.toSet());
        List<Fixture> counted = competition.fixtures().stream()
                .filter(f -> !f.isCup() && f.division() == division && played.contains(f.id()))
                .toList();
        OptionalInt first = counted.stream().filter(f -> f.involves(clubId)).mapToInt(Fixture::week).min();
        if (first.isEmpty()) {
            return List.of();
        }
        int last = counted.stream().mapToInt(Fixture::week).max().orElseThrow();
        Map<Long, Integer> weekOf = counted.stream().collect(Collectors.toMap(Fixture::id, Fixture::week));
        // Picked out once, as each week's table would otherwise go through every division's results
        List<FixtureResult> divisionResults = competition.results().stream()
                .filter(r -> weekOf.containsKey(r.fixtureId()))
                .toList();
        return IntStream.rangeClosed(first.getAsInt(), last).mapToObj(week -> {
            List<FixtureResult> soFar = divisionResults.stream()
                    .filter(r -> weekOf.get(r.fixtureId()) <= week)
                    .toList();
            Standing standing = of(career, division, soFar).standingOf(clubId);
            return new WeekPosition(week, standing.position(), standing.points());
        }).toList();
    }

    private static LeagueTable of(Career career, Division division, List<FixtureResult> results) {
        Competition competition = career.competition();
        List<PointsDeduction> deductions = competition.deductions().stream()
                .filter(d -> d.season() == career.season())
                .map(SeasonDeduction::deduction)
                .toList();
        // Lots are drawn from the same generator each time, so a table never reorders between looks
        return LeagueTable.of(division, competition.members(career.sport().pyramid()).get(division), competition.fixtures(),
                results, deductions, career.sport().points().forSeason(career), career.sport().table(),
                Streams.of(career.seed(), Purpose.LOTS, career.season(), 0));
    }

    /**
     * The division's table of one format's matches alone, which decides nothing but the format's prize
     * ({@link #formatWinners}): promotion, relegation and the title go by the whole table. A points deduction is the
     * whole table's, so it isn't taken off here.
     */
    public static LeagueTable of(Career career, Division division, CompetitionFormat format) {
        Competition competition = career.competition();
        List<Fixture> fixtures = competition.fixtures().stream().filter(f -> format.equals(f.format())).toList();
        // Lots of the format's own, so that the whole table's are drawn as they always were
        return LeagueTable.of(division, competition.members(career.sport().pyramid()).get(division), fixtures,
                competition.results(), List.of(), career.sport().points().forSeason(career), career.sport().table(),
                Streams.of(career.seed(), Purpose.LOTS, career.season(), 0, 2 + format.rank()));
    }

    /**
     * @return the formats the division's league matches are played in, in their order, if there's more than one;
     * otherwise none, since a format's table would only be the whole table again, as a race series' is
     */
    public static List<CompetitionFormat> formats(Career career, Division division) {
        List<CompetitionFormat> formats = career.competition().fixtures().stream()
                .filter(f -> !f.isCup() && division.equals(f.division()))
                .map(Fixture::format)
                .distinct()
                .sorted()
                .toList();
        return formats.size() > 1 ? formats : List.of();
    }

    /**
     * Who tops each format's table in each division, for the format's prize. A club that hasn't played a match of the
     * format with a result, as when it's all been washed out, tops nothing.
     *
     * @return each division's winners by format, leaving out a division played in one format
     */
    public static Map<Division, Map<CompetitionFormat, Integer>> formatWinners(Career career,
                                                                             Collection<Division> divisions) {
        Map<Division, Map<CompetitionFormat, Integer>> winners = new TreeMap<>();
        for (Division division : divisions) {
            Map<CompetitionFormat, Integer> tops = new TreeMap<>();
            for (CompetitionFormat format : formats(career, division)) {
                Standing top = of(career, division, format).standings().getFirst();
                if (top.played() > top.noResult()) {
                    tops.put(format, top.clubId());
                }
            }
            if (!tops.isEmpty()) {
                winners.put(division, tops);
            }
        }
        return winners;
    }

    public static Map<Division, LeagueTable> all(Career career) {
        return all(career, Category.MEN);
    }

    /**
     * @param career the career, or for the women's, the women's game seen as one ({@link WomensSeason#view})
     */
    public static Map<Division, LeagueTable> all(Career career, Category category) {
        Map<Division, LeagueTable> tables = new TreeMap<>();
        for (Division division : career.sport().pyramid().of(category)) {
            tables.put(division, of(career, division));
        }
        return tables;
    }

    /**
     * A division's championship of players this season, worked out again from its events' results as a table is, or
     * none for a sport that keeps none ({@link PlayerChampionship#NONE}). Its lots are drawn from a generator of their
     * own, so a sport that keeps one draws nothing from the table's.
     */
    public static Optional<Standings> players(Career career, Division division) {
        PlayerChampionship championship = career.sport().championship();
        if (!championship.kept()) {
            return Optional.empty();
        }
        Competition competition = career.competition();
        Map<Long, FixtureResult> results = new HashMap<>();
        competition.results().forEach(result -> results.put(result.fixtureId(), result));
        List<Standings.Counted> counted = new ArrayList<>();
        Set<Integer> entrants = new TreeSet<>();
        for (Fixture fixture : competition.fixtures()) {
            FixtureResult result = results.get(fixture.id());
            if (fixture.isCup() || !division.equals(fixture.division()) || result == null) {
                continue;
            }
            championship.classify(result).ifPresent(finish -> {
                counted.add(new Standings.Counted(fixture, finish));
                entrants.addAll(finish.entrants());
            });
        }
        return Optional.of(Standings.of(List.copyOf(entrants), counted, championship.points(), Map.of(), List.of(),
                Streams.of(career.seed(), Purpose.LOTS, career.season(), 0, 1)));
    }
}
