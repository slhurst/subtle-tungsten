package org.merrihurst.gameengine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.gameengine.model.Result;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.model.players.Team;
import org.merrihurst.gameengine.model.scorekeeping.Innings;
import org.merrihurst.gameengine.model.scorekeeping.Over;

import java.util.function.BiFunction;

public class InningsCalculator {

    private final OverCalculator overCalculator;

    public InningsCalculator(OverCalculator overCalculator) {
        this.overCalculator = overCalculator;
    }

    // TODO: function for when innings finishes?
    public Innings calculateNewInnings(Team bowlingTeam, Team battingTeam, BiFunction<Team, Player, Player> bowlerChooser) {
        ImmutableList.Builder<Over> oversBuilder = ImmutableList.builder();
        Player bowler = bowlerChooser.apply(bowlingTeam, null);
        Over over = overCalculator.calculateOver(battingTeam, bowler, battingTeam.players.get(0), battingTeam.players.get(1));
        oversBuilder.add(over);

        while (over.battersAtEndOfOver.size() == 2) {
            bowler = bowlerChooser.apply(bowlingTeam, bowler);
            Player facing;
            Player other;
            Result lastBallOfOverResult = over.results.get(over.results.size() - 1);

            //TODO: this is shit
            if (lastBallOfOverResult.runs % 2 == 1) {
                facing = over.playerWhoFaced.get(over.playerWhoFaced.size() - 1);
                other = over.battersAtEndOfOver.stream().filter(p -> !p.equals(facing)).findAny().get();
            } else {
                other = over.playerWhoFaced.get(over.playerWhoFaced.size() - 1);
                facing = over.battersAtEndOfOver.stream().filter(p -> !p.equals(other)).findAny().get();
            }


            over = overCalculator.calculateOver(battingTeam, bowler, facing, other);
            oversBuilder.add(over);
        }

        return constructInningsFromOvers(oversBuilder.build());

    }

    private Innings constructInningsFromOvers(ImmutableList<Over> overs) {
        int runs = 0;
        int wickets = 0;
        for (Over over : overs) {
            for (Result result : over.results) {
                runs += result.runs;
                if (result.wicket) {
                    wickets++;
                }
            }
        }
        return new Innings(runs, wickets, overs);
    }
}
