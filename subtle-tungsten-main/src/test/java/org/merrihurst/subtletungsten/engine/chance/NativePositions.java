package org.merrihurst.subtletungsten.engine.chance;

import com.google.common.collect.ImmutableList;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.engine.RandomMatch;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.cricket.NativeFixtures;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.SuperOver;
import org.merrihurst.subtletungsten.model.TieBreak;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Matches of every kind left at places drawn at random, to set the Rust port's playing out of them against
 * {@link WinSimulator}'s. A third are a career's fixtures, a third random matches, which stop for every decision, and a
 * third super overs. Run it with the library, the first seed and how many to compare, for more than the tests do, and with
 * how many times to play each out after those to time the two over the positions the approximate playout leaves.
 * With {@code golden} and a directory it writes the port's goldens ({@code tests/golden/full}), which are this engine's.
 */
public final class NativePositions {

    private static final int RUNS = 4;
    /** Roughly how long the goldens may be, in characters, and the longs of the longest position in them. */
    private static final int MOST_GOLDEN = 270_000;
    private static final int LONGEST_GOLDEN = 1_200;
    private static final int GOLDEN_RUNS = 25;

    /**
     * @param match   the match, played beyond the place or not
     * @param innings the place, as {@link WinSimulator#chance} is given it
     */
    record Place(Match match, int innings, int balls) {
        Match from() {
            return WinSimulator.at(match, innings, balls);
        }
    }

    private NativePositions() {
    }

    public static void main(String[] args) throws IOException {
        if (args[0].equals("golden")) {
            goldens(Path.of(args[1]));
            return;
        }
        NativeWinSimulator port = new NativeWinSimulator(Path.of(args[0]));
        int first = Integer.parseInt(args[1]);
        int count = Integer.parseInt(args[2]);
        if (args.length > 3) {
            time(port, first, count, Integer.parseInt(args[3]));
            return;
        }
        Map<String, Integer> seen = new TreeMap<>();
        List<String> different = IntStream.range(first, first + count).parallel().mapToObj(seed -> {
            Place place = place(seed);
            Match from = place.from();
            synchronized (seen) {
                kinds(from).forEach(kind -> seen.merge(kind, 1, Integer::sum));
            }
            String difference = difference(port, from);
            return difference == null ? null : "seed " + seed + " " + kinds(from) + ": " + difference;
        }).filter(Objects::nonNull).toList();
        different.stream().limit(12).forEach(System.out::println);
        System.out.println(different.size() + " of " + count + " differ");
        System.out.println(seen);
    }

    /**
     * Writes the port's goldens, which takes no port: positions as they cross, with what came of the Java's playing them
     * out. There's a short one of each kind, and a few more super overs.
     */
    public static void goldens(Path directory) throws IOException {
        Set<String> had = new TreeSet<>();
        StringBuilder text = new StringBuilder();
        int superOvers = 0;
        for (int seed = 0; seed < 3_000 && text.length() < MOST_GOLDEN; seed++) {
            Match from = place(seed).from();
            if (from.isComplete()) {
                continue;
            }
            // Long matches and short ones are played by different rules, so each has its own of every kind
            Set<String> kinds = kinds(from).stream().map(kind -> from.type().isMultiDay() + kind)
                    .collect(Collectors.toSet());
            long[] row = NativePosition.of(from).row();
            boolean another = from.isSuperOver() && superOvers < 16;
            if (row.length > LONGEST_GOLDEN || !another && had.containsAll(kinds)) {
                continue;
            }
            superOvers += from.isSuperOver() ? 1 : 0;
            had.addAll(kinds);
            NativeWinSimulator.Tally tally = played(from, GOLDEN_RUNS);
            text.append("# ").append(seed).append(' ').append(kinds(from)).append('\n');
            // Most of what a player is are whole numbers, which are far shorter than their bits
            text.append("P ").append(Arrays.stream(NativePosition.of(from).players())
                    .mapToObj(number -> number == (int) number ? String.valueOf((int) number)
                            : "x" + Long.toHexString(Double.doubleToRawLongBits(number)))
                    .collect(Collectors.joining(" "))).append('\n');
            text.append("R ").append(Arrays.stream(row).mapToObj(Long::toHexString)
                    .collect(Collectors.joining(" "))).append('\n');
            text.append("T ").append(GOLDEN_RUNS).append(' ').append(tally.won()).append(' ').append(tally.drawn()).append(' ')
                    .append(tally.lost()).append(' ').append(tally.runs()).append(' ').append(tally.wickets())
                    .append(' ').append(tally.balls()).append('\n');
        }
        Files.writeString(directory.resolve("positions.txt"), text);
    }

