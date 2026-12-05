package org.merrihurst.subtletungsten.api.dto.toserver;

import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.model.players.BattingAggression;

/**
 * Sends in a batter after a wicket.
 */
public class NextBatter {
    public Long matchId;
    public String batterName;
    /** How the new batter should play; {@code null} leaves it as it was */
    public BattingAggression aggression;

    /** What the page is showing */
    public Position position;

    public NextBatter() {}
}
