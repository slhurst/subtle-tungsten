package org.merrihurst.subtletungsten;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Component
public class OverCalculator {

    private final BallCalculator ballCalculator;

    public OverCalculator(BallCalculator ballCalculator) {
        this.ballCalculator = ballCalculator;
    }

    public Over calculateOver(Team battingTeam, Player bowler, final Player firstBatter, final Player otherBatter, MatchType matchType) {
        return calculateOver(battingTeam, null, bowler, firstBatter, otherBatter, matchType);
    }

    /**
     * @param bowlingTeam where fielders for dismissals are picked from; if {@code null} no fielders are assigned
     */
    public Over calculateOver(Team battingTeam, Team bowlingTeam, Player bowler, final Player firstBatter, final Player otherBatter, MatchType matchType) {
        ImmutableList.Builder<BallResult> resultsBuilder = ImmutableList.builder();

        BallResult ballResult;
        Player striker = firstBatter;
        Player nonStriker = otherBatter;
        for (int i = 1; i <= 6; i++) {
            ballResult = ballCalculator.calculateBall(bowler, striker, matchType);
            ballResult = withFielder(ballResult, bowlingTeam, bowler);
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

    /**
     * Picks the fielder separately from the ball calculator, so it doesn't disturb its (seeded) random stream.
     * Only a run out can involve the bowler; they can't take a catch or a stumping.
     */
    private static BallResult withFielder(BallResult ballResult, Team bowlingTeam, Player bowler) {
        if (bowlingTeam == null || !ballResult.wicket() || ballResult.wicketType() == null || !ballResult.wicketType().fielderRequired) {
            return ballResult;
        }
        List<Player> candidates = bowlingTeam.players().stream()
                .filter(p -> ballResult.wicketType() == WicketType.RUN_OUT || !p.equals(bowler))
                .toList();
        return ballResult.withFielder(candidates.get(ThreadLocalRandom.current().nextInt(candidates.size())));
    }

    private Player calculateNextBatter(Team team, Player currentBatter, Player otherBatter, BallResult ballResult) {
        // TODO: handle edge cases, e.g. run outs, crossing while out caught
        if (ballResult == null) {
            return currentBatter;
        }
        if (ballResult.runs() % 2 == 1) {
            return otherBatter;
        }
        if (ballResult.wicket()) {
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
