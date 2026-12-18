package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.extension.Extension;
import org.merrihurst.subtletungsten.league.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.records.Feats;
import org.merrihurst.subtletungsten.league.records.Matchups;
import org.merrihurst.subtletungsten.league.records.RecordBook;

import java.util.List;

/**
 * The features of a cricket career that the career itself doesn't name, each in a slot of its own. A save holds the
 * state of these and no others, so a new one is added here.
 */
public final class CricketExtensions {

    public static final List<Extension<?>> ALL = List.of(Groundstaff.EXTENSION, RecordBook.EXTENSION,
            Matchups.EXTENSION, Feats.EXTENSION);

    private CricketExtensions() {
    }
}
