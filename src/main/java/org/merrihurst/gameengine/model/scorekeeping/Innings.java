package org.merrihurst.gameengine.model.scorekeeping;

import com.google.common.collect.ImmutableMap;

public class Innings {
    public final int runs;
    public final int wickets;
    public final ImmutableMap<Integer, Over> overs;
    public final boolean closed;

    public Innings(int runs, int wickets, ImmutableMap<Integer, Over> overs, boolean closed) {
        this.runs = runs;
        this.wickets = wickets;
        this.overs = overs;
        this.closed = closed;
    }
}
