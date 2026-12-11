package org.merrihurst.subtletungsten.model.field;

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
 */
public record Shot(int angle, int reach, boolean aerial, Position fielder) {

    /**
     * A ball that went nowhere: left alone, missed, an appeal for LBW or a catch behind, or a dismissal at the stumps.
     * It's a shot rather than none, so that a ball whose shot was modelled can be told from one whose wasn't.
     */
    public static final Shot NOWHERE = new Shot(0, 0, false, null);

    public Shot {
        if (angle < -180 || angle > 180) {
            throw new IllegalArgumentException("An angle is from -180 to 180 degrees, not " + angle);
        }
        if (reach < 0) {
            throw new IllegalArgumentException("A shot can't go a negative distance");
        }
    }

    /**
     * @return whether it's {@link #NOWHERE}
     */
    public boolean nowhere() {
        return reach == 0;
    }
}
