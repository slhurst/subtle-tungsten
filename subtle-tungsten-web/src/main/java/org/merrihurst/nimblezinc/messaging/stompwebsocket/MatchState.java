package org.merrihurst.nimblezinc.messaging.stompwebsocket;

public class MatchState {
//    List<Innings> completedInnings;
//    int inningsOfMatch;
    int runs;
    int wickets;
    int overs;
    String striker;
    int strikerScore;
    String nonStriker;
    String error;
    int nonStrikerScore;

//    public List<Innings> getCompletedInnings() {
//        return completedInnings;
//    }
//
//    public void setCompletedInnings(List<Innings> completedInnings) {
//        this.completedInnings = completedInnings;
//    }
//
//    public int getInningsOfMatch() {
//        return inningsOfMatch;
//    }
//
//    public void setInningsOfMatch(int inningsOfMatch) {
//        this.inningsOfMatch = inningsOfMatch;
//    }
//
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


}
