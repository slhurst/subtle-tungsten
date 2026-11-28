package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.function.BiFunction;

/**
 * Interface to simplify the definitions - a function to choose a player (the bowler) from inputs of the team and the list of previous overs
 */
public interface BowlerChooser extends BiFunction<Team, ImmutableList<Over>, Player> {
}