    /**
     * Prints how long each engine takes to find a position's chances in each format, by as many runs in each.
     */
    private static void time(NativeWinSimulator port, int first, int count, int runs) {
        int threads = Math.max(1, Runtime.getRuntime().availableProcessors() - 1);
        Map<String, List<double[]>> times = new TreeMap<>();
        for (int seed = first; seed < first + count; seed++) {
            Place place = place(seed);
            Match from = place.from();
            if (from.isComplete() || NativeWinSimulator.plays(from)) {
                continue;
            }
            long start = System.nanoTime();
            WinSimulator.chance(place.match(), place.innings(), place.balls(), runs);
            long between = System.nanoTime();
            port.playOutExactly(place.from(), runs, threads);
            long end = System.nanoTime();
            // The first are left out, as the Java is still being compiled
            if (seed >= first + count / 5) {
                times.computeIfAbsent(from.type().name().startsWith("OVERS") ? "set overs" : from.type().name(),
                        _ -> new ArrayList<>()).add(new double[]{(between - start) / 1e6, (end - between) / 1e6});
            }
        }
        times.forEach((format, positions) -> {
            double java = positions.stream().mapToDouble(time -> time[0]).average().orElseThrow();
            double rust = positions.stream().mapToDouble(time -> time[1]).average().orElseThrow();
            System.out.printf(Locale.ROOT, "%-12s %4d positions, %d runs: java %.1f ms, rust %.1f ms (%.1fx)%n", format,
                    positions.size(), runs, java, rust, java / rust);
        });
    }

    /**
     * @return how the port's playing out of a match differs from the Java's, or {@code null} if it doesn't
     */
    static String difference(NativeWinSimulator port, Match from) {
        if (from.isComplete()) {
            return null;
        }
        NativeWinSimulator.Tally java = played(from, RUNS);
        try {
            NativeWinSimulator.Tally rust = port.playOutExactly(from, RUNS, 1);
            return java.equals(rust) ? null : rust + ", not " + java;
        } catch (RuntimeException e) {
            return e.toString();
        }
    }

    static NativeWinSimulator.Tally played(Match from, int runs) {
        long[] tally = new long[6];
        for (int run = 0; run < runs; run++) {
            Match match = WinSimulator.playOut(from, run);
            Team winner = match.result().winner();
            tally[winner == null ? 1 : winner.equals(match.playerTeam()) ? 0 : 2]++;
            for (Innings innings : match.inningses()) {
                tally[3] += innings.getRuns();
                tally[4] += innings.getWickets();
                tally[5] += balls(innings);
            }
        }
        return new NativeWinSimulator.Tally(tally[0], tally[1], tally[2], tally[3], tally[4], tally[5]);
    }

    /**
     * @return what a position has that the port's approximate playout has no rules for, and its format
     */
    static Set<String> kinds(Match from) {
        Innings latest = from.getLatestInnings();
        Map<String, Boolean> kinds = new TreeMap<>();
        kinds.put("over", from.isComplete());
        kinds.put(from.type().name().startsWith("OVERS") ? "set overs" : from.type().name(), true);
        kinds.put("approximated", NativeWinSimulator.plays(from));
        kinds.put("women", from.category() == Category.WOMEN);
        kinds.put("day-night", from.dayNight());
        kinds.put("injured", !from.injured().isEmpty());
        kinds.put("replaced", !latest.getReplaced().isEmpty());
        kinds.put("short", latest.getBattingTeam().players().size() < Team.FULL
                || latest.getBowlingTeam().players().size() < Team.FULL);
        kinds.put("part-over", latest.getPartOver() != null);
        kinds.put("awaiting a review", latest.getPartOver() != null && latest.getPartOver().awaitingReview());
        kinds.put("awaiting a batter", latest.getPartOver() != null && latest.getPartOver().needsBatter());
        kinds.put("awaiting a replacement", latest.getPartOver() != null
                && latest.getPartOver().awaitingReplacement() != null);
        kinds.put("rain-hit limited overs", !from.type().isMultiDay() && !from.weather().stoppages().isEmpty());
        kinds.put("the side's own new balls", latest.getNewBallCalls() != null);
        kinds.put("innings " + from.inningses().size(), true);
        return kinds.entrySet().stream().filter(Map.Entry::getValue).map(Map.Entry::getKey)
                .collect(Collectors.toCollection(TreeSet::new));
    }

    static Place place(int seed) {
        SplittableRandom random = new SplittableRandom(seed * 104_729L);
        Match match = switch (seed % 3) {
            case 0 -> new FixtureSimulator(new RainForecast()).simulate(NativeFixtures.setup(seed)).match();
            case 1 -> stopped(new RandomMatch(seed), random);
            default -> superOver(seed, random);
        };
        // Nobody is hurt in a super over, so none is played on once a batter who was named for it has been replaced
        if (match.inningses().isEmpty() || match.isSuperOver()
                && match.inningses().stream().anyMatch(innings -> !innings.getReplaced().isEmpty())) {
            return place(seed + 3_000_000);
        }
        // Where it has got to, half the time where it was stopped, as only there can it be waiting for anything
        boolean now = seed % 3 != 0 && random.nextInt(2) == 0;
        int innings = now ? match.inningses().size() - 1 : random.nextInt(match.inningses().size());
        int balls = balls(match.inningses().get(innings));
        return new Place(match, innings, now ? balls : random.nextInt(balls + 1));
    }

