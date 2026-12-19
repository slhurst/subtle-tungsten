package org.merrihurst.subtletungsten.league.motorsport;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

import org.merrihurst.subtletungsten.league.career.Advance;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerEngine;
import org.merrihurst.subtletungsten.league.career.ComputerChoices;
import org.merrihurst.subtletungsten.league.career.Decision;
import org.merrihurst.subtletungsten.league.career.UserClubChoices;
import org.merrihurst.subtletungsten.league.career.UserEvents;
import org.merrihurst.subtletungsten.league.world.GroundGenerator;
import org.merrihurst.subtletungsten.league.world.PlayerGenerator;
import org.merrihurst.subtletungsten.league.world.WorldGenerator;
import org.merrihurst.subtletungsten.league.world.YoungPlayers;

/**
 * Motorsport careers for the career's tests: the engine, put together as the app puts cricket's, and seasons of a
 * career played through it, which take well under a second each, so that a test of what a season does to the world
 * can run on real races rather than a stand-in.
 */
final class Careers {

    static final CareerEngine ENGINE = engine();
    /** The team the user manages, at the top of the ladder. */
    static final int USER_TEAM = 1;

    private Careers() {
    }

    /**
     * Seasons of one career.
     *
     * @param founded as founded, before a week is played
     * @param played  each season as its last week left it, held for the hub before the rollover, as a season whose
     *                last week the user plays is
     * @param rolled  the career once each season's rollover has begun the next
     */
    record Seasons(Career founded, List<Career> played, List<Career> rolled) {
    }

    static Career founded() {
        return ENGINE.found("Sam", OptionalInt.of(USER_TEAM), 7);
    }

    static Seasons play(int seasons) {
        Career founded = founded();
        List<Career> played = new ArrayList<>();
        List<Career> rolled = new ArrayList<>();
        Career career = founded;
        while (career.season() < founded.season() + seasons) {
            Career before = career;
            // A week at a time, so that each season is seen as its last race left it
            Advance advance = ENGINE.advance(career, UserEvents.NONE, 1);
            career = advance.career();
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = ENGINE.simulateOwn(career, own.fixture().id());
            }
            if (career.season() > before.season()) {
                played.add(before);
                rolled.add(career);
            }
        }
        return new Seasons(founded, played, rolled);
    }

    private static CareerEngine engine() {
        PlayerGenerator players = new PlayerGenerator(Drivers.INSTANCE);
        ComputerChoices computer = new ComputerChoices(Paddock.INSTANCE, Cockpits.INSTANCE);
        return new CareerEngine(Paddock.INSTANCE, new YoungPlayers(players), Motorsport.SPORT,
                new WorldGenerator(players, GroundGenerator.NONE), new RaceDays(), new Purse(), new Founding(), computer,
                new UserClubChoices(computer));
    }
}
