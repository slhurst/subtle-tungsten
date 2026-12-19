package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import java.util.List;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.KeyDeserializer;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

/**
 * Writes a competition format by its name and reads it back from the sport's formats, as when formats were an enum,
 * so that a format read back is the sport's own and a save naming one the sport doesn't have is refused.
 */
public final class Formats {

    private Formats() {
    }

    public static SimpleModule module(List<CompetitionFormat> formats) {
        return new SimpleModule("Formats")
                .addSerializer(CompetitionFormat.class, new Writer())
                .addKeySerializer(CompetitionFormat.class, new KeyWriter())
                .addDeserializer(CompetitionFormat.class, new Reader(formats))
                .addKeyDeserializer(CompetitionFormat.class, new KeyReader(formats));
    }

    private static CompetitionFormat named(List<CompetitionFormat> formats, String name) {
        for (CompetitionFormat format : formats) {
            if (format.name().equals(name)) {
                return format;
            }
        }
        throw new IllegalArgumentException("No format is named " + name);
    }

    private static final class Writer extends ValueSerializer<CompetitionFormat> {
        @Override
        public void serialize(CompetitionFormat format, JsonGenerator out, SerializationContext context) {
            out.writeString(format.name());
        }
    }

    private static final class KeyWriter extends ValueSerializer<CompetitionFormat> {
        @Override
        public void serialize(CompetitionFormat format, JsonGenerator out, SerializationContext context) {
            out.writeName(format.name());
        }
    }

    private static final class Reader extends ValueDeserializer<CompetitionFormat> {
        private final List<CompetitionFormat> formats;

        Reader(List<CompetitionFormat> formats) {
            this.formats = formats;
        }

        @Override
        public CompetitionFormat deserialize(JsonParser in, DeserializationContext context) {
            return named(formats, in.getString());
        }
    }

    private static final class KeyReader extends KeyDeserializer {
        private final List<CompetitionFormat> formats;

        KeyReader(List<CompetitionFormat> formats) {
            this.formats = formats;
        }

        @Override
        public Object deserializeKey(String key, DeserializationContext context) {
            return named(formats, key);
        }
    }
}
