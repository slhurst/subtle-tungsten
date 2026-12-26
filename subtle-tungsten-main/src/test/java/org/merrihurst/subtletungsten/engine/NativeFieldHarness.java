package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.FieldRestrictions;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.SplittableRandom;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Writes what this engine makes of fields, for the Rust port's {@code full::fields} to check itself against
 * ({@code subtle-tungsten-native/tests/full_fields.rs}). Run it with the directory to write to, which is
 * {@code subtle-tungsten-native/tests/golden/full}. Enums are written as their ordinals.
 */
public final class NativeFieldHarness {

    private static final List<MatchType> TYPES = Stream.concat(Stream.of(MatchType.values()),
            Stream.of(MatchType.SUPER_OVER)).toList();

    private NativeFieldHarness() {
    }

    public static void main(String[] args) throws IOException {
        Path directory = Files.createDirectories(Path.of(args[0]));
        Files.writeString(directory.resolve("fields_presets.txt"), presets());
        Files.writeString(directory.resolve("fields_random.txt"), random());
    }

    /** Every position, then every preset for each phase and style, as sides of each size set it. */
    private static String presets() {
        StringBuilder out = new StringBuilder("# P angle depth zone, by position\n");
        for (Position position : Position.values()) {
            out.append("P ").append(position.angle()).append(' ').append(position.depth().ordinal()).append(' ')
                    .append(position.zone().ordinal()).append('\n');
        }
        out.append("# F preset phase style fielders, whether it suits each format, the positions\n");
        for (FieldPreset preset : FieldPreset.values()) {
            for (InningsPhase phase : InningsPhase.values()) {
                for (BowlingStyle style : BowlingStyle.values()) {
                    for (int fielders = Field.FEWEST; fielders <= Field.SIZE; fielders++) {
                        String suits = TYPES.stream().map(type -> preset.suits(type, phase, style) ? "1" : "0")
                                .collect(Collectors.joining());
                        out.append("F ").append(preset.ordinal()).append(' ').append(phase.ordinal()).append(' ')
                                .append(style.ordinal()).append(' ').append(fielders).append(' ').append(suits)
                                .append(' ').append(positions(preset.field(phase, style).thinnedTo(fielders)))
                                .append('\n');
                    }
                }
            }
        }
        return out.toString();
    }

    /**
     * Fields nobody would set: whether each format's phases allow them, on time and behind the rate, what they thin
     * to, which presets they'd count as adjusted from, and one fielder moved.
     */
    private static String random() {
        SplittableRandom random = new SplittableRandom(5);
        StringBuilder out = new StringBuilder("# positions legal thinned adjusted from to moved\n");
        for (int i = 0; i < 1500; i++) {
            List<Position> shuffled = new ArrayList<>(List.of(Position.values()));
            Collections.shuffle(shuffled, random);
            int size = Field.FEWEST + random.nextInt(Field.SIZE - Field.FEWEST + 1);
            Field field = new Field(shuffled.subList(0, size));
            if (i % 3 == 0) {
                // One a preset gives, or nearly, as those are the ones worth telling from adjusted ones
                field = FieldPreset.values()[random.nextInt(FieldPreset.values().length)]
                        .field(InningsPhase.values()[random.nextInt(4)], BowlingStyle.values()[random.nextInt(6)])
                        .thinnedTo(size);
            }
            StringBuilder legal = new StringBuilder();
            for (MatchType type : TYPES) {
                for (InningsPhase phase : InningsPhase.values()) {
                    for (boolean behind : new boolean[]{false, true}) {
                        legal.append(FieldRestrictions.check(field, type, phase, behind).isEmpty() ? '1' : '0');
                    }
                }
            }
            Field set = field;
            String adjusted = Stream.of(FieldPreset.values())
                    .map(preset -> new FieldSetting(set, preset).adjusted() ? "1" : "0").collect(Collectors.joining());
            Position from = field.positions().get(random.nextInt(field.positions().size()));
            Position to = shuffled.stream().filter(position -> !set.has(position)).findFirst().orElseThrow();
            out.append(positions(field)).append(' ').append(legal).append(' ')
                    .append(positions(field.thinnedTo(6))).append(' ').append(adjusted).append(' ')
                    .append(from.ordinal()).append(' ').append(to.ordinal()).append(' ')
                    .append(positions(field.move(from, to))).append('\n');
        }
        return out.toString();
    }

    static String positions(Field field) {
        return field.positions().stream().map(position -> String.valueOf(position.ordinal()))
                .collect(Collectors.joining(","));
    }
}
