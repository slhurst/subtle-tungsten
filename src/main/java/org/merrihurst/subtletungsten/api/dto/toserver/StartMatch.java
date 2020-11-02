package org.merrihurst.subtletungsten.api.dto.toserver;

import java.util.UUID;

public class StartMatch {
    public UUID clientId;
    public long playerTeamId;
    public long oppositionTeamId;

    public StartMatch() {

    }
}
