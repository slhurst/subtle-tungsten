package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.Region;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Makes up a club's whole roster. Its keepers are always home players, and there are enough home bowlers among the
 * rest that a legal XI can always be picked.
 */
final class RosterGenerator {
    /**
     * The players every roster has, keepers first: 2 keepers, 7 batters, 2 all-rounders, 5 quicks and 2 spinners.
     */
    private static final List<PlayerRole> CORE = core();
    private static final int KEEPERS = 2;
    private static final int LONGEST_CONTRACT = 4;
    /** How much stronger a club's best player usually is than the rest, so the best of a low division stand out. */
    private static final int STAR = 15;
    private static final int OVERSEAS_EDGE = 5;
    /** The difference in ability that multiplies a wage by e. */
    private static final double ABILITY_PER_WAGE_FOLD = 14;
    /** Brings the mean wage back to the standard's average, since better players earn disproportionately more. */
    private static final double WAGE_SCALE = 0.82;

    private final PlayerGenerator players;

    RosterGenerator(PlayerGenerator players) {
        this.players = players;
    }

    private static List<PlayerRole> core() {
        List<PlayerRole> roles = new ArrayList<>();
        add(roles, PlayerRole.WICKETKEEPER, KEEPERS);
        add(roles, PlayerRole.BATTER, 7);
        add(roles, PlayerRole.ALL_ROUNDER, 2);
        add(roles, PlayerRole.PACE_BOWLER, 5);
        add(roles, PlayerRole.SPINNER, 2);
        return List.copyOf(roles);
    }

    private static void add(List<PlayerRole> roles, PlayerRole role, int count) {
        for (int i = 0; i < count; i++) {
            roles.add(role);
        }
    }

    /**
     * @param division the club's division, or {@code null} for an amateur club
     * @param firstId  the id of the first player, the others following on
     */
    ClubRoster generate(int clubId, Region region, boolean welsh, Division division, int season, int firstId,
                        Set<String> taken, RandomGenerator random) {
        return generate(clubId, region, welsh, division, Category.MEN, season, firstId, taken, random);
    }

    /**
     * As {@link #generate(int, Region, boolean, Division, int, int, Set, RandomGenerator)}, for a side of the
     * category's, whose division gives its standard as a men's does.
     */
    ClubRoster generate(int clubId, Region region, boolean welsh, Division division, Category category, int season,
                        int firstId, Set<String> taken, RandomGenerator random) {
        return generate(clubId, region, welsh, Standard.of(division), division != null && division.professional(),
                category, season, firstId, taken, random);
    }

    /**
     * As {@link #generate(int, Region, boolean, Division, Category, int, int, Set, RandomGenerator)}, for a squad of a
     * standard, which is all a squad takes from a division, as unattached players have no division to take it from.
     *
     * @param professional whether the players' contracts are full-time
     */
    ClubRoster generate(int clubId, Region region, boolean welsh, Standard standard, boolean professional,
                        Category category, int season, int firstId, Set<String> taken, RandomGenerator random) {
        List<PlayerRole> roles = new ArrayList<>(CORE);
        int size = Draws.between(standard.smallest(), standard.largest(), random);
        while (roles.size() < size) {
            int draw = random.nextInt(20);
            roles.add(draw < 8 ? PlayerRole.BATTER
                    : draw < 14 ? PlayerRole.PACE_BOWLER
                    : draw < 17 ? PlayerRole.SPINNER
                    : PlayerRole.ALL_ROUNDER);
        }

        boolean[] overseas = new boolean[size];
        int imports = Draws.between(standard.fewestOverseas(), standard.mostOverseas(), random);
        while (imports > 0) {
            int index = Draws.between(KEEPERS, size - 1, random);
            if (!overseas[index]) {
                overseas[index] = true;
                imports--;
            }
        }
        int star = Draws.between(KEEPERS, size - 1, random);
        double clubStrength = standard.strength() + 2.5 * random.nextGaussian();

        List<LeaguePlayer> squad = new ArrayList<>();
        List<Contract> contracts = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            Nationality nationality = overseas[i] ? overseasNationality(random)
                    : welsh && random.nextDouble() < 0.75 ? Nationality.WELSH : Nationality.ENGLISH;
            int age = i == star ? Draws.between(23, 31, random) : Math.clamp(Draws.around(25.5, 5, random), 17, 38);
            double strength = clubStrength + 8 * random.nextGaussian()
                    + (i == star ? STAR : 0) + (overseas[i] ? OVERSEAS_EDGE : 0);
            LeaguePlayer player = players.generate(firstId + i,
                    new PlayerBrief(roles.get(i), nationality, region, age, (int) Math.round(strength)), category, taken,
                    random);
            squad.add(player);
            contracts.add(new Contract(player.id(), clubId, wage(player, standard),
                    season + random.nextInt(LONGEST_CONTRACT), professional));
        }
        return new ClubRoster(clubId, squad, contracts);
    }

    private long wage(LeaguePlayer player, Standard standard) {
        double above = players.mainAbility(player) - standard.strength();
        double wage = standard.averageWage() * WAGE_SCALE * Math.exp(above / ABILITY_PER_WAGE_FOLD);
        return Math.round(wage / 100) * 100;
    }

    private static Nationality overseasNationality(RandomGenerator random) {
        int draw = random.nextInt(Arrays.stream(Nationality.values()).mapToInt(Nationality::weight).sum());
        for (Nationality nationality : Nationality.values()) {
            draw -= nationality.weight();
            if (draw < 0) {
                return nationality;
            }
        }
        throw new IllegalStateException("No nationality for the draw");
    }
}
