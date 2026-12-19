package org.merrihurst.subtletungsten.league.cricket.records;

import org.merrihurst.subtletungsten.league.extension.Extension;

import java.util.List;

/**
 * The achievements of a match that the user has earned. Those of a season are found from their CV, so only these are
 * kept, as a season's matches aren't.
 *
 * @param earned the first time each was earned, in the order they were
 */
public record Feats(List<Feat> earned) {

    public static final Feats NONE = new Feats(List.of());

    /**
     * The feats' slot on a career, which only cricket's careers have.
     */
    public static final Extension<Feats> EXTENSION = new Extension<>("feats", Feats.class, NONE);

    public Feats {
        earned = earned == null ? List.of() : List.copyOf(earned);
    }
}
