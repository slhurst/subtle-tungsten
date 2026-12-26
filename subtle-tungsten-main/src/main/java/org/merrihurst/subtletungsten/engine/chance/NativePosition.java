package org.merrihurst.subtletungsten.engine.chance;

import org.merrihurst.subtletungsten.engine.NativeCast;
import org.merrihurst.subtletungsten.engine.ball.NativeRow;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Fumble;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.SuperOver;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.field.FieldChange;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.Rolled;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.NewBallCalls;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.lang.foreign.MemorySegment;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * A match where it stands, as the Rust port's whole engine is given one to play out ({@code ffi/positions.rs}, which
 * reads it in the same order, so the two change together): its players as a row of doubles, and everything else as a row
 * of longs with every ball packed into a few of them.
 */
final class NativePosition {

    /** The port's {@code MatchType::ALL}, and then the super over. */
    private static final List<MatchType> FORMATS = List.of(MatchType.TEST, MatchType.FOUR_DAY, MatchType.FIFTY_OVER,
            MatchType.TWENTY_OVER, MatchType.T10, MatchType.HUNDRED, MatchType.SUPER_OVER);
    /** What stands for a match of a set number of overs, which has no place among them. */
    private static final int SET_OVERS = 7;
    /** The most players there can be, as a place has to fit in a byte with one to spare for nobody. */
    private static final int MOST_PLAYERS = 254;

    private final Match match;
    private final List<Player> cast;
    private final Map<Player, Integer> places = new HashMap<>();
    private final Pack row = new Pack();

    private NativePosition(Match match) {
        this.match = match;
        this.cast = cast(match);
        cast.forEach(player -> places.put(player, places.size()));
        write();
    }

    /**
     * @return whether the port can play the match out: it has started and no two of its
     * players share a name, as they'd be one player to the Java, which knows them by name alone
     */
    static boolean crosses(Match match) {
        List<Player> cast = cast(match);
        return !match.inningses().isEmpty() && match.isSuperOver() == match.type().equals(MatchType.SUPER_OVER)
                && cast.size() <= MOST_PLAYERS && Set.copyOf(cast).size() == cast.size();
    }

    /**
     * @param match one that {@link #crosses}, which nothing changes meanwhile
     */
    static NativePosition of(Match match) {
        return new NativePosition(match);
    }

    private static List<Player> cast(Match match) {
        return Stream.of(match.playerTeam().players(), match.opposingTeam().players(),
                match.reserves().of(match.playerTeam()), match.reserves().of(match.opposingTeam()))
                .flatMap(List::stream).toList();
    }

    double[] players() {
        NativeRow players = new NativeRow(MemorySegment.ofArray(
                new double[1 + NativeCast.mostFields(cast, match.fitness().history())]));
        players.put(cast.size());
        // Nobody is hurt while a match is played out, so nobody's risk of it is sent
        cast.forEach(player -> NativeCast.write(players, player, 0, match.fitness()));
        NativeCast.write(players, cast, match.fitness().history());
        return players.written();
    }

    long[] row() {
        return row.written();
    }

    private void write() {
        row.number(match.id());
        int format = FORMATS.indexOf(match.type());
        row.put(format < 0 ? SET_OVERS : format, 3);
        if (format < 0) {
            row.integer(match.type().getMaxOvers());
        }
        row.put(match.category().ordinal(), 1);
        row.flag(match.dayNight());
        match.ground().boundary().radiiM().forEach(row::number);
        row.flag(match.ground().homeTeamId().isPresent());
        match.ground().homeTeamId().ifPresent(row::number);
        write(match.weather());
        write(match.surface());
        List<Team> sides = List.of(match.playerTeam(), match.opposingTeam());
        sides.forEach(this::write);
        sides.forEach(side -> players(match.reserves().of(side)));
        row.flag(match.isSuperOver());
        if (match.isSuperOver()) {
            sides.forEach(this::superOver);
        }
        many(match.inningses(), 3, this::write);
    }

