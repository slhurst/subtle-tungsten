package org.merrihurst.subtletungsten.simulate;

import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Region;
import org.merrihurst.career.world.Nationality;
import org.merrihurst.career.world.PlayerBrief;
import org.merrihurst.career.world.PlayerGenerator;
import org.merrihurst.subtletungsten.league.cricket.CricketAthletes;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.PlayerRole;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

/**
 * Sets this engine against its Rust port ({@code subtle-tungsten-native}), which plays the simulator's neutral
 * innings and must play each seed's ball for ball. Run it with:
 * <ul>
 *     <li>{@code goldens <directory> [seeds]} to write the sides and results the Rust tests check themselves
 *     against (default 100 seeds of every format, men's and women's), after a change to how the engine plays;</li>
 *     <li>{@code bench [innings [rounds [formats [sides]]]]} to time the same innings as the Rust
 *     {@code innings-sim bench} does (default 2000 innings of the Test, 50-over and T20 formats, best of 5 rounds,
 *     the {@code rated} sides), on one thread and on every core. Its checksums are the Rust ones' when the two
 *     play alike.</li>
 * </ul>
 * It's in the test tree for the determinism test's sides, which the Rust port has built in.
 * {@link NativeEngineGoldensTest} fails when the engine no longer plays the innings it wrote.
 */
public final class NativeEngineHarness {

    private static final PlayerRole[] ORDER = {PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.BATTER,
            PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.ALL_ROUNDER, PlayerRole.WICKETKEEPER, PlayerRole.SPINNER,
            PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER};
    private static final int WARM_UP_ROUNDS = 2;

    private NativeEngineHarness() {
    }

    /** A bowling side and the side that bats against it. */
    record Sides(Team bowling, Team batting) {
        Sides in(Category category) {
            return category == Category.WOMEN ? new Sides(WomensSides.of(bowling), WomensSides.of(batting)) : this;
        }
    }

    public static void main(String[] args) throws IOException, ExecutionException, InterruptedException {
        String mode = args.length > 0 ? args[0] : "";
        switch (mode) {
            case "goldens" -> goldens(Path.of(args[1]), args.length > 2 ? Integer.parseInt(args[2]) : 100);
            case "bench" -> bench(args.length > 1 ? Integer.parseInt(args[1]) : 2000,
                    args.length > 2 ? Integer.parseInt(args[2]) : 5,
                    args.length > 3 ? Arrays.stream(args[3].split(",")).map(MatchType::valueOf).toList()
                            : List.of(MatchType.TEST, MatchType.FIFTY_OVER, MatchType.TWENTY_OVER),
                    sides().get(args.length > 4 ? args[4] : "rated"));
            default -> throw new IllegalArgumentException("Run it with goldens <directory> [seeds] or bench");
        }
    }

    /**
     * The sides played: the determinism test's, whose players have only a batting and a bowling rating; two
     * generated sides of average players, rated in everything; and a strong generated side bowling at a weak one,
     * for the tail's batting and the declarations.
     */
    static Map<String, Sides> sides() {
        PlayerGenerator players = new PlayerGenerator(CricketAthletes.INSTANCE);
        SplittableRandom random = new SplittableRandom(42);
        Set<String> taken = new HashSet<>();
        Map<String, Sides> sides = new LinkedHashMap<>();
        sides.put("flat", new Sides(InningsSimulatorDeterminismTest.SOUTH_AFRICA,
                InningsSimulatorDeterminismTest.ENGLAND));
        sides.put("rated", new Sides(side(1, "Home", 70, players, taken, random),
                side(2, "Away", 70, players, taken, random)));
        sides.put("mixed", new Sides(side(3, "Strong", 85, players, taken, random),
                side(4, "Weak", 50, players, taken, random)));
        return sides;
    }

    private static Team side(int clubId, String name, int rating, PlayerGenerator players, Set<String> taken,
                             SplittableRandom random) {
        List<Player> xi = new ArrayList<>();
        for (int i = 0; i < ORDER.length; i++) {
            xi.add(Cricketer.player(players.generate(clubId * 100 + i,
                    new PlayerBrief(ORDER[i], Nationality.ENGLISH, Region.SOUTH, 28, rating), taken, random)));
        }
        return new Team(xi, name, clubId);
    }

