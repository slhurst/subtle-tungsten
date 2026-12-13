package org.merrihurst.subtletungsten.engine.moment;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentStand;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.StandState;

import java.util.ArrayList;
import java.util.List;

/**
 * Places a ground's stands round its rope. A {@code Ground} says what each stand is called and how many it holds, not
 * where it is or what shape, so both are made up here, the same way every time: a stand is a band of rows behind the
 * rope, long and deep enough for its seats, and the stands go round the ground in the order the ground lists them, the
 * first behind end {@code A}, with the gaps between them equal.
 */
public final class Stands {

    /** How far behind the rope the front row is, in metres, which the page draws too. */
    static final double BEHIND_ROPE_M = 6;

    /** How many sit along a metre of a row. */
    static final double SEATS_PER_M = 2;

    /** No stand is shallower, however few it holds: a bank with a couple of benches is still a few rows. */
    static final int MIN_ROWS = 3;

    /**
     * No stand is deeper until the ground has no more room round the rope, when they all are. It's about as deep as
     * the biggest real stands.
     */
    static final int USUAL_MAX_ROWS = 36;

    /**
     * No stand is ever deeper, whatever it should hold: a ground with far more seats than there's room for round its
     * rope is drawn as big as a ground gets, and no bigger.
     */
    static final int MOST_ROWS = 80;

    /** How much of the way round the ground stands can take up, which leaves gaps to see between them. */
    static final double MOST_OF_THE_RING = 0.94;

    private Stands() {
    }

    /**
     * A stand to be placed.
     *
     * @param capacity how many it holds, or will
     * @param fill     how much of it is filled, from 0 to 1, which only counts if it's open
     */
    public record Sized(String name, int capacity, StandState state, double fill) {
    }

    /**
     * @param boundaryM how far the rope is from the middle of the pitch, in metres
     * @param stands    the stands in the order they go round the ground
     * @return each stand's place and size, in the same order
     */
    public static List<MomentStand> around(int boundaryM, List<Sized> stands) {
        if (stands.isEmpty()) {
            return List.of();
        }
        double ring = 2 * Math.PI * (boundaryM + BEHIND_ROPE_M);
        // A stand is about eight times as long as it is deep, so a small one is a few rows and a big one a bowl's side
        int[] rows = new int[stands.size()];
        double[] lengths = new double[stands.size()];
        double total = 0;
        for (int i = 0; i < rows.length; i++) {
            int capacity = Math.max(1, stands.get(i).capacity());
            rows[i] = Math.clamp(Math.round(Math.sqrt(capacity / 8.0)), MIN_ROWS, USUAL_MAX_ROWS);
            lengths[i] = capacity / (SEATS_PER_M * rows[i]);
            total += lengths[i];
        }
        double room = ring * MOST_OF_THE_RING;
        if (total > room) {
            // There isn't room for them side by side, so each is shortened and made deeper to hold as many
            double squeeze = room / total;
            for (int i = 0; i < rows.length; i++) {
                lengths[i] *= squeeze;
                rows[i] = Math.min(MOST_ROWS, (int) Math.ceil(rows[i] / squeeze));
            }
            total = room;
        }
        double gapDeg = (ring - total) / ring * 360 / rows.length;
        List<MomentStand> placed = new ArrayList<>();
        // The first stand is centred behind end A
        double from = -lengths[0] / ring * 180;
        for (int i = 0; i < rows.length; i++) {
            double sweep = lengths[i] / ring * 360;
            Sized stand = stands.get(i);
            placed.add(new MomentStand(stand.name(), tenths(from), tenths(from + sweep), rows[i], stand.state(),
                    stand.state() == StandState.OPEN ? hundredths(Math.clamp(stand.fill(), 0, 1)) : 0));
            from += sweep + gapDeg;
        }
        return List.copyOf(placed);
    }

    private static double tenths(double degrees) {
        return Math.round(degrees * 10) / 10.0 + 0.0;
    }

    private static double hundredths(double share) {
        return Math.round(share * 100) / 100.0;
    }
}
