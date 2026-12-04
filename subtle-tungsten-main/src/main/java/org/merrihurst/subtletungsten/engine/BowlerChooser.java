package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.List;

/**
 * Chooses the computer's bowler for the next over, from its team and the overs bowled so far in the innings.
 * <p>
 * It's told the {@link MatchStage}, which any captain can see, but never how the pitch is actually playing:
 * like a real captain, it has to judge the conditions from what's commonly known about how pitches wear. An innings
 * outside a match passes {@link MatchStage#NO_MATCH}, explicitly, so a caller can't forget the stage by accident.
 */
public interface BowlerChooser {

    /**
     * @param maxOversPerBowler the most overs one bowler may bowl in the innings, as
     *                          {@code Innings.getMaxOversPerBowler()} gives it; the chooser never picks a bowler who
     *                          has bowled them all
     * @param batters           the batters at the crease for the start of the over, as
     *                          {@code Innings.battersAtTheCrease()} gives them, so the chooser can pick a bowler who
     *                          suits them. It may be empty (once the side is all out, say), and then no matchup counts
     * @return the bowler for the next over
     */
    Player choose(Team team, ImmutableList<Over> previousOvers, int maxOversPerBowler, MatchStage stage,
                  List<Player> batters);
}
