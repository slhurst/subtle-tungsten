package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;

import static org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus.NEW;

public class Innings {
    private int runs;
    private int wickets;
    private List<Over> overs;
    private InningsStatus status;
    private Team battingTeam;
    private Team bowlingTeam;

    public Innings() {
    }

    public Innings(int runs, int wickets, ImmutableList<Over> overs, Team bowlingTeam, Team battingTeam) {
        this.runs = runs;
        this.setWickets(wickets);
        this.setOvers(overs);
        this.status = NEW;
        this.bowlingTeam = bowlingTeam;
        this.battingTeam = battingTeam;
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

    public InningsStatus getStatus() {
        return status;
    }

    public void setStatus(InningsStatus status) {
        this.status = status;
    }

    public Team getBattingTeam() {
        return battingTeam;
    }

    public void setBattingTeam(Team battingTeam) {
        this.battingTeam = battingTeam;
    }

    public Team getBowlingTeam() {
        return bowlingTeam;
    }

    public void setBowlingTeam(Team bowlingTeam) {
        this.bowlingTeam = bowlingTeam;
    }

    @Override
    public String toString() {
        return "Innings{" +
                "runs=" + runs +
                ", wickets=" + wickets +
                ", overs=" + overs +
                ", status=" + status +
                ", battingTeam=" + battingTeam +
                ", bowlingTeam=" + bowlingTeam +
                '}';
    }
}
