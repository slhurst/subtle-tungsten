package org.merrihurst.subtletungsten.league.cricket.records;

import org.merrihurst.career.extension.Extension;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.engine.moment.RecordBars;
import org.merrihurst.subtletungsten.league.cricket.CricketFigures;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.InningsScore;
import org.merrihurst.subtletungsten.league.cricket.ScoreSummary;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntPredicate;

/**
 * The best few performances of each kind, kept for the season being played, for each side (in all and against each
 * other side) and for each competition ({@code docs/record-books.md}). The {@link RecordBook} keeps only the single
 * best of the whole game; these are the lists a club's records page and a season's review show, which a career has to
 * gather as it goes, since a season's matches aren't kept. Immutable.
 *
 * @param boards one for each list that anything has been put on, in the order they were started
 */
public record Bests(List<Board> boards) {

    public static final Bests EMPTY = new Bests(List.of());

    /**
     * The lists' slot on a career, which only cricket's careers have.
     */
    public static final Extension<Bests> EXTENSION = new Extension<>("bests", Bests.class, EMPTY);

    /**
     * What a competition's lists are kept under for the cup, which has no division.
     */
    public static final String CUP = "CUP";

    public Bests {
        boards = boards == null ? List.of() : List.copyOf(boards);
    }

    /**
     * Whose performances a list is of. Each keeps the kinds that mean something at its reach, and as many of each as
     * a page shows, so that a long career's save stays small: a side's record against another, of which there are
     * hundreds, is only the best.
     */
    public enum Reach {
        /** The whole game's, in the season being played. */
        SEASON(5, EnumSet.of(Kind.SCORE, Kind.FIGURES, Kind.PARTNERSHIP)),
        /** One side's, in the season being played. */
        SEASON_CLUB(3, EnumSet.of(Kind.SCORE, Kind.FIGURES, Kind.PARTNERSHIP)),
        /** One side's, for good. */
        CLUB(5, EnumSet.allOf(Kind.class)),
        /** One side's against another, for good. */
        FIXTURE(1, EnumSet.of(Kind.SCORE, Kind.FIGURES, Kind.TOTAL)),
        /** One competition's (a division, or the cup), for good. */
        COMPETITION(5, EnumSet.allOf(Kind.class));

        private final int size;
        private final Set<Kind> kinds;

        Reach(int size, Set<Kind> kinds) {
            this.size = size;
            this.kinds = kinds;
        }

        public int size() {
            return size;
        }

        /**
         * @return whether the list is of the season being played, and so is let go when it ends
         */
        public boolean seasonal() {
            return this == SEASON || this == SEASON_CLUB;
        }
    }

    public enum Kind {
        /** A batter's innings; its {@code against} is 1 if they weren't out. */
        SCORE,
        /** A bowler's wickets in an innings; its {@code against} is the runs, of which fewer is better. */
        FIGURES,
        /** A bowler's wickets in a four-day match, both innings together. */
        MATCH_FIGURES,
        /** Two batters' stand, of whichever wicket; its {@code against} is 1 if it wasn't ended. */
        PARTNERSHIP,
        /** A side's innings; its {@code against} is the wickets lost. */
        TOTAL;

        boolean bowling() {
            return this == FIGURES || this == MATCH_FIGURES;
        }

        /**
         * @return what a performance of this kind must reach before going past a list's best is worth telling of, as
         * the record book's are ({@link RecordKind#floor})
         */
        public int floor(CompetitionFormat format) {
            return switch (this) {
                case SCORE -> RecordKind.HIGHEST_SCORE.floor(format);
                case FIGURES -> RecordKind.BEST_FIGURES.floor(format);
                case MATCH_FIGURES -> MATCH_FIGURES_FLOOR;
                case PARTNERSHIP -> RecordKind.PARTNERSHIP.floor(format);
                case TOTAL -> RecordKind.HIGHEST_TOTAL.floor(format);
            };
        }
    }

    /** The wickets in a four-day match, the only one with match figures, that make going past the best worth telling. */
    private static final int MATCH_FIGURES_FLOOR = 10;

    private static final int WICKETS = 10;

