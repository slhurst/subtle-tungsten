package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus.*;

/**
 * One side's innings. Its runs and wickets are worked out from the overs (and any part-over) bowled, and its status
 * moves on as they're added, so build one up with {@link #addOver} and {@link #setPartOver}. Tests can use
 * {@code InningsFixtures} (in this module's test-jar) to get an innings with a given score.
 */
public class Innings {
    private int runs;
    private int wickets;
    private final List<Over> overs;
    private InningsStatus status;
    private final Team battingTeam;
    private final Team bowlingTeam;
    private final Function<ImmutableList<Over>, Boolean> shouldDeclare;
    private final MatchType matchType;
    private Integer runsToWin;
    private Integer maxOvers;
    private PartOver partOver;
    private boolean declared;
    private final Map<Player, BattingAggression> aggression = new HashMap<>();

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
        List<List<BallResult>> balls = new ArrayList<>(overs.stream().<List<BallResult>>map(Over::ballResults).toList());
        if (partOver != null) {
            balls.add(partOver.balls());
        }
        for (List<BallResult> over : balls) {
            for (BallResult ballResult : over) {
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

    /**
     * Overrides the runs worked out from the overs, until the next over or part-over is added.
     *
     * @deprecated only for {@code DeclareWarningTest}, until it builds its innings with {@code InningsFixtures}; removed in #51
     */
    @Deprecated(forRemoval = true)
    public void setRuns(int runs) {
        this.runs = runs;
    }

    public int getWickets() {
        return wickets;
    }

    public ImmutableList<Over> getOvers() {
        return ImmutableList.copyOf(overs);
    }

    public InningsStatus getStatus() {
        return status;
    }

    /**
     * @deprecated only for the tests of {@link InningsStatus#PAUSED}, which is going, and {@code DeclareWarningTest},
     * until it builds its innings with {@code InningsFixtures}; removed in #51
     */
    @Deprecated(forRemoval = true)
    public void setStatus(InningsStatus status) {
        this.status = status;
    }

    public Team getBattingTeam() {
        return battingTeam;
    }

    public Team getBowlingTeam() {
        return bowlingTeam;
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
        this.partOver = null;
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

    /**
     * @return who bowled the over before last, i.e. the last over from the end the next over is bowled from, or
     * {@code null} if fewer than two overs have been bowled
     */
    public Player bowlerTwoOversAgo() {
        return overs.size() < 2 ? null : overs.get(overs.size() - 2).bowler();
    }

    /**
     * @return the over in progress, if it has been stopped part way through, e.g. for the next batter to be chosen;
     * otherwise {@code null}. Its balls count towards the runs and wickets, but not towards {@link #getOvers()}
     */
    public PartOver getPartOver() {
        return partOver;
    }

    public void setPartOver(PartOver partOver) {
        if (partOver != null && status == COMPLETE) {
            throw new UnsupportedOperationException("Cannot bowl in a complete innings");
        }
        if (partOver != null) {
            this.status = IN_PROGRESS;
        }
        this.partOver = partOver;
        this.extractRunsAndWickets();
    }

    /**
     * @return who will face the next ball: an opener, the batter on strike in the part-over, or whoever is on strike
     * at the start of the next over. {@code null} if a new batter is needed, or the side is all out
     */
    public Player nextStriker() {
        if (partOver != null) {
            return partOver.striker();
        }
        return overs.isEmpty() ? battingTeam.players().getFirst() : overs.getLast().nextOverStriker();
    }

    /**
     * @return who is at the non-striker's end for the next ball
     */
    public Player nextNonStriker() {
        if (partOver != null) {
            return partOver.nonStriker();
        }
        return overs.isEmpty() ? battingTeam.players().get(1) : overs.getLast().nextOverNonStriker();
    }

    /**
     * @return the batters who are yet to come in, in batting order
     */
    public List<Player> yetToBat() {
        return yetToBat(partOver != null ? partOver : PartOver.start(null, nextStriker(), nextNonStriker()));
    }

    /**
     * @param current the over being bowled, which needn't have been stored with {@link #setPartOver} yet
     * @return the batters who are yet to come in, in batting order: neither out, nor at the crease
     */
    public List<Player> yetToBat(PartOver current) {
        Set<Player> batted = new HashSet<>();
        overs.forEach(o -> o.ballResults().forEach(b -> batted.add(b.batter())));
        current.balls().forEach(b -> batted.add(b.batter()));
        batted.add(current.striker());
        batted.add(current.nonStriker());
        return battingTeam.players().stream().filter(p -> !batted.contains(p)).toList();
    }

    /**
     * A side can declare between overs, in a match where each side bats more than once, except in the final innings,
     * where it is chasing a target.
     */
    public boolean canDeclare() {
        return (status == NEW || status == IN_PROGRESS) && partOver == null && matchType.getMaxInningsesPerTeam() > 1
                && runsToWin == null;
    }

    /**
     * Ends the innings by the batting side's choice.
     *
     * @throws IllegalStateException if the side {@linkplain #canDeclare() can't declare}
     */
    public void declare() {
        if (!canDeclare()) {
            throw new IllegalStateException("The innings can't be declared");
        }
        this.declared = true;
        this.status = COMPLETE;
    }

    public boolean isDeclared() {
        return declared;
    }

    /**
     * @return how the batter has been told to play this innings; {@link BattingAggression#NEUTRAL} until told otherwise
     */
    public BattingAggression getAggression(Player batter) {
        return aggression.getOrDefault(batter, BattingAggression.NEUTRAL);
    }

    public void setAggression(Player batter, BattingAggression batterAggression) {
        aggression.put(batter, batterAggression);
    }
}
