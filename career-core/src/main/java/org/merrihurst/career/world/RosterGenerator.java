package org.merrihurst.career.world;

import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.Region;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Makes up a club's whole roster, starting from the roles its sport says every roster has
 * ({@link AthleteGenerator#roster}), so that a legal side can always be picked. Its specialists, as cricket's keepers,
 * are always home players.
 */
final class RosterGenerator {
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
        AthleteGenerator athletes = players.athletes();
        int specialists = athletes.specialists();
        List<Role> roles = new ArrayList<>(athletes.roster());
        RosterSize made = athletes.rosterSize(standard);
        int size = Draws.between(made.smallest(), made.largest(), random);
        if (size < roles.size()) {
            throw new IllegalStateException("A roster of " + size + " is smaller than its sport's " + roles.size());
        }
        while (roles.size() < size) {
            roles.add(athletes.filling(random));
        }

        boolean[] overseas = new boolean[size];
        int imports = Draws.between(made.fewestOverseas(), made.mostOverseas(), random);
        if (imports > size - specialists) {
            throw new IllegalStateException(imports + " from overseas in a roster of " + size + " with " + specialists
                    + " specialists");
        }
        while (imports > 0) {
            int index = Draws.between(specialists, size - 1, random);
            if (!overseas[index]) {
                overseas[index] = true;
                imports--;
            }
        }
        int star = Draws.between(specialists, size - 1, random);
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
