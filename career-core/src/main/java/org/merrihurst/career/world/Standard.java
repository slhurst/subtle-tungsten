package org.merrihurst.career.world;

import org.merrihurst.career.model.Division;

/**
 * What a squad at each level is like: how strong and what they're paid. How big it is, and how many of it from
 * overseas, is the sport's ({@link AthleteGenerator#rosterSize}).
 */
public enum Standard {
    DIVISION_ONE(72, 400_000),
    DIVISION_TWO(64, 150_000),
    DIVISION_THREE(57, 70_000),
    DIVISION_FOUR(50, 40_000),
    NATIONAL(42, 8_000),
    AMATEUR(26, 0);

    private final int strength;
    private final long averageWage;

    Standard(int strength, long averageWage) {
        this.strength = strength;
        this.averageWage = averageWage;
    }

    /**
     * @return the standard of a division's squads, or the amateurs' for no division
     */
    public static Standard of(Division division) {
        return division == null ? AMATEUR : ofLevel(division.level());
    }

    /**
     * @return the standard of a division at that level of its pyramid ({@link Division#level()}), the lowest level's
     *         for any below the fourth
     */
    public static Standard ofLevel(int level) {
        return switch (level) {
            case 1 -> DIVISION_ONE;
            case 2 -> DIVISION_TWO;
            case 3 -> DIVISION_THREE;
            case 4 -> DIVISION_FOUR;
            default -> NATIONAL;
        };
    }

    /**
     * @return the usual main ability of its players, as for {@link PlayerBrief#strength()}
     */
    public int strength() {
        return strength;
    }

    public long averageWage() {
        return averageWage;
    }
}
