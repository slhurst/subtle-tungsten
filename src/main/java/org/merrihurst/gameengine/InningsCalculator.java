package org.merrihurst.gameengine;

import com.google.common.collect.ImmutableList;
import org.merrihurst.gameengine.model.BallResult;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.model.players.Team;
import org.merrihurst.gameengine.model.scorekeeping.Innings;
import org.merrihurst.gameengine.model.scorekeeping.Over;

import java.util.function.BiFunction;
import java.util.function.Function;

public class InningsCalculator {

    private final OverCalculator overCalculator;

    public InningsCalculator(OverCalculator overCalculator) {
        this.overCalculator = overCalculator;
    }

    // TODO: function for when innings finishes?
    public Innings calculateNewInnings(Team bowlingTeam, Team battingTeam, BiFunction<Team, ImmutableList<Over>, Player> bowlerChooser, Function<ImmutableList<Over>, Boolean> shouldDeclare) {
        ImmutableList.Builder<Over> oversBuilder = ImmutableList.builder();
        Player bowler = bowlerChooser.apply(bowlingTeam, ImmutableList.of());
        Over over = overCalculator.calculateOver(battingTeam, bowler, battingTeam.getPlayers().get(0), battingTeam.getPlayers().get(1));
        oversBuilder.add(over);

        while (over.getBattersAtEndOfOver().size() == 2) {

            bowler = bowlerChooser.apply(bowlingTeam, oversBuilder.build());
            Player facing;
            Player other;
            BallResult lastBallOfOverBallResult = over.getBallResults().get(over.getBallResults().size() - 1);

            //TODO: this is shit
            if (lastBallOfOverBallResult.getRuns() % 2 == 1) {
                facing = over.getBallResults().get(over.getBallResults().size() - 1).getBatter();
                other = over.getBattersAtEndOfOver().stream().filter(p -> !p.equals(facing)).findAny().get();
            } else if (lastBallOfOverBallResult.isWicket()) {
                int highestPositionOfInBatters = over.getBattersAtEndOfOver().stream().mapToInt(player -> battingTeam.getPlayers().indexOf(player)).max().getAsInt();
                other = battingTeam.getPlayers().get(highestPositionOfInBatters);
                facing = over.getBattersAtEndOfOver().stream().filter(p -> !p.equals(other)).findAny().get();
            } else {
                other = over.getBallResults().get(over.getBallResults().size() - 1).getBatter();
                facing = over.getBattersAtEndOfOver().stream().filter(p -> !p.equals(other)).findAny().get();
            }


            over = overCalculator.calculateOver(battingTeam, bowler, facing, other);
            oversBuilder.add(over);
            //TODO: pump out over results here to front-end/persistence
        }

        return constructInningsFromOvers(oversBuilder.build());

    }

    private Innings constructInningsFromOvers(ImmutableList<Over> overs) {
        int runs = 0;
        int wickets = 0;
        for (Over over : overs) {
            for (BallResult ballResult : over.getBallResults()) {
                runs += ballResult.getRuns();
                if (ballResult.isWicket()) {
                    wickets++;
                }
            }
        }
        return new Innings(runs, wickets, overs);
    }
}
