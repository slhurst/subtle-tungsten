package org.merrihurst.subtletungsten.api.dto.toserver;

import org.merrihurst.subtletungsten.api.dto.Position;
import java.util.UUID;

public class NextOver {
    public UUID clientId;
    public Long matchId;
    public String bowlerName;

    /** What the page is showing */
    public Position position;

    public NextOver() {}
}
