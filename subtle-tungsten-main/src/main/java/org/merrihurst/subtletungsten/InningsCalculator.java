package org.merrihurst.subtletungsten;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.api.dto.toclient.InningsState;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class InningsCalculator {

    private static final Logger logger = LoggerFactory.getLogger(InningsCalculator.class);
    private final OverCalculator overCalculator;

    public InningsCalculator(OverCalculator overCalculator) {
        this.overCalculator = overCalculator;
    }

    public InningsState calculateNextOver(Innings innings, Player bowler) {
        return switch (innings.getStatus()) {
            case NEW, IN_PROGRESS -> doOverCalculation(innings, bowler);
            case PAUSED ->
                    new InningsState(null, null, null, null, false, "Innings is paused! Please resume via main menu");
            case COMPLETE ->
                    new InningsState(null, null, null, null, false, "Innings is already complete! Please start the next one");
        };
    }

    private InningsState doOverCalculation(Innings innings, Player bowler) {
        ImmutableList<Over> previousOvers = innings.getOvers();
        Over previousOver = previousOvers.isEmpty() ? null : previousOvers.get(previousOvers.size() - 1);
        Player previousBowler = previousOver == null ? null : previousOver.getBowler();
        if (bowler.equals(previousBowler)) {
            return new InningsState(null, null, null, null, false, previousBowler.getName() + " bowled the last over! Please choose someone else");
        }
        Player striker;
        Player nonStriker;
        Team battingTeam = innings.getBattingTeam();
        if (previousOver == null) {
            striker = battingTeam.players().get(0);
            nonStriker = battingTeam.players().get(1);
        } else {
            striker = previousOver.getNextOverStriker();
            nonStriker = previousOver.getNextOverNonStriker();
        }

        Over thisOver = overCalculator.calculateOver(battingTeam, bowler, striker, nonStriker, innings.getBowlingTeam());

        innings.addOver(thisOver);
        return new InningsState(innings, thisOver.getNextOverStriker(), thisOver.getNextOverNonStriker(), bowler, innings.getStatus() == InningsStatus.COMPLETE, null);
    }

}
