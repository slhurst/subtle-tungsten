package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.Region;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.career.world.Nationality;
import org.merrihurst.career.world.PlayerBrief;
import org.merrihurst.career.world.PlayerGenerator;
import org.merrihurst.subtletungsten.engine.Groundkeeping;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.subtletungsten.model.HeadToHead;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.field.FieldChange;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.Groundsperson;
import org.merrihurst.subtletungsten.model.pitch.PitchRequest;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Fixtures with everything a setup can bring drawn at random, to set the Rust port's matches against this engine's. Run
 * it with the library, the first seed and how many to play, for more than the tests do, or with the library, {@code golden}
 * and a directory to write the port's goldens ({@code tests/golden/full}), which are this engine's own matches.
 */
public final class NativeFixtures {

    /**
     * How a golden's line of a fixture's setup starts. It's written as the port is given it, so it takes the library.
     */
    public static final String SETUP = "F";

    private static final PlayerRole[] SQUAD = {PlayerRole.BATTER, PlayerRole.BATTER, PlayerRole.BATTER,
            PlayerRole.BATTER, PlayerRole.WICKETKEEPER, PlayerRole.ALL_ROUNDER, PlayerRole.SPINNER,
            PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER, PlayerRole.PACE_BOWLER, PlayerRole.ALL_ROUNDER,
            PlayerRole.WICKETKEEPER, PlayerRole.PACE_BOWLER, PlayerRole.BATTER, PlayerRole.SPINNER};

    /** How many numbers a bowler's record against a batter is. */
    private static final int HISTORY_FIELDS = 4;

    private NativeFixtures() {
    }

    public static void main(String[] args) throws IOException {
        FixtureSimulator java = new FixtureSimulator(new RainForecast());
        NativeFixtureSimulator port = new NativeFixtureSimulator(Path.of(args[0]));
        if (args[1].equals("golden")) {
            goldens(Path.of(args[2]), port);
            return;
        }
        int first = Integer.parseInt(args[1]);
        int count = Integer.parseInt(args[2]);
        Map<String, Integer> seen = new TreeMap<>();
        List<String> different = IntStream.range(first, first + count).parallel().mapToObj(seed -> {
            FixtureSetup setup = setup(seed);
            FixtureSimulator.Simulation played = java.simulate(setup);
            synchronized (seen) {
                seen(setup, played.match()).forEach(what -> seen.merge(what, 1, Integer::sum));
            }
            try {
                String difference = difference(played, simulate(port, setup));
                return difference == null ? null : "seed " + seed + ": " + difference;
            } catch (RuntimeException e) {
                return "seed " + seed + ": " + e;
            }
        }).filter(Objects::nonNull).toList();
        different.stream().limit(12).forEach(System.out::println);
        System.out.println(different.size() + " of " + count + " differ");
        System.out.println(seen);
    }

    /**
     * Writes the goldens as they are but for the numbers of each setup, for a test to check the matches where the
     * library hasn't been built, as in CI.
     */
    public static void withoutSetups(Path directory) throws IOException {
        goldens(directory, null);
    }

    /** Writes the goldens whole. */
    public static void withSetups(Path directory, Path library) throws IOException {
        goldens(directory, new NativeFixtureSimulator(library));
    }

    /**
     * A golden's line with who has got whom out, which ends a setup, in order. They're written in that of an immutable
     * map, which Java changes from run to run, and it means nothing to the port.
     */
    public static String withHistoryInOrder(String line) {
        if (!line.startsWith(SETUP)) {
            return line;
        }
        List<String> words = List.of(line.split(" "));
        // The history is all that follows the last player's name: how many records, then four small numbers for each.
        // So the last number as big as a letter is that name's end, or how many there are
        int last = words.size() - 1;
        while (last > 0 && Double.longBitsToDouble(Long.parseUnsignedLong(words.get(last), 16)) < ' ') {
            last--;
        }
        int start = last + 1 + (words.size() - last - 1) % HISTORY_FIELDS;
        return Stream.concat(words.subList(0, start).stream(),
                IntStream.iterate(start, i -> i < words.size(), i -> i + HISTORY_FIELDS)
                        .mapToObj(i -> String.join(" ", words.subList(i, i + HISTORY_FIELDS))).sorted())
                .collect(Collectors.joining(" "));
    }

