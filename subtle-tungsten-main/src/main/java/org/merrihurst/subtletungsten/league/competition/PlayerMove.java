package org.merrihurst.subtletungsten.league.competition;

/**
 * A player moved from one club to another at the end of a season by the competition's structure, as a motorsport's
 * series champion takes a seat in the series above and the driver whose seat it was drops into theirs. Their contract
 * goes with them as it stands.
 */
public record PlayerMove(int playerId, int fromClub, int toClub) {

    public PlayerMove {
        if (fromClub == toClub) {
            throw new IllegalArgumentException(playerId + " can't move to the club they're at, " + toClub);
        }
    }
}
