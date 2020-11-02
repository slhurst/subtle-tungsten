package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;

public class Innings {
    public final int runs;
    public final int wickets;
    public final ImmutableList<Over> overs;

    public Innings(int runs, int wickets, ImmutableList<Over> overs) {
        this.runs = runs;
        this.wickets = wickets;
        this.overs = overs;
    }

    @Override
    public String toString() {
        return "Innings{" +
                "runs=" + runs +
                ", wickets=" + wickets +
                '}';
    }
}