    private static int balls(Innings innings) {
        return innings.getOvers().stream().mapToInt(over -> over.ballResults().size()).sum()
                + (innings.getPartOver() == null ? 0 : innings.getPartOver().balls().size());
    }

    private static Match stopped(RandomMatch random, SplittableRandom places) {
        Match match = random.match();
        random.continueWith(new Match(match.id(), ImmutableList.of(), match.playerTeam(), match.opposingTeam(),
                match.type(), match.toss(), match.weather(), match.surface(), match.fitness(), match.ground(),
                places.nextInt(3) == 0 ? Category.WOMEN : Category.MEN, match.reserves())
                .withDayNight(match.type().isMultiDay() && places.nextInt(2) == 0));
        boolean ownNewBalls = places.nextInt(3) == 0;
        int steps = 1 + places.nextInt(match.type().isMultiDay() ? 400 : 60);
        for (int i = 0; i < steps && random.step(); i++) {
            Innings latest = random.match().getLatestInnings();
            if (ownNewBalls && match.type().isMultiDay() && latest.getStatus() != InningsStatus.COMPLETE) {
                latest.chooseNewBalls();
                List<Integer> taken = latest.getNewBallCalls().takenAfter();
                int age = latest.getOvers().size() - (taken.isEmpty() ? 0 : taken.getLast());
                if (age >= 80 && latest.getPartOver() == null && places.nextInt(8) == 0) {
                    latest.takeNewBall();
                }
            }
        }
        return random.match();
    }

    /**
     * A super over between a fixture's sides, some of whose players were hurt in the match it settles and some of whom
     * bowled in the super over before, stopped after a few of its balls.
     */
    private static Match superOver(int seed, SplittableRandom random) {
        Match tied = new FixtureSimulator(new RainForecast()).simulate(NativeFixtures.setup(seed - seed % 4 + 1)).match();
        List<SuperOver.Side> sides = List.of(tied.playerTeam(), tied.opposingTeam()).stream().map(team -> {
            Set<String> hurt = some(team.players(), 2, random);
            return new SuperOver.Side(team.id(), random.nextBoolean() ? List.of()
                    : team.players().reversed().stream().map(Player::name).filter(name -> !hurt.contains(name)).limit(3)
                    .toList(), hurt, hurt, some(team.players(), 2, random));
        }).toList();
        Team first = random.nextBoolean() ? tied.playerTeam() : tied.opposingTeam();
        MatchFitness fitness = tied.fitness();
        Match match = new Match(tied.id(), ImmutableList.of(), tied.playerTeam(), tied.opposingTeam(),
                MatchType.SUPER_OVER, null, tied.weather().withStoppages(List.of()), tied.surface(),
                new MatchFitness(fitness.carried(), Map.of(), fitness.nerves(), 0, fitness.confidence(),
                        fitness.history()), tied.ground(), tied.category(), tied.reserves(), tied.difficulty(),
                new TieBreak(TieBreak.Rule.STANDS, new SuperOver(1, 1, first.id(), sides)), false);
        match = match.withInnings(started(match, first));
        RandomMatch balls = new RandomMatch(seed);
        balls.continueWith(match);
        for (int steps = random.nextInt(4); steps > 0
                && balls.match().getLatestInnings().getStatus() != InningsStatus.COMPLETE; steps--) {
            balls.step();
        }
        match = balls.match();
        if (random.nextBoolean() && match.getLatestInnings().getStatus() == InningsStatus.COMPLETE
                && match.inningses().size() == 1) {
            Innings chase = started(match, first.equals(match.playerTeam()) ? match.opposingTeam()
                    : match.playerTeam());
            chase.setRunsToWin(match.target());
            match = match.withInnings(chase);
        }
        return match;
    }

    private static Innings started(Match match, Team side) {
        Team batting = match.battingSide(side);
        Team bowling = match.asItStands(side.equals(match.playerTeam()) ? match.opposingTeam() : match.playerTeam());
        Innings innings = match.keepingToItsRules(new Innings(bowling, batting, _ -> false, match.type()))
                .comingAfter(match);
        match.injured().stream().filter(bowling.players()::contains).forEach(innings::injure);
        innings.setMaxOvers(match.maxOversForNextInnings());
        return innings;
    }

    private static Set<String> some(List<Player> players, int most, SplittableRandom random) {
        return random.ints(random.nextInt(most + 1), 0, players.size()).mapToObj(i -> players.get(i).name())
                .collect(Collectors.toSet());
    }
}
