package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.records.Bests;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

import java.util.ArrayList;
import java.util.List;

/**
 * Writes each of a career's lists of bests ({@link Bests.Board}) as a bare array rather than an object. A long career
 * keeps a list for every side against every other it has played, so the names of an object's fields would be most of
 * the slot.
 * <p>
 * A board is {@code [reach, category, format, kind, club, opponent, competition, performance...]}, and a performance
 * {@code [value, against, wicket, clubId, opponentId, season, week, [by...]]}. That order is the saved format, so a
 * change to it needs a new format version ({@link CareerMapper#FORMAT_VERSION}).
 */
final class CompactBests {

    private CompactBests() {
    }

    static SimpleModule module() {
        return new SimpleModule("CompactBests")
                .addSerializer(Bests.Board.class, new Writer())
                .addDeserializer(Bests.Board.class, new Reader());
    }

    private static final class Writer extends ValueSerializer<Bests.Board> {
        @Override
        public void serialize(Bests.Board board, JsonGenerator out, SerializationContext context) {
            Bests.Key key = board.key();
            out.writeStartArray();
            out.writeString(key.reach().name());
            out.writeString(key.category().name());
            out.writeString(key.format().name());
            out.writeString(key.kind().name());
            out.writeNumber(key.club());
            out.writeNumber(key.opponent());
            out.writeString(key.competition());
            for (Bests.Performance p : board.top()) {
                out.writeStartArray();
                for (int n : new int[]{p.value(), p.against(), p.wicket(), p.clubId(), p.opponentId(), p.season(),
                        p.week()}) {
                    out.writeNumber(n);
                }
                out.writeStartArray();
                for (int id : p.by()) {
                    out.writeNumber(id);
                }
                out.writeEndArray();
                out.writeEndArray();
            }
            out.writeEndArray();
        }
    }

    private static final class Reader extends ValueDeserializer<Bests.Board> {
        private static final int KEY_PARTS = 7;
        private static final int PERFORMANCE_PARTS = 8;

        @Override
        public Bests.Board deserialize(JsonParser in, DeserializationContext context) {
            JsonNode board = context.readTree(in);
            if (!board.isArray() || board.size() < KEY_PARTS) {
                return context.reportInputMismatch(this, "A list of bests isn't an array of its key and performances");
            }
            Bests.Key key;
            try {
                key = new Bests.Key(Bests.Reach.valueOf(board.get(0).asString()),
                        Category.valueOf(board.get(1).asString()), CricketFormats.named(board.get(2).asString()),
                        Bests.Kind.valueOf(board.get(3).asString()), board.get(4).asInt(), board.get(5).asInt(),
                        board.get(6).asString());
            } catch (IllegalArgumentException e) {
                return context.reportInputMismatch(this, "A list of bests has a key this game doesn't know: "
                        + e.getMessage());
            }
            List<Bests.Performance> top = new ArrayList<>();
            for (int i = KEY_PARTS; i < board.size(); i++) {
                JsonNode p = board.get(i);
                if (!p.isArray() || p.size() != PERFORMANCE_PARTS || !p.get(PERFORMANCE_PARTS - 1).isArray()) {
                    return context.reportInputMismatch(this, "A best performance isn't an array of its numbers and"
                            + " who made it");
                }
                List<Integer> by = new ArrayList<>();
                p.get(7).forEach(id -> by.add(id.asInt()));
                top.add(new Bests.Performance(p.get(0).asInt(), p.get(1).asInt(), p.get(2).asInt(), by,
                        p.get(3).asInt(), p.get(4).asInt(), p.get(5).asInt(), p.get(6).asInt()));
            }
            return new Bests.Board(key, top);
        }
    }
}
