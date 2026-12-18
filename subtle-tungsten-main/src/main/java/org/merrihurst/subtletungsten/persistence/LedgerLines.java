package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.subtletungsten.league.finance.LedgerLine;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.KeyDeserializer;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Writes a ledger's lines by name and reads them back from the lines this game knows: the career's own and those its
 * sport and layers bring. The core can't list those, so the game does, and a save naming a line it doesn't know is
 * refused rather than read as some other line.
 */
public final class LedgerLines {

    private LedgerLines() {
    }

    public static SimpleModule module(List<LedgerLine> lines) {
        // Two lines of one name would be read back as whichever came first, so they're refused here
        Map<String, LedgerLine> byName = lines.stream().collect(Collectors.toMap(LedgerLine::name, Function.identity(),
                (one, other) -> {
                    throw new IllegalArgumentException("Two of the game's ledger lines are both called " + one.name()
                            + ": " + one.getClass().getName() + " and " + other.getClass().getName());
                }));
        return new SimpleModule("LedgerLines")
                .addSerializer(LedgerLine.class, new Writer())
                .addKeySerializer(LedgerLine.class, new KeyWriter())
                .addDeserializer(LedgerLine.class, new Reader(byName))
                .addKeyDeserializer(LedgerLine.class, new KeyReader(byName));
    }

    private static LedgerLine named(Map<String, LedgerLine> byName, String name) {
        LedgerLine line = byName.get(name);
        if (line == null) {
            throw new IllegalArgumentException("The career's accounts have a line this game doesn't know: " + name);
        }
        return line;
    }

    private static final class Writer extends ValueSerializer<LedgerLine> {
        @Override
        public void serialize(LedgerLine line, JsonGenerator out, SerializationContext context) {
            out.writeString(line.name());
        }
    }

    private static final class KeyWriter extends ValueSerializer<LedgerLine> {
        @Override
        public void serialize(LedgerLine line, JsonGenerator out, SerializationContext context) {
            out.writeName(line.name());
        }
    }

    private static final class Reader extends ValueDeserializer<LedgerLine> {
        private final Map<String, LedgerLine> byName;

        Reader(Map<String, LedgerLine> byName) {
            this.byName = byName;
        }

        @Override
        public LedgerLine deserialize(JsonParser in, DeserializationContext context) {
            return named(byName, in.getString());
        }
    }

    private static final class KeyReader extends KeyDeserializer {
        private final Map<String, LedgerLine> byName;

        KeyReader(Map<String, LedgerLine> byName) {
            this.byName = byName;
        }

        @Override
        public Object deserializeKey(String key, DeserializationContext context) {
            return named(byName, key);
        }
    }
}