    private static void goldens(Path directory, int seeds) throws IOException {
        Files.createDirectories(directory);
        for (Map.Entry<String, Sides> entry : sides().entrySet()) {
            for (Category category : Category.values()) {
                Sides sides = entry.getValue().in(category);
                String name = entry.getKey() + "_" + category.name().toLowerCase(Locale.ROOT);
                Files.writeString(directory.resolve(name + "_bowling.tsv"), NativeEngine.tsv(sides.bowling()));
                Files.writeString(directory.resolve(name + "_batting.tsv"), NativeEngine.tsv(sides.batting()));
                StringBuilder results = new StringBuilder(
                        "# seed runs wickets overs balls checksum, by format, as NativeEngineHarness wrote them\n");
                for (MatchType type : MatchType.values()) {
                    results.append("# ").append(type.name()).append('\n');
                    IntStream.rangeClosed(1, seeds).parallel()
                            .mapToObj(seed -> Played.of(sides, seed, type, category).line())
                            .forEachOrdered(line -> results.append(line).append('\n'));
                }
                Files.writeString(directory.resolve(name + ".txt"), results.toString());
            }
        }
    }

    /**
     * What the two engines compare of an innings. The checksum is of every ball's runs and wicket in order, as
     * {@link FixtureBenchmark}'s is.
     */
    record Played(int seed, int runs, int wickets, int overs, long balls, int checksum) {
        static Played of(Sides sides, int seed, MatchType type, Category category) {
            Innings innings = InningsSimulator.neutralInnings(sides.bowling(), sides.batting(), seed, type, category);
            long balls = 0;
            int checksum = 0;
            for (Over over : innings.getOvers()) {
                for (BallResult ball : over.ballResults()) {
                    balls++;
                    checksum = 31 * (31 * checksum + ball.runs()) + (ball.wicket() ? 1 : 0);
                }
            }
            return new Played(seed, innings.getRuns(), innings.getWickets(), innings.getOvers().size(), balls,
                    checksum);
        }

        String line() {
            return seed + " " + runs + " " + wickets + " " + overs + " " + balls + " " + checksum;
        }
    }

    private static void bench(int innings, int rounds, List<MatchType> formats, Sides sides)
            throws ExecutionException, InterruptedException {
        int threads = Runtime.getRuntime().availableProcessors();
        System.out.printf("%-12s %8s %12s %10s %14s %9s %16s  %s%n", "format", "innings", "balls/inns", "ns/ball",
                "innings/s (1)", "threads", "innings/s (all)", "checksum");
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (MatchType type : formats) {
                for (int round = 0; round < WARM_UP_ROUNDS; round++) {
                    onOneThread(sides, innings, type);
                    onEveryThread(pool, sides, innings, type);
                }
                // A round's time is its fastest, as anything else the machine is doing only ever makes one slower
                long single = Long.MAX_VALUE;
                long parallel = Long.MAX_VALUE;
                long balls = 0;
                int checksum = 0;
                for (int round = 0; round < rounds; round++) {
                    long start = System.nanoTime();
                    Played[] played = onOneThread(sides, innings, type);
                    single = Math.min(single, System.nanoTime() - start);
                    start = System.nanoTime();
                    Played[] again = onEveryThread(pool, sides, innings, type);
                    parallel = Math.min(parallel, System.nanoTime() - start);
                    if (!Arrays.equals(played, again)) {
                        throw new IllegalStateException("The threads played different innings from one thread");
                    }
                    balls = 0;
                    checksum = 0;
                    for (Played one : played) {
                        balls += one.balls();
                        checksum = 31 * checksum + one.checksum();
                    }
                }
                System.out.printf(Locale.ROOT, "%-12s %8d %12.0f %10.1f %14.0f %9d %16.0f  %08x%n", type.name(),
                        innings, (double) balls / innings, (double) single / balls, innings * 1e9 / single,
                        threads, innings * 1e9 / parallel, checksum);
            }
        }
    }

    private static Played[] onOneThread(Sides sides, int innings, MatchType type) {
        Played[] played = new Played[innings];
        for (int i = 0; i < innings; i++) {
            played[i] = Played.of(sides, i + 1, type, Category.MEN);
        }
        return played;
    }

    private static Played[] onEveryThread(ExecutorService pool, Sides sides, int innings, MatchType type)
            throws ExecutionException, InterruptedException {
        List<Future<Played>> futures = new ArrayList<>(innings);
        for (int i = 0; i < innings; i++) {
            int seed = i + 1;
            futures.add(pool.submit(() -> Played.of(sides, seed, type, Category.MEN)));
        }
        Played[] played = new Played[innings];
        for (int i = 0; i < innings; i++) {
            played[i] = futures.get(i).get();
        }
        return played;
    }
}