    /**
     * Which list a board is.
     *
     * @param club        the side, for a reach of a side's; otherwise 0
     * @param opponent    the side played against, for a {@link Reach#FIXTURE}; otherwise 0
     * @param competition the division's name, which is saved and so never changes (a division is renamed by its
     *                    label), or {@link #CUP}, for a {@link Reach#COMPETITION}; otherwise empty
     */
    public record Key(Reach reach, Category category, CompetitionFormat format, Kind kind, int club, int opponent,
                      String competition) {
        public Key {
            Objects.requireNonNull(reach, "reach");
            Objects.requireNonNull(kind, "kind");
            competition = competition == null ? "" : competition;
        }

        public static Key season(Category category, CompetitionFormat format, Kind kind) {
            return new Key(Reach.SEASON, category, format, kind, 0, 0, "");
        }

        public static Key seasonClub(int club, Category category, CompetitionFormat format, Kind kind) {
            return new Key(Reach.SEASON_CLUB, category, format, kind, club, 0, "");
        }

        public static Key club(int club, Category category, CompetitionFormat format, Kind kind) {
            return new Key(Reach.CLUB, category, format, kind, club, 0, "");
        }

        public static Key fixture(int club, int opponent, Category category, CompetitionFormat format, Kind kind) {
            return new Key(Reach.FIXTURE, category, format, kind, club, opponent, "");
        }

        public static Key competition(String competition, Category category, CompetitionFormat format, Kind kind) {
            return new Key(Reach.COMPETITION, category, format, kind, 0, 0, competition);
        }
    }

    /**
     * One list, best first.
     */
    public record Board(Key key, List<Performance> top) {
        public Board {
            Objects.requireNonNull(key, "key");
            top = top == null ? List.of() : List.copyOf(top);
        }
    }

    /**
     * One performance on a list. Who did it is kept by id alone, as a list may hold hundreds of them and the record
     * book remembers the names of those who leave the game ({@link Records#names}).
     *
     * @param value      the runs, or for figures the wickets
     * @param against    what goes with it, as each {@link Kind} says
     * @param wicket     which wicket a partnership was for, otherwise 0
     * @param by         who did it: none for a total, two for a partnership
     * @param clubId     the side they did it for
     * @param opponentId the side it was done against
     * @param season     the year
     * @param week       the week of the season
     */
    public record Performance(int value, int against, int wicket, List<Integer> by, int clubId, int opponentId,
                              int season, int week) {
        public Performance {
            by = by == null ? List.of() : List.copyOf(by);
        }

        /**
         * @return whether this is better than the other, of the same kind. One that only equals it isn't, so the
         * first to do something stays above those who match it
         */
        boolean betters(Performance other, Kind kind) {
            return value > other.value || kind.bowling() && value == other.value && against < other.against;
        }
    }

    /**
     * @return the list, best first, which is empty if nothing has been put on it
     */
    public List<Performance> top(Key key) {
        return boards.stream().filter(b -> b.key().equals(key)).findFirst().map(Board::top).orElse(List.of());
    }

    /**
     * What a ball must go past to break one of a club's or a competition's records worth telling of, as
     * {@link RecordBook#bars} is for the game's. A club keeps its partnerships of any wicket, so each wicket's bar is
     * the same.
     *
     * @param reach       {@link Reach#CLUB} or {@link Reach#COMPETITION}
     * @param club        the side, for a club's
     * @param competition the division's name or {@link #CUP}, for a competition's
     */
    public RecordBars bars(Reach reach, int club, String competition, Category category, CompetitionFormat format) {
        Function<Kind, List<Performance>> top = kind -> top(new Key(reach, category, format, kind,
                club, 0, competition));
        List<Performance> figures = top.apply(Kind.FIGURES);
        int fewest = Kind.FIGURES.floor(format);
        boolean worthy = !figures.isEmpty() && figures.getFirst().value() >= fewest;
        // Below the floor, the first to reach it beats whatever there was
        int wickets = figures.isEmpty() ? 0 : worthy ? figures.getFirst().value() : fewest - 1;
        int partnership = bar(top.apply(Kind.PARTNERSHIP), Kind.PARTNERSHIP, format);
        return new RecordBars(bar(top.apply(Kind.SCORE), Kind.SCORE, format), wickets,
                worthy ? figures.getFirst().against() : 0, Collections.nCopies(WICKETS, partnership),
                bar(top.apply(Kind.TOTAL), Kind.TOTAL, format));
    }

    private static int bar(List<Performance> top, Kind kind, CompetitionFormat format) {
        return top.isEmpty() ? 0 : Math.max(top.getFirst().value(), kind.floor(format) - 1);
    }

    /**
     * @param fixture  a played fixture
     * @param result   its full result, with its figures
     * @param category whose game it was
     */
    public record Played(Fixture fixture, FixtureResult result, Category category) {
    }

    /**
     * @param played the fixtures, in the order their performances are put on the lists, as the first to do something
     *               stays above those who only equal it
     * @param kept   the sides whose own lists are kept, which are those in a division: an amateur side's cup tie
     *               counts towards the season's and the cup's lists but keeps none of its own
     * @return the lists with what the fixtures did that was good enough to go on them
     */
    public Bests after(List<Played> played, IntPredicate kept) {
        Map<Key, List<Performance>> lists = new LinkedHashMap<>();
        boards.forEach(b -> lists.put(b.key(), new ArrayList<>(b.top())));
        int before = lists.size();
        boolean changed = false;
        for (Played p : played) {
            for (Offer offer : offers(p.fixture(), p.result())) {
                for (Key key : keys(offer, p.fixture(), p.category(), kept)) {
                    changed |= put(lists.computeIfAbsent(key, _ -> new ArrayList<>()), offer.performance(),
                            key.kind(), key.reach().size());
                }
            }
        }
        if (!changed && lists.size() == before) {
            return this;
        }
        return new Bests(lists.entrySet().stream().filter(e -> !e.getValue().isEmpty())
                .map(e -> new Board(e.getKey(), e.getValue())).toList());
    }