    private static void goldens(Path directory, NativeFixtureSimulator port) throws IOException {
        FixtureSimulator java = new FixtureSimulator(new RainForecast());
        for (CompetitionFormat format : CricketFormats.ALL) {
            int index = CricketFormats.ALL.indexOf(format);
            String golden = IntStream.range(0, format.equals(CricketFormats.FOUR_DAY) ? 8 : 10)
                    .map(i -> index + i * CricketFormats.ALL.size())
                    .mapToObj(seed -> golden(setup(seed), java, port)).collect(Collectors.joining());
            Files.writeString(directory.resolve("fixtures_" + format.name().toLowerCase(Locale.ROOT) + ".txt"),
                    golden);
        }
    }

    /**
     * Plays a fixture in the port alone, where {@link FixtureSimulator#simulate} would turn to the Java after a failure.
     */
    static FixtureSimulator.Simulation simulate(NativeFixtureSimulator port, FixtureSetup setup) {
        try (NativeFixtureSimulator.Game game = port.start(setup)) {
            return FixtureSimulator.simulate(setup, game);
        }
    }

    static FixtureSetup setup(int seed) {
        SplittableRandom random = new SplittableRandom(seed * 7919L);
        PlayerGenerator players = new PlayerGenerator(CricketAthletes.INSTANCE);
        CompetitionFormat format = CricketFormats.ALL.get(seed % CricketFormats.ALL.size());
        Category category = random.nextInt(3) == 0 ? Category.WOMEN : Category.MEN;
        boolean cup = random.nextInt(4) == 0 && !format.equals(CricketFormats.FOUR_DAY);
        boolean neutral = random.nextInt(5) == 0;
        Set<String> taken = new HashSet<>();
        int home = ClubIds.sideOf(1 + random.nextInt(9), category);
        int away = ClubIds.sideOf(10 + random.nextInt(9), category);
        FixtureSide homeSide = side(home, "Home", players, taken, random);
        FixtureSide awaySide = side(away, "Away", players, taken, random);
        Fixture fixture = new Fixture(1 + random.nextInt(1_000_000), 2000, 1, format,
                cup ? null : category == Category.WOMEN ? CountyPyramid.WOMEN_PREMIER : CountyPyramid.ONE, cup ? 1 : 0,
                home, away, neutral);
        List<LeaguePlayer> everybody = Stream.of(homeSide.xi(), homeSide.reserves(), awaySide.xi(),
                awaySide.reserves()).flatMap(List::stream).toList();
        Boundary boundary = random.nextInt(3) == 0 ? Boundary.REFERENCE
                : Boundary.shaped(60 + random.nextInt(20), 58 + random.nextInt(20), random.nextInt(12));
        MatchGround ground = new MatchGround("Ground", boundary,
                neutral || random.nextInt(6) == 0 ? OptionalLong.empty() : OptionalLong.of(home));
        PitchType[] types = PitchType.values();
        int matchSeed = FixtureSimulator.seedFor(4321, seed);
        boolean wet = seed % 5 == 0 && (cup || format.equals(CricketFormats.FOUR_DAY));
        if (wet) {
            // Few cup ties lose a day and need the reserve one, and few longer matches enough time to forfeit an
            // innings for, so some are chosen that do
            matchSeed = cup ? IntStream.iterate(matchSeed, s -> s + 1)
                    .filter(s -> startsWashedOut(FixtureSetup.matchType(format), s)).findFirst().orElseThrow()
                    : IntStream.range(matchSeed, matchSeed + 400).boxed()
                    .max(Comparator.comparingInt(s -> oversLost(MatchType.FOUR_DAY, s))).orElseThrow();
        }
        FixtureSetup setup = FixtureSetup.of(fixture, homeSide, awaySide, types[random.nextInt(4)], matchSeed)
                .withGround(category == Category.WOMEN ? ground.forWomen() : ground)
                .withGroundkeeping(random.nextBoolean() ? Groundkeeping.STANDARD
                        : Groundkeeping.of(random.nextDouble() * 2))
                .withDayNight(format.equals(CricketFormats.FOUR_DAY) && random.nextInt(3) == 0)
                .at(wet ? TimeOfYear.UNKNOWN : TimeOfYear.values()[random.nextInt(TimeOfYear.values().length)])
                .withTiredness(some(everybody, 3, random, r -> r.nextDouble() * 50))
                .withNerves(some(everybody, 3, random, SplittableRandom::nextDouble))
                .withConfidence(some(everybody, 2, random, r -> r.nextDouble() * 2 - 1))
                .withHistory(history(everybody, random));
        if (random.nextBoolean()) {
            setup = setup.withPitchRequest(random.nextInt(4) == 0 ? PitchRequest.AS_IT_COMES
                    : PitchRequest.of(types[random.nextInt(4)]), random.nextInt(4) == 0 ? null
                    : new Groundsperson(1, "Groundsperson", 50, 1 + random.nextInt(100),
                            random.nextBoolean() ? Optional.empty() : Optional.of(types[random.nextInt(4)]), null));
        }
        setup = switch (random.nextInt(5)) {
            case 0 -> setup;
            case 1 -> setup.withInjuries(Injuries.withKnockRiskTimes(100));
            case 2 -> setup.withInjuries(Injuries.withOverRiskTimes(60));
            default -> setup.withInjuries(Injuries.ON);
        };
        return random.nextInt(4) != 0 ? setup : setup.withInfluences(new Influences(random.nextBoolean(),
                random.nextBoolean(), random.nextBoolean(), random.nextBoolean()));
    }

