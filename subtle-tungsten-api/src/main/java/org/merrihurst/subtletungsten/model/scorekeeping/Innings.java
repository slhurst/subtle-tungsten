package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;

import static org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus.IN_PROGRESS;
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

    public Innings(ImmutableList<Over> overs, Team bowlingTeam, Team battingTeam) {
        extractRunsAndWickets(overs);
        this.setOvers(overs);
        if (overs.isEmpty()) {
            this.status = NEW;
        } else {
            this.status = IN_PROGRESS;
        }
        this.bowlingTeam = bowlingTeam;
        this.battingTeam = battingTeam;
    }

    private void extractRunsAndWickets(ImmutableList<Over> overs) {
        int runs = 0;
        int wickets = 0;
        for (Over over : overs) {
            for (BallResult ballResult : over.getBallResults()) {
                runs += ballResult.getRuns();
                if (ballResult.isWicket()) {
                    wickets++;
                }
            }
        }
        this.runs = runs;
        this.wickets = wickets;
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
