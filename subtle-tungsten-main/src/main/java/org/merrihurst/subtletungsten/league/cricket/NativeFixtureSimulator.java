package org.merrihurst.subtletungsten.league.cricket;

import com.google.common.collect.ImmutableList;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.subtletungsten.engine.NativeLibrary;
import org.merrihurst.subtletungsten.engine.TimeOfYear;
import org.merrihurst.subtletungsten.engine.ball.NativeRow;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Fumble;
import org.merrihurst.subtletungsten.model.HeadToHead;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.RareCall;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldChange;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Groundsperson;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.pitch.Rolled;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingPreference;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Plays a fixture's match in the Rust port of the engine ({@code fixture.rs}), ball for ball as
 * {@link FixtureSimulator} plays it, which has it do so when {@code subtletungsten.native-library} is the path of the
 * port's library. The match comes back as a real {@link Match}, so everything made of one is still made by the Java.
 * <p>
 * A setup crosses as a row of numbers and the match as another, each in the order {@code ffi/fixtures.rs} has, so the two
 * change together. This holds nothing of any fixture's, so threads can share it: each fixture has a {@link Game} of its
 * own in the port, which is one thread's.
 */
@Component
@ConditionalOnProperty("subtletungsten.native-library")
public final class NativeFixtureSimulator {

    /** The port's {@code MatchType::ALL}. */
    private static final List<MatchType> FORMATS = List.of(MatchType.TEST, MatchType.FOUR_DAY, MatchType.FIFTY_OVER,
            MatchType.TWENTY_OVER, MatchType.T10, MatchType.HUNDRED);

    private static final PitchType[] PITCH_TYPES = PitchType.values();
    private static final Weather.Sky[] SKIES = Weather.Sky.values();
    private static final Stoppage.Cause[] CAUSES = Stoppage.Cause.values();
    private static final End[] ENDS = End.values();
    private static final InningsStatus[] STATUSES = InningsStatus.values();
    private static final BattingAggression[] AGGRESSIONS = BattingAggression.values();
    private static final Roller[] ROLLERS = Roller.values();
    private static final Position[] POSITIONS = Position.values();
    private static final FieldPreset[] PRESETS = FieldPreset.values();
    private static final WicketType[] WICKETS = WicketType.values();
    private static final Extra[] EXTRAS = Extra.values();
    private static final Appeal.Status[] APPEALS = Appeal.Status.values();
    private static final Angle[] ANGLES = Angle.values();
    private static final Bounce[] BOUNCES = Bounce.values();
    private static final Variation.Kind[] VARIATIONS = Variation.Kind.values();
    private static final ShotKind[] SHOTS = ShotKind.values();
    private static final RetiredHurt.Injury[] INJURIES = RetiredHurt.Injury.values();
    private static final Fumble.Kind[] FUMBLES = Fumble.Kind.values();
    private static final RareCall[] RARE_CALLS = RareCall.values();

    /** Every enum that crosses by its ordinal, by what the port calls it. */
    private static final Map<String, Enum<?>[]> ENUMS = Map.ofEntries(Map.entry("PitchType", PITCH_TYPES),
            Map.entry("TimeOfYear", TimeOfYear.values()), Map.entry("Difficulty", Difficulty.values()),
            Map.entry("Sky", SKIES), Map.entry("Cause", CAUSES), Map.entry("End", ENDS),
            Map.entry("InningsStatus", STATUSES), Map.entry("BattingAggression", AGGRESSIONS),
            Map.entry("Roller", ROLLERS), Map.entry("Position", POSITIONS), Map.entry("FieldPreset", PRESETS),
            Map.entry("WicketType", WICKETS), Map.entry("Extra", EXTRAS), Map.entry("Appeal.Status", APPEALS),
            Map.entry("Angle", ANGLES), Map.entry("Bounce", BOUNCES), Map.entry("Variation.Kind", VARIATIONS),
            Map.entry("ShotKind", SHOTS), Map.entry("Injury", INJURIES), Map.entry("Fumble.Kind", FUMBLES),
            Map.entry("RareCall", RARE_CALLS));

