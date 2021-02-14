package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;

import java.util.List;

public class Innings {
    private int runs;
    private int wickets;
    private List<Over> overs;

    public Innings() {
    }

    public Innings(int runs, int wickets, ImmutableList<Over> overs) {
        this.runs = runs;
        this.setWickets(wickets);
        this.setOvers(overs);
    }

    public int getRuns() {
        return runs;
    }

    public void setRuns(int runs) {
        this.runs = runs;
    }

    public int getWickets() {
        return wickets;
    }

    public void setWickets(int wickets) {
        this.wickets = wickets;
    }

    public List<Over> getOvers() {
        return overs;
    }

    public void setOvers(List<Over> overs) {
        this.overs = overs;
    }

    @Override
    public String toString() {
        return "Innings{" +
                "runs=" + runs +
                ", wickets=" + getWickets() +
                '}';
    }
}
