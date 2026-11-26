package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus.*;

public class Innings {
    private int runs;
    private int wickets;
    private List<Over> overs;
    private InningsStatus status;
    private Team battingTeam;
    private Team bowlingTeam;
    private Function<ImmutableList<Over>, Boolean> shouldDeclare;
    private MatchType matchType;
    private Integer runsToWin;
    private Integer maxOvers;

    public Innings() {
    }

    public Innings(Team bowlingTeam, Team battingTeam, Function<ImmutableList<Over>, Boolean> shouldDeclare, MatchType matchType) {
        this.bowlingTeam = bowlingTeam;
        this.battingTeam = battingTeam;
        this.shouldDeclare = shouldDeclare;
        this.overs = new ArrayList<>();
        this.status = NEW;
        this.matchType = matchType;
    }

    private void extractRunsAndWickets() {
        int runs = 0;
        int wickets = 0;
        for (Over over : this.overs) {
            for (BallResult ballResult : over.ballResults()) {
                runs += ballResult.runs();
                if (ballResult.wicket()) {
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

    public ImmutableList<Over> getOvers() {
        return ImmutableList.copyOf(overs);
    }

    public void setOvers(List<Over> overs) {
        this.overs = new ArrayList<>(overs);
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

    public void addOver(Over over) {
        if (status == COMPLETE) {
            throw new UnsupportedOperationException("Cannot add overs to a complete innings");
        }
        this.status = IN_PROGRESS;
        this.overs.add(over);
        this.extractRunsAndWickets();
        if (allOut(over) || this.overs.size() >= getMaxOvers() || (runsToWin != null && runs >= runsToWin) || shouldDeclare.apply(ImmutableList.copyOf(overs))) {
            this.status = COMPLETE;
        }

    }
    /**
     * @return whether all but one of the batting side are out
     */
    public boolean isAllOut() {
        return wickets >= battingTeam.players().size() - 1;
    }

    private boolean allOut(Over thisOver) {
        return thisOver.nextOverNonStriker() == null || thisOver.nextOverStriker() == null;
    }

    /**
     * @return the runs this innings needs to win the match, or {@code null} if it isn't a chase
     */
    public Integer getRunsToWin() {
        return runsToWin;
    }

    /**
     * Makes this a chase: the innings ends as soon as it has scored this many runs, even part way through an over.
     */
    public void setRunsToWin(Integer runsToWin) {
        this.runsToWin = runsToWin;
    }

    /**
     * @return the most overs this innings can last: the match type's limit, unless {@link #setMaxOvers} lowered it
     */
    public int getMaxOvers() {
        return maxOvers != null ? maxOvers : matchType.getMaxOvers();
    }

    /**
     * Ends the innings after this many overs, e.g. because the match runs out of time. It can't raise the match
     * type's limit.
     */
    public void setMaxOvers(int maxOvers) {
        this.maxOvers = Math.min(maxOvers, matchType.getMaxOvers());
    }

    public MatchType getMatchType() {
        return this.matchType;
    }
}
