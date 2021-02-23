package org.merrihurst.subtletungsten;

import com.google.common.collect.ImmutableList;
import com.google.common.eventbus.Subscribe;
import org.merrihurst.subtletungsten.eventbased.ShouldDeclare;
import org.merrihurst.subtletungsten.eventbased.event.InningsCompletedEvent;
import org.merrihurst.subtletungsten.eventbased.event.NewInningsEvent;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.reporting.ScorePusher;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class InningsCalculator {

    private static final Logger logger = LoggerFactory.getLogger(InningsCalculator.class);
    private final OverCalculator overCalculator;
    private final BowlerChooser bowlerChooser;
    private final ShouldDeclare shouldDeclare;
    private final MatchRepository matchRepository;
    private final ScorePusher scorePusher;

    public InningsCalculator(OverCalculator overCalculator,
                             BowlerChooser bowlerChooser,
                             ShouldDeclare shouldDeclare,
                             MatchRepository matchRepository,
                             ScorePusher scorePusher) {
        this.overCalculator = overCalculator;
        this.bowlerChooser = bowlerChooser;
        this.shouldDeclare = shouldDeclare;
        this.matchRepository = matchRepository;
        this.scorePusher = scorePusher;
    }

    @Subscribe
    public void calculateNewInnings(NewInningsEvent newInningsEvent) {
        long matchId = newInningsEvent.getMatchId();
        Team battingTeam = newInningsEvent.getBattingTeam();
        Team bowlingTeam = newInningsEvent.getBowlingTeam();
        logger.info("Created new innings for match {} with {} batting and {} bowling", matchId, battingTeam, bowlingTeam);

        ImmutableList.Builder<Over> oversBuilder = ImmutableList.builder();

        Over lastOver = null;
//        oversBuilder.add(over);
        Player previousBowler = null;
        UUID clientId = newInningsEvent.getClientId();
        do {
            if (shouldDeclare.apply(oversBuilder.build())) {
                break;
            }

            Player bowler = bowlerChooser.apply(bowlingTeam, oversBuilder.build());
            if (bowler.equals(previousBowler)) {
                if (scorePusher != null) {
                    scorePusher.unableToCompleteOver(clientId, matchId, previousBowler.getName() + " bowled the last over! Please choose someone else");
                }
                continue;
            }
            previousBowler = bowler;
            Player striker;
            Player nonStriker;
            if (lastOver == null) {
                striker = battingTeam.getPlayers().get(0);
                nonStriker = battingTeam.getPlayers().get(1);
            } else {
                striker = lastOver.getNextOverStriker();
                nonStriker = lastOver.getNextOverNonStriker();
            }

            Over thisOver = overCalculator.calculateOver(battingTeam, bowler, striker, nonStriker);
            oversBuilder.add(thisOver);
            if (scorePusher != null) {
                ImmutableList<Over> overs = oversBuilder.build();
                Innings innings = constructInningsFromOvers(overs);
                scorePusher.overCompleted(clientId, matchId, innings, thisOver.getNextOverStriker(), thisOver.getNextOverNonStriker(), bowler);
            }
            lastOver = thisOver;
        } while (lastOver.getNextOverNonStriker() != null && lastOver.getNextOverStriker() != null);

        Innings innings = constructInningsFromOvers(oversBuilder.build());
        matchRepository.addInnings(clientId, matchId, innings);
        if (scorePusher != null) {
            scorePusher.completedInnings(new InningsCompletedEvent(clientId, matchId, innings));
        }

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
