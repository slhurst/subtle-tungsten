package org.merrihurst.gameengine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.model.players.Team;
import org.merrihurst.gameengine.model.scorekeeping.Over;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

public class BasedOnPreviousSpellBowlerChooser implements BowlerChooser {

    @Override
    public Player apply(Team team, ImmutableList<Over> previousOvers) {
        Player lastBowlerThisEnd = null;
        Player lastBowlerOtherEnd = null;
        Player lastButOneBowlerThisEnd = null;
        switch (previousOvers.size()) {
            case 0:
                break;
            case 1:
                lastBowlerOtherEnd = previousOvers.get(previousOvers.size() - 1).getBowler();
                break;
            case 2:
                lastBowlerOtherEnd = previousOvers.get(previousOvers.size() - 1).getBowler();
                lastBowlerThisEnd = previousOvers.get(previousOvers.size() - 2).getBowler();
                break;
            default:
                lastBowlerOtherEnd = previousOvers.get(previousOvers.size() - 1).getBowler();
                lastBowlerThisEnd = previousOvers.get(previousOvers.size() - 2).getBowler();
                lastButOneBowlerThisEnd = previousOvers.get(previousOvers.size() - 3).getBowler();
        }
        if (newBowlerNeeded(previousOvers, lastBowlerThisEnd)) {
            for (Player player : sortTeamByBowling(team)) {
                if (player.equals(lastBowlerOtherEnd) || player.equals(lastBowlerThisEnd) || player.equals(lastButOneBowlerThisEnd)) {
                    continue;
                }
                return player;
            }
        } else {
            return lastBowlerThisEnd;
        }
        return null;
    }

    private boolean newBowlerNeeded(ImmutableList<Over> previousOvers, Player lastBowler) {
        if (lastBowler == null) {
            return true;
        }
        ImmutableList.Builder<Over> spellBuilder = ImmutableList.builder();
        for (int i = previousOvers.size() - 2; i >= 0; i -= 2) {
            Over over = previousOvers.get(i);
            if (!over.getBowler().equals(lastBowler)) {
                break;
            }
            spellBuilder.add(over);
        }
        ImmutableList<Over> spell = spellBuilder.build();

        long wickets = spell.stream().flatMap(o -> o.getBallResults().stream()).filter(result -> result.isWicket()).count();

        return spell.size() >= 5 + wickets;

    }

    private List<Player> sortTeamByBowling(Team team) {
        return team.getPlayers().stream().sorted((p1, p2) -> Integer.compare(p2.bowlingAttributes.overallRating, p1.bowlingAttributes.overallRating)).collect(Collectors.toList());
    }


}
