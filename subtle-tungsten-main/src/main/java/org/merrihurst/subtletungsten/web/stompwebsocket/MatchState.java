package org.merrihurst.subtletungsten.web.stompwebsocket;

public class MatchState {
    int runs;
    int wickets;
    int overs;
    String striker;
    int strikerScore;
    String nonStriker;
    String error;
    int nonStrikerScore;
    String defaultBowler;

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
}
