package org.merrihurst.subtletungsten.league.squad;

import org.merrihurst.subtletungsten.model.league.LeaguePlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * The youngsters a club brings through each year. Spending more and drawing on more people brings more and better ones.
 */
public final class YouthIntake {
    /** The fewest and most players a roster holds. */
    public static final int MIN_ROSTER = 18;
    public static final int MAX_ROSTER = 28;

    private static final int YOUNGEST = 17;
    private static final int AGES = 3;

    private YouthIntake() {
    }

    /**
     * @param youthSpending the club's spending on youth this season, in pounds
     * @param catchment     the people it can draw on, after any is shared with a neighbouring club
     * @param rosterSize    the players it has, after the winter's retirements
     * @return the intake: enough to bring the roster up to {@value #MIN_ROSTER}, and never so many as to take it past
     * {@value #MAX_ROSTER}
     */
    public static List<LeaguePlayer> intake(int clubId, long youthSpending, int catchment, int rosterSize,
                                            YoungPlayerGenerator generator, RandomGenerator random) {
        int size = 1 + places(youthSpending) + (catchment >= 1_000_000 ? 1 : 0);
        size = Math.max(MIN_ROSTER - rosterSize, Math.min(size, MAX_ROSTER - rosterSize));
        List<LeaguePlayer> intake = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            int age = YOUNGEST + random.nextInt(AGES);
            int potential = (int) Math.clamp(
                    Math.round(potential(youthSpending, catchment) + random.nextGaussian() * 9), 30, 95);
            int ability = Math.max(10, potential - 20 - random.nextInt(11) + (age - YOUNGEST) * 3);
            intake.add(generator.youngPlayer(new YoungPlayerGenerator.Prospect(clubId, age,
                    Math.min(ability, potential), potential), random));
        }
        return List.copyOf(intake);
    }

    /**
     * @return how many youngsters a winter's intake has for this spending, beyond the one every club takes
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
