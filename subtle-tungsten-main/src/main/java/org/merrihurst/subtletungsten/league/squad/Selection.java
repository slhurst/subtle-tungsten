package org.merrihurst.subtletungsten.league.squad;

import java.util.List;

/**
 * A club's match squad and XI for a fixture. What the sport makes of it in a match is the sport's (cricket's is
 * {@code CricketLineUp}).
 *
 * @param squad    the match squad's player ids, the XI first
 * @param xi       the XI's player ids, in batting order
 * @param keeperId who keeps wicket
 * @param captainId who captains, or {@code null} for whoever of the XI would best captain it, as the computer's
 *                  selectors choose
 */
public record Selection(List<Integer> squad, List<Integer> xi, int keeperId, Integer captainId) {
    public Selection {
        squad = List.copyOf(squad);
        xi = List.copyOf(xi);
        if (!xi.contains(keeperId)) {
            throw new IllegalArgumentException("The keeper " + keeperId + " isn't in the XI");
        }
        if (captainId != null && !xi.contains(captainId)) {
            throw new IllegalArgumentException("The captain " + captainId + " isn't in the XI");
        }
    }

    /**
     * A selection whose captain is whoever of the XI would best captain it.
     */
    public Selection(List<Integer> squad, List<Integer> xi, int keeperId) {
        this(squad, xi, keeperId, null);
    }

    /**
     * The side as the club captain, if they play, leads it. A club captain captains whenever they're in the XI, so
     * they take the place of whoever was chosen for the fixture; one who isn't picked leaves the fixture's choice as
     * it was.
     *
     * @param clubCaptain the id of the club's appointed captain, or {@code null} if it has none
     */
    public Selection captainedBy(Integer clubCaptain) {
        return clubCaptain == null || !xi.contains(clubCaptain) || clubCaptain.equals(captainId) ? this
                : new Selection(squad, xi, keeperId, clubCaptain);
    }
}
