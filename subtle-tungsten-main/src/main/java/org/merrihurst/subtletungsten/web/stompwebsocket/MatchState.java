package org.merrihurst.subtletungsten.web.stompwebsocket;

import org.merrihurst.subtletungsten.web.Scorecard;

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
    String intervalTitle;
    String resumeLabel;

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
