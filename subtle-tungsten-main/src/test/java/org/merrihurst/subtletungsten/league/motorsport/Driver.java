package org.merrihurst.subtletungsten.league.motorsport;

import java.util.List;

import org.merrihurst.subtletungsten.league.world.Role;
import org.merrihurst.subtletungsten.model.league.Athlete;
import org.merrihurst.subtletungsten.model.league.SquadPlace;

/**
 * A racing driver, as the motorsport's athlete: how fast they are over a lap and how well they race in traffic. A
 * motorsport has no captains, so a driver answers the career's captaincy as unrated.
 */
record Driver(String name, int pace, int racecraft) implements Athlete {

    /**
     * The one place in a team's squad, and the one role a driver is made up for: two race seats and a reserve are
     * three drivers.
     */
    enum Seat implements SquadPlace, Role {
        DRIVER;

        @Override
        public int wanted() {
            return 3;
        }

        @Override
        public List<Seat> places() {
            return List.of(values());
        }
    }

    Driver {
        if (pace < 1 || racecraft < 1) {
            throw new IllegalArgumentException(name + "'s ratings must be positive");
        }
    }

    @Override
    public int ability() {
        return (pace * 3 + racecraft * 2) / 5;
    }

    @Override
    public boolean essential() {
        return false;
    }

    @Override
    public SquadPlace place() {
        return Seat.DRIVER;
    }

    @Override
    public boolean captaincyRated() {
        return false;
    }

    @Override
    public double captaincyWorth(int misjudged) {
        return 0;
    }

    @Override
    public boolean goodCaptain(int misjudged) {
        return false;
    }

    Driver improvedBy(int pacePoints, int racecraftPoints) {
        return new Driver(name, Math.clamp(pace + pacePoints, 1, 100), Math.clamp(racecraft + racecraftPoints, 1, 100));
    }
}
