package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

@Component
public class BasedOnPreviousSpellBowlerChooser implements BowlerChooser {

    private static final Comparator<Player> BEST_BOWLER_FIRST =
            Comparator.comparingInt((Player p) -> p.bowlingAttributes().overallRating()).reversed();

    @Override
    public Player apply(Team team, ImmutableList<Over> previousOvers) {
        int size = previousOvers.size();
        Player lastBowlerOtherEnd = size >= 1 ? previousOvers.get(size - 1).bowler() : null;
        Player lastBowlerThisEnd = size >= 2 ? previousOvers.get(size - 2).bowler() : null;
        Player lastButOneBowlerThisEnd = size >= 3 ? previousOvers.get(size - 3).bowler() : null;

        if (!newBowlerNeeded(previousOvers, lastBowlerThisEnd)) {
            return lastBowlerThisEnd;
        }
        return sortTeamByBowling(team).stream()
                .filter(player -> !player.equals(team.wicketkeeper())
                        && !player.equals(lastBowlerOtherEnd)
                        && !player.equals(lastBowlerThisEnd)
                        && !player.equals(lastButOneBowlerThisEnd))
                .findFirst()
                .orElse(null);
    }

    private boolean newBowlerNeeded(ImmutableList<Over> previousOvers, Player lastBowler) {
        if (lastBowler == null) {
            return true;
        }
        ImmutableList.Builder<Over> spellBuilder = ImmutableList.builder();
        for (int i = previousOvers.size() - 2; i >= 0; i -= 2) {
            Over over = previousOvers.get(i);
            if (!over.bowler().equals(lastBowler)) {
                break;
            }
            spellBuilder.add(over);
        }
        ImmutableList<Over> spell = spellBuilder.build();

        long wickets = spell.stream().flatMap(o -> o.ballResults().stream()).filter(BallResult::wicket).count();

        return spell.size() >= 5 + wickets;
    }

    private List<Player> sortTeamByBowling(Team team) {
        return team.players().stream().sorted(BEST_BOWLER_FIRST).toList();
    }
}
