package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.competition.ClubMove;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.SeasonMovement;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.Region;

import java.util.*;
import java.util.function.ToDoubleFunction;

/**
 * Promotion and relegation between the divisions: two up and two down within the League, and the champions of each
 * National League region swapping with Division Three's bottom two. A club whose ground doesn't grade stays down and
 * the next one up takes its place; if too few grade, as few come down as go up.
 */
public class PromotionRelegation {
    private static final int PLACES = 2;

    private final GroundGrading grading;

    public PromotionRelegation(GroundGrading grading) {
        this.grading = grading;
    }

    /**
     * @return how many clubs at the top of the division go up at the season's end if their grounds grade: two in the
     * League below the top, a National League region's champions, and the same in the women's pyramid
     */
    public static int promotionPlaces(Division division) {
        return switch (division.level()) {
            case 1 -> 0;
            case 2, 3, 4 -> PLACES;
            default -> 1;
        };
    }

    /**
     * @return how many clubs at the bottom of the division go down at the season's end, as many as come up to it when
     * every ground grades: two from each League division, one for each National League region's champions from the
     * bottom one, and the same in the women's pyramid
     */
    public static int relegationPlaces(Division division) {
        return switch (division.level()) {
            case 1, 2, 3, 4 -> PLACES;
            default -> 0;
        };
    }

    /**
     * @param tables   every division's final table
     * @param clubs    the clubs by id, for the region each relegated one drops into
     * @param grounds  the grounds as they are now, by club id
     * @param northing how far north a club is (its latitude will do), which picks the one that moves region when the
     *                 National League's halves are uneven
     */
    public SeasonMovement settle(Map<Division, LeagueTable> tables, Map<Integer, Club> clubs,
                                 Map<Integer, Ground> grounds, ToDoubleFunction<Club> northing) {
        return settle(Category.MEN, tables, clubs, grounds, northing);
    }

    /**
     * As {@link #settle(Map, Map, Map, ToDoubleFunction)}, in the category's pyramid, which is shaped as the men's is:
     * a league whose lowest division swaps with two regions' champions.
     *
     * @param clubs a side's club by the side's id, for its region and northing
     */
    public SeasonMovement settle(Category category, Map<Division, LeagueTable> tables, Map<Integer, Club> clubs,
                                 Map<Integer, Ground> grounds, ToDoubleFunction<Club> northing) {
        List<Division> pyramid = CountyPyramid.PYRAMID.of(category);
        Division northern = region(pyramid, CountyPyramid.NATIONAL_NORTH);
        Division southern = region(pyramid, CountyPyramid.NATIONAL_SOUTH);
        List<Division> league = pyramid.stream().filter(d -> d != northern && d != southern).toList();
        Division lowest = league.getLast();
        Map<Division, List<Integer>> divisions = new TreeMap<>();
        for (Division division : pyramid) {
            LeagueTable table = Objects.requireNonNull(tables.get(division), () -> "No table for " + division.inSentence());
            divisions.put(division, new ArrayList<>(table.clubIds()));
        }
        List<ClubMove> moves = new ArrayList<>();
        List<Integer> refused = new ArrayList<>();
        Set<Integer> promoted = new HashSet<>();

        for (int i = 0; i + 1 < league.size(); i++) {
            Division upper = league.get(i);
            Division lower = league.get(i + 1);
            List<Integer> up = eligible(tables.get(lower), upper, grounds, PLACES, refused);
            up.forEach(club -> moves.add(new ClubMove(club, lower, upper, ClubMove.Reason.PROMOTED)));
            promoted.addAll(up);
            for (int club : bottom(tables.get(upper), promoted, up.size())) {
                moves.add(new ClubMove(club, upper, lower, ClubMove.Reason.RELEGATED));
            }
        }

        List<Integer> champions = new ArrayList<>();
        for (Division region : List.of(northern, southern)) {
            for (int club : eligible(tables.get(region), lowest, grounds, 1, refused)) {
                champions.add(club);
                moves.add(new ClubMove(club, region, lowest, ClubMove.Reason.PROMOTED));
            }
        }
        for (int club : bottom(tables.get(lowest), promoted, champions.size())) {
            Division region = club(clubs, club).region() == Region.NORTH ? northern : southern;
            moves.add(new ClubMove(club, lowest, region, ClubMove.Reason.RELEGATED));
        }

        for (ClubMove move : moves) {
            divisions.get(move.from()).remove(Integer.valueOf(move.clubId()));
            divisions.get(move.to()).add(move.clubId());
        }
        evenRegions(divisions, northern, southern, clubs, northing, moves);
        divisions.replaceAll((_, ids) -> List.copyOf(ids));
        return new SeasonMovement(divisions, moves, refused);
    }

    private List<Integer> eligible(LeagueTable table, Division target, Map<Integer, Ground> grounds, int places,
                                   List<Integer> refused) {
        List<Integer> up = new ArrayList<>();
        for (int club : table.clubIds()) {
            if (up.size() == places) {
                break;
            }
            Ground ground = Objects.requireNonNull(grounds.get(club), () -> "No ground for club " + club);
            if (grading.meets(ground, target)) {
                up.add(club);
            } else {
                refused.add(club);
            }
        }
        return up;
    }

    /** The lowest clubs that aren't going up, lowest first. */
    private static List<Integer> bottom(LeagueTable table, Set<Integer> promoted, int places) {
        return table.clubIds().reversed().stream().filter(club -> !promoted.contains(club)).limit(places).toList();
    }

    /** The club nearest the border, from the bigger region, moves until the two are within one of each other. */
    private static void evenRegions(Map<Division, List<Integer>> divisions, Division northern, Division southern,
                                    Map<Integer, Club> clubs, ToDoubleFunction<Club> northing, List<ClubMove> moves) {
        List<Integer> north = divisions.get(northern);
        List<Integer> south = divisions.get(southern);
        while (Math.abs(north.size() - south.size()) > 1) {
            boolean southward = north.size() > south.size();
            Comparator<Integer> byNorthing =
                    Comparator.comparingDouble((Integer id) -> northing.applyAsDouble(club(clubs, id)))
                            .thenComparing(Comparator.naturalOrder());
            Integer moving = southward
                    ? north.stream().min(byNorthing).orElseThrow()
                    : south.stream().max(byNorthing).orElseThrow();
            (southward ? north : south).remove(moving);
            (southward ? south : north).add(moving);
            moves.add(new ClubMove(moving,
                    southward ? northern : southern,
                    southward ? southern : northern,
                    ClubMove.Reason.REGION_TRANSFER));
        }
    }

    /** The pyramid's division that stands with the men's region. */
    private static Division region(List<Division> pyramid, Division standing) {
        return pyramid.stream().filter(d -> d.standing() == standing).findFirst().orElseThrow();
    }

    private static Club club(Map<Integer, Club> clubs, int id) {
        return Objects.requireNonNull(clubs.get(id), () -> "No club " + id);
    }
}
