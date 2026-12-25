package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.Career;
import org.merrihurst.career.competition.LeagueTable;
import org.merrihurst.career.competition.Standing;
import org.merrihurst.career.honours.Honour;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.CareerRecord;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.subtletungsten.league.cricket.records.Bests;
import org.merrihurst.subtletungsten.league.cricket.records.Records;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * What a season leaves behind for the review page: each division's final table, the players of the year and each
 * competition's leading run-scorers, wicket-takers and catchers. The players' figures are kept for good, but who they
 * were and whom they played for may not be, so this is made as the season ends.
 *
 * @param tables  the final tables, each in order from the top
 * @param awards  the awards, in the order they are shown
 * @param leaders each division's leaders in the division's order, then the cup's; empty for a season reviewed before
 *                they were kept
 * @param retirements those who gave the game up in the winter after it: all of the club's the user managed, then the most
 *                distinguished of the rest; empty for a season reviewed before they were kept
 * @param divisionAwards each division's player, young player and team of the season, men's and women's; empty for a
 *                season reviewed before there were any
 * @param bests   the men's game's best scores, figures and partnerships of the season in each format, then the user's
 *                side's, if they had one; empty for a season reviewed before they were kept
 */
public record SeasonReview(Map<Division, List<Row>> tables, List<Award> awards, List<Leaders> leaders,
                           List<Retirement> retirements, List<DivisionAwards> divisionAwards, List<BestList> bests)
        implements Honour.Review {

    /**
     * @return the review a season's honours keep, or null for a season of the pre-history, which kept none, so that a
     *         page shows such a season with no review
     */
    public static SeasonReview of(Honour honour) {
        return honour.review() instanceof SeasonReview review ? review : null;
    }

    /**
     * @param figure what they did in the division, e.g. {@code 812 runs, 14 wickets}
     */
    public record Winner(int playerId, String name, int clubId, String figure) {
    }

    /**
     * @param player the player of the season, or {@code null} if nobody did anything, as for {@code young}
     * @param team   the eleven: five batters, the wicketkeeper and five bowlers
     */
    public record DivisionAwards(Division division, Winner player, Winner young, List<Winner> team) {
        public DivisionAwards {
            team = team == null ? List.of() : List.copyOf(team);
        }
    }

    /**
     * One of the season's best performances, kept with the names of whoever made it, as the review outlives them.
     *
     * @param who        the batter, bowler or the two batters of a partnership
     * @param against    what goes with the value, as {@link Bests.Kind} says
     * @param wicket     which wicket a partnership was for, otherwise 0
     * @param clubId     the side it was done for
     * @param opponentId the side it was done against
     */
    public record Best(String who, int value, int against, int wicket, int clubId, int opponentId, int week) {
    }

    /**
     * One list of the season's bests, best first.
     *
     * @param clubId the side whose list it is, or 0 for the whole men's game's
     */
    public record BestList(Bests.Kind kind, CompetitionFormat format, int clubId, List<Best> top) {
        public BestList {
            top = top == null ? List.of() : List.copyOf(top);
        }
    }

    /**
     * The kinds of best a season's review keeps, in the order it shows them.
     */
    public static final List<Bests.Kind> SEASON_BESTS = List.of(Bests.Kind.SCORE, Bests.Kind.FIGURES,
            Bests.Kind.PARTNERSHIP);

    /**
     * A review without its bests.
     */
    public SeasonReview(Map<Division, List<Row>> tables, List<Award> awards, List<Leaders> leaders,
                        List<Retirement> retirements, List<DivisionAwards> divisionAwards) {
        this(tables, awards, leaders, retirements, divisionAwards, List.of());
    }

    /**
     * A review without division awards.
     */
    public SeasonReview(Map<Division, List<Row>> tables, List<Award> awards, List<Leaders> leaders,
                        List<Retirement> retirements) {
        this(tables, awards, leaders, retirements, List.of());
    }

    /**
     * How many retiring players from other clubs a review names.
     */
    public static final int NOTABLE_RETIREMENTS = 8;

    /** What a wicket is worth in runs, when weighing one player's career against another's. */
    private static final int RUNS_PER_WICKET = 25;

    /**
     * @param player  the name, kept as text since the player is gone
     * @param age     their age when they retired
     * @param clubId  the club they left, or 0 for a free agent
     * @param matches in this career, as are the runs and wickets
     */
    public record Retirement(String player, int age, int clubId, int matches, int runs, int wickets) {

        /**
         * @return what they did in this career, as the review of the season says it after their name
         */
        public String figures() {
            return matches + " matches, " + runs + " runs, " + wickets + " wickets";
        }
    }

    /**
     * How many players each of a competition's lists of leaders names.
     */
    public static final int LEADERS = 5;

    /** The titles of the awards that the press's review of the season looks for. */
    static final String TOP_RUN_SCORER = "Top run-scorer";
    static final String TOP_WICKET_TAKER = "Top wicket-taker";

    /**
     * @param position from 1
     */
    public record Row(int position, int clubId, int played, int won, int lost, int drawn, int points) {
    }

    /**
     * @param player the winner's name, kept as text so that it outlives the player
     * @param figure what earned it, e.g. {@code 812 runs}
     */
    public record Award(String title, String player, int clubId, String figure) {
    }

    /**
     * One competition's leaders, best first, each list leaving out anyone with none.
     *
     * @param division the division, or {@code null} for the cup
     */
    public record Leaders(Division division, List<Leader> runs, List<Leader> wickets, List<Leader> catches) {
        public Leaders {
            runs = List.copyOf(runs);
            wickets = List.copyOf(wickets);
            catches = List.copyOf(catches);
        }

        /**
         * @return the lists under their headings, in the order the review of the season shows them
         */
        public List<Board> boards() {
            return List.of(new Board("Runs", runs), new Board("Wickets", wickets), new Board("Catches", catches));
        }
    }

    /**
     * One of a competition's lists of leaders, under the heading the review of the season gives it.
     */
    public record Board(String heading, List<Leader> leaders) {
    }

    /**
     * @param player  the name, kept as text so that it outlives the player
     * @param clubId  the club they played most of the competition's matches for
     * @param value   the runs, wickets or catches that put them on the list
     * @param average the batting or bowling average to go with it, or {@code null} if there's none
     */
    public record Leader(int playerId, String player, int clubId, int matches, int value, Double average) {
    }

    public SeasonReview {
        Map<Division, List<Row>> copy = new TreeMap<>();
        if (tables != null) {
            tables.forEach((division, rows) -> copy.put(division, List.copyOf(rows)));
        }
        tables = Collections.unmodifiableMap(copy);
        awards = awards == null ? List.of() : List.copyOf(awards);
        leaders = leaders == null ? List.of() : List.copyOf(leaders);
        retirements = retirements == null ? List.of() : List.copyOf(retirements);
        divisionAwards = divisionAwards == null ? List.of() : List.copyOf(divisionAwards);
        bests = bests == null ? List.of() : List.copyOf(bests);
    }

    public SeasonReview withRetirements(List<Retirement> retired) {
        return new SeasonReview(tables, awards, leaders, retired, divisionAwards, bests);
    }

    public SeasonReview withDivisionAwards(List<DivisionAwards> won) {
        return new SeasonReview(tables, awards, leaders, retirements, won, bests);
    }

    public SeasonReview withBests(List<BestList> kept) {
        return new SeasonReview(tables, awards, leaders, retirements, divisionAwards, kept);
    }

    /**
     * @return the list of this kind and format, or {@code null} if the review kept none
     * @param clubId the side's, or 0 for the whole game's
     */
    public BestList best(Bests.Kind kind, CompetitionFormat format, int clubId) {
        return bests.stream().filter(b -> b.kind() == kind && b.format().equals(format) && b.clubId() == clubId)
                .findFirst().orElse(null);
    }

    /**
     * Takes the season's bests from the lists the career kept as it was played, naming whoever made them.
     *
     * @param ended the career as the season ended, before its lists of the season are let go
     */
    public static List<BestList> bests(Career ended) {
        Bests kept = ended.extension(Bests.EXTENSION);
        Map<Integer, String> names = Records.names(ended);
        List<BestList> lists = new ArrayList<>();
        OptionalInt side = ended.userClub();
        // The women's season is gathered too, for the records page while it's played, but this review is the men's
        for (CompetitionFormat format : CricketFormats.ALL) {
            for (Bests.Kind kind : SEASON_BESTS) {
                lists.add(named(kind, format, 0, kept.top(Bests.Key.season(Category.MEN, format, kind)), names));
            }
        }
        if (side.isPresent()) {
            int club = side.getAsInt();
            for (CompetitionFormat format : CricketFormats.ALL) {
                for (Bests.Kind kind : SEASON_BESTS) {
                    lists.add(named(kind, format, club, kept.top(Bests.Key.seasonClub(club,
                            ClubIds.categoryOf(club), format, kind)), names));
                }
            }
        }
        return lists.stream().filter(l -> !l.top().isEmpty()).toList();
    }

    private static BestList named(Bests.Kind kind, CompetitionFormat format, int club, List<Bests.Performance> top,
                                  Map<Integer, String> names) {
        return new BestList(kind, format, club, top.stream()
                .map(p -> new Best(String.join(" and ", p.by().stream()
                        .map(id -> names.getOrDefault(id, "A player of the past")).toList()),
                        p.value(), p.against(), p.wicket(), p.clubId(), p.opponentId(), p.week()))
                .toList());
    }

    /**
     * Picks out the retirements worth telling of.
     *
     * @param start   the career as the season ended, when those retiring still had their clubs
     * @param retired those retiring, at the ages they retired at
     */
    public static List<Retirement> retirements(Career start, List<LeaguePlayer> retired) {
        Map<Integer, Integer> clubOf = new HashMap<>();
        start.market().contracts().forEach(c -> clubOf.put(c.playerId(), c.clubId()));
        OptionalInt yours = start.userClub();
        List<Retirement> own = new ArrayList<>();
        List<Retirement> others = new ArrayList<>();
        for (LeaguePlayer player : retired) {
            CricketLine line = CricketLine.of(start.squads().records().getOrDefault(player.id(), CareerRecord.NONE)
                    .total());
            int club = clubOf.getOrDefault(player.id(), 0);
            Retirement retirement = new Retirement(player.name(), player.age(), club, line.matches(),
                    line.runs(), line.wickets());
            if (yours.isPresent() && yours.getAsInt() == club) {
                own.add(retirement);
            } else if (line.matches() > 0) {
                others.add(retirement);
            }
        }
        others.sort(Comparator.comparingInt((Retirement r) -> r.runs() + RUNS_PER_WICKET * r.wickets()).reversed()
                .thenComparing(Retirement::player));
        own.addAll(others.stream().limit(NOTABLE_RETIREMENTS).toList());
        return own;
    }

    /**
     * Reviews the season the career has just played, from its tables and its players' figures for the season.
     */
    public static SeasonReview of(Career career, Map<Division, LeagueTable> finals) {
        Map<Division, List<Row>> tables = new TreeMap<>();
        finals.forEach((division, table) -> tables.put(division, table.standings().stream().map(SeasonReview::row)
                .toList()));
        Map<Integer, String> names = new HashMap<>();
        career.market().players().forEach(p -> names.put(p.id(), p.name()));
        career.world().amateurRosters().forEach(r -> r.players().forEach(p -> names.put(p.id(), p.name())));
        // In id order, so that a tie goes the same way however the map is kept
        Map<Integer, List<CareerRecord.Entry>> season = new TreeMap<>();
        career.squads().records().forEach((id, record) -> {
            // The men's season's: a woman's figures are her own game's
            List<CareerRecord.Entry> entries = record.of(career.season()).stream()
                    .filter(e -> ClubIds.categoryOf(e.clubId()) == Category.MEN).toList();
            if (!entries.isEmpty()) {
                season.put(id, entries);
            }
        });
        return new SeasonReview(tables, awards(season, names), leaders(season, names), List.of());
    }

    private static Row row(Standing s) {
        return new Row(s.position(), s.clubId(), s.played(), s.won(), s.lost(), s.drawn() + s.tied(), s.points());
    }

    /**
     * A player's figures in some part of the season, and whom they played most of it for.
     */
    private record Tally(int playerId, int clubId, CricketLine line) {
        static Tally of(int playerId, List<CareerRecord.Entry> entries) {
            Map<Integer, Integer> matches = new LinkedHashMap<>();
            CricketLine line = CricketLine.NONE;
            for (CareerRecord.Entry entry : entries) {
                matches.merge(entry.clubId(), entry.line().matches(), Integer::sum);
                line = line.plus(entry.line());
            }
            int club = matches.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey)
                    .orElse(0);
            return new Tally(playerId, club, line);
        }
    }

    private static final Comparator<Tally> BY_ID = Comparator.comparingInt(Tally::playerId);

    private static Comparator<Tally> most(ToIntFunction<CricketLine> figure) {
        return Comparator.comparingInt((Tally t) -> figure.applyAsInt(t.line())).reversed();
    }

    private static final Comparator<Tally> RUNS = most(CricketLine::runs).thenComparing(BY_ID);

    private static final Comparator<Tally> WICKETS = most(CricketLine::wickets)
            .thenComparingInt(t -> t.line().runsConceded()).thenComparing(BY_ID);

    private static final Comparator<Tally> CATCHES = most(CricketLine::catches).thenComparing(BY_ID);

    private static List<Award> awards(Map<Integer, List<CareerRecord.Entry>> season, Map<Integer, String> names) {
        List<Tally> tallies = season.entrySet().stream().map(e -> Tally.of(e.getKey(), e.getValue())).toList();
        List<Award> awards = new ArrayList<>();
        best(tallies, RUNS, CricketLine::runs).ifPresent(t -> awards.add(
                new Award(TOP_RUN_SCORER, name(t.playerId(), names), t.clubId(), t.line().runs() + " runs")));
        best(tallies, WICKETS, CricketLine::wickets).ifPresent(t -> awards.add(new Award(TOP_WICKET_TAKER,
                name(t.playerId(), names), t.clubId(), t.line().wickets() + " wickets")));
        // The innings is in one entry, so it's that entry's club that it was made for
        int bestScore = 0;
        Award highest = null;
        for (Map.Entry<Integer, List<CareerRecord.Entry>> player : season.entrySet()) {
            for (CareerRecord.Entry entry : player.getValue()) {
                int score = CricketLine.of(entry.line()).highScore();
                if (score > bestScore) {
                    bestScore = score;
                    highest = new Award("Highest score", name(player.getKey(), names), entry.clubId(),
                            bestScore + " runs");
                }
            }
        }
        if (highest != null) {
            awards.add(highest);
        }
        return awards;
    }

    private static List<Leaders> leaders(Map<Integer, List<CareerRecord.Entry>> season, Map<Integer, String> names) {
        Map<Division, List<Tally>> divisions = new TreeMap<>();
        List<Tally> cup = new ArrayList<>();
        season.forEach((id, entries) -> {
            Map<Division, List<CareerRecord.Entry>> byDivision = new TreeMap<>();
            List<CareerRecord.Entry> inCup = new ArrayList<>();
            for (CareerRecord.Entry entry : entries) {
                if (entry.division() == null) {
                    inCup.add(entry);
                } else {
                    byDivision.computeIfAbsent(entry.division(), _ -> new ArrayList<>()).add(entry);
                }
            }
            byDivision.forEach((division, played) -> divisions.computeIfAbsent(division, _ -> new ArrayList<>())
                    .add(Tally.of(id, played)));
            if (!inCup.isEmpty()) {
                cup.add(Tally.of(id, inCup));
            }
        });
        List<Leaders> leaders = new ArrayList<>();
        divisions.forEach((division, tallies) -> leaders.add(leaders(division, tallies, names)));
        if (!cup.isEmpty()) {
            leaders.add(leaders(null, cup, names));
        }
        return leaders;
    }

    private static Leaders leaders(Division division, List<Tally> tallies, Map<Integer, String> names) {
        return new Leaders(division,
                top(tallies, RUNS, CricketLine::runs, CricketLine::battingAverage, names),
                top(tallies, WICKETS, CricketLine::wickets, CricketLine::bowlingAverage, names),
                top(tallies, CATCHES, CricketLine::catches, _ -> null, names));
    }

    private static List<Leader> top(List<Tally> tallies, Comparator<Tally> order, ToIntFunction<CricketLine> figure,
                                    Function<CricketLine, Double> average,
                                    Map<Integer, String> names) {
        return tallies.stream().filter(t -> figure.applyAsInt(t.line()) > 0).sorted(order).limit(LEADERS)
                .map(t -> new Leader(t.playerId(), name(t.playerId(), names), t.clubId(), t.line().matches(),
                        figure.applyAsInt(t.line()), average.apply(t.line()))).toList();
    }

    private static Optional<Tally> best(List<Tally> tallies, Comparator<Tally> order, ToIntFunction<CricketLine> figure) {
        return tallies.stream().filter(t -> figure.applyAsInt(t.line()) > 0).min(order);
    }

    private static String name(int playerId, Map<Integer, String> names) {
        return names.getOrDefault(playerId, "A player of the past");
    }
}
