package org.merrihurst.career.motorsport;

import java.util.Collections;
import java.util.List;
import java.util.random.RandomGenerator;

import org.merrihurst.career.model.Athlete;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.world.AthleteGenerator;
import org.merrihurst.career.world.PlayerBrief;
import org.merrihurst.career.world.Role;
import org.merrihurst.career.world.RosterSize;
import org.merrihurst.career.world.Standard;

/**
 * Makes up a new driver around the level the world asks for. A driver has one role, so a roster is three drivers and
 * every role drawn is a driver's, drawing nothing.
 */
final class Drivers implements AthleteGenerator {

    static final Drivers INSTANCE = new Drivers();

    @Override
    public Athlete athlete(int id, String name, PlayerBrief brief, int level, Category category,
                           RandomGenerator random) {
        return driver(name, level, random);
    }

    static Driver driver(String name, int level, RandomGenerator random) {
        return new Driver(name, Math.clamp(level + random.nextInt(-5, 6), 1, 100),
                Math.clamp(level + random.nextInt(-8, 9), 1, 100));
    }

    @Override
    public int mainAbility(Athlete athlete) {
        return athlete.ability();
    }

    @Override
    public List<Role> roster() {
        return Collections.nCopies(Driver.Seat.DRIVER.wanted(), Driver.Seat.DRIVER);
    }

    /**
     * Two race seats, a reserve and perhaps a test driver or two, the top series' teams keeping the most, and a
     * foreign driver now and then.
     */
    @Override
    public RosterSize rosterSize(Standard standard) {
        return switch (standard) {
            case DIVISION_ONE -> new RosterSize(4, 6, 0, 2);
            case DIVISION_TWO, DIVISION_THREE -> new RosterSize(4, 5, 0, 1);
            case DIVISION_FOUR, NATIONAL, AMATEUR -> new RosterSize(4, 5, 0, 0);
        };
    }

    @Override
    public int specialists() {
        return 0;
    }

    @Override
    public Role filling(RandomGenerator random) {
        return Driver.Seat.DRIVER;
    }

    @Override
    public Role youngster(RandomGenerator random) {
        return Driver.Seat.DRIVER;
    }

    @Override
    public Role specialist() {
        return Driver.Seat.DRIVER;
    }
}
