package org.merrihurst.subtletungsten.api.dto.toclient;

import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.HashMap;
import java.util.Map;

public class InningsState {
    private Innings innings;
    private Player striker;
    private Player nonStriker;
    private Player bowler;
    private boolean inningsComplete;
    private String error;
    private Map<String, Integer> playerToScore;

    public InningsState() {
    }

    public InningsState(Innings innings, Player striker, Player nonStriker, Player bowler, boolean inningsComplete, String error) {
        this.innings = innings;
        this.striker = striker;
        this.nonStriker = nonStriker;
        this.bowler = bowler;
        this.inningsComplete = inningsComplete;
        this.error = error;
        this.playerToScore = generatePlayerScores(innings);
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

    public Map<String, Integer> getPlayerToScore() {
        return playerToScore;
    }

    public void setPlayerToScore(Map<String, Integer> playerToScore) {
        this.playerToScore = playerToScore;
    }



    private Map<String, Integer> generatePlayerScores(Innings innings) {
        if (innings == null) {
            return Map.of();
        }

        Map<String, Integer> playerScores = new HashMap<>(11);
        innings.getBattingTeam().getPlayers().forEach(p -> playerScores.put(p.getName(), 0));
        for (Over over : innings.getOvers()) {
            for (BallResult ballResult : over.getBallResults()) {
                String striker = ballResult.getBatter().getName();
                Integer score = playerScores.get(striker);
                Integer newScore = (score == null) ? ballResult.getRuns() : (score + ballResult.getRuns());
                playerScores.put(striker, newScore);
            }
        }

        return playerScores;
    }
}
