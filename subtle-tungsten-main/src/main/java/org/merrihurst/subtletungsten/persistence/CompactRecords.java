package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.squad.CareerRecord;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.merrihurst.subtletungsten.league.cricket.records.Splits;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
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
 * The order of an entry's numbers (season, club, division, format, then {@link CricketLine}'s components in their
 * order) is the saved format, so a change to it, or a new component of the line, needs a new format version
 * ({@link CareerMapper#FORMAT_VERSION}). The line's last, the runs of the best figures, is written only where it's
 * known.
 * <p>
 * A line of a player's splits ({@link Splits.Line}) is written the same way, as
 * {@code [format, kind, index, innings, dismissals, runs, balls, highScore, ballsBowled, runsConceded, wickets]}, as
 * every player has a few dozen of them.
 */
final class CompactRecords {

    static SimpleModule module() {
        return new SimpleModule("CompactRecords")
                .addSerializer(CareerRecord.Entry.class, new EntryWriter())
                .addDeserializer(CareerRecord.Entry.class, new EntryReader())
                .addSerializer(Splits.Line.class, new SplitWriter())
                .addDeserializer(Splits.Line.class, new SplitReader())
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

    private static final class SplitWriter extends ValueSerializer<Splits.Line> {
        @Override
        public void serialize(Splits.Line line, JsonGenerator out, SerializationContext context) {
            out.writeStartArray();
            out.writeString(line.format().name());
            out.writeString(line.kind().name());
            for (int n : new int[]{line.index(), line.innings(), line.dismissals(), line.runs(), line.balls(),
                    line.highScore(), line.ballsBowled(), line.runsConceded(), line.wickets()}) {
                out.writeNumber(n);
            }
            out.writeEndArray();
        }
    }

    private static final class SplitReader extends ValueDeserializer<Splits.Line> {
        private static final int PARTS = 11;

        @Override
        public Splits.Line deserialize(JsonParser in, DeserializationContext context) {
            JsonNode line = context.readTree(in);
            if (!line.isArray() || line.size() != PARTS) {
                return context.reportInputMismatch(this, "A line of a player's splits isn't an array of " + PARTS);
            }
            int[] n = new int[PARTS - 2];
            for (int i = 0; i < n.length; i++) {
                if (!line.get(i + 2).isInt()) {
                    return context.reportInputMismatch(this, "A line of a player's splits has a figure that isn't one");
                }
                n[i] = line.get(i + 2).asInt();
            }
            // A save may have come from an upload, so a name that isn't known is refused as a misshapen save is
            try {
                Splits.Kind kind = Splits.Kind.valueOf(line.get(1).asString());
                if (kind == Splits.Kind.PITCH && (n[0] < 0 || n[0] >= PitchType.values().length)) {
                    return context.reportInputMismatch(this, "A line of a player's splits is of no pitch type");
                }
                return new Splits.Line(CricketFormats.named(line.get(0).asString()), kind,
                        n[0], n[1], n[2], n[3], n[4], n[5], n[6], n[7], n[8]);
            } catch (IllegalArgumentException e) {
                return context.reportInputMismatch(this, "A line of a player's splits is of an unknown format or kind");
            }
        }
    }

    private static final class EntryWriter extends ValueSerializer<CareerRecord.Entry> {
        @Override
        public void serialize(CareerRecord.Entry entry, JsonGenerator out, SerializationContext context) {
            CricketLine l = CricketLine.of(entry.line());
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
                return context.reportInputMismatch(this, "A player's figures aren't an array");
            }
            int season = nextInt(in);
            int clubId = nextInt(in);
            Division division = in.nextToken() == JsonToken.VALUE_NULL ? null : CountyPyramid.PYRAMID.named(in.getString());
            in.nextToken();
            CompetitionFormat format = CricketFormats.named(in.getString());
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
                    new CricketLine(n[0], n[1], n[2], n[3], n[4], n[5], n[6], n[7], n[8], n[9], n[10], n[11],
                            bestRuns));
        }

        private static int nextInt(JsonParser in) {
            in.nextToken();
            return in.getIntValue();
        }
    }
}
