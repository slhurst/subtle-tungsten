package org.merrihurst.subtletungsten;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.api.dto.toclient.InningsState;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.springframework.stereotype.Component;

@Component
public class InningsCalculator {

    private final OverCalculator overCalculator;

    public InningsCalculator(OverCalculator overCalculator) {
        this.overCalculator = overCalculator;
    }

    public InningsState calculateNextOver(Innings innings, Player bowler) {
        // Innings is mutable; stop two requests adding overs to the same innings at once
        synchronized (innings) {
            return switch (innings.getStatus()) {
                case NEW, IN_PROGRESS -> doOverCalculation(innings, bowler);
                case PAUSED ->
                        new InningsState(null, null, null, null, false, "Innings is paused! Please resume via main menu");
                // Report completion rather than an error, so the client moves on to the end of the innings
                case COMPLETE -> new InningsState(innings, null, null, null, true, null);
            };
        }
    }

    private InningsState doOverCalculation(Innings innings, Player bowler) {
        ImmutableList<Over> previousOvers = innings.getOvers();
        Over previousOver = previousOvers.isEmpty() ? null : previousOvers.getLast();
        Player previousBowler = previousOver == null ? null : previousOver.bowler();
        if (bowler.equals(previousBowler)) {
            return new InningsState(null, null, null, null, false, previousBowler.name() + " bowled the last over! Please choose someone else");
        }
        if (!innings.getBowlingTeam().players().contains(bowler)) {
            return new InningsState(null, null, null, null, false, bowler.name() + " isn't in the " + innings.getBowlingTeam().name() + " XI! Please choose someone else");
        }
        if (bowler.equals(innings.getBowlingTeam().wicketkeeper())) {
            return new InningsState(null, null, null, null, false, bowler.name() + " is the wicketkeeper and can't bowl! Please choose someone else");
        }
        Player striker;
        Player nonStriker;
        Team battingTeam = innings.getBattingTeam();
        if (previousOver == null) {
            striker = battingTeam.players().getFirst();
            nonStriker = battingTeam.players().get(1);
        } else {
            striker = previousOver.nextOverStriker();
            nonStriker = previousOver.nextOverNonStriker();
        }

        Over thisOver = overCalculator.calculateOver(battingTeam, innings.getBowlingTeam(), bowler, striker, nonStriker, innings.getMatchType(),
                innings.getRunsToWin() == null ? null : innings.getRunsToWin() - innings.getRuns());

        innings.addOver(thisOver);
        return new InningsState(innings, thisOver.nextOverStriker(), thisOver.nextOverNonStriker(), bowler, innings.getStatus() == InningsStatus.COMPLETE, null);
    }

}
