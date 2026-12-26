package org.merrihurst.subtletungsten.engine;

import org.merrihurst.career.model.Difficulty;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Fumble;
import org.merrihurst.subtletungsten.model.RareCall;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The enums whose values cross to the Rust port, and back, by their ordinals.
 */
public final class NativeEnums {

    /** By what the port calls each. */
    private static final Map<String, Enum<?>[]> ENUMS = Map.ofEntries(
            Map.entry("PitchType", PitchType.values()),
            Map.entry("TimeOfYear", TimeOfYear.values()),
            Map.entry("Difficulty", Difficulty.values()),
            Map.entry("Sky", Weather.Sky.values()),
            Map.entry("Cause", Stoppage.Cause.values()),
            Map.entry("End", End.values()),
            Map.entry("InningsStatus", InningsStatus.values()),
            Map.entry("BattingAggression", BattingAggression.values()),
            Map.entry("Roller", Roller.values()),
            Map.entry("Position", Position.values()),
            Map.entry("FieldPreset", FieldPreset.values()),
            Map.entry("WicketType", WicketType.values()),
            Map.entry("Extra", Extra.values()),
            Map.entry("Appeal.Status", Appeal.Status.values()),
            Map.entry("Angle", Angle.values()),
            Map.entry("Bounce", Bounce.values()),
            Map.entry("Variation.Kind", Variation.Kind.values()),
            Map.entry("ShotKind", ShotKind.values()),
            Map.entry("Injury", RetiredHurt.Injury.values()),
            Map.entry("Fumble.Kind", Fumble.Kind.values()),
            Map.entry("RareCall", RareCall.values()));

    private NativeEnums() {
    }

    /**
     * Checks that the port has the same enums as this engine, which whatever sends it one does as it loads the library.
     */
    public static void check(NativeLibrary port) {
        check(of(port));
    }

    private static String of(NativeLibrary port) {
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
    static void check(String port) {
        Map<String, List<String>> theirs = port.lines().map(line -> List.of(line.split(" ")))
                .collect(Collectors.toMap(List::getFirst, words -> words.subList(1, words.size())));
        Map<String, List<String>> ours = new HashMap<>();
        ENUMS.forEach((name, values) -> ours.put(name, Arrays.stream(values).map(Enum::name).toList()));
        if (!theirs.equals(ours)) {
            throw new IllegalStateException("The native library's enums are " + theirs + " and this engine's " + ours
                    + ": build it again from this branch");
        }
    }
}
