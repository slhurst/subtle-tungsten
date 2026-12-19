package org.merrihurst.subtletungsten.league.cricket.history;

import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.competition.ClubMove;
import org.merrihurst.subtletungsten.league.cricket.history.PreHistory;
import org.merrihurst.subtletungsten.league.history.History;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.ClubSide;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Region;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.random.RandomGenerator;
import java.util.function.ToDoubleFunction;

/**
 * Plays out the Women's League's history from its founding in 1926 to the year before a career begins, so that a new
 * career's women's pyramid has a past: its champions, its cup winners, and the moves that leave each side where the
 * career finds it.
 * <p>
 * It's simpler than the men's {@link PreHistory}, as the plan allows: no fixtures are drawn, only each season's order,
 * from each side's strength and a season's luck. A side's strength drifts towards what its place in the static data
 * says it has become, and is pulled a little by the division it plays in, so the sides that the static data puts at the
 * top usually end there, but not always. The League forms with every side founded by then: the ten strongest are the
 * Women's League (today's Premier Division), the next ten its second division, and the rest play in regional leagues;
 * sides founded later join their region's league. Promotion and relegation follow the career's rules
 * ({@code PromotionRelegation}): two up and two down between the top two, and the regional champions up for the
 * second division's bottom two. The regions are kept even, as the men's National League's are, by moving the side
 * nearest the border across. The Women's Cup is played from {@link #CUP_FROM} among the League's sides.
 * <p>
 * It draws only from the generator it's given, in a fixed order, so the same generator gives the same history.
 */
public final class WomensPreHistory {

    /** The season the Women's League was founded, with the real Women's Cricket Association. */
    public static final int FIRST_SEASON = 1926;
    /** The first season of the Women's Cup. */
    public static final int CUP_FROM = 1950;
    /** When the top of the women's game turned professional, and its long match became a four-day one. */
    static final int PROFESSIONAL_FROM = 1996;

    private static final int DIVISION_SIZE = 10;
    private static final int PLACES = 2;
    private static final double DRIFT = 0.2;
    private static final double SPREAD = 2.5;
    private static final double LUCK = 5;
    private static final double DIVISION_PULL = 0.3;
    private static final double CUP_SCALE = 6;

    private WomensPreHistory() {
    }

    /**
     * The history's seasons, oldest first, and where each side starts the career.
     *
     * @param seasons           each season's honours: its divisions' final orders, cup and moves
     * @param startingDivisions where each side in the pyramid starts, by side id. A side that wasn't founded by the
     *                          history's last season isn't in it
     */
    public record Played(List<History.Season> seasons, Map<Integer, Division> startingDivisions) {
        public Played {
            seasons = List.copyOf(seasons);
            startingDivisions = Map.copyOf(startingDivisions);
        }
    }

