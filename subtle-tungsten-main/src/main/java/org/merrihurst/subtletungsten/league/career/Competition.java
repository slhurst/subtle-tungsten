package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.competition.Rivalries;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.Pyramid;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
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
 * @param rivalries     how the seasons have changed the clubs' rivalries from geography's
 */
public record Competition(Map<Integer, Division> divisions, List<Fixture> fixtures, List<FixtureResult> results,
                          List<SeasonDeduction> deductions, CupState cup, List<Fixture> lastFourDay,
                          long nextFixtureId, List<Honour> honours, Rivalries rivalries) {

    /**
     * A competition whose rivalries are still geography's.
     */
    public Competition(Map<Integer, Division> divisions, List<Fixture> fixtures, List<FixtureResult> results,
                       List<SeasonDeduction> deductions, CupState cup, List<Fixture> lastFourDay, long nextFixtureId,
                       List<Honour> honours) {
        this(divisions, fixtures, results, deductions, cup, lastFourDay, nextFixtureId, honours,
                Rivalries.GEOGRAPHIC);
    }

    public Competition {
        // A career saved before rivalries changed has geography's
        rivalries = rivalries == null ? Rivalries.GEOGRAPHIC : rivalries;
        divisions = Map.copyOf(divisions);
        fixtures = List.copyOf(fixtures);
        results = List.copyOf(results);
        deductions = List.copyOf(deductions);
        lastFourDay = List.copyOf(lastFourDay);
        honours = List.copyOf(honours);
    }

    /**
     * @return the clubs in each division, each list in id order: every men's division of the pyramid, even an empty
     * one, and any other division with clubs in it
     */
    public Map<Division, List<Integer>> members(Pyramid pyramid) {
        Map<Division, List<Integer>> members = new TreeMap<>();
        for (Division division : pyramid.of(Category.MEN)) {
            members.put(division, List.of());
        }
        divisions.entrySet().stream().collect(Collectors.groupingBy(Map.Entry::getValue,
                () -> new TreeMap<>(), Collectors.mapping(Map.Entry::getKey, Collectors.toList())))
                .forEach((division, clubs) -> members.put(division, clubs.stream().sorted().toList()));
        return members;
    }

    public Competition withFixtures(List<Fixture> newFixtures) {
        return new Competition(divisions, newFixtures, results, deductions, cup, lastFourDay, nextFixtureId,
                honours, rivalries);
    }

    public Competition withResults(List<FixtureResult> newResults) {
        return new Competition(divisions, fixtures, newResults, deductions, cup, lastFourDay, nextFixtureId,
                honours, rivalries);
    }

    public Competition withDeductions(List<SeasonDeduction> newDeductions) {
        return new Competition(divisions, fixtures, results, newDeductions, cup, lastFourDay, nextFixtureId,
                honours, rivalries);
    }

    public Competition withCup(CupState newCup) {
        return new Competition(divisions, fixtures, results, deductions, newCup, lastFourDay, nextFixtureId,
                honours, rivalries);
    }

    public Competition withNextFixtureId(long next) {
        return new Competition(divisions, fixtures, results, deductions, cup, lastFourDay, next, honours, rivalries);
    }

    public Competition withDivisions(Map<Integer, Division> newDivisions) {
        return new Competition(newDivisions, fixtures, results, deductions, cup, lastFourDay, nextFixtureId,
                honours, rivalries);
    }

    public Competition withLastFourDay(List<Fixture> fixtures4) {
        return new Competition(divisions, fixtures, results, deductions, cup, fixtures4, nextFixtureId, honours,
                rivalries);
    }

    public Competition withHonours(List<Honour> newHonours) {
        return new Competition(divisions, fixtures, results, deductions, cup, lastFourDay, nextFixtureId,
                newHonours, rivalries);
    }

    public Competition withRivalries(Rivalries newRivalries) {
        return new Competition(divisions, fixtures, results, deductions, cup, lastFourDay, nextFixtureId, honours,
                newRivalries);
    }
}
