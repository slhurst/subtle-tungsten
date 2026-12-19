package org.merrihurst.career.motorsport;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;

import org.merrihurst.career.Advance;
import org.merrihurst.career.Career;
import org.merrihurst.career.CareerEngine;
import org.merrihurst.career.Decision;
import org.merrihurst.career.UserEvents;
import org.merrihurst.career.choices.ComputerChoices;
import org.merrihurst.career.choices.UserClubChoices;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.market.SquadSizes;
import org.merrihurst.career.world.AthleteGenerator;
import org.merrihurst.career.world.ClubDirectory;
import org.merrihurst.career.world.GroundGenerator;
import org.merrihurst.career.world.PlayerGenerator;
import org.merrihurst.career.world.WorldGenerator;
import org.merrihurst.career.world.YoungPlayers;

/**
 * Motorsport careers for the career's tests: the engine, put together as the app puts cricket's, and seasons of a
 * career played through it, which take well under a second each, so that a test of what a season does to the world
 * can run on real races rather than a stand-in. It's public so that the tests of the core's other packages can found
 * their careers here, as a sport using the core as a library would.
 */
public final class Careers {

    public static final CareerEngine ENGINE = engine();
    /** The teams, as the career sees its clubs. */
    public static final ClubDirectory CLUBS = Paddock.INSTANCE;
    /** How a new driver is made up, for a test of the core's world that needs a sport's players. */
    public static final AthleteGenerator ATHLETES = Drivers.INSTANCE;

    public static final SquadSizes SQUADS = Motorsport.SQUADS;
    /** The team the user manages, at the top of the ladder. */
    public static final int USER_TEAM = 1;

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
    public record Seasons(Career founded, List<Career> played, List<Career> rolled) {
    }

    /**
     * Where Continue stopped in the first season, in order, with the career's season and week when it did.
     */
    public record Stop(Decision decision, int season, int week) {
    }

    /**
     * @return the user's career as founded, before a week is played, which is founded once, as a career is immutable
     */
    public static Career founded() {
        return Founded.CAREER;
    }

    public static Seasons play(int seasons) {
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

    /**
     * @return the first season once its last week has been played, held for the hub before the season ends, played
     * once by Continue as the user would
     */
    public static Career endOfFirstSeason() {
        return Objects.requireNonNull(FirstSeason.HELD,
                "the user's team didn't race in the season's last week, so the season wasn't held");
    }

    /**
     * @return the career once the first season has ended and the next begun
     */
    public static Career afterFirstSeason() {
        return FirstSeason.CAREER;
    }

    /**
     * @return where Continue stopped in the first season, in order
     */
    public static List<Stop> stopsInFirstSeason() {
        return FirstSeason.STOPS;
    }

    /**
     * @return a driver of about the given ability, aged twenty-five, for a test that needs a player but not which
     */
    public static LeaguePlayer driver(int id, int rating) {
        return driver(id, rating, 25);
    }

    /**
     * @return a driver of about the given ability and age, for a test that needs a player but not which
     */
    public static LeaguePlayer driver(int id, int rating, int age) {
        return new LeaguePlayer(id, new Driver("Driver " + id, rating, rating), age, "English", false, 80);
    }

    private static final class Founded {
        static final Career CAREER = ENGINE.found("Sam", OptionalInt.of(USER_TEAM), 7);
    }

    private static final class FirstSeason {
        static final Career CAREER;
        static final Career HELD;
        static final List<Stop> STOPS;

        static {
            Career career = founded();
            Career held = null;
            List<Stop> stops = new ArrayList<>();
            while (career.season() == founded().season()) {
                Advance advance = ENGINE.advance(career, UserEvents.NONE);
                career = advance.career();
                stops.add(new Stop(advance.decision(), career.season(), career.week()));
                if (CareerEngine.seasonPlayed(career)) {
                    held = career;
                }
                if (advance.decision() instanceof Decision.OwnFixture own) {
                    career = ENGINE.simulateOwn(career, own.fixture().id());
                }
            }
            CAREER = career;
            HELD = held;
            STOPS = List.copyOf(stops);
        }
    }

    private static CareerEngine engine() {
        PlayerGenerator players = new PlayerGenerator(Drivers.INSTANCE);
        ComputerChoices computer = new ComputerChoices(Paddock.INSTANCE, Cockpits.INSTANCE);
        return new CareerEngine(Paddock.INSTANCE, new YoungPlayers(players), Motorsport.SPORT,
                new WorldGenerator(players, GroundGenerator.NONE), new RaceDays(), new Purse(), new Founding(), computer,
                new UserClubChoices(computer));
    }
}
