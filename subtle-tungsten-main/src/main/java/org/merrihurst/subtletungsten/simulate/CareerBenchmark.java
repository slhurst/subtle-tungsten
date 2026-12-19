package org.merrihurst.subtletungsten.simulate;

import org.merrihurst.subtletungsten.league.career.Advance;
import org.merrihurst.subtletungsten.league.career.UserEvents;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerEngine;
import org.merrihurst.subtletungsten.league.career.Decision;

import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Times a career played headless with computer managers everywhere, to tell where a season's time goes beyond its
 * cricket, which {@link FixtureBenchmark} times by itself. Run it with {@code [seasons [seed]]}; it defaults to 3
 * seasons.
 * <p>
 * It prints how long founding the career took, then each season: its ticks, the fixtures played and the time. Nothing
 * is warmed up, so the first season is slower than the rest by the time the JIT takes, and the later ones are those to
 * compare. A week's fixtures are played in parallel, so the time is the clock's; run it with {@code
 * -Djava.util.concurrent.ForkJoinPool.common.parallelism=0} to play them on one thread, when a profile's shares are
 * shares of the time. The checksum is of every fixture's result, scores and figures included, in the order the career
 * records them, and is the same from run to run and whatever the number of threads, so a change that is only meant to
 * be faster must leave it alone.
 * <p>
 * With {@code --ahead}, each week the user has a fixture in has the rest of its fixtures decided ahead first, as
 * {@code DecidingAhead} does while the user plays theirs, and the season's line says how long that took ("ahead") and
 * how long the ticks then took ("waited"), which is what a user waits for when they end a week.
 */
public final class CareerBenchmark {

    private static final int DEFAULT_SEASONS = 3;
    private static final long DEFAULT_SEED = 1000;

    private CareerBenchmark() {
    }

    public static void main(String[] arguments) {
        boolean ahead = java.util.Arrays.asList(arguments).contains("--ahead");
        String[] args = java.util.Arrays.stream(arguments).filter(a -> !a.equals("--ahead")).toArray(String[]::new);
        int seasons = args.length > 0 ? Integer.parseInt(args[0]) : DEFAULT_SEASONS;
        long seed = args.length > 1 ? Long.parseLong(args[1]) : DEFAULT_SEED;
        if (seasons < 1) {
            throw new IllegalArgumentException("There must be at least one season");
        }
        CareerEngine engine = EconomyRunner.engine();
        long start = System.nanoTime();
        Career career = engine.found("Benchmark", OptionalInt.of(EconomyRunner.KENT), seed);
        System.out.printf(Locale.ROOT, "founding: %.2f s%n", seconds(start));
        System.out.printf("%-8s %6s %9s %9s %12s %9s %9s  %s%n", "season", "ticks", "fixtures", "seconds",
                "ms/fixture", "ahead", "waited", "checksum");
        int checksum = 0;
        for (int played = 0; played < seasons; played++) {
            int season = career.season();
            int ticks = 0;
            int fixtures = 0;
            long seasonStart = System.nanoTime();
            long aheadNanos = 0;
            long waitedNanos = 0;
            while (career.season() == season) {
                long tickStart = System.nanoTime();
                Advance advance = engine.advance(career, UserEvents.NONE, 1);
                waitedNanos += System.nanoTime() - tickStart;
                career = advance.career();
                // A tick that rolls the season over is the last of the season it began in
                ticks++;
                for (Advance.Result result : advance.played()) {
                    fixtures++;
                    // The whole result as text, since an enum's own hash code differs from one run to the next
                    checksum = 31 * checksum + result.result().toString().hashCode();
                }
                if (advance.decision() instanceof Decision.AwaitingMatch) {
                    // Nobody is here to play a match, so waiting for one would never end
                    throw new IllegalStateException("The career is waiting for a match: " + advance.decision());
                }
                if (advance.decision() instanceof Decision.OwnFixture own) {
                    if (ahead && engine.wantsDecidingAhead(career)) {
                        long aheadStart = System.nanoTime();
                        career = engine.withDecided(career, career, engine.decideAhead(career, () -> false));
                        aheadNanos += System.nanoTime() - aheadStart;
                    }
                    // Its result is among those of the tick that carries the week on, so it's counted then
                    career = engine.simulateOwn(career, own.fixture().id());
                }
            }
            double took = seconds(seasonStart);
            System.out.printf(Locale.ROOT, "%-8d %6d %9d %9.2f %12.2f %9.2f %9.2f  %08x%n", season, ticks, fixtures,
                    took, took * 1000 / Math.max(1, fixtures), aheadNanos / 1e9, waitedNanos / 1e9, checksum);
        }
    }

    private static double seconds(long since) {
        return (System.nanoTime() - since) / 1e9;
    }
}
