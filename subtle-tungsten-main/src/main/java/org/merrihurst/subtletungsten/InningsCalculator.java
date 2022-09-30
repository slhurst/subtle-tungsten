package org.merrihurst.subtletungsten;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.api.dto.toclient.InningsState;
import org.merrihurst.subtletungsten.eventbased.ShouldDeclare;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class InningsCalculator {

    private static final Logger logger = LoggerFactory.getLogger(InningsCalculator.class);
    private final OverCalculator overCalculator;
    private final ShouldDeclare shouldDeclare;

    public InningsCalculator(OverCalculator overCalculator,
                             ShouldDeclare shouldDeclare) {
        this.overCalculator = overCalculator;
        this.shouldDeclare = shouldDeclare;
    }

    public InningsState calculateNextOver(UUID clientId, Long matchId, Innings innings, Player bowler) {
        switch (innings.getStatus()) {
            case NEW:
            case IN_PROGRESS:
                return doOverCalculation(innings, bowler, clientId, matchId);
            case PAUSED:
                return new InningsState(null, null, null, null, false, "Innings is paused! Please resume via main menu");
            case COMPLETE:
                return new InningsState(null, null, null, null, false, "Innings is already complete! Please start the next one");
        }
        return null;
    }

    private InningsState doOverCalculation(Innings innings, Player bowler, UUID clientId, long matchId) {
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
            striker = battingTeam.getPlayers().get(0);
            nonStriker = battingTeam.getPlayers().get(1);
        } else {
            striker = previousOver.getNextOverStriker();
            nonStriker = previousOver.getNextOverNonStriker();
        }

        Over thisOver = overCalculator.calculateOver(battingTeam, bowler, striker, nonStriker);

        ImmutableList.Builder<Over> builder = ImmutableList.builder();
        ImmutableList<Over> overs = builder.addAll(innings.getOvers()).add(thisOver).build();
        innings.addOver(thisOver);

        boolean inningsComplete = allOut(thisOver) || shouldDeclare.apply(overs);
        if (inningsComplete) {
            innings.setStatus(InningsStatus.COMPLETE);
        }
        return new InningsState(innings, striker, nonStriker, bowler, inningsComplete, null);
    }

    private boolean allOut(Over thisOver) {
        return thisOver.getNextOverNonStriker() == null || thisOver.getNextOverStriker() == null;
    }
}
