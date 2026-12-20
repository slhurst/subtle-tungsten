package org.merrihurst.career.squad;

import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.career.sport.StatBook;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * A player's career figures, kept for each season, club, competition and format, so that they add up to a season's
 * record as well as a career's.
 */
public record CareerRecord(List<Entry> entries) {
    public static final CareerRecord NONE = new CareerRecord(List.of());

    /**
     * @param season   the year, or 0 for figures from before seasons were kept apart, which belong to no one season
     * @param clubId   the club played for, or 0 for figures from before clubs were kept
     * @param division the division played in, or {@code null} for the cup
     */
    public record Entry(int season, int clubId, Division division, CompetitionFormat format, CareerLine line) {
    }

    public CareerRecord {
        entries = List.copyOf(entries);
    }

    /**
     * @return every player's record, by player id, with the fixture added as the sport's stat book counts it
     */
    public static Map<Integer, CareerRecord> after(Map<Integer, CareerRecord> careers, Fixture fixture,
                                                   FixtureResult result, StatBook book) {
        Map<Integer, CareerRecord> updated = new HashMap<>(careers);
        add(updated, fixture, result, book);
        return ById.copyOf(updated);
    }

    /**
     * Adds the fixture to the records of those who played in it, as {@link #after} does, but in the map given: a week
     * has hundreds of fixtures, and a copy of every player's record for each took longer than playing them.
     *
     * @param careers every player's record, by player id, which is changed
     */
    public static void add(Map<Integer, CareerRecord> careers, Fixture fixture, FixtureResult result, StatBook book) {
        for (PlayerPerformance performance : result.performances()) {
            careers.put(performance.playerId(),
                    careers.getOrDefault(performance.playerId(), NONE).plus(fixture, performance, book));
        }
    }

    public CareerRecord plus(Fixture fixture, PlayerPerformance performance, StatBook book) {
        List<Entry> updated = new ArrayList<>(entries);
        CareerLine line = book.line(performance);
        for (int i = 0; i < updated.size(); i++) {
            Entry entry = updated.get(i);
            if (entry.season() == fixture.season() && entry.clubId() == performance.clubId()
                    && entry.division() == fixture.division() && entry.format() == fixture.format()) {
                updated.set(i, new Entry(entry.season(), entry.clubId(), entry.division(), entry.format(),
                        entry.line().plus(line)));
                return new CareerRecord(updated);
            }
        }
        updated.add(new Entry(fixture.season(), performance.clubId(), fixture.division(), fixture.format(), line));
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

    /**
     * @return the entries of one season, in the order they were first played
     */
    public List<Entry> of(int season) {
        return entries.stream().filter(entry -> entry.season() == season).toList();
    }

    /**
     * One season's figures in one format, whichever competitions they came from.
     *
     * @param clubIds the clubs played for, in the order first played for
     */
    public record SeasonLine(int season, CompetitionFormat format, List<Integer> clubIds, CareerLine line) {
        public SeasonLine {
            clubIds = List.copyOf(clubIds);
        }
    }

    /**
     * @return each season's figures in each format, latest season first and then the formats in their order, leaving
     * out those from before seasons were kept apart
     */
    public List<SeasonLine> seasons() {
        List<SeasonLine> lines = new ArrayList<>();
        entries.stream().filter(entry -> entry.season() != 0)
                .sorted(Comparator.comparingInt(Entry::season).reversed().thenComparing(Entry::format))
                .forEach(entry -> {
                    SeasonLine last = lines.isEmpty() ? null : lines.getLast();
                    if (last != null && last.season() == entry.season() && last.format() == entry.format()) {
                        List<Integer> clubs = new ArrayList<>(last.clubIds());
                        if (!clubs.contains(entry.clubId())) {
                            clubs.add(entry.clubId());
                        }
                        lines.set(lines.size() - 1, new SeasonLine(last.season(), last.format(), clubs,
                                last.line().plus(entry.line())));
                    } else {
                        lines.add(new SeasonLine(entry.season(), entry.format(), List.of(entry.clubId()),
                                entry.line()));
                    }
                });
        return lines;
    }

    private CareerLine sum(Predicate<Entry> wanted) {
        return entries.stream().filter(wanted).map(Entry::line).reduce(CareerLine.NONE, CareerLine::plus);
    }
}
