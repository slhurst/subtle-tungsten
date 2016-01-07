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

        Over lastOver = null;
//        oversBuilder.add(over);

        do {
            if (shouldDeclare.apply(oversBuilder.build())) {
                break;
            }

            Player bowler = bowlerChooser.apply(bowlingTeam, oversBuilder.build());
            Player facing;
            Player other;

            if (lastOver != null) {
                BallResult lastBallOfOverBallResult = lastOver.getBallResults().get(lastOver.getBallResults().size() - 1);

                //TODO: this is shit
                if (lastBallOfOverBallResult.getRuns() % 2 == 1) {
                    facing = lastOver.getBallResults().get(lastOver.getBallResults().size() - 1).getBatter();
                    other = lastOver.getBattersAtEndOfOver().stream().filter(p -> !p.equals(facing)).findAny().get();
                } else if (lastBallOfOverBallResult.isWicket()) {
                    int highestPositionOfInBatters = lastOver.getBattersAtEndOfOver().stream().mapToInt(player -> battingTeam.getPlayers().indexOf(player)).max().getAsInt();
                    other = battingTeam.getPlayers().get(highestPositionOfInBatters);
                    facing = lastOver.getBattersAtEndOfOver().stream().filter(p -> !p.equals(other)).findAny().get();
                } else {
                    other = lastOver.getBallResults().get(lastOver.getBallResults().size() - 1).getBatter();
                    facing = lastOver.getBattersAtEndOfOver().stream().filter(p -> !p.equals(other)).findAny().get();
                }
            } else {
                facing = battingTeam.getPlayers().get(0);
                other = battingTeam.getPlayers().get(1);
            }


            lastOver = overCalculator.calculateOver(battingTeam, bowler, facing, other);
            oversBuilder.add(lastOver);
            //TODO: pump out over results here to front-end/persistence
        } while (lastOver.getBattersAtEndOfOver().size() == 2);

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
