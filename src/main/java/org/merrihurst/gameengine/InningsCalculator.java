package org.merrihurst.gameengine;

import com.google.common.collect.ImmutableList;
import com.google.common.eventbus.EventBus;
import com.google.common.eventbus.Subscribe;
import org.merrihurst.gameengine.eventbased.ShouldDeclare;
import org.merrihurst.gameengine.eventbased.event.InningsCompletedEvent;
import org.merrihurst.gameengine.eventbased.event.NewInningsEvent;
import org.merrihurst.gameengine.eventbased.event.OverCompletedEvent;
import org.merrihurst.gameengine.model.BallResult;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.model.players.Team;
import org.merrihurst.gameengine.model.scorekeeping.Innings;
import org.merrihurst.gameengine.model.scorekeeping.Over;
import org.merrihurst.gameengine.repository.MatchRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class InningsCalculator {

    private static final Logger logger = LoggerFactory.getLogger(InningsCalculator.class);
    private final OverCalculator overCalculator;
    private final BowlerChooser bowlerChooser;
    private final ShouldDeclare shouldDeclare;
    private final MatchRepository matchRepository;
    private EventBus reportingBus;

    public InningsCalculator(OverCalculator overCalculator,
                             BowlerChooser bowlerChooser,
                             ShouldDeclare shouldDeclare,
                             MatchRepository matchRepository) {
        this.overCalculator = overCalculator;
        this.bowlerChooser = bowlerChooser;
        this.shouldDeclare = shouldDeclare;
        this.matchRepository = matchRepository;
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

        do {
            if (shouldDeclare.apply(oversBuilder.build())) {
                break;
            }

            //FIXME: something weird happens here with a different bowler
            Player bowler = bowlerChooser.apply(bowlingTeam, oversBuilder.build());
            Player striker;
            Player nonStriker;

            if (lastOver != null) {
                BallResult lastBallOfOverBallResult = lastOver.getBallResults().get(lastOver.getBallResults().size() - 1);

                //TODO: this is shit
                if (lastBallOfOverBallResult.getRuns() % 2 == 1) {
                    striker = lastOver.getBallResults().get(lastOver.getBallResults().size() - 1).getBatter();
                    nonStriker = lastOver.getBattersAtEndOfOver().stream().filter(p -> !p.equals(striker)).findAny().get();
                } else if (lastBallOfOverBallResult.isWicket()) {
                    int highestPositionOfInBatters = lastOver.getBattersAtEndOfOver().stream().mapToInt(player -> battingTeam.getPlayers().indexOf(player)).max().getAsInt();
                    nonStriker = battingTeam.getPlayers().get(highestPositionOfInBatters);
                    striker = lastOver.getBattersAtEndOfOver().stream().filter(p -> !p.equals(nonStriker)).findAny().get();
                } else {
                    nonStriker = lastOver.getBallResults().get(lastOver.getBallResults().size() - 1).getBatter();
                    striker = lastOver.getBattersAtEndOfOver().stream().filter(p -> !p.equals(nonStriker)).findAny().get();
                }
            } else {
                striker = battingTeam.getPlayers().get(0);
                nonStriker = battingTeam.getPlayers().get(1);
            }


            lastOver = overCalculator.calculateOver(battingTeam, bowler, striker, nonStriker);
            oversBuilder.add(lastOver);
            if (reportingBus != null) {
                reportingBus.post(new OverCompletedEvent(matchId, lastOver, newInningsEvent.getClientId()));
            }
            //TODO: pump out over results here to front-end/persistence
        } while (lastOver.getBattersAtEndOfOver().size() == 2);

        Innings innings = constructInningsFromOvers(oversBuilder.build());
        matchRepository.addInnings(newInningsEvent.getClientId(), matchId, innings);
        if (reportingBus != null) {
            reportingBus.post(new InningsCompletedEvent(newInningsEvent.getClientId(), matchId, innings));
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

    public void setReportingBus(EventBus reportingBus) {
        this.reportingBus = reportingBus;
    }

}
