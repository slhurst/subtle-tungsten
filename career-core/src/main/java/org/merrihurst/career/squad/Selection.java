package org.merrihurst.career.squad;

import java.util.List;

/**
 * A club's match squad and XI for a fixture. What the sport makes of it in a match is the sport's (cricket's is
 * {@code CricketLineUp}).
 *
 * @param squad    the match squad's player ids, the XI first
 * @param xi       the XI's player ids, in the order the sport plays them, as cricket's batting order
 * @param specialistId the one player the sport's line-up needs in a place of their own, as cricket's keeps wicket, or
 *                     {@code null} for a sport whose line-up has none
 * @param captainId who captains, or {@code null} for whoever of the XI would best captain it, as the computer's
 *                  selectors choose
 */
public record Selection(List<Integer> squad, List<Integer> xi, Integer specialistId, Integer captainId) {
    public Selection {
        squad = List.copyOf(squad);
        xi = List.copyOf(xi);
        if (specialistId != null && !xi.contains(specialistId)) {
            throw new IllegalArgumentException("The specialist " + specialistId + " isn't in the side");
        }
        if (captainId != null && !xi.contains(captainId)) {
            throw new IllegalArgumentException("The captain " + captainId + " isn't in the side");
        }
    }

    /**
     * A selection whose captain is whoever of the XI would best captain it.
     */
    public Selection(List<Integer> squad, List<Integer> xi, Integer specialistId) {
        this(squad, xi, specialistId, null);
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
                : new Selection(squad, xi, specialistId, clubCaptain);
    }
}