    /**
     * @param sides      the women's sides of the pyramid, which the static data gives a starting division, and their
     *                   clubs
     * @param lastSeason the last season of the history, the year before the career's first
     * @param northing   how far north a club is, which picks the side that crosses between the regions
     */
    public static Played play(Map<ClubSide, Club> sides, int lastSeason, RandomGenerator random,
                              ToDoubleFunction<Club> northing) {
        List<Side> all = sides.entrySet().stream()
                .filter(e -> e.getKey().category() == Category.WOMEN && e.getKey().startingDivision() != null)
                .map(e -> new Side(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingInt(Side::id)).toList();
        for (Side side : all) {
            side.strength = level(side.today) + random.nextGaussian() * SPREAD * 2;
        }
        List<History.Season> seasons = new ArrayList<>();
        for (int year = FIRST_SEASON; year <= lastSeason; year++) {
            int season = year;
            List<Side> joining = all.stream().filter(s -> s.division == null && s.founded <= season).toList();
            if (year == FIRST_SEASON) {
                found(joining);
            } else {
                joining.forEach(s -> s.division = regional(s));
            }
            List<Side> playing = all.stream().filter(s -> s.division != null).toList();
            for (Side side : playing) {
                double target = (1 - DIVISION_PULL) * level(side.today) + DIVISION_PULL * level(side.division);
                side.strength += DRIFT * (target - side.strength) + random.nextGaussian() * SPREAD;
            }
            Map<Division, List<Integer>> tables = new TreeMap<>();
            Map<Division, List<Side>> orders = new TreeMap<>();
            for (Division division : CountyPyramid.PYRAMID.of(Category.WOMEN)) {
                List<Side> in = playing.stream().filter(s -> s.division == division).toList();
                if (in.isEmpty()) {
                    continue;
                }
                Map<Side, Double> score = new HashMap<>();
                in.forEach(s -> score.put(s, s.strength + random.nextGaussian() * LUCK));
                List<Side> order = in.stream().sorted(Comparator.comparingDouble((Side s) -> -score.get(s))
                        .thenComparingInt(Side::id)).toList();
                orders.put(division, order);
                tables.put(division, order.stream().map(Side::id).toList());
            }
            int[] cup = year >= CUP_FROM && playing.size() > 1 ? cup(playing, random) : new int[]{0, 0};
            List<ClubMove> moves = move(orders, northing);
            seasons.add(new History.Season(year, tables, cup[0], cup[1], moves,
                    Era.of(year).points(), year >= PROFESSIONAL_FROM ? 4 : 3));
        }
        // A side founded after the history's last season isn't in the pyramid yet
        Map<Integer, Division> starting = new HashMap<>();
        all.stream().filter(s -> s.division != null).forEach(s -> starting.put(s.id(), s.division));
        return new Played(seasons, starting);
    }

    private static void found(List<Side> founders) {
        List<Side> strongest = founders.stream().sorted(Comparator.comparingDouble((Side s) -> -s.strength)
                .thenComparingInt(Side::id)).toList();
        for (int i = 0; i < strongest.size(); i++) {
            Side side = strongest.get(i);
            side.division = i < DIVISION_SIZE ? CountyPyramid.WOMEN_PREMIER
                    : i < 2 * DIVISION_SIZE ? CountyPyramid.WOMEN_CHAMPIONSHIP : regional(side);
        }
    }

    private static List<ClubMove> move(Map<Division, List<Side>> orders, ToDoubleFunction<Club> northing) {
        List<ClubMove> moves = new ArrayList<>();
        List<Side> premier = orders.getOrDefault(CountyPyramid.WOMEN_PREMIER, List.of());
        List<Side> championship = orders.getOrDefault(CountyPyramid.WOMEN_CHAMPIONSHIP, List.of());
        List<Side> north = orders.getOrDefault(CountyPyramid.WOMEN_NORTH, List.of());
        List<Side> south = orders.getOrDefault(CountyPyramid.WOMEN_SOUTH, List.of());
        if (premier.size() >= DIVISION_SIZE && championship.size() >= PLACES) {
            premier.subList(premier.size() - PLACES, premier.size())
                    .forEach(s -> moves.add(s.moveTo(CountyPyramid.WOMEN_CHAMPIONSHIP, ClubMove.Reason.RELEGATED)));
            championship.subList(0, PLACES)
                    .forEach(s -> moves.add(s.moveTo(CountyPyramid.WOMEN_PREMIER, ClubMove.Reason.PROMOTED)));
        }
        // The regional champions go up for the bottom two, or the larger region's runner-up if one has none
        List<Side> up = new ArrayList<>();
        if (!north.isEmpty()) {
            up.add(north.getFirst());
        }
        if (!south.isEmpty()) {
            up.add(south.getFirst());
        }
        if (up.size() == 1) {
            List<Side> only = north.isEmpty() ? south : north;
            if (only.size() > 1) {
                up.add(only.get(1));
            }
        }
        if (championship.size() >= DIVISION_SIZE && up.size() == PLACES) {
            championship.subList(championship.size() - PLACES, championship.size())
                    .forEach(s -> moves.add(s.moveTo(regional(s), ClubMove.Reason.RELEGATED)));
            up.forEach(s -> moves.add(s.moveTo(CountyPyramid.WOMEN_CHAMPIONSHIP, ClubMove.Reason.PROMOTED)));
        }
        moves.addAll(balance(orders, northing));
        return moves;
    }

    /**
     * Moves the side nearest the border from the larger region to the other until they differ by one at most.
     */
    private static List<ClubMove> balance(Map<Division, List<Side>> orders, ToDoubleFunction<Club> northing) {
        List<Side> regional = new ArrayList<>(orders.values().stream().flatMap(List::stream)
                .filter(s -> s.division == CountyPyramid.WOMEN_NORTH || s.division == CountyPyramid.WOMEN_SOUTH).toList());
        List<ClubMove> moves = new ArrayList<>();
        while (true) {
            long north = regional.stream().filter(s -> s.division == CountyPyramid.WOMEN_NORTH).count();
            long south = regional.size() - north;
            if (Math.abs(north - south) <= 1) {
                return moves;
            }
            Division from = north > south ? CountyPyramid.WOMEN_NORTH : CountyPyramid.WOMEN_SOUTH;
            Comparator<Side> border = Comparator.comparingDouble(s -> northing.applyAsDouble(s.club));
            Side crossing = regional.stream().filter(s -> s.division == from)
                    .min(from == CountyPyramid.WOMEN_NORTH ? border.thenComparingInt(Side::id)
                            : border.reversed().thenComparingInt(Side::id)).orElseThrow();
            moves.add(crossing.moveTo(from == CountyPyramid.WOMEN_NORTH ? CountyPyramid.WOMEN_SOUTH : CountyPyramid.WOMEN_NORTH,
                    ClubMove.Reason.REGION_TRANSFER));
        }
    }

    /**
     * A knockout among the League's sides, with byes in the first round for as many as make the rest a power of two.
     *
     * @return the winner and the runner-up
     */
    private static int[] cup(List<Side> entrants, RandomGenerator random) {
        List<Side> left = new ArrayList<>(entrants.stream().sorted(Comparator.comparingInt(Side::id)).toList());
        for (int i = left.size() - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            left.set(i, left.set(j, left.get(i)));
        }
        Side runnerUp = null;
        while (left.size() > 1) {
            int target = Integer.highestOneBit(left.size() - 1);
            int ties = left.size() - target;
            List<Side> next = new ArrayList<>(left.subList(2 * ties, left.size()));
            for (int t = 0; t < ties; t++) {
                Side home = left.get(2 * t);
                Side away = left.get(2 * t + 1);
                double homeWins = 1 / (1 + Math.exp(-(home.strength - away.strength) / CUP_SCALE));
                boolean won = random.nextDouble() < homeWins;
                next.add(t, won ? home : away);
                if (left.size() == 2) {
                    runnerUp = won ? away : home;
                }
            }
            left = next;
        }
        return new int[]{left.getFirst().id(), runnerUp == null ? 0 : runnerUp.id()};
    }

    private static Division regional(Side side) {
        return side.club.region() == Region.NORTH ? CountyPyramid.WOMEN_NORTH : CountyPyramid.WOMEN_SOUTH;
    }

    /**
     * How strong a side in the division is, on the scale the sides' strengths are on.
     */
    private static double level(Division division) {
        return switch (division.tier()) {
            case 1 -> 70;
            case 2 -> 62;
            default -> 54;
        };
    }

    private static final class Side {
        private final int id;
        private final int founded;
        private final Club club;
        private final Division today;
        private Division division;
        private double strength;

        Side(ClubSide side, Club club) {
            this.id = ClubIds.sideOf(side.clubId(), Category.WOMEN);
            this.founded = side.founded();
            this.club = club;
            this.today = side.startingDivision();
        }

        int id() {
            return id;
        }

        ClubMove moveTo(Division to, ClubMove.Reason reason) {
            ClubMove move = new ClubMove(id, division, to, reason);
            division = to;
            return move;
        }
    }
}
