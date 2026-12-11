package org.merrihurst.subtletungsten.model.league;

/**
 * Two clubs whose meetings draw a bigger crowd.
 *
 * @param strength from 1 (neighbours) to 10 (the fiercest derby)
 */
public record Rivalry(int clubId, int otherClubId, int strength) {
    public boolean between(int first, int second) {
        return clubId == first && otherClubId == second || clubId == second && otherClubId == first;
    }
}
