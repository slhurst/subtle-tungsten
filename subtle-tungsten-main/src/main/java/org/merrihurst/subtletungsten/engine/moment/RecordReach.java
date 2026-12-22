package org.merrihurst.subtletungsten.engine.moment;

import java.util.Objects;

/**
 * One reach of records that a match can break, such as the whole game's, a competition's or a club's, with what a ball
 * must go past to break each. It's what {@link RecordBreaks} tells the page of, in words, as each is broken.
 *
 * @param whose    whose records they are, in the possessive, e.g. {@code "Kent's"} or {@code "the game's"}
 * @param game     the game they're kept for, e.g. {@code "T20"} or {@code "women's one-day"}
 * @param side     whose performances can break them: either side's, or only the user's side's or the other side's,
 *                 as a club's batting records are only broken by its batters and its bowling records by its bowlers
 * @param byWicket whether partnerships are kept for each wicket, as the whole game's are, or for any wicket
 * @param bars     what must be gone past
 */
public record RecordReach(String whose, String game, Side side, boolean byWicket, RecordBars bars) {

    /**
     * Whose performances can break a reach's records.
     */
    public enum Side {
        EITHER,
        PLAYER,
        OPPOSITION
    }

    public RecordReach {
        Objects.requireNonNull(whose, "whose");
        Objects.requireNonNull(game, "game");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(bars, "bars");
    }
}