    private static boolean startsWashedOut(MatchType type, int seed) {
        return new FixtureSimulator(new RainForecast()).weatherOf(type, seed).stoppages().stream()
                .anyMatch(stoppage -> stoppage.from() == 0 && stoppage.overs() >= type.getMaxOvers());
    }

    private static int oversLost(MatchType type, int seed) {
        return new FixtureSimulator(new RainForecast()).weatherOf(type, seed).stoppages().stream()
                .mapToInt(Stoppage::overs).sum();
    }

    private static Map<Integer, Double> some(List<LeaguePlayer> players, int oneIn, SplittableRandom random,
                                             Function<SplittableRandom, Double> value) {
        Map<Integer, Double> some = new HashMap<>();
        if (random.nextInt(4) != 0) {
            players.stream().filter(_ -> random.nextInt(oneIn) == 0)
                    .forEach(player -> some.put(player.id(), value.apply(random)));
        }
        return some;
    }

    private static HeadToHead history(List<LeaguePlayer> players, SplittableRandom random) {
        Map<String, Map<String, Dismissals>> byBatter = new HashMap<>();
        if (random.nextBoolean()) {
            for (LeaguePlayer batter : players) {
                for (LeaguePlayer bowler : players) {
                    if (batter != bowler && random.nextInt(6) == 0) {
                        int times = 1 + random.nextInt(6);
                        byBatter.computeIfAbsent(batter.name(), _ -> new HashMap<>())
                                .put(bowler.name(), new Dismissals(times, random.nextInt(times + 1)));
                    }
                }
            }
            byBatter.put("Somebody who isn't playing", Map.of(players.getFirst().name(), new Dismissals(2, 1)));
        }
        return new HeadToHead(byBatter);
    }

    private static FixtureSide side(int clubId, String name, PlayerGenerator players, Set<String> taken,
                                    SplittableRandom random) {
        List<LeaguePlayer> squad = new ArrayList<>();
        int level = 45 + random.nextInt(45);
        for (int i = 0; i < SQUAD.length; i++) {
            squad.add(players.generate(clubId * 100 + i, new PlayerBrief(SQUAD[i], Nationality.ENGLISH, Region.SOUTH,
                    18 + random.nextInt(20), Math.clamp(level + random.nextInt(21) - 10, 20, 95)), taken, random));
        }
        int size = random.nextInt(4) == 0 ? Team.FEWEST + random.nextInt(3) : Team.FULL;
        List<LeaguePlayer> xi = squad.subList(0, size);
        List<LeaguePlayer> reserves = random.nextInt(4) == 0 ? List.of()
                : squad.subList(Team.FULL, Team.FULL + 1 + random.nextInt(4));
        Integer captain = random.nextBoolean() ? null : xi.get(random.nextInt(size)).id();
        return new FixtureSide(clubId, name, xi, null, reserves, captain,
                Difficulty.values()[random.nextInt(Difficulty.values().length)]);
    }

