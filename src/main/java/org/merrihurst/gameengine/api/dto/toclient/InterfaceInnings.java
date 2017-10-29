package org.merrihurst.gameengine.api.dto.toclient;

import java.util.List;

public class InterfaceInnings {
    public Long matchId;
    public int runs;
    public int wickets;
    public List<InterfaceOver> overs;

    public InterfaceInnings() {}

    public InterfaceInnings(Long matchId, int runs, int wickets, List<InterfaceOver> overs) {
        this.matchId = matchId;
        this.runs = runs;
        this.wickets = wickets;
        this.overs = overs;
    }
}
