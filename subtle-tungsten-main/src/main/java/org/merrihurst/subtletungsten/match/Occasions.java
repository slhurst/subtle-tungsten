package org.merrihurst.subtletungsten.match;

import org.merrihurst.subtletungsten.engine.moment.Occasion;
import org.merrihurst.subtletungsten.model.Match;

import java.util.UUID;

/**
 * Says what a client's match is beyond its cricket: its ground, crowd, colours and stakes. The matches know nothing of
 * careers, so whatever does know tells them through this.
 */
@FunctionalInterface
public interface Occasions {

    /** Every match is played for itself at a plain ground, with only its own rope, as outside a career. */
    Occasions NONE = (_, match) -> Occasion.plain(match);

    /**
     * It may take the client's career's lock, which comes before a match's, so never call it while holding a match's
     * lock or an innings'.
     *
     * @param match one of the client's matches. Only what never changes about it is read: its id, format, weather and
     *              ground
     * @return the match's occasion, which is {@link Occasion#plain} unless something says otherwise
     */
    Occasion of(UUID clientId, Match match);
}
