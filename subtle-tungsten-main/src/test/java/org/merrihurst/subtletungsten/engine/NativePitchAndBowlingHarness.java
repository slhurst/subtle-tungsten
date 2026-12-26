package org.merrihurst.subtletungsten.engine;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.engine.ball.Breeze;
import org.merrihurst.subtletungsten.engine.ball.FieldEffect;
import org.merrihurst.subtletungsten.engine.ball.SetUp;
import org.merrihurst.subtletungsten.engine.mind.RecentBalls;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.PlayingLight;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.Groundsperson;
import org.merrihurst.subtletungsten.model.pitch.Length;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchRequest;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.pitch.Rolled;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.pitch.RollerEffect;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.pitch.WideLines;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingDetail;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.function.IntFunction;

/**
 * Writes what this engine makes of the weather, the pitch and the bowling, for the Rust port's modules to check
 * themselves against ({@code subtle-tungsten-native/tests/full_bowling.rs}). Run it with the directory to write to,
 * which is {@code subtle-tungsten-native/tests/golden/full}.
 * <p>
 * A case is drawn from a generator seeded with its number, and only what the engine makes of it is written, a line
 * each: the Rust test draws the same case from the same seed. So a change to how a case is drawn is a change to both.
 * Doubles are written as their bits in hex, and enums as their ordinals.
 */
public final class NativePitchAndBowlingHarness {
    static final List<MatchType> TYPES = List.of(MatchType.values());

    private NativePitchAndBowlingHarness() {
    }

    public static void main(String[] args) throws IOException {
        Path directory = Files.createDirectories(Path.of(args[0]));
        write(directory, "climate_weather.txt", 1500, NativePitchAndBowlingHarness::weather);
        write(directory, "climate_months.txt", TimeOfYear.values().length, NativePitchAndBowlingHarness::month);
        write(directory, "climate_wind.txt", 360, NativePitchAndBowlingHarness::wind);
        write(directory, "climate_cosines.txt", 3601, i -> hex(Math.cos(Math.toRadians((i - 1800) / 2.0))));
        write(directory, "surface_prepared.txt", 700, NativePitchAndBowlingHarness::prepared);
        write(directory, "surface_in_play.txt", 700, NativePitchAndBowlingHarness::inPlay);
        write(directory, "bowling_lengths.txt", 76, NativePitchAndBowlingHarness::lengths);
        write(directory, "bowling_balls.txt", 1000, NativePitchAndBowlingHarness::ball);
    }

