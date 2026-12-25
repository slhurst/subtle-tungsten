package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.Region;
import org.merrihurst.career.world.Nationality;
import org.merrihurst.career.world.PlayerBrief;
import org.merrihurst.career.world.PlayerGenerator;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.DayNight;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchResult;
import org.merrihurst.subtletungsten.model.PlayingLight;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Plays the same four-day fixtures twice, by day and as day-night matches, between sides of the same strength on
 * balanced pitches at a neutral ground, and prints runs per wicket by session of the day, the results, and how often the
 * side batting first won, by the first day's sky. {@code docs/day-night.md} has the figures, from
 * {@code -Dcalibration.dayNight=7000 -Dtest.jvmArgs=-Xmx5g} (every match is kept in memory), and {@code -Dcalibration.dayNight.strength} sets how good the sides are.
 */
@Slow
class DayNightCalibrationTest {

    private static final int STRENGTH = Integer.getInteger("calibration.dayNight.strength", 60);
    private static final PlayerRole[] ROLES = {PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.BATTER,
            PlayerRole.BATTER, PlayerRole.WICKETKEEPER, PlayerRole.ALL_ROUNDER, PlayerRole.PACE_BOWLER,
            PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER, PlayerRole.SPINNER, PlayerRole.SPINNER};

    private final FixtureSimulator simulator = new FixtureSimulator(new RainForecast());
    private final PlayerGenerator generator = new PlayerGenerator(CricketAthletes.INSTANCE);

    /**
     * What the bowling at some stage of the day came to.
     */
    private static final class Tally {
        private int runs;
        private int wickets;
        private int balls;
        private int spinBalls;
        private int spinWickets;

        private void add(Over over) {
            boolean spin = over.bowler().bowlingAttributes().style().isSpin();
            for (BallResult ball : over.ballResults()) {
                runs += ball.runs();
                balls += ball.isLegal() ? 1 : 0;
                spinBalls += ball.isLegal() && spin ? 1 : 0;
                wickets += ball.wicket() ? 1 : 0;
                spinWickets += ball.wicket() && spin ? 1 : 0;
            }
        }

        private double average() {
            return runs / (double) wickets;
        }

        private String figures() {
            return String.format(Locale.ROOT, "runs/wkt %5.2f, balls/wkt %5.1f, runs/over %4.2f, wickets %d, spin %2.0f%% of"
                            + " balls and %2.0f%% of wickets", average(), balls / (double) wickets, 6.0 * runs / balls, wickets,
                    100.0 * spinBalls / balls, 100.0 * spinWickets / wickets);
        }
    }

    @Test
    void thePinkBallIsMostDangerousUnderTheLights() {
        int fixtures = Integer.getInteger("calibration.dayNight", 300);
        Tally[] ordinary = report("day", play(fixtures, false));
        Tally[] pink = report("day-night", play(fixtures, true));

        double day = ordinary[2].average() / ordinary[0].average();
        double night = pink[2].average() / pink[0].average();
        assertTrue(night < day - 0.08, "the last session is worth " + night + " of the first, and by day " + day);
        assertEquals(0.9, pink[3].average() / ordinary[3].average(), 0.1, "the match as a whole");
    }

    /**
     * @return the tally of each session, then of the whole matches
     */
    private static Tally[] report(String name, List<Match> matches) {
        Tally[] sessions = {new Tally(), new Tally(), new Tally(), new Tally()};
        Map<PlayingLight, Tally> lights = new EnumMap<>(PlayingLight.class);
        Tally[] places = {new Tally(), new Tally(), new Tally(), new Tally()};
        int drawn = 0;
        int declared = 0;
        // Won by the side batting first, and decided, without cloud on the first day and with it
        int[] won = new int[2];
        int[] decided = new int[2];
        for (Match match : matches) {
            int perDay = match.type().getOversPerDay();
            for (int i = 0; i < match.inningses().size(); i++) {
                Innings innings = match.inningses().get(i);
                declared += innings.isDeclared() ? 1 : 0;
                int elapsed = match.oversElapsedBefore(i);
                for (Over over : innings.getOvers()) {
                    sessions[Math.min(2, elapsed % perDay / (perDay / 3))].add(over);
                    sessions[3].add(over);
                    lights.computeIfAbsent(DayNight.lightAt(elapsed, perDay), _ -> new Tally()).add(over);
                    places[i].add(over);
                    elapsed = Stoppage.elapsedAfter(match.weather().stoppages(), elapsed, 1);
                }
            }
            MatchResult result = match.result();
            if (result.winner() == null || result.drawn()) {
                drawn++;
                continue;
            }
            int cloud = match.weather().skyOn(1) == Weather.Sky.OVERCAST ? 1 : 0;
            decided[cloud]++;
            won[cloud] += result.winner().equals(match.inningses().getFirst().getBattingTeam()) ? 1 : 0;
        }
        for (int i = 0; i < sessions.length; i++) {
            System.out.printf("DAYNIGHT %-9s %-9s %s%n", name, i == 3 ? "match" : "session " + (i + 1),
                    sessions[i].figures());
        }
        lights.forEach((light, tally) -> System.out.printf("DAYNIGHT %-9s %-9s %s%n", name, light, tally.figures()));
        for (int i = 0; i < places.length; i++) {
            System.out.printf("DAYNIGHT %-9s innings %d %s%n", name, i + 1, places[i].figures());
        }
        System.out.printf("DAYNIGHT %-9s %d matches: drawn %.1f%%, declarations %.2f a match, side batting first won %.3f of %d"
                        + " decided, and %.3f of %d under cloud%n", name, matches.size(), 100.0 * drawn / matches.size(),
                declared / (double) matches.size(), won[0] / (double) decided[0], decided[0],
                won[1] / (double) decided[1], decided[1]);
        return sessions;
    }

    private List<Match> play(int fixtures, boolean dayNight) {
        Random random = new Random(31);
        List<FixtureSetup> setups = new ArrayList<>();
        long id = 1;
        while (setups.size() < fixtures) {
            Set<String> taken = new HashSet<>();
            FixtureSide home = side(1, random, taken);
            FixtureSide away = side(2, random, taken);
            for (int leg = 0; leg < 4 && setups.size() < fixtures; leg++) {
                Fixture fixture = new Fixture(id, 2000, 1, CricketFormats.FOUR_DAY, CountyPyramid.ONE, 0, home.clubId(),
                        away.clubId(), false);
                setups.add(FixtureSetup.of(fixture, home, away, PitchType.BALANCED,
                        FixtureSimulator.seedFor(29, id++)).withDayNight(dayNight));
            }
        }
        return setups.parallelStream().map(setup -> simulator.simulate(setup).match()).toList();
    }

    private FixtureSide side(int clubId, Random random, Set<String> taken) {
        List<LeaguePlayer> xi = new ArrayList<>();
        for (PlayerRole role : ROLES) {
            xi.add(generator.generate(clubId * 100 + xi.size(),
                    new PlayerBrief(role, Nationality.ENGLISH, Region.NORTH, 27, STRENGTH), taken, random));
        }
        return new FixtureSide(clubId, "Club " + clubId, xi, null);
    }
}
