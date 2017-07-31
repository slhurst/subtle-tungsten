package org.merrihurst.gameengine.api.dto;

import java.util.UUID;

public class StartMatch {
    public UUID clientId;
    public long playerTeamId;
    public long oppositionTeamId;

    public StartMatch() {

    }
}