    /**
     * What of a fixture it was, for a count to show that nothing went unplayed.
     */
    private static List<String> seen(FixtureSetup setup, Match match) {
        Map<String, Boolean> things = new LinkedHashMap<>();
        things.put(match.type().name() + " " + match.category(), true);
        things.put("cup", setup.fixture().isCup());
        things.put("cup, reserve day", setup.fixture().isCup() && setup.influences().weather()
                && startsWashedOut(match.type(), setup.seed()) && setup.time() == TimeOfYear.UNKNOWN);
        things.put("cup, settled after", setup.fixture().isCup()
                && (match.result().noResult() || match.result().winner() == null));
        things.put("day-night", match.dayNight());
        things.put("short", match.playerTeam().players().size() < 11 || match.opposingTeam().players().size() < 11);
        things.put("no result", match.result().noResult());
        things.put("rain", !match.weather().stoppages().isEmpty());
        things.put("follow-on", match.inningses().size() > 2
                && match.inningses().get(1).getBattingTeam().equals(match.inningses().get(2).getBattingTeam()));
        for (Innings innings : match.inningses()) {
            things.merge("declared", innings.isDeclared(), Boolean::logicalOr);
            things.merge("forfeited", innings.isForfeited(), Boolean::logicalOr);
            things.merge("bowler hurt", !innings.getUnfit().isEmpty(), Boolean::logicalOr);
            things.merge("batter hurt", !innings.getHurt().isEmpty(), Boolean::logicalOr);
            things.merge("replaced", !innings.getReplaced().isEmpty(), Boolean::logicalOr);
            things.merge("rolled", !innings.getRollings().isEmpty(), Boolean::logicalOr);
            things.merge("opened with penalties", innings.getOpeningPenalties() > 0, Boolean::logicalOr);
        }
        return things.entrySet().stream().filter(Map.Entry::getValue).map(Map.Entry::getKey).toList();
    }

    /**
     * @return where two simulations first differ in anything a match or its result holds, or {@code null} if they don't
     */
    static String difference(FixtureSimulator.Simulation java, FixtureSimulator.Simulation port) {
        Match expected = java.match();
        Match actual = port.match();
        String found = first(Stream.of(
                differ("weather", expected.weather(), actual.weather()),
                differ("surface", expected.surface(), actual.surface()),
                differ("toss", expected.toss(), actual.toss()),
                differ("home side", described(expected.playerTeam()), described(actual.playerTeam())),
                differ("away side", described(expected.opposingTeam()), described(actual.opposingTeam()))));
        for (int i = 0; found == null && i < Math.min(expected.inningses().size(), actual.inningses().size()); i++) {
            found = difference(expected.inningses().get(i), actual.inningses().get(i));
            found = found == null ? null : "innings " + i + ", " + found;
        }
        return found != null ? found : first(Stream.of(
                differ("inningses", expected.inningses().size(), actual.inningses().size()),
                differ("result", expected.result(), actual.result()),
                differ("injured", expected.injured(), actual.injured()),
                differ("time", expected.oversElapsed(), actual.oversElapsed()),
                differ("the rest", rest(expected), rest(actual)),
                differ("played", java.played(), port.played())));
    }

