package org.merrihurst.subtletungsten.api.dto.toserver;

import org.merrihurst.subtletungsten.api.dto.Position;
import org.merrihurst.subtletungsten.model.players.BattingAggression;

/**
 * Tells a batter at the crease how to play.
 */
public class BatterAggression {
    public Long matchId;
    public String batterName;
    public BattingAggression aggression;

    /** What the page is showing */
    public Position position;

    public BatterAggression() {}
}
