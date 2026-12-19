package org.merrihurst.subtletungsten.league.cricket.records;

import org.merrihurst.subtletungsten.engine.moment.RecordBars;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;
import org.merrihurst.subtletungsten.league.extension.Extension;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.IntStream;

/**
 * The best that has been done in a career's cricket, immutable. Records are kept apart for the men's and the women's
 * games and for each format. Club run scorers and wicket takers aren't here, as the players' own figures add up to them
 * ({@link ClubLeaders}).
 *
 * @param marks  one for each record that has been set
 * @param former by player id, the names of those who have left the game, for the tables their figures are still in
 */
public record RecordBook(List<Mark> marks, Map<Integer, String> former) {

    public static final RecordBook EMPTY = new RecordBook(List.of(), Map.of());

    /**
     * The record book's slot on a career, which only cricket's careers have.
     */
    public static final Extension<RecordBook> EXTENSION = new Extension<>("recordBook", RecordBook.class, EMPTY);

    private static final int WICKETS = 10;

    public RecordBook {
        marks = marks == null ? List.of() : List.copyOf(marks);
        former = former == null ? Map.of() : Map.copyOf(former);
    }

    public record Holder(int playerId, String name) {
    }

    /**
     * One record as it stands.
     *
     * @param ground     whose ground it was set at, for a record kept by ground, 0 being the cup's headquarters;
     *                   otherwise 0
     * @param wicket     which wicket a partnership was for, otherwise 0
     * @param value      the runs, or for figures the wickets
     * @param against    the runs conceded for figures, the wickets lost in a total or chase, and 1 for a score or
     *                   partnership that wasn't ended
     * @param holders    who did it, which is nobody in particular for a total or chase
     * @param clubId     the side they did it for
     * @param opponentId the side it was done against, or 0 if that's no longer known
     * @param week       the week of the season, or 0 if that's no longer known
     */
    public record Mark(RecordKind kind, Category category, CompetitionFormat format, int ground, int wicket, int value,
                       int against, List<Holder> holders, int clubId, int opponentId, int season, int week) {

        public Mark {
            holders = holders == null ? List.of() : List.copyOf(holders);
        }

        /**
         * @return whether this is a better performance than the other of the same record. One that only equals it
         * isn't, so the first to do something keeps it
         */
        boolean betters(Mark other) {
            return value > other.value
                    || kind == RecordKind.BEST_FIGURES && value == other.value && against < other.against;
        }

        private boolean sameRecord(Mark other) {
            return kind == other.kind && category == other.category && format == other.format
                    && ground == other.ground && wicket == other.wicket;
        }
    }

    public Optional<Mark> find(RecordKind kind, Category category, CompetitionFormat format, int ground, int wicket) {
        return marks.stream().filter(m -> m.kind() == kind && m.category() == category && m.format() == format
                && m.ground() == ground && m.wicket() == wicket).findFirst();
    }

    /**
     * @return the book with each of these set, where it betters what stands
     */
    public RecordBook with(List<Mark> offered) {
        List<Mark> updated = new ArrayList<>(marks);
        boolean changed = false;
        for (Mark mark : offered) {
            int at = IntStream.range(0, updated.size()).filter(i -> updated.get(i).sameRecord(mark)).findFirst()
                    .orElse(-1);
            if (at < 0) {
                updated.add(mark);
                changed = true;
            } else if (mark.betters(updated.get(at))) {
                updated.set(at, mark);
                changed = true;
            }
        }
        return changed ? new RecordBook(updated, former) : this;
    }