    /**
     * Writes how many there are, in so many bits, and then each.
     */
    private <T> void many(Collection<T> all, int bits, Consumer<T> one) {
        row.put(all.size(), bits);
        all.forEach(one);
    }

    private void players(Collection<Player> players) {
        many(players, Byte.SIZE, this::player);
    }

    private void player(Player player) {
        row.put(places.get(player), Byte.SIZE);
    }

    private void maybe(Player player) {
        row.put(player == null ? 0 : places.get(player) + 1, Byte.SIZE);
    }

    private void maybe(Enum<?> value, int bits) {
        row.put(value == null ? 0 : value.ordinal() + 1, bits);
    }

    private void write(MatchWeather weather) {
        many(weather.skies(), 8, (Weather.Sky sky) -> row.put(sky.ordinal(), 2));
        row.flag(weather.dew());
        many(weather.stoppages(), 16, (Stoppage stoppage) -> {
            row.put(stoppage.cause().ordinal(), 1);
            row.integer(stoppage.from());
            row.integer(stoppage.overs());
        });
        row.number(weather.badLight());
        many(weather.winds(), 8, (Wind wind) -> {
            row.number(wind.mph());
            row.integer(wind.towards());
        });
    }

    private void write(PitchSurface surface) {
        row.put(surface.type().ordinal(), 2);
        many(surface.features(), 8, (PitchFeature feature) -> {
            row.put(switch (feature) {
                case PitchFeature.Crack _ -> 0;
                case PitchFeature.LowPatch _ -> 1;
                case PitchFeature.HighSpot _ -> 2;
            }, 2);
            row.put(feature.end().ordinal(), 1);
            write(feature.area().centre());
            row.number(feature.area().lengthM());
            row.number(feature.area().widthCm());
        });
    }

    private void write(PitchSpot spot) {
        row.number(spot.fromStumpsM());
        row.number(spot.lineCm());
    }

    private void write(Team team) {
        row.number(team.id());
        players(team.players());
        maybe(team.wicketkeeper());
        maybe(team.captain());
    }

    private void superOver(Team team) {
        SuperOver.Side side = match.superOver().side(team);
        players(match.battingSide(team).players().subList(0, SuperOver.BATTERS));
        players(team.players().stream().filter(player -> side.hurt().contains(player.name())).toList());
        players(cast.stream().filter(player -> side.haveBowled().contains(player.name())).toList());
    }

    private void write(Innings innings) {
        write(innings.getBowlingTeam());
        write(innings.getStartingTeam());
        players(innings.getSubstitutes());
        row.put(innings.getStatus().ordinal(), 2);
        row.flag(innings.isDeclared());
        row.flag(innings.getRunsToWin() != null);
        if (innings.getRunsToWin() != null) {
            row.integer(innings.getRunsToWin());
        }
        row.integer(innings.getMaxOvers());
        many(cast, 8, player -> row.put(innings.getAggression(player).ordinal(), 2));
        // In the order of the cast, as a set's own differs from one run of the app to the next
        players(cast.stream().filter(innings.getUnfit()::contains).toList());
        row.flag(match.isSuperOver());
        players(innings.getBowlingTeam().players().stream().filter(innings::isBarred).toList());
        row.integer(innings.getOpeningPenalties());
        row.flag(innings.areFieldersYetToBat());
        row.flag(innings.isRollable());
        if (innings.isRollable()) {
            many(innings.getRollings(), 16, (Rolled rolled) -> {
                row.integer(rolled.over());
                row.integer(rolled.elapsed());
                row.put(rolled.roller().ordinal(), 2);
            });
        }
        NewBallCalls calls = innings.getNewBallCalls();
        row.flag(calls != null);
        if (calls != null) {
            many(calls.takenAfter(), 16, row::integer);
            row.integer(calls.through());
        }
        // Only the field as it's set now makes any difference to what's still to be bowled
        List<FieldChange> fields = innings.getFieldChanges();
        many(fields.subList(Math.max(0, fields.size() - 1), fields.size()), 16, (FieldChange change) -> {
            row.integer(change.ball());
            write(change.setting());
        });
        many(innings.getOvers(), 16, (Over over) -> {
            player(over.bowler());
            maybe(over.nextOverStriker());
            maybe(over.nextOverNonStriker());
            many(over.ballResults(), 8, this::write);
        });
        PartOver part = innings.getPartOver();
        row.flag(part != null);
        if (part != null) {
            player(part.bowler());
            maybe(part.striker());
            maybe(part.nonStriker());
            many(part.balls(), 8, this::write);
        }
    }

