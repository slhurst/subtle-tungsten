package org.merrihurst.subtletungsten.model.field;

import java.util.Objects;

/**
 * Where a ball went on the ground once it had been played, as the engine decided it. It's measured from the batter, as
 * a {@link Position} is, so it means the same for either hand until it's drawn.
 *
 * @param angle    degrees from straight past the bowler, positive to the off side and negative to the leg side; beyond
 *                 164 either way is behind the wicket, which is in no {@link Zone}
 * @param reach    how far it went, as a percentage of the way to the boundary in that direction; over 100 has cleared
 *                 the rope, and 0 is {@link #NOWHERE}
 * @param aerial   whether it went through the air
 * @param fielder  the position of the fielder it went to, or {@code null} if it went to none of them, or to the keeper
 *                 or bowler, who have no position
 * @param kind     the shot it was played with, which a ball that went nowhere has too: the batter can be bowled
 *                 trying to ramp it
 */
public record Shot(int angle, int reach, boolean aerial, Position fielder, ShotKind kind) {

    /**
     * A ball that went nowhere: left alone, missed, an appeal for LBW or a catch behind, or a dismissal at the stumps.
     * It's a shot rather than none, so that a ball whose shot was modelled can be told from one whose wasn't. One the
     * batter tried something unorthodox at also went {@link #nowhere()}, but isn't equal to this.
     */
    public static final Shot NOWHERE = new Shot(0, 0, false, null);

    /**
     * A shot from the coaching book.
     */
    public Shot(int angle, int reach, boolean aerial, Position fielder) {
        this(angle, reach, aerial, fielder, ShotKind.ORTHODOX);
    }

    public Shot {
        Objects.requireNonNull(kind, "kind");
        if (angle < -180 || angle > 180) {
            throw new IllegalArgumentException("An angle is from -180 to 180 degrees, not " + angle);
        }
        if (reach < 0) {
            throw new IllegalArgumentException("A shot can't go a negative distance");
        }
    }

    /**
     * @return the same ball, played with that shot
     */
    public Shot with(ShotKind kind) {
        return kind == this.kind ? this : new Shot(angle, reach, aerial, fielder, kind);
    }

    /**
     * @return whether it went nowhere, as {@link #NOWHERE} did
     */
    public boolean nowhere() {
        return reach == 0;
    }
}
