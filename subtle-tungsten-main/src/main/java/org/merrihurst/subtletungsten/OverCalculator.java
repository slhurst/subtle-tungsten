package org.merrihurst.subtletungsten;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.springframework.stereotype.Component;

@Component
public class OverCalculator {

    private final BallCalculator ballCalculator;

    public OverCalculator(BallCalculator ballCalculator) {
        this.ballCalculator = ballCalculator;
    }

    public Over calculateOver(Team battingTeam, Player bowler, final Player firstBatter, final Player otherBatter, MatchType matchType) {
        ImmutableList.Builder<BallResult> resultsBuilder = ImmutableList.builder();

        BallResult ballResult;
        Player striker = firstBatter;
        Player nonStriker = otherBatter;
        for (int i = 1; i <= 6; i++) {
            ballResult = ballCalculator.calculateBall(bowler, striker, matchType);
            resultsBuilder.add(ballResult);
            Player newBatter = calculateNextBatter(battingTeam, striker, nonStriker, ballResult);
            if (newBatter == null) {
                return new Over(bowler, resultsBuilder.build(), null, nonStriker);
            }
            if (newBatter.equals(nonStriker)) {
                nonStriker = striker;
            }
            striker = newBatter;
        }
        return new Over(bowler, resultsBuilder.build(), nonStriker, striker); //
    }

    private Player calculateNextBatter(Team team, Player currentBatter, Player otherBatter, BallResult ballResult) {
        // TODO: handle edge cases, e.g. run outs, crossing while out caught
        if (ballResult == null) {
            return currentBatter;
        }
        if (ballResult.getRuns() % 2 == 1) {
            return otherBatter;
        }
        if (ballResult.isWicket()) {
            int outPosition = team.players().indexOf(currentBatter);
            int stillInPosition = team.players().indexOf(otherBatter);
            int newPosition = Math.max(outPosition, stillInPosition) + 1;
            if (newPosition >= team.players().size()) {
                return null;
            }
            return team.players().get(newPosition);
        }
        return currentBatter;
    }
}