    /**
     * @return the lists without those of the season that has ended, which its review has kept
     */
    public Bests newSeason() {
        List<Board> lasting = boards.stream().filter(b -> !b.key().reach().seasonal()).toList();
        return lasting.size() == boards.size() ? this : new Bests(lasting);
    }

    private record Offer(Kind kind, Performance performance) {
    }

    private static List<Offer> offers(Fixture fixture, FixtureResult result) {
        CompetitionFormat format = fixture.format();
        List<Offer> offers = new ArrayList<>();
        for (InningsScore innings : ScoreSummary.of(result).innings()) {
            int club = innings.clubId();
            int other = other(fixture, club);
            // The card keeps an innings' best few batters and bowlers, which is all that could make a list
            for (InningsScore.Batting b : innings.batters()) {
                if (b.runs() > 0) {
                    offers.add(new Offer(Kind.SCORE, performance(fixture, b.runs(), b.notOut() ? 1 : 0, 0,
                            List.of(b.playerId()), club, other)));
                }
            }
            for (InningsScore.Bowling b : innings.bowlers()) {
                if (b.wickets() > 0) {
                    offers.add(new Offer(Kind.FIGURES, performance(fixture, b.wickets(), b.runs(), 0,
                            List.of(b.playerId()), other, club)));
                }
            }
            for (InningsScore.Partnership s : innings.partnerships()) {
                offers.add(new Offer(Kind.PARTNERSHIP, performance(fixture, s.runs(), s.unbroken() ? 1 : 0,
                        s.wicket(), List.of(s.firstId(), s.secondId()), club, other)));
            }
            if (innings.runs() > 0) {
                offers.add(new Offer(Kind.TOTAL, performance(fixture, innings.runs(), innings.wickets(), 0,
                        List.of(), club, other)));
            }
        }
        // A one-innings match's figures are its innings', which are already offered
        if (format.equals(CricketFormats.FOUR_DAY)) {
            for (PlayerPerformance p : result.performances()) {
                if (p.figures() instanceof CricketFigures f && f.wickets() > 0 && fixture.involves(p.clubId())) {
                    offers.add(new Offer(Kind.MATCH_FIGURES, performance(fixture, f.wickets(),
                            f.runsConceded(), 0, List.of(p.playerId()), p.clubId(), other(fixture, p.clubId()))));
                }
            }
        }
        return offers;
    }

    private static List<Key> keys(Offer offer, Fixture fixture, Category category, IntPredicate kept) {
        Kind kind = offer.kind();
        CompetitionFormat format = fixture.format();
        Performance p = offer.performance();
        List<Key> keys = new ArrayList<>();
        keys.add(Key.season(category, format, kind));
        keys.add(Key.competition(fixture.division() == null ? CUP : fixture.division().name(), category, format,
                kind));
        if (kept.test(p.clubId())) {
            keys.add(Key.seasonClub(p.clubId(), category, format, kind));
            keys.add(Key.club(p.clubId(), category, format, kind));
            if (kept.test(p.opponentId())) {
                keys.add(Key.fixture(p.clubId(), p.opponentId(), category, format, kind));
            }
        }
        return keys.stream().filter(k -> k.reach().kinds.contains(kind)).toList();
    }

    /**
     * Puts a performance in its place on a list, if it's good enough to be there.
     *
     * @return whether it was
     */
    private static boolean put(List<Performance> list, Performance performance, Kind kind, int size) {
        int at = 0;
        while (at < list.size() && !performance.betters(list.get(at), kind)) {
            at++;
        }
        if (at >= size) {
            return false;
        }
        list.add(at, performance);
        if (list.size() > size) {
            list.removeLast();
        }
        return true;
    }

    private static Performance performance(Fixture fixture, int value, int against, int wicket, List<Integer> by,
                                           int club, int opponent) {
        return new Performance(value, against, wicket, by, club, opponent, fixture.season(), fixture.week());
    }

    /**
     * The side that faced the given one. A stand-in sport's innings may not name a club at all, and such an innings
     * is put down against the home side, as the record book does.
     */
    private static int other(Fixture fixture, int club) {
        return fixture.involves(club) ? Sides.opponent(fixture, club) : Sides.home(fixture);
    }
}
