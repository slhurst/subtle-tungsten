package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * The youngsters a club takes into its academy each year. Spending more and drawing on more people brings more and
 * better ones.
 */
public final class YouthIntake {
    /** The youngest an academy takes, and how many ages its intake spans. */
    static final int YOUNGEST = 16;
    private static final int AGES = 2;

    /** How many a winter's intake has at the least, before what spending and a large catchment add. */
    static final int LEAST = 2;

    private YouthIntake() {
    }

    /**
     * @param youthSpending the club's spending on youth this season, in pounds
     * @param catchment     the people it can draw on, after any is shared with a neighbouring club
     * @param staying       the youngsters staying in its academy through the winter
     * @return the winter's intake: {@value #LEAST} youngsters, more for spending and a large catchment, but never so many
     * as to take the academy past {@value Academy#MOST}
     */
    public static List<LeaguePlayer> intake(int clubId, long youthSpending, int catchment, int staying,
                                            YoungPlayerGenerator generator, RandomGenerator random) {
        int size = Math.min(size(youthSpending, catchment), Math.max(0, Academy.MOST - staying));
        List<LeaguePlayer> intake = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            intake.add(prospect(clubId, YOUNGEST + random.nextInt(AGES), youthSpending, catchment, generator, random));
        }
        return List.copyOf(intake);
    }

    /**
     * The academy of a club that has never had one: as if it had been running for some years, so it has youngsters of
     * every age, those who have been there longer the further on.
     */
    public static List<LeaguePlayer> founding(int clubId, long youthSpending, int catchment,
                                              YoungPlayerGenerator generator, RandomGenerator random) {
        int size = Math.min(size(youthSpending, catchment) * (Academy.LEAVING_AGE - YOUNGEST) / AGES, Academy.MOST);
        List<LeaguePlayer> intake = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            intake.add(prospect(clubId, YOUNGEST + i % (Academy.LEAVING_AGE - YOUNGEST), youthSpending, catchment,
                    generator, random));
        }
        return List.copyOf(intake);
    }

    static int size(long youthSpending, int catchment) {
        return LEAST + places(youthSpending) + (catchment >= 1_000_000 ? 1 : 0);
    }

    private static LeaguePlayer prospect(int clubId, int age, long youthSpending, int catchment,
                                         YoungPlayerGenerator generator, RandomGenerator random) {
        int potential = (int) Math.clamp(
                Math.round(potential(youthSpending, catchment) + random.nextGaussian() * 9), 30, 95);
        // Each year in the academy brings them on, much as a winter's growth does
        int ability = Math.max(10, potential - 24 - random.nextInt(11) + (age - YOUNGEST) * 4);
        return generator.youngPlayer(new YoungPlayerGenerator.Prospect(clubId, age, Math.min(ability, potential),
                potential), random);
    }

    /**
     * @return how many youngsters a winter's intake has for this spending, beyond the least every club takes
     */
    public static int places(long youthSpending) {
        return (youthSpending >= 50_000 ? 1 : 0) + (youthSpending >= 150_000 ? 1 : 0);
    }

    /**
     * @return how much higher a typical youngster's potential is for spending {@code to} rather than {@code from},
     * which is the same whatever the club's catchment
     */
    public static double potentialGain(long from, long to) {
        return potential(to, 500_000) - potential(from, 500_000);
    }

    /**
     * @return the potential of a typical youngster there
     */
    static double potential(long youthSpending, int catchment) {
        return 52 + 12 * Math.log10(1 + Math.max(0, youthSpending) / 25_000.0)
                + 6 * Math.log10(Math.max(50_000, catchment) / 500_000.0);
    }
}
