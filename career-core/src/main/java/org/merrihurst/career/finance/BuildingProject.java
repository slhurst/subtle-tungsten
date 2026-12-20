package org.merrihurst.career.finance;

import java.util.Objects;

/**
 * Something a club can build.
 *
 * @param stand  the stand's name, for a new stand or an extension, and otherwise {@code null}
 * @param amount the seats of a new stand or extension, or the number of hospitality boxes; 1 otherwise
 */
public record BuildingProject(Kind kind, String stand, int amount) {
    /**
     * What a seat costs, by how many are built in one project: the first thousand are benches and temporary terracing, so
     * that a small club can raise its ground to the next division's grading in a season or two, and a big stand costs
     * what steel and concrete do. The bands are by project, not by the stand, so building in phases keeps the cheap rate:
     * that is intended, as it's how a poor club grows its ground a little at a time. Each band is {upper bound of the seats in it, pounds a seat}.
     */
    private static final long[][] SEAT_BANDS = {{1_000, 120}, {3_000, 280}, {7_000, 450}, {Long.MAX_VALUE, 600}};
    /** The seats a phased build adds at a time. */
    public static final int PHASE_SEATS = 250;
    static final long COST_FLOODLIGHTS = 1_200_000;
    static final long COST_PER_BOX = 60_000;
    /** The cost of improving the club's facilities, from each standard to the next, up to the graded best. */
    private static final long[] FACILITIES_COST = {250_000, 600_000, 1_500_000, 3_000_000};
    /**
     * The best standard ground grading asks for. Facilities can be built beyond it, each standard costing twice the
     * last and bringing players on by half as much as the last did, so that a rich club always has something to
     * spend on, which buys a little more however much it has spent already.
     */
    public static final int BEST_FACILITIES = 5;
    /** The share of what a standard beyond the graded best cost to build that it costs a year to keep up. */
    static final double UPKEEP_BEYOND_BEST = 0.05;

    public enum Kind {
        NEW_STAND, EXTEND_STAND, FLOODLIGHTS, HOSPITALITY, FACILITIES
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
     * @return the work to raise the facilities' standard by one
     */
    public static BuildingProject facilities() {
        return new BuildingProject(Kind.FACILITIES, null, 1);
    }

    private static long seatCost(int seats) {
        long cost = 0;
        long from = 0;
        for (long[] band : SEAT_BANDS) {
            long in = Math.min(seats, band[0]) - from;
            if (in <= 0) {
                break;
            }
            cost += in * band[1];
            from += in;
        }
        return cost;
    }

    /**
     * @return the same work with a different number of seats
     */
    public BuildingProject withAmount(int newAmount) {
        return new BuildingProject(kind, stand, newAmount);
    }

    /**
     * @param facilities the facilities' standard now
     * @return the cost in pounds
     */
    public long cost(int facilities) {
        return switch (kind) {
            case NEW_STAND, EXTEND_STAND -> seatCost(amount);
            case FLOODLIGHTS -> COST_FLOODLIGHTS;
            case HOSPITALITY -> amount * COST_PER_BOX;
            case FACILITIES -> facilitiesCost(facilities);
        };
    }

    /**
     * @param facilities the standard built from
     * @return what it costs to raise the facilities from a standard to the next
     */
    static long facilitiesCost(int facilities) {
        if (facilities < BEST_FACILITIES) {
            return FACILITIES_COST[Math.clamp(facilities - 1, 0, FACILITIES_COST.length - 1)];
        }
        // Doubling past the last graded step, with the doublings capped so that a standard nobody can reach can't
        // overflow
        return FACILITIES_COST[FACILITIES_COST.length - 1] << Math.min(30, facilities - BEST_FACILITIES + 1);
    }

    /**
     * @return what the standards beyond the graded best cost a year to keep up, beyond what every standard does
     */
    public static long upkeepBeyondBest(int facilities) {
        long upkeep = 0;
        for (int standard = BEST_FACILITIES; standard < facilities; standard++) {
            upkeep += Math.round(facilitiesCost(standard) * UPKEEP_BEYOND_BEST);
        }
        return upkeep;
    }

    /**
     * @param facilities the facilities' standard now
     */
    public int weeks(int facilities) {
        return switch (kind) {
            case NEW_STAND, EXTEND_STAND -> 8 + amount / 250;
            case FLOODLIGHTS -> 12;
            case HOSPITALITY -> 6;
            case FACILITIES -> 6 + 6 * Math.clamp(facilities, 1, FACILITIES_COST.length);
        };
    }
}
