package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.function.BiFunction;

/**
 * Chooses the computer's bowler for the next over, from its team and the overs bowled so far in the innings.
 * <p>
 * It's told the {@link MatchStage}, which any captain can see, but never how the pitch is actually playing:
 * like a real captain, it has to judge the conditions from what's commonly known about how pitches wear.
 */
public interface BowlerChooser extends BiFunction<Team, ImmutableList<Over>, Player> {

    /**
     * @return the bowler for the next over
     */
    Player choose(Team team, ImmutableList<Over> previousOvers, MatchStage stage);

    /**
     * Chooses for an innings that isn't part of a match (see {@link MatchStage#NO_MATCH}).
     */
    @Override
    default Player apply(Team team, ImmutableList<Over> previousOvers) {
        return choose(team, previousOvers, MatchStage.NO_MATCH);
    }
}
