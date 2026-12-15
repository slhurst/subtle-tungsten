package org.merrihurst.subtletungsten.api.dto.toserver;

import org.merrihurst.subtletungsten.api.dto.Position;

/**
 * Brings on a reserve for a batter just concussed.
 */
public class Replacement {
    public Long matchId;
    public String playerName;

    /** What the page is showing */
    public Position position;

    public Replacement() {}
}