    private static String difference(Innings expected, Innings actual) {
        String found = differ("batting side", described(expected.getBattingTeam()), described(actual.getBattingTeam()));
        for (int i = 0; found == null && i < Math.min(expected.getOvers().size(), actual.getOvers().size()); i++) {
            Over over = expected.getOvers().get(i);
            Over played = actual.getOvers().get(i);
            if (over.equals(played)) {
                continue;
            }
            String where = "over " + i + " ";
            found = differ(where + "bowler", over.bowler(), played.bowler());
            for (int ball = 0; found == null && ball < Math.min(over.ballResults().size(),
                    played.ballResults().size()); ball++) {
                found = differ(where + "ball " + ball, over.ballResults().get(ball), played.ballResults().get(ball));
                found = found == null ? null : where + "ball " + ball + ": "
                        + fields(over.ballResults().get(ball), played.ballResults().get(ball));
            }
            found = found != null ? found : where + "ends as " + played + ", not " + over;
        }
        return found != null ? found : first(Stream.of(
                differ("overs", expected.getOvers().size(), actual.getOvers().size()),
                differ("bowling side", described(expected.getBowlingTeam()), described(actual.getBowlingTeam())),
                differ("status", expected.getStatus(), actual.getStatus()),
                differ("declared", expected.isDeclared(), actual.isDeclared()),
                differ("forfeited", expected.isForfeited(), actual.isForfeited()),
                differ("target", expected.getRunsToWin(), actual.getRunsToWin()),
                differ("most overs", expected.getMaxOvers(), actual.getMaxOvers()),
                differ("runs", expected.getRuns(), actual.getRuns()),
                differ("wickets", expected.getWickets(), actual.getWickets()),
                differ("aggression", aggression(expected), aggression(actual)),
                differ("fields", expected.getFieldChanges(), actual.getFieldChanges()),
                differ("kept fields", expected.getKeptFields(), actual.getKeptFields()),
                differ("unfit", expected.getUnfit(), actual.getUnfit()),
                differ("hurt", expected.getHurt(), actual.getHurt()),
                differ("replaced", expected.getReplaced(), actual.getReplaced()),
                differ("rollable", expected.isRollable(), actual.isRollable()),
                differ("rollings", expected.getRollings(), actual.getRollings()),
                differ("new balls", expected.getNewBallCalls(), actual.getNewBallCalls()),
                differ("opening penalties", expected.getOpeningPenalties(), actual.getOpeningPenalties()),
                differ("fielders yet to bat", expected.areFieldersYetToBat(), actual.areFieldersYetToBat()),
                differ("substitutes", expected.getSubstitutes(), actual.getSubstitutes()),
                differ("evenings", expected.getDayNight(), actual.getDayNight())));
    }

    /**
     * @return the fields of a ball that differ, without the players' own, which would bury them
     */
    private static String fields(BallResult expected, BallResult actual) {
        return Stream.of(differ("runs", expected.runs(), actual.runs()),
                        differ("wicket", expected.wicketType(), actual.wicketType()),
                        differ("extra", expected.extra(), actual.extra()),
                        differ("trajectory", expected.trajectory(), actual.trajectory()),
                        differ("shot", expected.shot(), actual.shot()),
                        differ("fumble", expected.fumble(), actual.fumble()),
                        differ("rare call", expected.rareCall(), actual.rareCall()),
                        differ("appeal", expected.appeal(), actual.appeal()),
                        differ("missed", expected.missed(), actual.missed()),
                        differ("retired", expected.retired(), actual.retired()))
                .filter(Objects::nonNull).collect(Collectors.joining("; "));
    }

    private static List<Object> aggression(Innings innings) {
        return Stream.concat(innings.getBattingTeam().players().stream(), innings.getBowlingTeam().players().stream())
                .<Object>map(innings::getAggression).toList();
    }

    private static List<Object> rest(Match match) {
        return List.of(match.id(), match.type(), match.fitness(), match.ground(), match.category(), match.reserves(),
                match.difficulty(), match.dayNight(), String.valueOf(match.tieBreak()));
    }

    /**
     * All of a side, as teams are equal by id and players by name, which would miss their form.
     */
    private static String described(Team team) {
        return team.toString();
    }

    private static String differ(String what, Object expected, Object actual) {
        return Objects.equals(expected, actual) ? null : what + " is " + actual + ", not " + expected;
    }

    private static String first(Stream<String> differences) {
        return differences.filter(Objects::nonNull).findFirst().orElse(null);
    }