    static void write(Path directory, String name, int cases, IntFunction<String> line) throws IOException {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < cases; i++) {
            out.append(line.apply(i).strip()).append('\n');
        }
        Files.writeString(directory.resolve(name), out);
    }

    static String hex(double... values) {
        StringBuilder out = new StringBuilder();
        for (double value : values) {
            out.append(Long.toHexString(Double.doubleToRawLongBits(value))).append(' ');
        }
        return out.toString();
    }

    private static Groundkeeping keeping(SplittableRandom random) {
        return random.nextInt(3) == 0 ? Groundkeeping.STANDARD : Groundkeeping.of(random.nextDouble() * 2.4 - 0.2);
    }

    private static String weather(int seed) {
        SplittableRandom random = new SplittableRandom(seed);
        MatchType type = TYPES.get(random.nextInt(TYPES.size()));
        TimeOfYear time = TimeOfYear.values()[random.nextInt(7)];
        Groundkeeping keeping = keeping(random);
        SplittableRandom draws = random.split();
        RainForecast rain = new RainForecast();
        MatchWeather weather = keeping.weather(rain.addInPlay(rain.addTo(WeatherForecast.draw(type, time, draws), type,
                time, draws), type, draws)).withWinds(WindForecast.forAttempt(type, random.nextLong(), random.nextInt(3)));
        StringBuilder out = new StringBuilder();
        weather.skies().forEach(sky -> out.append(sky.ordinal()));
        out.append(weather.dew() ? " 1 " : " 0 ").append(hex(weather.badLight()));
        for (Stoppage stoppage : weather.stoppages()) {
            out.append(stoppage.cause().ordinal()).append(':').append(stoppage.from()).append(':')
                    .append(stoppage.overs()).append(' ');
        }
        for (Wind wind : weather.winds()) {
            out.append(wind.mph()).append('@').append(wind.towards()).append(' ');
        }
        double loss = RainForecast.expectedLoss(weather.skyOn(1), 90 + random.nextInt(9), weather.badLight());
        return out + hex(loss) + draws.nextLong();
    }

    private static String month(int ordinal) {
        TimeOfYear time = TimeOfYear.values()[ordinal];
        StringBuilder out = new StringBuilder(hex(time.clear(), time.overcast(), time.dewFactor(),
                time.badLightFactor(), time.badLightCost(), time.seamLean()));
        for (PitchType type : PitchType.values()) {
            out.append(hex(time.chance(type), time.shift(type)));
        }
        return out.toString() + time.mostLostToLight();
    }

    private static String wind(int towards) {
        Wind wind = new Wind(1 + towards % 28, towards);
        Breeze a = Breeze.of(wind, End.A);
        Breeze b = Breeze.of(wind, End.B);
        return hex(a.behind(), a.across(), b.behind(), b.across());
    }

    private static PitchSurface prepare(SplittableRandom random, SplittableRandom draws, StringBuilder chance) {
        PitchType[] types = PitchType.values();
        PitchType leaning = types[random.nextInt(4)];
        PitchType asked = random.nextInt(3) == 0 ? null : types[random.nextInt(4)];
        PitchType specialism = random.nextBoolean() ? null : types[random.nextInt(4)];
        Groundsperson groundsperson = new Groundsperson(1, "Them", 50, 1 + random.nextInt(100),
                Optional.ofNullable(specialism), null);
        boolean employed = random.nextInt(4) != 0;
        Groundkeeping keeping = keeping(random);
        TimeOfYear time = TimeOfYear.values()[random.nextInt(7)];
        if (random.nextInt(10) == 0) {
            return PitchPreparation.draw(draws);
        }
        chance.append(hex(PitchPreparation.chance(leaning, asked == null ? leaning : asked, groundsperson, time)));
        return PitchPreparation.draw(leaning, PitchRequest.of(asked), employed ? groundsperson : null, keeping, time,
                draws);
    }

    private static String prepared(int seed) {
        SplittableRandom random = new SplittableRandom(seed);
        SplittableRandom draws = random.split();
        StringBuilder out = new StringBuilder();
        PitchSurface surface = prepare(random, draws, out);
        out.append(surface.type().ordinal()).append(' ');
        for (PitchFeature feature : surface.features()) {
            int kind = switch (feature) {
                case PitchFeature.Crack _ -> 0;
                case PitchFeature.LowPatch _ -> 1;
                case PitchFeature.HighSpot _ -> 2;
            };
            PitchArea area = feature.area();
            out.append(kind).append(' ').append(feature.end().ordinal()).append(' ')
                    .append(hex(area.centre().fromStumpsM(), area.centre().lineCm(), area.lengthM(), area.widthCm()));
        }
        return out.toString() + draws.nextLong();
    }

    /** Rough by random bowlers, on a pitch random rollers have been over. */
    private static PitchInPlay pitch(SplittableRandom random) {
        PitchSurface surface = prepare(random, random.split(), new StringBuilder());
        Footmarks.Wear wear = new Footmarks.Wear();
        int balls = random.nextInt(4) == 0 ? 0 : random.nextInt(900);
        for (int i = 0; i < balls; i++) {
            wear.add(End.values()[random.nextInt(2)], BowlingArm.values()[random.nextInt(2)],
                    Angle.values()[random.nextInt(4)], 40 + random.nextInt(60));
        }
        double progress = random.nextDouble() * 1.2 - 0.1;
        int days = 1 + random.nextInt(5);
        int elapsed = random.nextInt(450);
        List<Rolled> rollings = new ArrayList<>();
        for (int i = random.nextInt(4); i > 0; i--) {
            rollings.add(new Rolled(0, Math.max(0, elapsed - random.nextInt(i * 25)), Roller.values()[random.nextInt(3)]));
        }
        List<PitchFeature> learnt = surface.features().stream()
                .filter(f -> !(f instanceof PitchFeature.Crack) && random.nextBoolean()).toList();
        PitchInPlay pitch = new PitchInPlay(surface, wear.footmarks(), progress, days, learnt,
                RollerEffect.of(rollings, surface, elapsed, 450));
        return random.nextInt(4) == 0 ? pitch.knowingEveryPatch() : pitch;
    }

    private static String pitch(PitchAttributes pitch) {
        return pitch.seamMovement() + "/" + pitch.unevenBounce() + "/" + pitch.spin() + " ";
    }

    private static String effect(RollerEffect effect) {
        return effect.latest().ordinal() + " " + hex(effect.flattening(), effect.moisture(), effect.breakUp());
    }

    private static String inPlay(int seed) {
        SplittableRandom random = new SplittableRandom(seed);
        PitchInPlay pitch = pitch(random);
        StringBuilder out = new StringBuilder(pitch(pitch.overall())).append(effect(pitch.rolled()))
                .append(effect(RollerEffect.expected(Roller.values()[random.nextInt(3)], pitch.surface().visible(),
                        pitch.progress())));
        for (Footmarks.Rough rough : pitch.footmarks().patches()) {
            out.append(hex(rough.depth()));
        }
        for (End end : End.values()) {
            out.append(pitch.patchesAt(end).size()).append(pitch.roughAt(end).size()).append(pitch.cracksAt(end).size())
                    .append(' ');
        }
        for (int i = 0; i < 8; i++) {
            End end = End.values()[random.nextInt(2)];
            PitchSpot spot = spot(random, pitch, end);
            out.append(pitch(pitch.at(end, spot))).append(pitch.bounceBiasAt(end, spot).ordinal()).append(' ');
        }
        return out.toString();
    }

    /** Half the time near a feature or the rough, as few spots chosen anywhere are. */
    private static PitchSpot spot(SplittableRandom random, PitchInPlay pitch, End end) {
        List<PitchArea> areas = new ArrayList<>(pitch.surface().features().stream().map(PitchFeature::area).toList());
        pitch.footmarks().patches().forEach(r -> areas.add(new PitchArea(r.centre(), 3, 50)));
        if (areas.isEmpty() || random.nextBoolean()) {
            return new PitchSpot(random.nextDouble() * 13 - 1, random.nextDouble() * 160 - 80);
        }
        PitchArea area = areas.get(random.nextInt(areas.size()));
        return area.centre().plus((random.nextDouble() - 0.5) * 1.2 * area.lengthM(),
                (random.nextDouble() - 0.5) * 1.2 * area.widthCm());
    }

    private static String lengths(int slowest) {
        int speed = slowest + 30;
        StringBuilder out = new StringBuilder();
        for (Length length : Length.values()) {
            out.append(hex(length.middleM(speed), length.halfWidthM(speed), length.upToM(speed)));
        }
        return out.toString();
    }

    private static int rating(SplittableRandom random) {
        return random.nextInt(101);
    }

    static Player player(SplittableRandom random, String name) {
        BattingAttributes batting = new BattingAttributes(random.nextInt(4) == 0 ? random.nextInt(50) : rating(random),
                rating(random), rating(random), rating(random), rating(random),
                BattingHand.values()[random.nextInt(2)], rating(random), rating(random), rating(random), rating(random));
        BowlingStyle style = BowlingStyle.values()[random.nextInt(6)];
        int overall = rating(random);
        boolean rated = random.nextInt(5) != 0;
        BowlingAttributes bowling = new BowlingAttributes(overall, BowlingArm.values()[random.nextInt(2)], style,
                Math.clamp(style.typicalSpeedInMph() - 20 + random.nextInt(30), 30, 105),
                rated ? rating(random) : overall, rated ? rating(random) : overall, rating(random), rating(random),
                new BowlingDetail(gap(random), gap(random), gap(random), gap(random), gap(random), gap(random)));
        return new Player(name, batting, bowling, false, random.nextInt(31) - 15);
    }

    private static int gap(SplittableRandom random) {
        return random.nextInt(3) == 0 ? 0 : random.nextInt(61) - 30;
    }

    static Field field(SplittableRandom random, InningsPhase phase, BowlingStyle style) {
        if (random.nextBoolean()) {
            return FieldPreset.values()[random.nextInt(FieldPreset.values().length)].field(phase, style);
        }
        List<Position> positions = new ArrayList<>();
        int size = Field.FEWEST + random.nextInt(4);
        // Most of them from one end of the positions, so that some fields are packed on a side
        while (positions.size() < size) {
            Position position = Position.values()[random.nextInt(30)];
            if (!positions.contains(position) && (position.isLegSide() || random.nextInt(3) != 0)) {
                positions.add(position);
            }
        }
        return new Field(positions);
    }

    private static List<PitchSpot> aims(SplittableRandom random, Player bowler, Player batter) {
        List<PitchSpot> aims = new ArrayList<>();
        double good = Length.GOOD.middleM(bowler.bowlingAttributes().speedInMph());
        for (int i = random.nextInt(4); i > 0; i--) {
            aims.add(PitchSpot.forBatter(random.nextInt(6) == 0 ? 11 : good, random.nextInt(5) == 0 ? 0 : 26.43,
                    batter.battingAttributes().hand()));
        }
        return aims;
    }

    private static BowlingSituation situation(SplittableRandom random, PitchInPlay pitch, End towards) {
        Player bowler = player(random, "Bowler");
        Player batter = player(random, "Batter");
        MatchType type = TYPES.get(random.nextInt(TYPES.size()));
        InningsPhase phase = type.isMultiDay() ? InningsPhase.NONE : InningsPhase.values()[random.nextInt(3)];
        Wind wind = random.nextInt(3) == 0 ? Wind.CALM : new Wind(random.nextInt(29), random.nextInt(360));
        Weather weather = new Weather(Weather.Sky.values()[random.nextInt(3)], random.nextInt(4) == 0,
                PlayingLight.values()[random.nextInt(4)], wind);
        FieldEffect field = random.nextInt(4) == 0 ? FieldEffect.STANDARD
                : FieldEffect.of(field(random, phase, bowler.bowlingAttributes().style()));
        RecentBalls recent = RecentBalls.NONE;
        List<Variation.Kind> repertoire = Variation.repertoire(bowler.bowlingAttributes());
        for (int i = random.nextInt(8); i > 0; i--) {
            recent = recent.after(repertoire.isEmpty() || random.nextInt(3) != 0 ? Variation.Kind.STOCK
                    : repertoire.get(random.nextInt(repertoire.size())));
        }
        int times = random.nextInt(4);
        return new BowlingSituation(bowler, batter, phase, random.nextInt(90), random.nextDouble() * 30 - 5, weather,
                pitch.roughAt(towards), pitch.cracksAt(towards), pitch.patchesAt(towards), field, WideLines.of(type),
                Category.values()[random.nextInt(2)], aims(random, bowler, batter), random.nextInt(3),
                new Dismissals(times, random.nextInt(times + 1)),
                new Variety(type.tempo(), recent, random.nextDouble()), Breeze.of(wind, towards));
    }

    /** An over's worth of balls in one situation, all but the first with the whim the variations draw. */
    private static String ball(int seed) {
        SplittableRandom random = new SplittableRandom(seed);
        PitchInPlay pitch = pitch(random);
        End towards = End.values()[random.nextInt(2)];
        BowlingSituation situation = situation(random, pitch, towards);
        Player bowler = situation.bowler();
        BowlingAttributes bowling = bowler.bowlingAttributes();
        BattingAttributes batting = situation.batter().battingAttributes();
        PlayingLight light = situation.weather().light();
        Breeze breeze = situation.breeze();
        StringBuilder out = new StringBuilder(hex(breeze.rating(bowling, situation.ballAge(), light),
                breeze.endPreference(bowling, situation.ballAge(), light), breeze.effort(bowling.style())));
        TrajectoryModel.Surface surface = new TrajectoryModel.Surface() {
            @Override
            public PitchAttributes at(PitchSpot spot) {
                return pitch.at(towards, spot);
            }

            @Override
            public Bounce bounceBias(PitchSpot spot) {
                return pitch.bounceBiasAt(towards, spot);
            }
        };
        long deliveringSeed = random.nextLong();
        SplittableRandom draws = new SplittableRandom(deliveringSeed);
        Delivering delivering = Delivering.seeded(draws);
        long matchSeed = random.nextLong();
        Variations variations = Variations.forMatch(matchSeed);
        int faced = random.nextInt(45);
        for (int i = 0; i < 2; i++) {
            if (i > 0) {
                double whim = variations.whim(bowler);
                situation = situation.withAimedAt(List.of()).withVariety(new Variety(situation.variety().tempo(),
                        situation.variety().recent(), whim / 3));
            }
            BowlingPlan plan = TargetChooser.choose(situation);
            SetUp setUp = SetUpReader.read(plan.setUp(), batting, faced, bowling);
            double chance = plan.variation() == Variation.Kind.STOCK ? 0
                    : VariationReader.chance(plan.variation(), batting, faced, bowling, situation.variety().recent());
            Trajectory ball = delivering.bowl(situation, plan, surface)
                    .withVariation(variations.faced(plan.variation(), chance));
            out.append(plan.setUp().ordinal()).append(plan.variation().ordinal()).append(ball.angle().ordinal())
                    .append(ball.bounce().ordinal()).append(ball.variation().picked() ? 1 : 0).append(' ')
                    .append(hex(setUp.readChance(), chance, ball.target().fromStumpsM(), ball.target().lineCm(),
                            ball.landed().fromStumpsM(), ball.landed().lineCm(), ball.swingCm(), ball.deviationCm()));
        }
        // One more whim shows that the variations' generator, which can't be reached, is left where it should be
        return out + hex(variations.whim(bowler)) + draws.nextLong();
    }
}
