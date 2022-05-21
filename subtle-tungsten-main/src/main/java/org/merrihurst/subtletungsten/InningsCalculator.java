package org.merrihurst.subtletungsten;

import com.google.common.collect.ImmutableList;
import com.google.common.eventbus.Subscribe;
import org.merrihurst.subtletungsten.api.dto.toclient.InningsState;
import org.merrihurst.subtletungsten.eventbased.ShouldDeclare;
import org.merrihurst.subtletungsten.eventbased.event.NewInningsEvent;
import org.merrihurst.subtletungsten.eventbased.event.NextOverEvent;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.reporting.ScorePusher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class InningsCalculator {

    private static final Logger logger = LoggerFactory.getLogger(InningsCalculator.class);
    private final OverCalculator overCalculator;
    private final ShouldDeclare shouldDeclare;
    private final ScorePusher scorePusher;

    public InningsCalculator(OverCalculator overCalculator,
                             ShouldDeclare shouldDeclare,
                             ScorePusher scorePusher) {
        this.overCalculator = overCalculator;
        this.shouldDeclare = shouldDeclare;
        this.scorePusher = scorePusher;
    }

    @Subscribe
    public void calculateNewInnings(NewInningsEvent newInningsEvent) {
//        long matchId = newInningsEvent.getMatchId();
//        Team battingTeam = newInningsEvent.getBattingTeam();
//        Team bowlingTeam = newInningsEvent.getBowlingTeam();
//        logger.info("Created new innings for match {} with {} batting and {} bowling", matchId, battingTeam, bowlingTeam);
//
//        ImmutableList.Builder<Over> oversBuilder = ImmutableList.builder();
//
//        Over lastOver = null;
////        oversBuilder.add(over);
//        Player previousBowler = null;
//        UUID clientId = newInningsEvent.getClientId();
//        do {
//            if (shouldDeclare.apply(oversBuilder.build())) {
//                break;
//            }
//
//            Player bowler = bowlerChooser.apply(bowlingTeam, oversBuilder.build());
//            if (bowler.equals(previousBowler)) {
//                if (scorePusher != null) {
//                    scorePusher.unableToCompleteOver(clientId, matchId, previousBowler.getName() + " bowled the last over! Please choose someone else");
//                }
//                continue;
//            }
//            previousBowler = bowler;
//            Player striker;
//            Player nonStriker;
//            if (lastOver == null) {
//                striker = battingTeam.getPlayers().get(0);
//                nonStriker = battingTeam.getPlayers().get(1);
//            } else {
//                striker = lastOver.getNextOverStriker();
//                nonStriker = lastOver.getNextOverNonStriker();
//            }
//
//            Over thisOver = overCalculator.calculateOver(battingTeam, bowler, striker, nonStriker);
//            oversBuilder.add(thisOver);
//            if (scorePusher != null) {
//                ImmutableList<Over> overs = oversBuilder.build();
//                Innings innings = constructInningsFromOvers(overs);
//                scorePusher.overCompleted(clientId, matchId, innings, thisOver.getNextOverStriker(), thisOver.getNextOverNonStriker(), bowler);
//            }
//            lastOver = thisOver;
//        } while (allOut(lastOver));
//
//        Innings innings = constructInningsFromOvers(oversBuilder.build());
//        matchRepository.addInnings(clientId, matchId, innings);
//        if (scorePusher != null) {
//            scorePusher.completedInnings(new InningsCompletedEvent(clientId, matchId, innings));
//        }

    }

    @Subscribe
    public InningsState calculateNextOver(NextOverEvent nextOverEvent) {
        Innings innings = nextOverEvent.getInnings();
        switch (innings.getStatus()) {
            case NEW:
            case IN_PROGRESS:
                return doOverCalculation(innings, nextOverEvent.getBowler(), nextOverEvent.getClientId(), nextOverEvent.getMatchId());
            case PAUSED:
                return new InningsState(null, null, null, null, false, "Innings is paused! Please resume via main menu");
            case COMPLETE:
                return new InningsState(null, null, null, null, false, "Innings is already complete! Please start the next one");
        }
        return null;
    }

    private InningsState doOverCalculation(Innings innings, Player bowler, UUID clientId, long matchId) {
        ImmutableList<Over> previousOvers = ImmutableList.copyOf(innings.getOvers());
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
        Innings newInnings = new Innings(overs, innings.getBowlingTeam(), battingTeam);
        if (scorePusher != null) {
            scorePusher.overCompleted(clientId, matchId, newInnings, thisOver.getNextOverStriker(), thisOver.getNextOverNonStriker(), bowler);
        }


        boolean inningsComplete = allOut(thisOver) || shouldDeclare.apply(overs);
        if (inningsComplete) {
            newInnings.setStatus(InningsStatus.COMPLETE);
        }
        return new InningsState(newInnings, striker, nonStriker, bowler, inningsComplete, null);
    }

    private boolean allOut(Over thisOver) {
        return thisOver.getNextOverNonStriker() == null || thisOver.getNextOverStriker() == null;
    }

}
