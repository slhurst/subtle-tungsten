package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.career.model.Athlete;
import org.merrihurst.subtletungsten.league.cricket.BattingPreferences;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.model.players.Player;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

/**
 * Saves a career's players' {@link Athlete}s as their sport's own codec has them. The career only knows an athlete as
 * the interface, so it can't read one back unaided: a sport says what its athletes are written as. A cricket career's
 * are {@link Cricketer}s, written as the {@link Player} each wraps, just as players were before there was a seam. A
 * batter saved preferring the lower order, as they once could, reads back preferring a higher place.
 * <p>
 * A second sport would bring a module of its own, and a save would then say which sport wrote it, so that one sport's
 * career is never read as another's (see {@code docs/sports-framework.md}).
 */
public final class AthleteCodec {

    private AthleteCodec() {
    }

    /**
     * @return what reads and writes a cricket career's athletes, for any mapper that saves a part of a career
     */
    public static SimpleModule cricket() {
        return new SimpleModule("CricketAthletes")
                .addSerializer(Cricketer.class, new CricketerWriter())
                .addDeserializer(Athlete.class, new CricketerReader());
    }

    private static final class CricketerWriter extends ValueSerializer<Cricketer> {
        @Override
        public void serialize(Cricketer cricketer, JsonGenerator out, SerializationContext context) {
            context.writeValue(out, cricketer.player());
        }
    }

    private static final class CricketerReader extends ValueDeserializer<Athlete> {
        @Override
        public Athlete deserialize(JsonParser in, DeserializationContext context) {
            return new Cricketer(BattingPreferences.corrected(context.readValue(in, Player.class)));
        }
    }
}
