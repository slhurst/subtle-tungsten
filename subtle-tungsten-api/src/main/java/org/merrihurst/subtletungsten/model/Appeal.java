package org.merrihurst.subtletungsten.model;

import org.merrihurst.subtletungsten.model.players.Player;

import java.util.Objects;

/**
 * An appeal for LBW or a catch behind, on which a side may ask for a review: the batting side against a batter given
 * out, the bowling side against a not out. The umpire isn't always right, so what was given and what really happened
 * are kept apart. Only a review shows the second.
 *
 * @param type     what was appealed for: {@link WicketType#LBW} or {@link WicketType#CAUGHT}
 * @param fielder  the keeper who took the catch, or {@code null} for an LBW
 * @param givenOut whether the umpire gave the batter out
 * @param out      whether the batter really was out
 * @param doubt    from 0 to 100, how strongly the side that could review feels the umpire got it wrong. It tends to be
 *                 high when the umpire did, but is no proof
 * @param status   what has become of the decision
 */
public record Appeal(WicketType type, Player fielder, boolean givenOut, boolean out, int doubt, Status status) {

    public enum Status {
        /** The side that may review hasn't decided whether to. */
        PENDING,
        /** The decision stands without a review. */
        NOT_REVIEWED,
        /** Reviewed, and the umpire was right. The side loses a review. */
        UPHELD,
        /** Reviewed, and the umpire was wrong. The side keeps its review. */
        OVERTURNED
    }

    /**
     * A side in an innings.
     */
    public enum Side {
        BATTING, BOWLING
    }

    public Appeal {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(status, "status");
        if (type != WicketType.LBW && type != WicketType.CAUGHT) {
            throw new IllegalArgumentException("Only an LBW or a catch behind can be reviewed, not " + type);
        }
        if ((type == WicketType.CAUGHT) != (fielder != null)) {
            throw new IllegalArgumentException("A catch behind, and only that, names the keeper");
        }
        if (doubt < 0 || doubt > 100) {
            throw new IllegalArgumentException("Doubt runs from 0 to 100, not " + doubt);
        }
        if (status == Status.UPHELD && givenOut != out || status == Status.OVERTURNED && givenOut == out) {
            throw new IllegalArgumentException("A review shows what really happened");
        }
    }

    /**
     * An appeal the side that may review has yet to decide on.
     */
    public static Appeal pending(WicketType type, Player fielder, boolean givenOut, boolean out, int doubt) {
        return new Appeal(type, fielder, givenOut, out, doubt, Status.PENDING);
    }

    /**
     * @return the side that may ask for a review: the one the umpire's decision went against
     */
    public Side reviewer() {
        return givenOut ? Side.BATTING : Side.BOWLING;
    }

    /**
     * @return whether the batter is out as things stand: as the umpire gave it, unless a review has overturned that
     */
    public boolean standsAsOut() {
        return status == Status.OVERTURNED ? !givenOut : givenOut;
    }

    Appeal withStatus(Status status) {
        return new Appeal(type, fielder, givenOut, out, doubt, status);
    }

    /**
     * @return how many reviews the side has lost: only those that find the umpire right are used up
     */
    public static int reviewsLost(Iterable<BallResult> balls, Side side) {
        int lost = 0;
        for (BallResult ball : balls) {
            Appeal appeal = ball.appeal();
            if (appeal != null && appeal.status == Status.UPHELD && appeal.reviewer() == side) {
                lost++;
            }
        }
        return lost;
    }
}
