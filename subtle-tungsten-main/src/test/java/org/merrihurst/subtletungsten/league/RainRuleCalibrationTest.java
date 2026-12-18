package org.merrihurst.subtletungsten.league;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.league.cricket.CricketAthletes;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.league.world.Nationality;
import org.merrihurst.subtletungsten.league.world.PlayerBrief;
import org.merrihurst.subtletungsten.league.world.PlayerGenerator;
import org.merrihurst.subtletungsten.league.world.PlayerRole;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.RainRule;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.Region;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalLong;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks {@link RainRule}'s constants against what this engine scores. It plays limited-overs fixtures between
 * generated sides, notes after every over of each first innings how many runs were still to come, and compares the
 * averages with the rule's resources. Only first innings are used, as a chase stops at its target.
 * <p>
 * It also fits {@code Z(u, w) = Z0(w) * (1 - exp(-b(w) * u))} to the same figures by weighted least squares, keeping
 * the constraints the rule relies on, and prints the constants. If the engine's scoring moves enough to fail this, put
 * those in {@code RainRule}. Set {@code -Dcalibration.innings} for a bigger sample.
 */
@Slow
class RainRuleCalibrationTest {

    private static final int WICKETS = 10;
    private static final int MEAN_STRENGTH = 55;
    private static final PlayerRole[] ROLES = {PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.BATTER,
            PlayerRole.BATTER, PlayerRole.WICKETKEEPER, PlayerRole.ALL_ROUNDER, PlayerRole.PACE_BOWLER,
            PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER, PlayerRole.SPINNER, PlayerRole.SPINNER};

    private final FixtureSimulator simulator = new FixtureSimulator(new RainForecast());
    private final PlayerGenerator generator = new PlayerGenerator(CricketAthletes.INSTANCE);

    /**
     * The runs still to come from every point of a sample of innings, by overs left and wickets lost.
     */
    private record Sample(double[][] total, int[][] count) {
        double mean(int oversLeft, int wicketsLost) {
            return total[oversLeft][wicketsLost] / count[oversLeft][wicketsLost];
        }
    }

    private record Fit(double[] z0, double[] b) {
    }

    static Stream<Arguments> formats() {
        return Stream.of(Category.values()).flatMap(category -> Stream.of(MatchType.FIFTY_OVER, MatchType.TWENTY_OVER)
                .map(type -> Arguments.of(type, category)));
    }

    @ParameterizedTest
    @MethodSource("formats")
    void theRuleMatchesHowTheEngineScores(MatchType type, Category category) {
        int innings = Integer.getInteger("calibration.innings", 4000);
        int overs = type.getMaxOvers();
        Sample sample = sample(type, category, innings);
        RainRule rule = RainRule.of(type, category);
        double average = sample.mean(overs, 0);
        Fit fit = fit(sample);
        System.out.printf("CALIBRATION %s %s average %.1f%n  Z0 %s%n  b  %s%n", category, type, average,
                format(fit.z0(), "%.1f"), format(fit.b(), "%.4f"));

        double squares = 0;
        double weight = 0;
        double worst = 0;
        String worstCell = "";
        for (int u = 1; u <= overs; u++) {
            for (int w = 0; w < WICKETS; w++) {
                int n = sample.count()[u][w];
                if (n == 0) {
                    continue;
                }
                double error = rule.resources(u, w) - sample.mean(u, w) / average;
                squares += n * error * error;
                weight += n;
                // Rarer positions are too noisy to hold to a tolerance one at a time
                if (n >= innings / 20 && Math.abs(error) > worst) {
                    worst = Math.abs(error);
                    worstCell = u + " overs left, " + w + " down";
                }
            }
        }
        double rootMeanSquare = Math.sqrt(squares / weight);
        System.out.printf("CALIBRATION %s resources: root mean square error %.4f, worst %.4f (%s)%n", type,
                rootMeanSquare, worst, worstCell);
        for (int u : new int[]{overs, overs * 3 / 4, overs / 2, overs / 4}) {
            for (int w : new int[]{0, 2, 5, 8}) {
                if (sample.count()[u][w] > 0) {
                    System.out.printf("CALIBRATION %s %2d left %d down: rule %.3f engine %.3f (%d)%n", type, u, w,
                            rule.resources(u, w), sample.mean(u, w) / average, sample.count()[u][w]);
                }
            }
        }
        assertEquals(average, rule.averageScore(), average * 0.05, "Average first innings");
        assertTrue(rootMeanSquare < 0.03, "Root mean square error " + rootMeanSquare);
        assertTrue(worst < 0.08, "Out by " + worst + " with " + worstCell);
    }