    /**
     * A fixture's setup as it crosses to the port, as the bits of its numbers in hex, then the match this engine makes of
     * it: a line for each innings and each over of it. An over's line is its bowler, each ball's runs, with a {@code W}
     * for a wicket, and a hash of every field of its balls.
     *
     * @param port the port, or {@code null} to leave out the setup's numbers, which only it is given
     */
    private static String golden(FixtureSetup setup, FixtureSimulator java, NativeFixtureSimulator port) {
        Match match = java.simulate(setup).match();
        StringBuilder text = new StringBuilder(SETUP);
        try (NativeFixtureSimulator.Game game = port == null ? null : port.start(setup)) {
            for (double field : game == null ? new double[0] : game.fields()) {
                text.append(' ').append(Long.toHexString(Double.doubleToRawLongBits(field)));
            }
        }
        Map<Player, Integer> ids = new HashMap<>();
        Stream.of(match.playerTeam().players(), match.opposingTeam().players(),
                match.reserves().of(match.playerTeam()), match.reserves().of(match.opposingTeam()))
                .flatMap(List::stream).forEach(player -> ids.put(player, ids.size()));
        text.append('\n');
        for (Innings innings : match.inningses()) {
            text.append("I ").append(innings.getBattingTeam().equals(match.playerTeam()) ? 1 : 0).append(' ')
                    .append(innings.isDeclared() ? 1 : 0).append(' ').append(innings.getRuns()).append(' ')
                    .append(innings.getWickets()).append(' ').append(innings.getMaxOvers()).append(' ')
                    .append(innings.getRunsToWin() == null ? -1 : innings.getRunsToWin()).append(' ')
                    .append(innings.getUnfit().stream().map(ids::get).sorted().map(String::valueOf)
                            .collect(Collectors.joining(",", "[", "]"))).append(' ')
                    .append(innings.getRollings().stream().map(r -> r.over() + ":" + r.elapsed() + ":"
                            + r.roller().ordinal()).collect(Collectors.joining(",", "[", "]"))).append(' ')
                    .append(Long.toHexString(hash(innings.getFieldChanges()))).append('\n');
            for (Over over : innings.getOvers()) {
                Hash hash = new Hash();
                text.append("O ").append(ids.get(over.bowler())).append(' ');
                for (BallResult ball : over.ballResults()) {
                    text.append(ball.runs()).append(ball.wicket() ? "W" : "").append(',');
                    hash.add(ball, player -> player == null ? 0 : ids.get(player) + 1);
                }
                text.append(' ').append(Long.toHexString(hash.value)).append('\n');
            }
        }
        return text.toString();
    }

    private static long hash(List<FieldChange> changes) {
        Hash hash = new Hash();
        for (FieldChange change : changes) {
            hash.add(change.ball());
            change.setting().field().positions().forEach(position -> hash.add(position.ordinal()));
            hash.add(place(change.setting().preset()));
            hash.add(change.setting().adjusted() ? 1 : 0);
        }
        return hash.value;
    }

    private static int place(Enum<?> value) {
        return value == null ? 0 : value.ordinal() + 1;
    }

    /** The hash the port's {@code tests/full_fixture.rs} makes of the same fields in the same order. */
    private static final class Hash {
        private long value = 17;

        void add(long part) {
            value = value * 1_000_003 + part;
        }

        void add(double part) {
            add(Double.doubleToRawLongBits(part));
        }

        void add(PitchSpot spot) {
            add(spot.fromStumpsM());
            add(spot.lineCm());
        }

        void add(BallResult ball, ToIntFunction<Player> place) {
            add(ball.runs());
            add(ball.wicket() ? 1 : 0);
            add(place(ball.wicketType()));
            add(place(ball.extra()));
            add(place(ball.rareCall()));
            add(ball.nonStrikerOut() ? 1 : 0);
            add(place.applyAsInt(ball.batter()));
            add(place.applyAsInt(ball.nonStriker()));
            add(place.applyAsInt(ball.fielder()));
            if (ball.missed() != null) {
                add(place(ball.missed().type()));
                add(place.applyAsInt(ball.missed().fielder()));
            }
            if (ball.appeal() != null) {
                add(place(ball.appeal().type()));
                add(place.applyAsInt(ball.appeal().fielder()));
                add(ball.appeal().givenOut() ? 1 : 0);
                add(ball.appeal().out() ? 1 : 0);
                add(ball.appeal().doubt());
                add(place(ball.appeal().status()));
            }
            if (ball.retired() != null) {
                add(place(ball.retired().injury()));
                add(place.applyAsInt(ball.retired().replacement()));
            }
            if (ball.fumble() != null) {
                add(place(ball.fumble().kind()));
                add(place.applyAsInt(ball.fumble().fielder()));
                add(ball.fumble().runs());
            }
            if (ball.shot() != null) {
                add(ball.shot().angle());
                add(ball.shot().reach());
                add(ball.shot().aerial() ? 1 : 0);
                add(place(ball.shot().fielder()));
                add(place(ball.shot().kind()));
            }
            if (ball.trajectory() != null) {
                Trajectory trajectory = ball.trajectory();
                add(place(trajectory.angle()));
                add(trajectory.target());
                add(trajectory.landed());
                add(trajectory.swingCm());
                add(trajectory.deviationCm());
                add(place(trajectory.bounce()));
                add(place(trajectory.variation().kind()));
                add(trajectory.variation().picked() ? 1 : 0);
            }
        }
    }
}
