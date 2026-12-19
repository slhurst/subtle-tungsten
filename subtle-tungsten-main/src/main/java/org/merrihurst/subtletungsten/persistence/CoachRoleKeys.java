package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.career.coaches.CoachRoles;
import org.merrihurst.career.model.CoachRole;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

/**
 * Writes a coach's role by its key and reads it back from the sport's roles, as when the roles were an enum, so that a
 * role read back is the sport's own, words and all, and a save naming one the sport doesn't have is refused.
 */
public final class CoachRoleKeys {

    private CoachRoleKeys() {
    }

    public static SimpleModule module(CoachRoles roles) {
        return new SimpleModule("CoachRoleKeys")
                .addSerializer(CoachRole.class, new Writer())
                .addDeserializer(CoachRole.class, new Reader(roles));
    }

    private static final class Writer extends ValueSerializer<CoachRole> {
        @Override
        public void serialize(CoachRole role, JsonGenerator out, SerializationContext context) {
            out.writeString(role.key());
        }
    }

    private static final class Reader extends ValueDeserializer<CoachRole> {
        private final CoachRoles roles;

        Reader(CoachRoles roles) {
            this.roles = roles;
        }

        @Override
        public CoachRole deserialize(JsonParser in, DeserializationContext context) {
            return roles.named(in.getString());
        }
    }
}
