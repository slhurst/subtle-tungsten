package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The divisions and the season's fixtures and results. Results are kept without the players' figures, which are only
 * needed once and go to the store, so a save stays small however long the season.
 *
 * @param divisions     each club's division, for the clubs of the pyramid
 * @param fixtures      the season's league fixtures, and the cup ties drawn so far
 * @param lastFourDay   last season's four-day fixtures, which the home sides of this season's follow from
 * @param nextFixtureId the id the next fixture drawn or scheduled gets, which is never reused
 * @param honours       each past season's honours, oldest first
 */
public record Competition(Map<Integer, Division> divisions, List<Fixture> fixtures, List<FixtureResult> results,
                          List<SeasonDeduction> deductions, CupState cup, List<Fixture> lastFourDay,
                          long nextFixtureId, List<Honour> honours) {

    public Competition {
        divisions = Map.copyOf(divisions);
        fixtures = List.copyOf(fixtures);
        results = List.copyOf(results);
        deductions = List.copyOf(deductions);
        lastFourDay = List.copyOf(lastFourDay);
        honours = List.copyOf(honours);
    }

    /**
     * @return the clubs in each division, each list in id order
     */
    public Map<Division, List<Integer>> members() {
        Map<Division, List<Integer>> members = new EnumMap<>(Division.class);
        for (Division division : Division.values()) {
            members.put(division, List.of());
        }
        divisions.entrySet().stream().collect(Collectors.groupingBy(Map.Entry::getValue,
                () -> new EnumMap<>(Division.class), Collectors.mapping(Map.Entry::getKey, Collectors.toList())))
                .forEach((division, clubs) -> members.put(division, clubs.stream().sorted().toList()));
        return members;
    }

    public Competition withFixtures(List<Fixture> newFixtures) {
        return new Competition(divisions, newFixtures, results, deductions, cup, lastFourDay, nextFixtureId, honours);
    }

    public Competition withResults(List<FixtureResult> newResults) {
        return new Competition(divisions, fixtures, newResults, deductions, cup, lastFourDay, nextFixtureId, honours);
    }

    public Competition withDeductions(List<SeasonDeduction> newDeductions) {
        return new Competition(divisions, fixtures, results, newDeductions, cup, lastFourDay, nextFixtureId,
                honours);
    }

    public Competition withCup(CupState newCup) {
        return new Competition(divisions, fixtures, results, deductions, newCup, lastFourDay, nextFixtureId, honours);
    }

    public Competition withNextFixtureId(long next) {
        return new Competition(divisions, fixtures, results, deductions, cup, lastFourDay, next, honours);
    }

    public Competition withDivisions(Map<Integer, Division> newDivisions) {
        return new Competition(newDivisions, fixtures, results, deductions, cup, lastFourDay, nextFixtureId,
                honours);
    }

    public Competition withLastFourDay(List<Fixture> fixtures4) {
        return new Competition(divisions, fixtures, results, deductions, cup, fixtures4, nextFixtureId, honours);
    }

    public Competition withHonours(List<Honour> newHonours) {
        return new Competition(divisions, fixtures, results, deductions, cup, lastFourDay, nextFixtureId,
                newHonours);
    }
}
