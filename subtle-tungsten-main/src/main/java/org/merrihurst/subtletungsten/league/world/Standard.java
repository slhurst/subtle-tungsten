package org.merrihurst.subtletungsten.league.world;

import org.merrihurst.subtletungsten.model.league.Division;

/**
 * What a squad at each level is like: how strong, how big, how many from overseas and what they're paid.
 */
public enum Standard {
    DIVISION_ONE(72, 24, 28, 3, 4, 400_000),
    DIVISION_TWO(64, 22, 26, 2, 4, 150_000),
    DIVISION_THREE(57, 21, 25, 2, 3, 70_000),
    DIVISION_FOUR(50, 20, 24, 1, 3, 40_000),
    NATIONAL(42, 18, 22, 0, 2, 8_000),
    AMATEUR(26, 18, 20, 0, 1, 0);

    private final int strength;
    private final int smallest;
    private final int largest;
    private final int fewestOverseas;
    private final int mostOverseas;
    private final long averageWage;

    Standard(int strength, int smallest, int largest, int fewestOverseas, int mostOverseas, long averageWage) {
        this.strength = strength;
        this.smallest = smallest;
        this.largest = largest;
        this.fewestOverseas = fewestOverseas;
        this.mostOverseas = mostOverseas;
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

    int smallest() {
        return smallest;
    }

    int largest() {
        return largest;
    }

    int fewestOverseas() {
        return fewestOverseas;
    }

    int mostOverseas() {
        return mostOverseas;
    }
}
