package org.merrihurst.subtletungsten.league.cricket;

import org.jooq.CloseableDSLContext;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.career.versus.Outcome;
import org.merrihurst.career.world.ClubRoster;
import org.merrihurst.career.world.GeneratedWorld;
import org.merrihurst.career.world.PlayerGenerator;
import org.merrihurst.career.world.WorldGenerator;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Plays four-day fixtures between generated sides of the same division and checks that the mix of results and scores
 * is plausible for county cricket, which is how {@code DeclarationRule}'s four-day thresholds were calibrated. It
 * prints what it saw, so that they can be tuned by running it with {@code -DfourDayMatches=400}. The band it asserts
 * on a short run is deliberately loose; the tuning is in the numbers printed, which {@code docs/league.md} records. The
 * real county game ends in a result about two times in three.
 */
@Slow
class FourDayCalibrationTest {

    private static final int MATCHES = Integer.getInteger("fourDayMatches", 60);

    private static ClubRepository clubs;
    private static GeneratedWorld world;

    @BeforeAll
    static void generate() {
        try (CloseableDSLContext create = DSL.using("jdbc:sqlite::resource:db/static-data.db?open_mode=1")) {
            clubs = new ClubRepository(create);
        }
        world = new WorldGenerator(new PlayerGenerator(CricketAthletes.INSTANCE), CricketGrounds.INSTANCE).generate(clubs.clubs(), clubs.startingDivisions(), 2027,
                new Random(11));
    }

    private static FixtureSide side(int clubId, String name, Fixture fixture, Random random) {
        ClubRoster roster = world.roster(clubId);
        List<Candidate> candidates = roster.players().stream()
                .map(p -> new Candidate(p, CricketConditioning.INSTANCE.atStartOfSeason(random), true)).toList();
        Selection selection = SquadSelector.select(candidates, fixture);
        List<LeaguePlayer> xi = selection.xi().stream()
                .map(id -> roster.players().stream().filter(p -> p.id() == id).findFirst().orElseThrow()).toList();
        return new FixtureSide(clubId, name, xi, selection.specialistId());
    }

    @Test
    void fourDayMatchesBetweenGeneratedSidesHaveAPlausibleMixOfResults() {
        FixtureSimulator simulator = new FixtureSimulator(new RainForecast());
        List<Integer> division = clubs.startingDivisions().entrySet().stream()
                .filter(e -> e.getValue() == CountyPyramid.TWO).map(Map.Entry::getKey).sorted().toList();
        Map<Outcome, Integer> outcomes = new EnumMap<>(Outcome.class);
        List<Integer> firstInningsRuns = new ArrayList<>();
        int[] declared = new int[4];
        long[] daysPlayed = new long[1];
        int[] followOns = new int[2];
        Random random = new Random(5);
        IntStream.range(0, MATCHES).forEach(i -> {
            int home = division.get(i % division.size());
            int away = division.get((i + 1 + i / division.size() % (division.size() - 1)) % division.size());
            Fixture fixture = new Fixture(i, 2027, 1, CricketFormats.FOUR_DAY, CountyPyramid.TWO, 0, home, away, false);
            FixtureSetup setup = FixtureSetup.of(fixture, side(home, "Home " + home, fixture, random),
                    side(away, "Away " + away, fixture, random), PitchType.BALANCED, FixtureSimulator.seedFor(7, i));
            FixtureSimulator.Simulation simulation = simulator.simulate(setup);
            outcomes.merge(Outcome.of(fixture, simulation.played().result()), 1, Integer::sum);
            daysPlayed[0] += simulation.played().result().daysPlayed();
            List<Innings> inningses = simulation.match().inningses();
            if (!inningses.isEmpty()) {
                firstInningsRuns.add(inningses.getFirst().getRuns());
            }
            int lead = inningses.size() < 3 ? 0 : inningses.get(0).getRuns() - inningses.get(1).getRuns();
            if (lead >= MatchType.FOUR_DAY.getFollowOnLead()) {
                followOns[0]++;
                followOns[1] += inningses.get(2).getBattingTeam().equals(inningses.get(1).getBattingTeam()) ? 1 : 0;
            }
            for (int n = 0; n < inningses.size(); n++) {
                declared[n] += inningses.get(n).isDeclared() ? 1 : 0;
            }
        });
        int draws = outcomes.getOrDefault(Outcome.DRAW, 0);
        double meanFirst = firstInningsRuns.stream().mapToInt(Integer::intValue).average().orElse(0);
        System.out.printf("Four-day calibration, %d matches: %s; mean first innings %.0f; declarations by innings %s;"
                        + " mean days played %.2f; follow-on enforced %d of %d%n", MATCHES, outcomes, meanFirst, Arrays.toString(declared),
                (double) daysPlayed[0] / MATCHES, followOns[1], followOns[0]);

        double drawShare = (double) draws / MATCHES;
        assertTrue(drawShare > 0.1 && drawShare < 0.6, "draws " + drawShare);
        assertTrue(meanFirst > 200 && meanFirst < 450, "mean first innings " + meanFirst);
    }
}
