package org.merrihurst.subtletungsten.api.dto.toserver;

import org.merrihurst.subtletungsten.api.dto.Position;

/**
 * Keeps a bowler's field, to be set again whenever they bowl, or stops keeping it.
 */
public class FieldKeeping {
    public Long matchId;

    /** Whose field, between overs. Not needed during an over */
    public String bowlerName;

    public boolean keep;

    /** What the page is showing */
    public Position position;

    public FieldKeeping() {}
}
