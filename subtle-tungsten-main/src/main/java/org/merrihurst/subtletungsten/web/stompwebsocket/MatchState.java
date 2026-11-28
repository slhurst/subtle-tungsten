package org.merrihurst.subtletungsten.web.stompwebsocket;

import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.web.Scorecard;

import java.util.List;

public class MatchState {
    long matchId;
    boolean inningsComplete;
    int runs;
    int wickets;
    int overs;
    String striker;
    String strikerHand;
    int strikerScore;
    String nonStriker;
    String nonStrikerHand;
    String error;
    int nonStrikerScore;
    String defaultBowler;
    Scorecard scorecard;
    String summary;
    int day;
    String nextBreak = "";
    String intervalTitle;
    String resumeLabel;
    String nextBowler;
    String nextBowlerType;
    boolean needsBatter;
    List<Candidate> batterChoices = List.of();
    String wicket;
    List<String> thisOver = List.of();
    boolean canDeclare;
    String declareWarning;
    BattingAggression strikerAggression;
    BattingAggression nonStrikerAggression;

    /**
     * A batter who could go in next.
     *
     * @param hand e.g. "Left-handed"
     */
    public record Candidate(String name, String hand) {
    }

    /**
     * @return who will bowl the next over at the user's side, or who is bowling the over in progress; {@code null}
     * when the user's side is bowling and chooses for itself
     */
    public String getNextBowler() {
        return nextBowler;
    }

    public void setNextBowler(String nextBowler) {
        this.nextBowler = nextBowler;
    }

    /**
     * @return e.g. "Right-arm fast-medium"
     */
    public String getNextBowlerType() {
        return nextBowlerType;
    }

    public void setNextBowlerType(String nextBowlerType) {
        this.nextBowlerType = nextBowlerType;
    }

    /**
     * @return whether a wicket has stopped the over until the next batter is sent in. The striker is then empty
     */
    public boolean isNeedsBatter() {
        return needsBatter;
    }

    public void setNeedsBatter(boolean needsBatter) {
        this.needsBatter = needsBatter;
    }

    /**
     * @return who could go in next, in batting order; empty unless {@link #isNeedsBatter()}
     */
    public List<Candidate> getBatterChoices() {
        return batterChoices;
    }

    public void setBatterChoices(List<Candidate> batterChoices) {
        this.batterChoices = batterChoices;
    }

    /**
     * @return the batter just out and how, e.g. {@code "AN Cook b Rabada 23"}, or {@code null} if no batter is needed
     */
    public String getWicket() {
        return wicket;
    }

    public void setWicket(String wicket) {
        this.wicket = wicket;
    }

    /**
     * @return the balls of the over just bowled, or bowled so far, e.g. {@code [".", "4", "1", "W"]}
     */
    public List<String> getThisOver() {
        return thisOver;
    }

    public void setThisOver(List<String> thisOver) {
        this.thisOver = thisOver;
    }

    /**
     * @return whether the batting side may declare now
     */
    public boolean isCanDeclare() {
        return canDeclare;
    }

    public void setCanDeclare(boolean canDeclare) {
        this.canDeclare = canDeclare;
    }

    /**
     * @return how the striker has been told to play, or {@code null} if a new batter is needed
     */
    public BattingAggression getStrikerAggression() {
        return strikerAggression;
    }

    public void setStrikerAggression(BattingAggression strikerAggression) {
        this.strikerAggression = strikerAggression;
    }

    public BattingAggression getNonStrikerAggression() {
        return nonStrikerAggression;
    }

    public void setNonStrikerAggression(BattingAggression nonStrikerAggression) {
        this.nonStrikerAggression = nonStrikerAggression;
    }

    /**
     * @return what declaring now would cost the batting side, if it's behind, or {@code null}
     */
    public String getDeclareWarning() {
        return declareWarning;
    }

    public void setDeclareWarning(String declareWarning) {
        this.declareWarning = declareWarning;
    }

    /**
     * @return the day on which the next over will be bowled, or 0 if the match isn't split into days
     */
    public int getDay() {
        return day;
    }

    public void setDay(int day) {
        this.day = day;
    }

    /**
     * @return the next break and how many overs away it is, e.g. {@code "Lunch in 12 overs"}, or an empty string if
     * the match isn't split into days
     */
    public String getNextBreak() {
        return nextBreak;
    }

    public void setNextBreak(String nextBreak) {
        this.nextBreak = nextBreak;
    }

    /**
     * @return the break the over just bowled has brought about, e.g. {@code "Lunch on day 1"}, or {@code null} if
     * play goes straight on
     */
    public String getIntervalTitle() {
        return intervalTitle;
    }

    public void setIntervalTitle(String intervalTitle) {
        this.intervalTitle = intervalTitle;
    }

    /**
     * @return what to call restarting play after the break, or {@code null} if there isn't one
     */
    public String getResumeLabel() {
        return resumeLabel;
    }

    public void setResumeLabel(String resumeLabel) {
        this.resumeLabel = resumeLabel;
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

    public int getOvers() {
        return overs;
    }

    public void setOvers(int overs) {
        this.overs = overs;
    }

    public String getStriker() {
        return striker;
    }

    public void setStriker(String striker) {
        this.striker = striker;
    }

    /**
     * @return e.g. "Left-handed"
     */
    public String getStrikerHand() {
        return strikerHand;
    }

    public void setStrikerHand(String strikerHand) {
        this.strikerHand = strikerHand;
    }

    public int getStrikerScore() {
        return strikerScore;
    }

    public void setStrikerScore(int strikerScore) {
        this.strikerScore = strikerScore;
    }


    public String getNonStriker() {
        return nonStriker;
    }

    public void setNonStriker(String nonStriker) {
        this.nonStriker = nonStriker;
    }

    /**
     * @return e.g. "Left-handed"
     */
    public String getNonStrikerHand() {
        return nonStrikerHand;
    }

    public void setNonStrikerHand(String nonStrikerHand) {
        this.nonStrikerHand = nonStrikerHand;
    }

    public String getError() {
        return error;
    }

    public void setError(String error) {
        this.error = error;
    }

    public int getNonStrikerScore() {
        return nonStrikerScore;
    }

    public void setNonStrikerScore(int nonStrikerScore) {
        this.nonStrikerScore = nonStrikerScore;
    }
    public String getDefaultBowler() {
        return defaultBowler;
    }

    public void setDefaultBowler(String defaultBowler) {
        this.defaultBowler = defaultBowler;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public Scorecard getScorecard() {
        return scorecard;
    }

    public void setScorecard(Scorecard scorecard) {
        this.scorecard = scorecard;
    }

    public long getMatchId() {
        return matchId;
    }

    public void setMatchId(long matchId) {
        this.matchId = matchId;
    }

    public boolean isInningsComplete() {
        return inningsComplete;
    }

    public void setInningsComplete(boolean inningsComplete) {
        this.inningsComplete = inningsComplete;
    }

    static MatchState error(String error) {
        MatchState matchState = new MatchState();
        matchState.setError(error);
        return matchState;
    }
}
