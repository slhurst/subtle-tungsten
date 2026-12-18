package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.subtletungsten.league.extension.Extension;
import org.merrihurst.subtletungsten.league.extension.Extensions;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Writes a career's extensions as an object of their states by key, and reads each back as the type its extension
 * says, which the JSON alone can't tell. Only the extensions it's given can be read: a save holding another is refused
 * rather than read without it.
 */
final class ExtensionStates {

    private ExtensionStates() {
    }

    static SimpleModule module(List<Extension<?>> extensions) {
        Map<String, Extension<?>> byKey = extensions.stream()
                .collect(Collectors.toMap(Extension::key, Function.identity()));
        return new SimpleModule("ExtensionStates")
                .addSerializer(Extensions.class, new Writer())
                .addDeserializer(Extensions.class, new Reader(byKey));
    }

    private static final class Writer extends ValueSerializer<Extensions> {
        @Override
        public void serialize(Extensions extensions, JsonGenerator out, SerializationContext context) {
            out.writeStartObject();
            // In the order of their keys, so that the same career is always written alike
            for (Map.Entry<String, Object> state : new TreeMap<>(extensions.states()).entrySet()) {
                out.writeName(state.getKey());
                context.writeValue(out, state.getValue());
            }
            out.writeEndObject();
        }
    }

    private static final class Reader extends ValueDeserializer<Extensions> {

        private final Map<String, Extension<?>> byKey;

        Reader(Map<String, Extension<?>> byKey) {
            this.byKey = byKey;
        }

        @Override
        public Extensions deserialize(JsonParser in, DeserializationContext context) {
            JsonNode states = context.readTree(in);
            Map<String, Object> read = new HashMap<>();
            for (Map.Entry<String, JsonNode> state : states.properties()) {
                Extension<?> extension = byKey.get(state.getKey());
                if (extension == null) {
                    throw new IllegalArgumentException("The career has a feature this game doesn't know: "
                            + state.getKey());
                }
                // A slot written as null holds nothing, as one with its initial state does
                if (!state.getValue().isNull()) {
                    read.put(state.getKey(), context.readTreeAsValue(state.getValue(), extension.type()));
                }
            }
            return new Extensions(read);
        }
    }
}
