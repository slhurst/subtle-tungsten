package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.career.finance.SlotType;
import org.merrihurst.career.finance.SponsorSlots;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

/**
 * Writes a kind of sponsorship by its key and reads it back from the sport's kinds, as when the kinds were an enum, so
 * that a kind read back is the sport's own, label and worth and all, and a save naming one the sport doesn't sell is
 * refused.
 */
public final class SlotTypeKeys {

    private SlotTypeKeys() {
    }

    public static SimpleModule module(SponsorSlots kinds) {
        return new SimpleModule("SlotTypeKeys")
                .addSerializer(SlotType.class, new Writer())
                .addDeserializer(SlotType.class, new Reader(kinds));
    }

    private static final class Writer extends ValueSerializer<SlotType> {
        @Override
        public void serialize(SlotType type, JsonGenerator out, SerializationContext context) {
            out.writeString(type.key());
        }
    }

    private static final class Reader extends ValueDeserializer<SlotType> {
        private final SponsorSlots kinds;

        Reader(SponsorSlots kinds) {
            this.kinds = kinds;
        }

        @Override
        public SlotType deserialize(JsonParser in, DeserializationContext context) {
            return kinds.named(in.getString());
        }
    }
}