    private static String format(double[] values, String format) {
        return Arrays.stream(values).mapToObj(v -> String.format(format, v)).toList().toString();
    }

    /**
     * Fits each number of wickets in turn, none first, so that neither Z0 nor Z0 * b can rise above the figure before:
     * that's what stops a lost wicket adding resources. For a given b the best Z0 is found directly, so only b is
     * searched.
     */
    private static Fit fit(Sample sample) {
        double[] z0 = new double[WICKETS];
        double[] b = new double[WICKETS];
        double maxZ0 = Double.MAX_VALUE;
        double maxSlope = Double.MAX_VALUE;
        for (int w = 0; w < WICKETS; w++) {
            double best = Double.MAX_VALUE;
            for (int step = 1; step <= 10_000; step++) {
                double rate = step * 0.0001;
                double cross = 0;
                double squares = 0;
                for (int u = 1; u < sample.count().length; u++) {
                    int n = sample.count()[u][w];
                    if (n > 0) {
                        double shape = -Math.expm1(-rate * u);
                        cross += shape * sample.total()[u][w];
                        squares += n * shape * shape;
                    }
                }
                double scale = Math.min(cross / squares, Math.min(maxZ0, maxSlope / rate));
                // The sum of squared errors, less the part that no choice of constants changes
                double error = scale * scale * squares - 2 * scale * cross;
                if (error < best) {
                    best = error;
                    z0[w] = scale;
                    b[w] = rate;
                }
            }
            maxZ0 = z0[w];
            maxSlope = z0[w] * b[w];
        }
        return new Fit(z0, b);
    }

    private Sample sample(MatchType type, Category category, int innings) {
        int overs = type.getMaxOvers();
        CompetitionFormat format = type == MatchType.FIFTY_OVER ? CompetitionFormat.ONE_DAY : CompetitionFormat.T20;
        Sample sample = new Sample(new double[overs + 1][WICKETS + 1], new int[overs + 1][WICKETS + 1]);
        Random random = new Random(List.of(MatchType.values()).indexOf(type));
        List<FixtureSetup> setups = new ArrayList<>();
        int pairs = 40;
        int id = 1;
        for (int pair = 0; pair < pairs; pair++) {
            Set<String> taken = new HashSet<>();
            // Sides from weak to strong, meeting their equals and their betters, as a pyramid and its cup have them
            int strength = MEAN_STRENGTH - 12 + 8 * (pair % 4);
            // A women's fixture is one between women's sides, by their ids
            int first = ClubIds.sideOf(1, category);
            int second = ClubIds.sideOf(2, category);
            FixtureSide home = side(first, category, strength, random, taken);
            FixtureSide away = side(second, category, pair % 8 < 4 ? strength : 2 * MEAN_STRENGTH - strength, random,
                    taken);
            for (int i = 0; i < Math.ceilDiv(innings, pairs); i++) {
                Fixture fixture = new Fixture(id, 2000, 1, format,
                        category == Category.WOMEN ? Division.WOMEN_PREMIER : Division.ONE, 0, first, second, false);
                setups.add(FixtureSetup.of(fixture, home, away, PitchType.BALANCED, FixtureSimulator.seedFor(11, id++))
                        .withInfluences(new Influences(true, false, true, false))
                        .withGround(new MatchGround("Club 1's ground", Boundary.REFERENCE, OptionalLong.of(first))));
            }
        }
        setups.parallelStream()
                .map(setup -> simulator.simulate(setup).match().inningses().getFirst())
                .toList()
                .forEach(first -> add(sample, overs, first));
        return sample;
    }

    private static void add(Sample sample, int overs, Innings innings) {
        int runs = 0;
        int wickets = 0;
        List<Over> bowled = innings.getOvers();
        for (int faced = 0; faced <= bowled.size(); faced++) {
            // Once the innings is over there is nothing left to come, which the rule takes as given
            if (faced < overs && wickets < WICKETS) {
                sample.total()[overs - faced][wickets] += innings.getRuns() - runs;
                sample.count()[overs - faced][wickets]++;
            }
            if (faced < bowled.size()) {
                for (BallResult ball : bowled.get(faced).ballResults()) {
                    runs += ball.runs();
                    wickets += ball.wicket() ? 1 : 0;
                }
            }
        }
    }

    private FixtureSide side(int clubId, Category category, int strength, Random random, Set<String> taken) {
        List<LeaguePlayer> xi = new ArrayList<>();
        for (PlayerRole role : ROLES) {
            xi.add(generator.generate(clubId * 100 + xi.size(),
                    new PlayerBrief(role, Nationality.ENGLISH, Region.NORTH, 27, strength), category, taken, random));
        }
        return new FixtureSide(clubId, "Club " + clubId, xi, null);
    }
}
