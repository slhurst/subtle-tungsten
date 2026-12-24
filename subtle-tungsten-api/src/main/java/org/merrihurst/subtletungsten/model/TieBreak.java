package org.merrihurst.subtletungsten.model;

import java.util.Objects;

/**
 * What a {@link Match} has to do with super overs: what happens if it's tied, and whether it's one itself.
 *
 * @param rule      what happens if the match is tied
 * @param superOver what makes the match a super over, or {@code null} if it isn't one
 */
public record TieBreak(Rule rule, SuperOver superOver) {

    /** What happens to a tied match. Its names are saved. */
    public enum Rule {
        /**
         * It stays tied as far as the match knows, as every match did before super overs could be played. A career
         * may still settle it, by simulating a super over.
         */
        STANDS,
        /** The user may play a super over if they like, as for a match outside a career. */
        MAY_BE_SETTLED,
        /** A super over must be played or simulated before anything can follow, as in a cup tie. */
        MUST_BE_SETTLED
    }

    /** An ordinary match, whose tie stands. */
    public static final TieBreak NONE = new TieBreak(Rule.STANDS, null);

    public TieBreak {
        Objects.requireNonNull(rule, "rule");
    }
}
