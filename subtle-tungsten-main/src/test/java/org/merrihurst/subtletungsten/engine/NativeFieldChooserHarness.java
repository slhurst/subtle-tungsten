package org.merrihurst.subtletungsten.engine;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.SplittableRandom;

/**
 * Writes the fields this engine's computer captain sets in made-up innings, and what a batter makes of made-up ones,
 * for the Rust port's {@code full::fields} to check itself against
 * ({@code subtle-tungsten-native/tests/full_field_chooser.rs}). Run it with the directory to write to, which is
 * {@code subtle-tungsten-native/tests/golden/full}.
 */
public final class NativeFieldChooserHarness {

    static final int BATCHES = 3000;
    static final int STAGES = 20;

    private NativeFieldChooserHarness() {
    }

    public static void main(String[] args) throws IOException {
        StringBuilder out = new StringBuilder("# For each innings: hashes of the fields chosen, of the standard ones"
                + " and of the readings, then the presets chosen\n");
        for (int batch = 0; batch < BATCHES; batch++) {
            out.append(batch(batch)).append('\n');
        }
        Files.writeString(Files.createDirectories(Path.of(args[0])).resolve("field_chooser.txt"), out);
    }

    private static String batch(int batch) {
        SplittableRandom random = new SplittableRandom(batch);
        Team batting = NativeFuzz.team(0, random);
        Team bowling = NativeFuzz.team(batting.players().size(), random);
        MatchType type = NativeFuzz.TYPES.get(random.nextInt(NativeFuzz.TYPES.size()));
        NativeFuzz.Situation situation = NativeFuzz.innings(batting, bowling, type, random);
        Innings innings = situation.innings();
        PartOver current = situation.current();
        NativeFuzz.Hash chosen = new NativeFuzz.Hash();
        NativeFuzz.Hash standard = new NativeFuzz.Hash();
        NativeFuzz.Hash readings = new NativeFuzz.Hash();
        StringBuilder presets = new StringBuilder();
        for (int i = 0; i < STAGES; i++) {
            innings.setAggression(current.striker(), NativeFuzz.any(BattingAggression.values(), random));
            innings.setRunsToWin(random.nextBoolean() ? null
                    : innings.getRuns() + 1 + random.nextInt(random.nextBoolean() ? 20 : 300));
            double progress = random.nextDouble();
            boolean firstSession = random.nextBoolean();
            MatchStage stage = new MatchStage(progress, firstSession).withMatchType(type)
                    .withWeather(NativeFuzz.weather(random)).withFootmarks(NativeFuzz.footmarks(random))
                    .withBoundary(NativeFuzz.boundary(random))
                    .withCategory(NativeFuzz.any(Category.values(), random));
            FieldSetting setting = FieldChooser.choose(innings, current, stage, random.nextInt(90));
            add(setting, chosen);
            presets.append(setting.preset().ordinal());
            add(FieldChooser.standard(innings, current, stage), standard);

            Field field = NativeFuzz.field(6 + random.nextInt(4), random);
            Field usual = FieldPreset.STANDARD.field(NativeFuzz.any(InningsPhase.values(), random),
                    NativeFuzz.any(BowlingStyle.values(), random));
            BattingAggression instruction = NativeFuzz.any(BattingAggression.values(), random);
            int faced = random.nextInt(100);
            Player batter = NativeFuzz.any(batting.players().toArray(Player[]::new), random);
            readings.add(FieldReader.read(field, usual, type, instruction, faced, batter.battingAttributes(),
                    60 + random.nextInt(40)).ordinal());
        }
        return chosen + " " + standard + " " + readings + " " + presets;
    }

    private static void add(FieldSetting setting, NativeFuzz.Hash hash) {
        for (Position position : setting.field().positions()) {
            hash.add(position.ordinal());
        }
        hash.add(setting.preset().ordinal()).add(setting.adjusted() ? 1 : 0);
    }
}
