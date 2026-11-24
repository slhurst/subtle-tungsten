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
        return calculateOver(battingTeam, null, bowler, firstBatter, otherBatter, matchType, null);
    }

    public Over calculateOver(Team battingTeam, Team bowlingTeam, Player bowler, final Player firstBatter, final Player otherBatter, MatchType matchType) {
        return calculateOver(battingTeam, bowlingTeam, bowler, firstBatter, otherBatter, matchType, null);
    }

    /**
     * @param bowlingTeam where fielders for dismissals are picked from; if {@code null} no fielders are assigned
     * @param runsNeeded  the runs the batting side still needs to win, or {@code null} if it isn't chasing. The over
     *                    stops on the ball that gets them there
     */
    public Over calculateOver(Team battingTeam, Team bowlingTeam, Player bowler, final Player firstBatter, final Player otherBatter, MatchType matchType, Integer runsNeeded) {
        ImmutableList.Builder<BallResult> resultsBuilder = ImmutableList.builder();

        BallResult ballResult;
        Player striker = firstBatter;
        Player nonStriker = otherBatter;
        int runsInOver = 0;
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
            runsInOver += ballResult.runs();
            if (runsNeeded != null && runsInOver >= runsNeeded) {
                break;
            }
        }
        return new Over(bowler, resultsBuilder.build(), nonStriker, striker); //
    }

    /**
     * Picks the fielder separately from the ball calculator, so it doesn't disturb its (seeded) random stream.
     * The wicketkeeper takes every stumping and a quarter of the catches. Bowlers can take catches (caught and bowled) but not stumpings.
     */
    private static BallResult withFielder(BallResult ballResult, Team bowlingTeam, Player bowler) {
        if (bowlingTeam == null || !ballResult.wicket() || ballResult.wicketType() == null || !ballResult.wicketType().fielderRequired) {
            return ballResult;
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        WicketType type = ballResult.wicketType();
        Player keeper = bowlingTeam.wicketkeeper();
        if (keeper != null && (type == WicketType.STUMPED || (type == WicketType.CAUGHT && random.nextInt(4) == 0))) {
            return ballResult.withFielder(keeper);
        }
        List<Player> candidates = bowlingTeam.players().stream()
                .filter(p -> type != WicketType.STUMPED || !p.equals(bowler))
                .filter(p -> type != WicketType.CAUGHT || keeper == null || !p.equals(keeper))
                .toList();
        return ballResult.withFielder(candidates.get(random.nextInt(candidates.size())));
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
