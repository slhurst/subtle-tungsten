package org.merrihurst.gameengine;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import org.merrihurst.gameengine.model.Result;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.model.players.Team;
import org.merrihurst.gameengine.model.scorekeeping.Over;

public class OverCalculator {

    private final BallCalculator ballCalculator;

    public OverCalculator(BallCalculator ballCalculator) {
        this.ballCalculator = ballCalculator;
    }

    public Over calculateOver(Team battingTeam, Player bowler, Player firstBatter, Player otherBatter) {
        ImmutableList.Builder<Player> playersBuilder = ImmutableList.builder();
        ImmutableList.Builder<Result> resultsBuilder = ImmutableList.builder();

        Result result;
        Player batter = firstBatter;
        for (int i = 1; i <= 6; i++) {
            result = ballCalculator.calculateBall(bowler, batter);
            playersBuilder.add(batter);
            resultsBuilder.add(result);
            Player newBatter = calculateNextBatter(battingTeam, batter, otherBatter, result);
            if (newBatter == null) {
                return new Over(bowler, playersBuilder.build(), resultsBuilder.build(), ImmutableSet.of(otherBatter));
            }
            if (newBatter.equals(otherBatter)) {
                otherBatter = batter;
            }
            batter = newBatter;
        }
        return new Over(bowler, playersBuilder.build(), resultsBuilder.build(), ImmutableSet.of(batter, otherBatter));
    }

    private Player calculateNextBatter(Team team, Player currentBatter, Player otherBatter, Result result) {
        // TODO: handle edge cases, e.g. run outs, crossing while out caught
        if (result == null) {
            return currentBatter;
        }
        if (result.runs % 2 == 1) {
            return otherBatter;
        }
        if (result.wicket) {
            int outPosition = team.players.indexOf(currentBatter);
            int stillInPosition = team.players.indexOf(otherBatter);
            int newPosition = Math.max(outPosition, stillInPosition) + 1;
            if (newPosition >= team.players.size()) {
                return null;
            }
            return team.players.get(newPosition);
        }
        return currentBatter;
    }
}
