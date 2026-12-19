package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Pyramid;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.KeyDeserializer;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

/**
 * Writes a division by its name and reads it back from the sport's pyramid, as when divisions were an enum, so that a
 * division read back is the pyramid's own and a save naming one the pyramid doesn't have is refused.
 */
public final class Divisions {

    private Divisions() {
    }

    public static SimpleModule module(Pyramid pyramid) {
        return new SimpleModule("Divisions")
                .addSerializer(Division.class, new Writer())
                .addKeySerializer(Division.class, new KeyWriter())
                .addDeserializer(Division.class, new Reader(pyramid))
                .addKeyDeserializer(Division.class, new KeyReader(pyramid));
    }

    private static final class Writer extends ValueSerializer<Division> {
        @Override
        public void serialize(Division division, JsonGenerator out, SerializationContext context) {
            out.writeString(division.name());
        }
    }

    private static final class KeyWriter extends ValueSerializer<Division> {
        @Override
        public void serialize(Division division, JsonGenerator out, SerializationContext context) {
            out.writeName(division.name());
        }
    }

    private static final class Reader extends ValueDeserializer<Division> {
        private final Pyramid pyramid;

        Reader(Pyramid pyramid) {
            this.pyramid = pyramid;
        }

        @Override
        public Division deserialize(JsonParser in, DeserializationContext context) {
            return pyramid.named(in.getString());
        }
    }

    private static final class KeyReader extends KeyDeserializer {
        private final Pyramid pyramid;

        KeyReader(Pyramid pyramid) {
            this.pyramid = pyramid;
        }

        @Override
        public Object deserializeKey(String key, DeserializationContext context) {
            return pyramid.named(key);
        }
    }
}
