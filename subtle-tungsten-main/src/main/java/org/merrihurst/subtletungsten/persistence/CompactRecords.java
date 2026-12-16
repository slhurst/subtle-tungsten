package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.subtletungsten.league.squad.CareerLine;
import org.merrihurst.subtletungsten.league.squad.CareerRecord;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

/**
 * Writes each entry of a player's figures as a bare array of its numbers rather than an object. Every player keeps an
 * entry for each season, club, competition and format they played in, for good, so over a long career these are the
 * bulk of a save, and the names of an object's fields would be most of each.
 * <p>
 * The order of an entry's numbers (season, club, division, format, then {@link CareerLine}'s components in their
 * order) is the saved format, so a change to it, or a new component of the line, needs a step in
 * {@link CareerMapper#decode} and a new format version, like any change old saves can't be read as.
 * The one exception is the line's last, the runs of the best figures, which is written only where it's known: an entry
 * without it reads as not knowing, so older saves need no step.
 * <p>
 * An entry is read either way, as a save from before entries were arrays has them as objects, without a season or a
 * club, which read as 0.
 */
final class CompactRecords {

    static SimpleModule module() {
        return new SimpleModule("CompactRecords")
                .addSerializer(CareerRecord.Entry.class, new EntryWriter())
                .addDeserializer(CareerRecord.Entry.class, new EntryReader())
                .addSerializer(Dismissals.class, new DismissalsWriter())
                .addDeserializer(Dismissals.class, new DismissalsReader());
    }

    private CompactRecords() {
    }

    /** A pair's dismissals as {@code [times, atStumps]}, as a long career has thousands of pairs. */
    private static final class DismissalsWriter extends ValueSerializer<Dismissals> {
        @Override
        public void serialize(Dismissals dismissals, JsonGenerator out, SerializationContext context) {
            out.writeStartArray();
            out.writeNumber(dismissals.times());
            out.writeNumber(dismissals.atStumps());
            out.writeEndArray();
        }
    }

    private static final class DismissalsReader extends ValueDeserializer<Dismissals> {
        @Override
        public Dismissals deserialize(JsonParser in, DeserializationContext context) {
            JsonNode pair = context.readTree(in);
            return new Dismissals(pair.get(0).asInt(), pair.get(1).asInt());
        }
    }

    private static final class EntryWriter extends ValueSerializer<CareerRecord.Entry> {
        @Override
        public void serialize(CareerRecord.Entry entry, JsonGenerator out, SerializationContext context) {
            CareerLine l = entry.line();
            out.writeStartArray();
            out.writeNumber(entry.season());
            out.writeNumber(entry.clubId());
            if (entry.division() == null) {
                out.writeNull();
            } else {
                out.writeString(entry.division().name());
            }
            out.writeString(entry.format().name());
            for (int n : new int[]{l.matches(), l.innings(), l.dismissals(), l.runs(), l.ballsFaced(), l.highScore(),
                    l.ballsBowled(), l.runsConceded(), l.wickets(), l.bestWickets(), l.catches(), l.stumpings()}) {
                out.writeNumber(n);
            }
            if (l.bestRuns() != null) {
                out.writeNumber(l.bestRuns());
            }
            out.writeEndArray();
        }
    }

    private static final class EntryReader extends ValueDeserializer<CareerRecord.Entry> {
        @Override
        public CareerRecord.Entry deserialize(JsonParser in, DeserializationContext context) {
            if (in.currentToken() != JsonToken.START_ARRAY) {
                return fromObject(context.readTree(in), context);
            }
            int season = nextInt(in);
            int clubId = nextInt(in);
            Division division = in.nextToken() == JsonToken.VALUE_NULL ? null : Division.valueOf(in.getString());
            in.nextToken();
            CompetitionFormat format = CompetitionFormat.valueOf(in.getString());
            int[] n = new int[12];
            for (int i = 0; i < n.length; i++) {
                n[i] = nextInt(in);
            }
            Integer bestRuns = null;
            if (in.nextToken() == JsonToken.VALUE_NUMBER_INT) {
                bestRuns = in.getIntValue();
                in.nextToken();
            }
            if (in.currentToken() != JsonToken.END_ARRAY) {
                return context.reportInputMismatch(this, "A player's figures have too many numbers");
            }
            return new CareerRecord.Entry(season, clubId, division, format,
                    new CareerLine(n[0], n[1], n[2], n[3], n[4], n[5], n[6], n[7], n[8], n[9], n[10], n[11],
                            bestRuns));
        }

        private static int nextInt(JsonParser in) {
            in.nextToken();
            return in.getIntValue();
        }

        private CareerRecord.Entry fromObject(JsonNode node, DeserializationContext context) {
            JsonNode division = node.path("division");
            JsonNode format = node.path("format");
            if (!format.isString()) {
                return context.reportInputMismatch(this, "A player's figures have no format");
            }
            return new CareerRecord.Entry(node.path("season").asInt(0), node.path("clubId").asInt(0),
                    division.isNull() || division.isMissingNode() ? null : Division.valueOf(division.asString()),
                    CompetitionFormat.valueOf(format.asString()),
                    context.readTreeAsValue(node.path("line"), CareerLine.class));
        }
    }
}
