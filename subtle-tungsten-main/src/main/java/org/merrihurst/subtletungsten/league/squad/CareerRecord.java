package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * A player's career figures, kept for each competition and format.
 */
public record CareerRecord(List<Entry> entries) {
    public static final CareerRecord NONE = new CareerRecord(List.of());

    /**
     * @param division the division played in, or {@code null} for the cup
     */
    public record Entry(Division division, CompetitionFormat format, CareerLine line) {
    }

    public CareerRecord {
        entries = List.copyOf(entries);
    }

    /**
     * @return every player's record, by player id, with the fixture added
     */
    public static Map<Integer, CareerRecord> after(Map<Integer, CareerRecord> careers, Fixture fixture,
                                                   FixtureResult result) {
        Map<Integer, CareerRecord> updated = new HashMap<>(careers);
        for (PlayerPerformance performance : result.performances()) {
            updated.put(performance.playerId(),
                    updated.getOrDefault(performance.playerId(), NONE).plus(fixture, performance));
        }
        return Map.copyOf(updated);
    }

    public CareerRecord plus(Fixture fixture, PlayerPerformance performance) {
        List<Entry> updated = new ArrayList<>(entries);
        CareerLine line = CareerLine.of(performance);
        for (int i = 0; i < updated.size(); i++) {
            Entry entry = updated.get(i);
            if (entry.division() == fixture.division() && entry.format() == fixture.format()) {
                updated.set(i, new Entry(entry.division(), entry.format(), entry.line().plus(line)));
                return new CareerRecord(updated);
            }
        }
        updated.add(new Entry(fixture.division(), fixture.format(), line));
        return new CareerRecord(updated);
    }

    public CareerLine total() {
        return sum(_ -> true);
    }

    public CareerLine in(CompetitionFormat format) {
        return sum(entry -> entry.format() == format);
    }

    public CareerLine inCup(CompetitionFormat format) {
        return sum(entry -> entry.division() == null && entry.format() == format);
    }

    public CareerLine in(Division division, CompetitionFormat format) {
        return sum(entry -> entry.division() == division && entry.format() == format);
    }

    private CareerLine sum(Predicate<Entry> wanted) {
        return entries.stream().filter(wanted).map(Entry::line).reduce(CareerLine.NONE, CareerLine::plus);
    }
}
