package org.merrihurst.subtletungsten.league.cricket;

import org.jooq.CloseableDSLContext;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.career.world.ClubRoster;
import org.merrihurst.career.world.GeneratedWorld;
import org.merrihurst.career.world.PlayerGenerator;
import org.merrihurst.career.world.WorldGenerator;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Plays the same fixtures between generated sides at their weeks' time of year and at none, and checks that a season
 * comes out about the same either way, which is what {@link TimeOfYear}'s chances are balanced for. It prints each
 * month's figures too, for tuning them with {@code -DtimeOfYearMatches=1100}; {@code docs/time-of-year.md} records what
 * it showed.
 */
@Slow
class TimeOfYearCalibrationTest {

    /** A multiple of the eleven weeks each format has, so that every week counts alike. */
    private static final int MATCHES = Integer.getInteger("timeOfYearMatches", 110);

    private static ClubRepository clubs;
    private static GeneratedWorld world;

    @BeforeAll
    static void generate() {
        try (CloseableDSLContext create = DSL.using("jdbc:sqlite::resource:db/static-data.db?open_mode=1")) {
            clubs = new ClubRepository(create);
        }
        world = new WorldGenerator(new PlayerGenerator(CricketAthletes.INSTANCE), CricketGrounds.INSTANCE)
                .generate(clubs.clubs(), clubs.startingDivisions(), 2027, new Random(11));
    }

    /** What a set of matches came to. */
    private static final class Tally {
        private int matches;
        private int draws;
        private int unfinished;
        private int runs;
        private int wickets;
        private int overs;
        private int firstInnings;
        private int spinWickets;
        private int bowlersWickets;
        private int oversLost;
        private int spinners;
        private final Map<PitchType, Integer> pitches = new EnumMap<>(PitchType.class);

        private void add(FixtureSetup setup, FixtureSimulator.Simulation simulation) {
            matches++;
            Outcome outcome = Outcome.of(setup.fixture(), simulation.played().result());
            draws += outcome == Outcome.DRAW ? 1 : 0;
            unfinished += outcome == Outcome.NO_RESULT || outcome == Outcome.ABANDONED ? 1 : 0;
            pitches.merge(simulation.match().surface().type(), 1, Integer::sum);
            oversLost += simulation.match().weather().stoppages().stream().mapToInt(Stoppage::overs).sum();
            List<Innings> inningses = simulation.match().inningses();
            firstInnings += inningses.isEmpty() ? 0 : inningses.getFirst().getRuns();
            for (Innings innings : inningses) {
                runs += innings.getRuns();
                wickets += innings.getWickets();
                overs += innings.getOvers().size();
            }
            Map<Integer, LeaguePlayer> players = new HashMap<>();
            setup.home().xi().forEach(p -> players.put(p.id(), p));
            setup.away().xi().forEach(p -> players.put(p.id(), p));
            spinners += (int) players.values().stream()
                    .filter(p -> PlayerType.of(Cricketer.player(p)) == PlayerType.SPINNER).count();
            simulation.played().result().performances().forEach(p -> {
                int taken = CricketFigures.of(p).wickets();
                bowlersWickets += taken;
                if (players.containsKey(p.playerId())
                        && Cricketer.player(players.get(p.playerId())).bowlingAttributes().style().isSpin()) {
                    spinWickets += taken;
                }
            });
        }

        private double average() {
            return (double) runs / wickets;
        }

        private double rate() {
            return (double) runs / overs;
        }

        @Override
        public String toString() {
            return String.format("%d matches: runs a wicket %.1f, an over %.2f, first innings %.0f, draws %.0f%%, no"
                            + " result %.1f%%, overs lost %.1f, spinners' wickets %.0f%%, spinners a side %.2f, %s",
                    matches, average(), rate(), (double) firstInnings / matches, 100.0 * draws / matches,
                    100.0 * unfinished / matches, (double) oversLost / matches,
                    100.0 * spinWickets / bowlersWickets, spinners / 2.0 / matches, pitches);
        }
    }

    private static FixtureSide side(int clubId, Fixture fixture, Random random) {
        ClubRoster roster = world.roster(clubId);
        List<Candidate> candidates = roster.players().stream()
                .map(p -> new Candidate(p, CricketConditioning.INSTANCE.atStartOfSeason(random), true)).toList();
        Selection selection = SquadSelector.select(candidates, fixture);
        List<LeaguePlayer> xi = selection.xi().stream()
                .map(id -> roster.players().stream().filter(p -> p.id() == id).findFirst().orElseThrow()).toList();
        return new FixtureSide(clubId, "Club " + clubId, xi, selection.specialistId());
    }

    /**
     * @param selectedIn the week the sides are picked for, whose time of year the selectors go by
     */
    private static FixtureSetup setup(int i, CompetitionFormat format, int week, int selectedIn) {
        List<Integer> division = clubs.startingDivisions().entrySet().stream()
                .filter(e -> e.getValue() == CountyPyramid.TWO).map(Map.Entry::getKey).sorted().toList();
        // By the round of the weeks, so that no club is always at home in the same month
        int at = i + i / division.size() + i / 11;
        int home = division.get(at % division.size());
        int away = division.get((at + 1 + i % (division.size() - 1)) % division.size());
        Fixture picked = new Fixture(i, 2027, selectedIn, format, CountyPyramid.TWO, 0, home, away, false);
        Random random = new Random(i);
        FixtureSide homeSide = side(home, picked, random);
        FixtureSide awaySide = side(away, picked, random);
        return FixtureSetup.of(new Fixture(i, 2027, week, format, CountyPyramid.TWO, 0, home, away, false), homeSide,
                awaySide, CricketGround.of(clubs.ground(home)).pitchLeaning(), FixtureSimulator.seedFor(7, i));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void aSeasonPlaysAboutAsItWouldWithNoTimeOfYear(int index) {
        CompetitionFormat format = List.copyOf(CricketFormats.ALL).get(index);
        FixtureSimulator simulator = new FixtureSimulator(new RainForecast());
        List<Integer> weeks = CricketCalendar.leagueWeeks(format, true);
        // The selectors lean neither way in June, so week 10's sides are those they'd pick with no time of year
        List<FixtureSetup> before = IntStream.range(0, MATCHES)
                .mapToObj(i -> setup(i, format, weeks.get(i % weeks.size()), 10)).toList();
        List<FixtureSetup> after = IntStream.range(0, MATCHES).mapToObj(i -> {
            int week = weeks.get(i % weeks.size());
            return setup(i, format, week, week).at(TimeOfYear.ofWeek(week));
        }).toList();
        Tally usual = new Tally();
        Tally season = new Tally();
        Map<TimeOfYear, Tally> months = new EnumMap<>(TimeOfYear.class);
        List<FixtureSimulator.Simulation> usually = before.parallelStream().map(simulator::simulate).toList();
        List<FixtureSimulator.Simulation> seasonal = after.parallelStream().map(simulator::simulate).toList();
        for (int i = 0; i < MATCHES; i++) {
            usual.add(before.get(i), usually.get(i));
            season.add(after.get(i), seasonal.get(i));
            months.computeIfAbsent(after.get(i).time(), _ -> new Tally()).add(after.get(i), seasonal.get(i));
        }
        System.out.println(format + ", no time of year: " + usual);
        System.out.println(format + ", a season: " + season);
        months.forEach((month, tally) -> System.out.println(format + ", " + month + ": " + tally));

        assertEquals(usual.average(), season.average(), 0.12 * usual.average(), "runs a wicket");
        assertEquals(usual.rate(), season.rate(), 0.06 * usual.rate(), "runs an over");
    }
}
