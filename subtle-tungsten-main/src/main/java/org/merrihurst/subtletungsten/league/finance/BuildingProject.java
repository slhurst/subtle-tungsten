package org.merrihurst.subtletungsten.league.finance;

import java.util.Objects;

/**
 * Something a club can build.
 *
 * @param stand  the stand's name, for a new stand or an extension, and otherwise {@code null}
 * @param amount the seats of a new stand or extension, or the number of hospitality boxes; 1 otherwise
 */
public record BuildingProject(Kind kind, String stand, int amount) {
    static final long COST_PER_SEAT = 600;
    static final long COST_FLOODLIGHTS = 1_200_000;
    static final long COST_PER_BOX = 60_000;
    /** The cost of improving a pavilion, from each standard to the next. */
    private static final long[] PAVILION_COST = {250_000, 600_000, 1_500_000, 3_000_000};
    static final int BEST_PAVILION = 5;

    public enum Kind {
        NEW_STAND, EXTEND_STAND, FLOODLIGHTS, HOSPITALITY, PAVILION
    }

    public BuildingProject {
        Objects.requireNonNull(kind, "kind");
        boolean standWork = kind == Kind.NEW_STAND || kind == Kind.EXTEND_STAND;
        if (standWork != (stand != null) || amount < 1) {
            throw new IllegalArgumentException("Not a project: " + kind + " " + stand + " " + amount);
        }
    }

    public static BuildingProject newStand(String name, int seats) {
        return new BuildingProject(Kind.NEW_STAND, name, seats);
    }

    public static BuildingProject extendStand(String name, int seats) {
        return new BuildingProject(Kind.EXTEND_STAND, name, seats);
    }

    public static BuildingProject floodlights() {
        return new BuildingProject(Kind.FLOODLIGHTS, null, 1);
    }

    public static BuildingProject hospitality(int boxes) {
        return new BuildingProject(Kind.HOSPITALITY, null, boxes);
    }

    /**
     * @return the work to raise the pavilion's standard by one
     */
    public static BuildingProject pavilion() {
        return new BuildingProject(Kind.PAVILION, null, 1);
    }

    /**
     * @param pavilion the pavilion's standard now
     * @return the cost in pounds
     */
    public long cost(int pavilion) {
        return switch (kind) {
            case NEW_STAND, EXTEND_STAND -> amount * COST_PER_SEAT;
            case FLOODLIGHTS -> COST_FLOODLIGHTS;
            case HOSPITALITY -> amount * COST_PER_BOX;
            case PAVILION -> PAVILION_COST[Math.clamp(pavilion - 1, 0, PAVILION_COST.length - 1)];
        };
    }

    /**
     * @param pavilion the pavilion's standard now
     */
    public int weeks(int pavilion) {
        return switch (kind) {
            case NEW_STAND, EXTEND_STAND -> 8 + amount / 250;
            case FLOODLIGHTS -> 12;
            case HOSPITALITY -> 6;
            case PAVILION -> 6 + 6 * Math.clamp(pavilion, 1, PAVILION_COST.length);
        };
    }
}
