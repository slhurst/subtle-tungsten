package org.merrihurst.subtletungsten.engine.chance;

import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.world.Nationality;
import org.merrihurst.career.model.Region;
import org.merrihurst.career.world.PlayerBrief;
import org.merrihurst.career.world.PlayerGenerator;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketAthletes;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.FixtureSide;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.cricket.PlayerRole;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * Sets {@link NativeWinSimulator}'s chances against {@link WinSimulator}'s, at positions of matches between generated
 * sides of all strengths. Run it with the path of the port's library and one of:
 * <ul>
 * <li>{@code rates FORMAT MATCHES}: the first innings of so many matches as the Java played them, and as the port does,
 * which is what the port's factors are tuned to;</li>
 * <li>{@code compare FORMAT MATCHES RUNS SEED}: the chances at three places in each match, by {@code RUNS} play-outs in
 * the Java and many more in the port, and how long each took over the same number.</li>
 * </ul>
 * Factors to play with in place of the port's own can follow, as four numbers.
 */
final class NativeWinChanceComparison {

    private static final PlayerRole[] ORDER = {PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.BATTER,
            PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.ALL_ROUNDER, PlayerRole.WICKETKEEPER, PlayerRole.SPINNER,
            PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER};
    private static final int NATIVE_RUNS = 20_000;
    private static final int THREADS = Math.max(1, Runtime.getRuntime().availableProcessors() - 1);

    private NativeWinChanceComparison() {
    }

    public static void main(String[] args) {
        NativeWinSimulator port = new NativeWinSimulator(Path.of(args[0]));
        CompetitionFormat format = CricketFormats.named(args[2]);
        int matches = Integer.parseInt(args[3]);
        if (args[1].equals("rates")) {
            rates(port, format, matches, factors(args, 4));
        } else {
            compare(port, format, matches, Integer.parseInt(args[4]), Integer.parseInt(args[5]), factors(args, 6));
        }
    }

    private static double[] factors(String[] args, int from) {
        if (args.length <= from) {
            return null;
        }
        double[] factors = new double[4];
        for (int i = 0; i < factors.length; i++) {
            factors[i] = Double.parseDouble(args[from + i]);
        }
        return factors;
    }

    static List<Match> played(CompetitionFormat format, int matches, int seed) {
        FixtureSimulator simulator = new FixtureSimulator(new RainForecast());
        PlayerGenerator players = new PlayerGenerator(CricketAthletes.INSTANCE);
        SplittableRandom random = new SplittableRandom(seed);
        List<FixtureSetup> setups = new ArrayList<>();
        for (int i = 0; i < matches; i++) {
            Set<String> taken = new HashSet<>();
            int strength = 60 + random.nextInt(21);
            FixtureSide home = side(1, "Home", strength + random.nextInt(-5, 6), players, taken, random);
            FixtureSide away = side(2, "Away", strength + random.nextInt(-5, 6), players, taken, random);
            Fixture fixture = new Fixture(i + 1 + 100_000 * seed, 2000, 1, format, CountyPyramid.ONE, 0, 1, 2, false);
            setups.add(FixtureSetup.of(fixture, home, away, PitchType.values()[i % PitchType.values().length],
                    FixtureSimulator.seedFor(seed, i + 1)));
        }
        return setups.parallelStream().map(setup -> simulator.simulate(setup).match()).toList();
    }

    private static FixtureSide side(int clubId, String name, int strength, PlayerGenerator players, Set<String> taken,
                                    SplittableRandom random) {
        List<LeaguePlayer> xi = new ArrayList<>();
        for (int i = 0; i < ORDER.length; i++) {
            xi.add(players.generate(clubId * 100 + i,
                    new PlayerBrief(ORDER[i], Nationality.ENGLISH, Region.SOUTH, 28, strength), taken, random));
        }
        return new FixtureSide(clubId, name, xi, null);
    }

    private static int balls(Innings innings) {
        return innings.getOvers().stream().mapToInt(over -> over.ballResults().size()).sum();
    }