    /**
     * @param result   the fixture's full result, with its figures
     * @param ground   whose ground it was played at, 0 being the cup's headquarters
     * @param category whose game it was
     * @return the book with whatever the fixture did better than anything before
     */
    public RecordBook after(Fixture fixture, FixtureResult result, int ground, Category category) {
        List<Mark> offered = new ArrayList<>();
        for (InningsScore innings : ScoreSummary.of(result).innings()) {
            int club = innings.clubId();
            int other = other(fixture, club);
            // The card lists its batters and bowlers best first
            innings.batters().stream().findFirst().filter(b -> b.runs() > 0).ifPresent(b -> offered.add(mark(
                    RecordKind.HIGHEST_SCORE, category, fixture, 0, 0, b.runs(), b.notOut() ? 1 : 0,
                    List.of(new Holder(b.playerId(), b.name())), club, other)));
            innings.bowlers().stream().findFirst().filter(b -> b.wickets() > 0).ifPresent(b -> offered.add(mark(
                    RecordKind.BEST_FIGURES, category, fixture, 0, 0, b.wickets(), b.runs(),
                    List.of(new Holder(b.playerId(), b.name())), other, club)));
            for (InningsScore.Partnership p : innings.partnerships()) {
                offered.add(mark(RecordKind.PARTNERSHIP, category, fixture, 0, p.wicket(), p.runs(),
                        p.unbroken() ? 1 : 0, List.of(new Holder(p.firstId(), p.first()),
                                new Holder(p.secondId(), p.second())), club, other));
            }
            if (innings.runs() > 0) {
                offered.add(mark(RecordKind.HIGHEST_TOTAL, category, fixture, 0, 0, innings.runs(),
                        innings.wickets(), List.of(), club, other));
            }
        }
        chaser(fixture, result).ifPresent(chase -> offered.add(mark(RecordKind.HIGHEST_CHASE, category, fixture,
                ground, 0, chase.runs(), chase.wickets(), List.of(), chase.clubId(),
                other(fixture, chase.clubId()))));
        return with(offered);
    }

    /**
     * The side that faced the given one. A stand-in sport's innings may not name a club at all, and such an innings
     * is put down against the home side, as it always was, rather than refused.
     */
    private static int other(Fixture fixture, int club) {
        return fixture.involves(club) ? Sides.opponent(fixture, club) : Sides.home(fixture);
    }

    /**
     * @return the innings that won the match by batting last, if one did. A tie settled some other way isn't one
     */
    private static Optional<InningsScore> chaser(Fixture fixture, FixtureResult result) {
        int innings = ScoreSummary.of(result).innings().size();
        boolean won = result.classification().decided();
        // A tie or draw settled by a super over says so first
        if (!won || result.summary().startsWith(FixtureSimulator.SETTLED_AFTERWARDS) || (innings != 2 && innings != 4)) {
            return Optional.empty();
        }
        InningsScore last = ScoreSummary.of(result).innings().getLast();
        int winner = result.classification().winner().getAsInt();
        return last.clubId() == winner ? Optional.of(last) : Optional.empty();
    }

    private static Mark mark(RecordKind kind, Category category, Fixture fixture, int ground, int wicket, int value,
                             int against, List<Holder> holders, int clubId, int opponentId) {
        return new Mark(kind, category, fixture.format(), ground, wicket, value, against, holders, clubId,
                opponentId, fixture.season(), fixture.week());
    }

    /**
     * @return the records of {@code after} that broke one of {@code before}'s by enough to be worth telling of
     */
    public static List<Mark> broken(RecordBook before, RecordBook after) {
        return after.marks.stream().filter(mark -> mark.value() >= mark.kind().floor(mark.format())
                && before.find(mark.kind(), mark.category(), mark.format(), mark.ground(), mark.wicket())
                .filter(mark::betters).isPresent()).toList();
    }

    /**
     * @return what a ball of a match of this kind must go past to break a record worth celebrating
     */
    public RecordBars bars(Category category, CompetitionFormat format) {
        Optional<Mark> figures = find(RecordKind.BEST_FIGURES, category, format, 0, 0);
        int fewest = RecordKind.BEST_FIGURES.floor(format);
        boolean worthy = figures.filter(m -> m.value() >= fewest).isPresent();
        // Below the floor, the first to reach it beats whatever there was
        int wickets = figures.isEmpty() ? 0 : worthy ? figures.get().value() : fewest - 1;
        return new RecordBars(bar(RecordKind.HIGHEST_SCORE, category, format, 0), wickets,
                worthy ? figures.get().against() : 0,
                IntStream.rangeClosed(1, WICKETS)
                        .mapToObj(w -> bar(RecordKind.PARTNERSHIP, category, format, w)).toList(),
                bar(RecordKind.HIGHEST_TOTAL, category, format, 0));
    }

    private int bar(RecordKind kind, Category category, CompetitionFormat format, int wicket) {
        return find(kind, category, format, 0, wicket)
                .map(m -> Math.max(m.value(), kind.floor(format) - 1)).orElse(0);
    }

    /**
     * @return the book with these names of players who have left the game
     */
    public RecordBook remembering(Map<Integer, String> names) {
        if (names.isEmpty()) {
            return this;
        }
        Map<Integer, String> all = new TreeMap<>(former);
        all.putAll(names);
        return new RecordBook(marks, all);
    }
}