    private static final Logger LOG = LoggerFactory.getLogger(NativeFixtureSimulator.class);
    private static final long FAILED = -1;
    private static final int NONE = -1;
    /**
     * At least how many numbers a setup is without its players, a player without their name, and a bowler's record
     * against a batter.
     */
    private static final int SETUP_FIELDS = 64;
    private static final int PLAYER_FIELDS = 48;
    private static final int HISTORY_FIELDS = 4;

    private final MethodHandle start;
    private final MethodHandle play;
    private final MethodHandle free;

    @Autowired
    public NativeFixtureSimulator(@Value("${subtletungsten.native-library}") String library) {
        this(Path.of(library));
        LOG.info("Fixtures are played by the native library {}", library);
    }

    public NativeFixtureSimulator(Path library) {
        NativeLibrary port = new NativeLibrary(library);
        start = port.function("st_fixture_new",
                FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG));
        play = port.function("st_fixture_play",
                FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
        free = port.function("st_fixture_free", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS));
        checkEnums(enumsOf(port));
    }

    private static String enumsOf(NativeLibrary port) {
        MethodHandle enums = port.function("st_fixture_enums",
                FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS));
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment length = arena.allocate(ValueLayout.JAVA_LONG);
            MemorySegment text = (MemorySegment) enums.invokeExact(length);
            if (MemorySegment.NULL.equals(text)) {
                throw new IllegalStateException("The native library doesn't know its own enums");
            }
            return new String(text.reinterpret(length.get(ValueLayout.JAVA_LONG, 0)).toArray(ValueLayout.JAVA_BYTE),
                    StandardCharsets.UTF_8);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException("The native library couldn't be called", e);
        }
    }

    /**
     * Checks that an ordinal means the same on both sides, as a value added to an enum, or moved in it, would otherwise
     * be read as another.
     *
     * @param port a line for each enum the port has, its name and then its values' in order
     */
    static void checkEnums(String port) {
        Map<String, List<String>> theirs = port.lines().map(line -> List.of(line.split(" ")))
                .collect(Collectors.toMap(List::getFirst, words -> words.subList(1, words.size())));
        Map<String, List<String>> ours = new HashMap<>();
        ENUMS.forEach((name, values) -> ours.put(name, Arrays.stream(values).map(Enum::name).toList()));
        if (!theirs.equals(ours)) {
            throw new IllegalStateException("The native library's enums are " + theirs + " and this engine's " + ours
                    + ": build it again from this branch");
        }
    }

    /**
     * @return the fixture, ready to be played, which its caller closes
     * @throws IllegalArgumentException if it's one the port can't play
     */
    Game start(FixtureSetup setup) {
        return new Game(setup);
    }

    /**
     * A fixture the port is playing. It's for one thread, and keeps the port's half until it's closed.
     */
    final class Game implements FixtureSimulator.Playing, AutoCloseable {
        private final FixtureSetup setup;
        private final Team home;
        private final Team away;
        private final SplittableRandom tieRandom;
        /** Everybody who may play, whose places in this are what the port calls them. */
        private final List<Player> cast;
        private final Set<Player> unfit = new HashSet<>();
        private final double[] fields;
        private MemorySegment game;

        private Game(FixtureSetup setup) {
            this.setup = setup;
            List<Team> formed = FixtureSimulator.formed(setup.home().team(), setup.away().team(), setup.seed());
            this.home = formed.getFirst();
            this.away = formed.getLast();
            this.tieRandom = FixtureSimulator.Splits.of(setup.seed()).tie();
            List<List<Player>> reserves = Stream.of(home, away).map(FixtureSimulator.reservesOf(setup)::of).toList();
            this.cast = Stream.concat(Stream.of(home.players(), away.players()), reserves.stream())
                    .flatMap(List::stream).toList();
            if (new HashSet<>(cast).size() < cast.size()) {
                // They'd be one player to the Java, which knows them by name alone
                throw new IllegalArgumentException("Two reserves share a name in fixture " + setup.fixture().id());
            }
            this.fields = fields(reserves);
            try (Arena arena = Arena.ofConfined()) {
                game = (MemorySegment) start.invokeExact(arena.allocateFrom(ValueLayout.JAVA_DOUBLE, fields),
                        (long) fields.length);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable e) {
                throw new IllegalStateException("The native engine couldn't be called", e);
            }
            if (MemorySegment.NULL.equals(game)) {
                throw new IllegalArgumentException("The native engine can't play fixture " + setup.fixture().id());
            }
        }

        @Override
        public Team home() {
            return home;
        }

        @Override
        public Team away() {
            return away;
        }

        @Override
        public Set<Player> unfit() {
            return unfit;
        }

        @Override
        public SplittableRandom tieRandom() {
            return tieRandom;
        }

        @Override
        public Match play() {
            if (game == null) {
                throw new IllegalStateException("Fixture " + setup.fixture().id() + " is over");
            }
            long[] row;
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment place = arena.allocate(ValueLayout.ADDRESS);
                long length = (long) play.invokeExact(game, place);
                if (length == FAILED) {
                    throw new IllegalStateException("The native engine couldn't play fixture " + setup.fixture().id());
                }
                // Copied, as the port's own goes when the fixture is played again or closed
                row = place.get(ValueLayout.ADDRESS, 0).reinterpret(length * Long.BYTES)
                        .toArray(ValueLayout.JAVA_LONG);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable e) {
                throw new IllegalStateException("The native engine couldn't be called", e);
            }
            return new Reader(this, row).match();
        }

        @Override
        public void close() {
            if (game == null) {
                return;
            }
            MemorySegment owned = game;
            game = null;
            try {
                free.invokeExact(owned);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable e) {
                throw new IllegalStateException("The native engine's fixture couldn't be freed", e);
            }
        }

        /**
         * @return the setup as it crossed
         */
        double[] fields() {
            return fields.clone();
        }

        private double[] fields(List<List<Player>> reserves) {
            NativeRow row = new NativeRow(MemorySegment.ofArray(new double[mostFields()]));
            write(row, reserves);
            return row.written();
        }

        /**
         * @return at least as many numbers as the setup takes, counting a name's as its UTF-16 units, which is how it's
         * written
         */
        private int mostFields() {
            long names = cast.stream().mapToLong(player -> player.name().length()).sum();
            long history = setup.history().byBatter().values().stream().mapToLong(Map::size).sum();
            return Math.toIntExact(SETUP_FIELDS + (long) PLAYER_FIELDS * cast.size() + names + HISTORY_FIELDS * history);
        }

        private void write(NativeRow row, List<List<Player>> reserves) {
            MatchFitness fitness = FixtureSimulator.fitnessOf(setup);
            Influences influences = setup.influences();
            putExactly(row, setup.fixture().id());
            row.put(FORMATS.indexOf(setup.matchType()));
            row.put(ClubIds.categoryOf(setup.fixture().entrants().getFirst()));
            row.put(setup.seed());
            row.put(influences.toss());
            row.put(influences.weather());
            row.put(influences.pitch());
            row.put(influences.followOn());
            row.put(setup.pitchLeaning().ordinal());
            row.put(setup.pitchRequest().asked().map(Enum::ordinal).orElse(NONE));
            Groundsperson groundsperson = setup.groundsperson();
            row.put(groundsperson == null ? NONE : groundsperson.skill());
            row.put(groundsperson == null ? NONE : groundsperson.specialism().map(Enum::ordinal).orElse(NONE));
            row.put(setup.groundkeeping().reliability());
            row.put(setup.time().ordinal());
            row.put(setup.dayNight());
            setup.ground().boundary().radiiM().forEach(row::put);
            row.put(setup.ground().homeTeamId().isPresent());
            row.put(setup.ground().homeTeamId().orElse(0));
            row.put(setup.injuries().enabled());
            row.put(fitness.knockRisk());
            write(row, setup.home(), home, reserves.getFirst());
            write(row, setup.away(), away, reserves.getLast());

            // As they carry it, since the port draws the match's form for itself
            Map<Player, Player> carrying = Stream.of(setup.home().team(), setup.away().team())
                    .flatMap(team -> team.players().stream()).collect(Collectors.toMap(p -> p, p -> p));
            // Reserves too, since one who comes on for a concussed batter may bowl, and be hurt doing it
            Map<String, Double> overRisk = new HashMap<>();
            Stream.of(setup.home().xi(), setup.away().xi(), setup.home().reserves(), setup.away().reserves())
                    .flatMap(List::stream)
                    .forEach(player -> overRisk.putIfAbsent(player.name(), setup.injuries().overRisk(player)));
            for (Player player : cast) {
                write(row, carrying.getOrDefault(player, player), overRisk.get(player.name()), fitness);
            }
            write(row, setup.history());
        }

        private void write(NativeRow row, FixtureSide side, Team team, List<Player> reserves) {
            putExactly(row, side.clubId());
            row.put(side.captaincy().ordinal());
            row.put(team.players().indexOf(team.wicketkeeper()));
            row.put(team.players().indexOf(team.captain()));
            row.put(team.players().size());
            row.put(reserves.size());
        }

        private void write(NativeRow row, Player player, double overRisk, MatchFitness fitness) {
            String name = player.name();
            row.put(player.battingAttributes());
            row.put(player.bowlingAttributes());
            row.put(player.bowlingAttributes().variation());
            FieldingAttributes fielding = player.fielding();
            row.put(fielding.fielding());
            row.put(fielding.keeping());
            row.put(fielding.speed());
            row.put(fielding.closeCatching());
            row.put(fielding.throwing());
            row.put(player.form());
            row.put(player.wicketkeeper());
            BattingPreference preference = player.preference();
            row.put(preference.none() ? NONE : switch (preference.role()) {
                case OPENER -> 0;
                case TOP_ORDER -> 1;
                case MIDDLE_ORDER -> 2;
                case LOWER_ORDER -> 3;
            });
            row.put(preference.strength());
            row.put(player.captaincy().management());
            row.put(player.captaincy().tactics());
            row.put(fitness.carried().getOrDefault(name, 0.0));
            row.put(overRisk);
            row.put(fitness.nerves().getOrDefault(name, 0.0));
            row.put(fitness.confidence().getOrDefault(name, 0.0));
            row.put(name.length());
            name.chars().forEach(row::put);
        }

        /**
         * Who of those here has got whom of them out. Nobody else's record is asked for.
         */
        private void write(NativeRow row, HeadToHead history) {
            Map<String, Integer> places = new HashMap<>();
            cast.forEach(player -> places.put(player.name(), places.size()));
            List<Runnable> known = new ArrayList<>();
            history.byBatter().forEach((batter, bowlers) -> bowlers.forEach((bowler, dismissals) -> {
                if (places.containsKey(batter) && places.containsKey(bowler)) {
                    known.add(() -> {
                        row.put(places.get(batter));
                        row.put(places.get(bowler));
                        row.put(dismissals.times());
                        row.put(dismissals.atStumps());
                    });
                }
            }));
            row.put(known.size());
            known.forEach(Runnable::run);
        }
    }

    /**
     * Puts an id that has to cross without losing any of it, which a double has room for unless it's enormous.
     */
    private static void putExactly(NativeRow row, long id) {
        if ((long) (double) id != id) {
            throw new IllegalArgumentException("The native engine can't be given an id of " + id);
        }
        row.put(id);
    }

    /**
     * Takes a match's numbers out of the longs {@code Pack} put them in, from the lowest bits up. One that wouldn't have
     * fitted in what was left of a long is in the next, as a double always is.
     */
    private static final class Unpack {
        private final long[] row;
        private int next;
        private long current;
        private int left;

        Unpack(long[] row) {
            this.row = row;
        }

        int take(int bits) {
            if (bits > left) {
                current = row[next++];
                left = Long.SIZE;
            }
            int value = (int) (current & (1L << bits) - 1);
            current >>>= bits;
            left -= bits;
            return value;
        }

        boolean flag() {
            return take(1) != 0;
        }

        int integer() {
            return take(Integer.SIZE);
        }

        double number() {
            left = 0;
            return Double.longBitsToDouble(row[next++]);
        }

        /**
         * @return one of {@code values}, or {@code null} for none
         */
        <T> T maybe(T[] values, int bits) {
            int place = take(bits);
            return place == 0 ? null : values[place - 1];
        }

        void checkAllRead() {
            if (next != row.length) {
                throw new IllegalStateException("The native engine's match is " + row.length + " longs and " + next
                        + " were read: build it again from this branch");
            }
        }
    }

    /**
     * Rebuilds the match the port played.
     */
    private static final class Reader {
        private final Game game;
        private final Unpack row;

        Reader(Game game, long[] row) {
            this.game = game;
            this.row = new Unpack(row);
        }

        Match match() {
            MatchWeather weather = weather();
            Match match = FixtureSimulator.matchOf(game.setup, game.home, game.away, weather, surface());
            if (row.flag()) {
                Toss.Coin landed = row.flag() ? Toss.Coin.HEADS : Toss.Coin.TAILS;
                match = match.withToss(new Toss(landed, side(row.flag()), side(row.flag())));
            }
            int inningses = row.take(3);
            for (int i = 0; i < inningses; i++) {
                match = match.withInnings(innings(match));
            }
            game.unfit.addAll(players());
            row.checkAllRead();
            return match;
        }

        private Team side(boolean home) {
            return home ? game.home : game.away;
        }

        private Player player() {
            return game.cast.get(row.take(8));
        }

        private Player maybePlayer() {
            int place = row.take(8);
            return place == 0 ? null : game.cast.get(place - 1);
        }

        private Set<Player> players() {
            Set<Player> players = new HashSet<>();
            int count = row.take(8);
            for (int i = 0; i < count; i++) {
                players.add(player());
            }
            return players;
        }

        private MatchWeather weather() {
            List<Weather.Sky> skies = new ArrayList<>();
            int days = row.take(8);
            for (int i = 0; i < days; i++) {
                skies.add(SKIES[row.take(2)]);
            }
            boolean dew = row.flag();
            List<Stoppage> stoppages = new ArrayList<>();
            int stops = row.take(16);
            for (int i = 0; i < stops; i++) {
                stoppages.add(new Stoppage(CAUSES[row.take(1)], row.integer(), row.integer()));
            }
            double badLight = row.number();
            List<Wind> winds = new ArrayList<>();
            int windy = row.take(8);
            for (int i = 0; i < windy; i++) {
                winds.add(new Wind(row.number(), row.integer()));
            }
            return new MatchWeather(skies, dew, stoppages, badLight, winds);
        }

        private PitchSurface surface() {
            PitchType type = PITCH_TYPES[row.take(2)];
            List<PitchFeature> features = new ArrayList<>();
            int count = row.take(8);
            for (int i = 0; i < count; i++) {
                int kind = row.take(2);
                End end = ENDS[row.take(1)];
                PitchArea area = new PitchArea(spot(), row.number(), row.number());
                features.add(switch (kind) {
                    case 0 -> new PitchFeature.Crack(end, area);
                    case 1 -> new PitchFeature.LowPatch(end, area);
                    default -> new PitchFeature.HighSpot(end, area);
                });
            }
            return new PitchSurface(type, features);
        }

        private PitchSpot spot() {
            return new PitchSpot(row.number(), row.number());
        }

        private Innings innings(Match before) {
            boolean homeBats = row.flag();
            Team batting = before.asItStands(side(homeBats));
            Team bowling = before.asItStands(side(!homeBats));
            InningsStatus status = STATUSES[row.take(2)];
            boolean declared = row.flag();
            boolean chasing = row.flag();
            int runsToWin = row.integer();
            int maxOvers = row.integer();
            Map<Player, BattingAggression> aggression = new HashMap<>();
            int told = row.take(8);
            for (int i = 0; i < told; i++) {
                BattingAggression approach = AGGRESSIONS[row.take(2)];
                if (approach != BattingAggression.NEUTRAL) {
                    aggression.put(game.cast.get(i), approach);
                }
            }
            Set<Player> unfit = players();
            List<Rolled> rollings = new ArrayList<>();
            int rolled = row.take(16);
            for (int i = 0; i < rolled; i++) {
                rollings.add(new Rolled(row.integer(), row.integer(), ROLLERS[row.take(2)]));
            }
            List<FieldChange> fields = new ArrayList<>();
            int changes = row.take(16);
            for (int i = 0; i < changes; i++) {
                fields.add(new FieldChange(row.integer(), field()));
            }
            List<Over> overs = new ArrayList<>();
            int bowled = row.take(16);
            for (int i = 0; i < bowled; i++) {
                overs.add(over());
            }
            return Innings.restore(bowling, batting, _ -> false, before.type(), new Innings.State(overs, null, status,
                            declared, chasing ? runsToWin : null, maxOvers, aggression, fields, Map.of(), unfit, null,
                            rollings))
                    .withSubstitutes(before.reservesLeft(bowling)).comingAfter(before);
        }

        private FieldSetting field() {
            int places = row.take(POSITIONS.length);
            List<Position> positions = new ArrayList<>(Field.SIZE);
            for (Position position : POSITIONS) {
                if ((places >> position.ordinal() & 1) != 0) {
                    positions.add(position);
                }
            }
            return new FieldSetting(new Field(positions), row.maybe(PRESETS, 4), row.flag());
        }

        private Over over() {
            Player bowler = player();
            Player nextStriker = maybePlayer();
            Player nextNonStriker = maybePlayer();
            int balls = row.take(8);
            ImmutableList.Builder<BallResult> results = ImmutableList.builderWithExpectedSize(balls);
            for (int i = 0; i < balls; i++) {
                results.add(ball());
            }
            return new Over(bowler, results.build(), nextStriker, nextNonStriker);
        }

        private BallResult ball() {
            int runs = row.take(8);
            boolean wicket = row.flag();
            WicketType wicketType = row.maybe(WICKETS, 4);
            Extra extra = row.maybe(EXTRAS, 3);
            RareCall rareCall = row.maybe(RARE_CALLS, 3);
            boolean nonStrikerOut = row.flag();
            Player batter = player();
            Player nonStriker = maybePlayer();
            Player fielder = maybePlayer();
            MissedChance missed = row.flag() ? new MissedChance(WICKETS[row.take(4)], player()) : null;
            Appeal appeal = row.flag() ? new Appeal(WICKETS[row.take(4)], maybePlayer(), row.flag(), row.flag(),
                    row.take(7), APPEALS[row.take(2)]) : null;
            RetiredHurt retired = row.flag() ? new RetiredHurt(INJURIES[row.take(2)], maybePlayer()) : null;
            Fumble fumble = row.flag() ? new Fumble(FUMBLES[row.take(1)], player(), row.take(4)) : null;
            Shot shot = row.flag() ? new Shot(row.take(9) - 180, row.take(16), row.flag(), row.maybe(POSITIONS, 5),
                    SHOTS[row.take(2)]) : null;
            Trajectory trajectory = row.flag() ? trajectory() : null;
            return new BallResult(runs, wicket, batter, wicketType, fielder, extra, nonStriker, nonStrikerOut, missed,
                    appeal, trajectory, shot, retired, fumble, rareCall);
        }

        private Trajectory trajectory() {
            Angle angle = ANGLES[row.take(2)];
            Bounce bounce = BOUNCES[row.take(2)];
            Variation variation = new Variation(VARIATIONS[row.take(3)], row.flag());
            return new Trajectory(angle, spot(), spot(), row.number(), row.number(), bounce, variation);
        }
    }
}