    /**
     * Whole matches from their first ball, so what differs is the engines and not the positions. The rain isn't in the
     * port's matches, so only dry ones count.
     */
    private static void rates(NativeWinSimulator port, CompetitionFormat format, int matches, double[] factors) {
        double[] java = new double[3];
        double[] rust = new double[3];
        int counted = 0;
        int[] results = new int[3];
        double[] chances = new double[3];
        for (Match match : played(format, matches, 1)) {
            if (match.inningses().isEmpty() || !match.weather().stoppages().isEmpty()) {
                continue;
            }
            Match start = WinSimulator.at(match, 0, 0);
            if (!NativeWinSimulator.plays(start)) {
                continue;
            }
            counted++;
            NativeWinSimulator.Tally tally = port.playOut(start, 500, THREADS, factors);
            rust[0] += tally.runs() / 500.0;
            rust[1] += tally.wickets() / 500.0;
            rust[2] += tally.balls() / 500.0;
            Chance chance = tally.chance();
            // Seen from the side that bats first, which is where a chase going wrong shows
            boolean usFirst = match.inningses().getFirst().getBattingTeam().equals(match.playerTeam());
            chances[0] += usFirst ? chance.win() : chance.loss();
            chances[1] += chance.draw();
            chances[2] += usFirst ? chance.loss() : chance.win();
            for (Innings innings : match.inningses()) {
                java[0] += innings.getRuns();
                java[1] += innings.getWickets();
                java[2] += balls(innings);
            }
            var winner = match.result().winner();
            results[winner == null ? 1 : winner.equals(match.inningses().getFirst().getBattingTeam()) ? 0 : 2]++;
        }
        System.out.printf(Locale.ROOT, "%-9s %4d matches   java %.4f runs/ball %.5f wickets/ball %.0f balls | "
                        + "rust %.4f %.5f %.0f | runs ratio %.4f wickets ratio %.4f | first/draw/second java "
                        + "%.3f %.3f %.3f rust %.3f %.3f %.3f%n", format.name(), counted,
                java[0] / java[2], java[1] / java[2], java[2] / counted, rust[0] / rust[2], rust[1] / rust[2],
                rust[2] / counted, java[0] / java[2] / (rust[0] / rust[2]), java[1] / java[2] / (rust[1] / rust[2]),
                (double) results[0] / counted, (double) results[1] / counted, (double) results[2] / counted,
                chances[0] / counted, chances[1] / counted, chances[2] / counted);
    }

    private static void compare(NativeWinSimulator port, CompetitionFormat format, int matches, int runs, int seed,
                                double[] factors) {
        SplittableRandom random = new SplittableRandom(seed);
        int positions = 0;
        int skipped = 0;
        double squares = 0;
        double noise = 0;
        double gaps = 0;
        double[] bias = new double[2];
        int[] counted = new int[2];
        double drawBias = 0;
        int far = 0;
        long javaNanos = 0;
        long rustNanos = 0;
        for (Match match : played(format, matches, seed)) {
            for (int i = 0; i < 3 && !match.inningses().isEmpty(); i++) {
                int innings = random.nextInt(match.inningses().size());
                int ball = random.nextInt(balls(match.inningses().get(innings)) + 1);
                Match from = WinSimulator.at(match, innings, ball);
                if (from.isComplete()) {
                    continue;
                }
                if (!NativeWinSimulator.plays(from)) {
                    skipped++;
                    continue;
                }
                long start = System.nanoTime();
                Chance java = WinSimulator.chance(match, innings, ball, runs);
                long between = System.nanoTime();
                port.playOut(WinSimulator.at(match, innings, ball), runs, THREADS, factors);
                long end = System.nanoTime();
                Chance rust = port.playOut(from, NATIVE_RUNS, THREADS, factors).chance();
                javaNanos += between - start;
                rustNanos += end - between;
                positions++;
                boolean us = from.getLatestInnings().getBattingTeam().equals(match.playerTeam());
                double javaBatting = us ? java.win() : java.loss();
                double rustBatting = us ? rust.win() : rust.loss();
                double gap = rustBatting - javaBatting;
                squares += gap * gap;
                noise += rustBatting * (1 - rustBatting) * (1.0 / runs + 1.0 / NATIVE_RUNS);
                gaps += Math.abs(gap);
                boolean last = innings == (format.name().equals("FOUR_DAY") || format.name().equals("TEST") ? 3 : 1);
                bias[last ? 1 : 0] += gap;
                counted[last ? 1 : 0]++;
                drawBias += rust.draw() - java.draw();
                far += Math.abs(gap) > 0.1 ? 1 : 0;
                if (System.getProperty("each") != null) {
                    Innings at = from.getLatestInnings();
                    System.out.printf(Locale.ROOT, "EACH,%d,%d,%d,%d,%d,%s,%s,%s,%s,%.1f,%.0f,%.4f,%.4f,%s%n", match.id(),
                            innings + 1, at.getRuns(), at.getWickets(), at.getOvers().size(), at.getRunsToWin(),
                            from.surface().type(), from.weatherNow().sky(), from.weather().dew(),
                            from.weatherNow().wind().mph(), from.ground().boundary().meanM(), javaBatting, rustBatting,
                            from.surface().features().size());
                }
            }
        }
        double real = Math.sqrt(Math.max(0, squares - noise) / positions);
        System.out.printf(Locale.ROOT, "%-9s %4d positions (%d it can't play)  mean gap %.1f  rms gap %.1f, of it "
                        + "sampling %.1f, real %.1f  over 10 points %d%%  batting side's bias %+.1f, in the last innings "
                        + "%+.1f  draws %+.1f | ms a position: java %.1f rust %.2f (%.0fx)%n", format.name(), positions, skipped,
                100 * gaps / positions, 100 * Math.sqrt(squares / positions), 100 * Math.sqrt(noise / positions),
                100 * real, 100 * far / positions, 100 * bias[0] / Math.max(1, counted[0]),
                100 * bias[1] / Math.max(1, counted[1]), 100 * drawBias / positions, javaNanos / 1e6 / positions,
                rustNanos / 1e6 / positions, (double) javaNanos / rustNanos);
    }
}
