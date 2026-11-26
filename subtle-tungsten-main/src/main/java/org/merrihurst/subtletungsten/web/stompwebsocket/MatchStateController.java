package org.merrihurst.subtletungsten.web.stompwebsocket;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.InningsCalculator;
import org.merrihurst.subtletungsten.api.dto.toclient.InningsState;
import org.merrihurst.subtletungsten.api.dto.toserver.NextOver;
import org.merrihurst.subtletungsten.model.Interval;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.repository.PlayerRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.merrihurst.subtletungsten.web.Scorecard;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

import java.util.Map;
import java.util.UUID;

@Controller
public class MatchStateController {

    private final PlayerRepository playerRepository;
    private final MatchRepository matchRepository;
    private final InningsCalculator inningsCalculator;

    public MatchStateController(PlayerRepository playerRepository, MatchRepository matchRepository, InningsCalculator inningsCalculator) {
        this.playerRepository = playerRepository;
        this.matchRepository = matchRepository;
        this.inningsCalculator = inningsCalculator;
    }

    /**
     * Bowls the next over of the given match. The client id always comes from the session, never the payload,
     * so one browser can't bowl in another's match. The reply goes only to the session that sent the message.
     */
    @MessageMapping("/bowler")
    @SendToUser(destinations = "/queue/state", broadcast = false)
    public MatchState bowler(@Payload NextOver nextOver, SimpMessageHeaderAccessor headers) {
        UUID clientId = ClientSession.clientId(headers.getSessionAttributes());
        if (clientId == null || nextOver.matchId == null) {
            return MatchState.error("No match in progress. Please start a match from the home page");
        }
        Match match = matchRepository.getMatch(clientId, nextOver.matchId);
        if (match == null || match.getLatestInnings() == null) {
            return MatchState.error("No innings in progress for match " + nextOver.matchId);
        }
        Player bowler = nextOver.bowlerName == null ? null : playerRepository.getPlayerByName(nextOver.bowlerName);
        if (bowler == null) {
            return MatchState.error("Unknown bowler: " + nextOver.bowlerName);
        }
        return toMatchState(match, inningsCalculator.calculateNextOver(match.getLatestInnings(), bowler));
    }

    private MatchState toMatchState(Match match, InningsState inningsState) {
        MatchState matchState = new MatchState();
        matchState.setMatchId(match.id());
        if (inningsState.isInningsComplete()) {
            matchState.setInningsComplete(true);
            return matchState;
        }
        matchState.setError(inningsState.getError());
        if (inningsState.getError() == null) {
            Innings innings = inningsState.getInnings();
            Map<String, Integer> playerToScore = inningsState.getPlayerToScore();
            String striker = inningsState.getStriker().name();
            String nonStriker = inningsState.getNonStriker().name();
            matchState.setStriker(striker);
            matchState.setStrikerHand(inningsState.getStriker().battingAttributes().hand().description());
            matchState.setStrikerScore(playerToScore.get(striker));
            matchState.setNonStriker(nonStriker);
            matchState.setNonStrikerHand(inningsState.getNonStriker().battingAttributes().hand().description());
            matchState.setNonStrikerScore(playerToScore.get(nonStriker));
            matchState.setRuns(innings.getRuns());
            matchState.setWickets(innings.getWickets());
            matchState.setOvers(innings.getOvers().size());
            matchState.setScorecard(Scorecard.of(innings));
            matchState.setSummary(match.situation());
            matchState.setDefaultBowler(calculateDefaultBowler(innings.getOvers()));
            matchState.setDay(match.day());
            Interval interval = match.currentInterval();
            if (interval != null) {
                matchState.setIntervalTitle(interval.title());
                matchState.setResumeLabel(interval.resumeLabel());
            }
        }
        return matchState;
    }

    //TODO: This feels like it's in the wrong place (leaking the whole innings :O)
    private String calculateDefaultBowler(ImmutableList<Over> overs) {
        int numberOfOvers = overs.size();
        return numberOfOvers < 2 ? null : overs.get(numberOfOvers - 2).bowler().name();
    }
}