    private void write(FieldSetting setting) {
        long places = 0;
        for (Position position : setting.field().positions()) {
            places |= 1L << position.ordinal();
        }
        row.put(places, 30);
        maybe(setting.preset(), 4);
        row.flag(setting.adjusted());
    }

    private void write(BallResult ball) {
        row.put(ball.runs(), 8);
        row.flag(ball.wicket());
        maybe(ball.wicketType(), 4);
        maybe(ball.extra(), 3);
        maybe(ball.rareCall(), 3);
        row.flag(ball.nonStrikerOut());
        player(ball.batter());
        maybe(ball.nonStriker());
        maybe(ball.fielder());
        MissedChance missed = ball.missed();
        row.flag(missed != null);
        if (missed != null) {
            row.put(missed.type().ordinal(), 4);
            player(missed.fielder());
        }
        Appeal appeal = ball.appeal();
        row.flag(appeal != null);
        if (appeal != null) {
            row.put(appeal.type().ordinal(), 4);
            maybe(appeal.fielder());
            row.flag(appeal.givenOut());
            row.flag(appeal.out());
            row.put(appeal.doubt(), 7);
            row.put(appeal.status().ordinal(), 2);
        }
        RetiredHurt retired = ball.retired();
        row.flag(retired != null);
        if (retired != null) {
            row.put(retired.injury().ordinal(), 2);
            maybe(retired.replacement());
        }
        Fumble fumble = ball.fumble();
        row.flag(fumble != null);
        if (fumble != null) {
            row.put(fumble.kind().ordinal(), 1);
            player(fumble.fielder());
            row.put(fumble.runs(), 4);
        }
        Shot shot = ball.shot();
        row.flag(shot != null);
        if (shot != null) {
            row.put(shot.angle() + 180L, 9);
            row.put(shot.reach(), 16);
            row.flag(shot.aerial());
            maybe(shot.fielder(), 5);
            row.put(shot.kind().ordinal(), 2);
        }
        Trajectory trajectory = ball.trajectory();
        row.flag(trajectory != null);
        if (trajectory != null) {
            row.put(trajectory.angle().ordinal(), 2);
            row.put(trajectory.bounce().ordinal(), 2);
            row.put(trajectory.variation().kind().ordinal(), 3);
            row.flag(trajectory.variation().picked());
            write(trajectory.target());
            write(trajectory.landed());
            row.number(trajectory.swingCm());
            row.number(trajectory.deviationCm());
        }
    }

    /**
     * Numbers packed into longs, from the lowest bits up. One that doesn't fit in what's left of a long starts the next,
     * as a double, or a whole long, always does.
     */
    private static final class Pack {
        private long[] row = new long[1024];
        private int length;
        private int left;

        void put(long value, int bits) {
            if (value >>> bits != 0) {
                throw new IllegalArgumentException(value + " takes more than " + bits + " bits");
            }
            if (bits > left) {
                add(0);
                left = Long.SIZE;
            }
            row[length - 1] |= value << (Long.SIZE - left);
            left -= bits;
        }

        void flag(boolean flag) {
            put(flag ? 1 : 0, 1);
        }

        void integer(int value) {
            put(Integer.toUnsignedLong(value), Integer.SIZE);
        }

        void number(long value) {
            add(value);
            left = 0;
        }

        void number(double value) {
            number(Double.doubleToRawLongBits(value));
        }

        private void add(long value) {
            if (length == row.length) {
                row = Arrays.copyOf(row, 2 * length);
            }
            row[length++] = value;
        }

        long[] written() {
            return Arrays.copyOf(row, length);
        }
    }
}
