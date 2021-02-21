package org.merrihurst.subtletungsten.api.dto.toclient;

import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

public class InningsState {
    private Innings innings;
    private Player striker;
    private Player nonStriker;
    private Player bowler;
    private boolean inningsComplete;
    private String error;

    public InningsState() {
    }

    public InningsState(Innings innings, Player striker, Player nonStriker, Player bowler, boolean inningsComplete, String error) {
        this.innings = innings;
        this.striker = striker;
        this.nonStriker = nonStriker;
        this.bowler = bowler;
        this.inningsComplete = inningsComplete;
        this.error = error;
    }

    public Innings getInnings() {
        return innings;
    }

    public void setInnings(Innings innings) {
        this.innings = innings;
    }

    public Player getStriker() {
        return striker;
    }

    public void setStriker(Player striker) {
        this.striker = striker;
    }

    public Player getNonStriker() {
        return nonStriker;
    }

    public void setNonStriker(Player nonStriker) {
        this.nonStriker = nonStriker;
    }

    public Player getBowler() {
        return bowler;
    }

    public void setBowler(Player bowler) {
        this.bowler = bowler;
    }

    public boolean isInningsComplete() {
        return inningsComplete;
    }

    public void setInningsComplete(boolean inningsComplete) {
        this.inningsComplete = inningsComplete;
    }

    public String getError() {
        return error;
    }

    public void setError(String error) {
        this.error = error;
    }
}
