
package org.merrihurst.subtletungsten.api.dto.toserver;

import java.util.UUID;

public class StartInnings {
    public UUID clientId;
    public long matchId;
    public long battingTeamId;
    public long bowlingTeamId;
    public boolean autoBowler;

    public StartInnings() {

    }
}
