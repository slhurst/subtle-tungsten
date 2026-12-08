package org.merrihurst.subtletungsten.model.pitch;

/**
 * One end of the pitch. Each end wears on its own: a ball pitches at the end it's bowled towards, and a bowler's
 * follow-through scuffs the end they bowl from.
 */
public enum End {
    A,
    B;

    /**
     * The end an over is bowled from. Overs alternate ends, and every innings is taken to start from {@link #A}, so the
     * end is worked out from the over's place in the innings and never needs saving. In real cricket the fielding
     * captain picks the end for the first over, but nothing here depends on which they pick.
     *
     * @param over the over's place in its innings, counting from 0
     */
    public static End of(int over) {
        if (over < 0) {
            throw new IllegalArgumentException("over can't be negative: " + over);
        }
        return over % 2 == 0 ? A : B;
    }

    /**
     * @return the end at the other end of the pitch, which a ball bowled from this one pitches at
     */
    public End opposite() {
        return this == A ? B : A;
    }
}
