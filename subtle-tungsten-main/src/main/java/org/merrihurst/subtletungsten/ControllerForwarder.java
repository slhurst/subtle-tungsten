package org.merrihurst.subtletungsten;

import org.merrihurst.subtletungsten.api.dto.toclient.InningsState;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchStarted;
import org.merrihurst.subtletungsten.api.dto.toserver.*;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.repository.ClientRepository;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.repository.PlayerRepository;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

import static org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus.COMPLETE;


@Component
public class ControllerForwarder {

    private final TeamRepository teamRepository;
    private final MatchRepository matchRepository;
    private final ClientRepository clientRepository;
    private final InningsCalculator inningsCalculator;
    private final PlayerRepository playerRepository;

    @Autowired
    public ControllerForwarder(TeamRepository teamRepository, MatchRepository matchRepository, ClientRepository clientRepository, InningsCalculator inningsCalculator, PlayerRepository playerRepository) {
        this.teamRepository = teamRepository;
        this.matchRepository = matchRepository;
        this.clientRepository = clientRepository;
        this.inningsCalculator = inningsCalculator;
        this.playerRepository = playerRepository;
    }

    public List<Team> getTeams() {
        return teamRepository.getAllTeams();
    }

    public Team getTeams(Long id) {
        return teamRepository.getTeamById(id);
    }

    public MatchDto getMatch(UUID clientId, Long matchId) {
        Match match = matchRepository.getMatch(clientId, matchId);
        return MatchDto.fromMatch(clientId, match);
    }

    public List<MatchDto> getMatches(UUID clientId) {
        List<Match> matches = matchRepository.getMatches(clientId);
        return matches.stream().map(m -> MatchDto.fromMatch(clientId, m)).toList();
    }

    public MatchStarted startMatch(StartMatch startMatch) {
        Team playerTeam = teamRepository.getTeamById(startMatch.playerTeamId);
        Team oppositionTeam = teamRepository.getTeamById(startMatch.oppositionTeamId);
        //TODO: somewhere, validate that the client exists - document imagined handshake contract with clients
        Match match = matchRepository.createMatch(startMatch.clientId, playerTeam, oppositionTeam, startMatch.type);
        return new MatchStarted(match.id(), match.playerTeam(), match.opposingTeam());
    }

    public String startInnings(StartInnings startInnings) {
        Match match = matchRepository.getMatch(startInnings.clientId, startInnings.matchId);

        Team bowlingTeam = teamRepository.getTeamById(startInnings.bowlingTeamId);
        Team battingTeam = teamRepository.getTeamById(startInnings.battingTeamId);
        Innings innings = new Innings(bowlingTeam, battingTeam, overs -> false, match.type());
        matchRepository.addInnings(startInnings.clientId, startInnings.matchId, innings);
        if (startInnings.autoBowler) {
            BowlerChooser bowlerChooser = new BasedOnPreviousSpellBowlerChooser();
            while (!COMPLETE.equals(innings.getStatus())) {
                Player bowler = bowlerChooser.apply(bowlingTeam, innings.getOvers());
                inningsCalculator.calculateNextOver(innings, bowler);
            }
        }
        return "Success";
    }

    public InningsState nextOver(NextOver nextOver) {
        Player bowler = playerRepository.getPlayerByName(nextOver.bowlerName);
        Match match = matchRepository.getMatch(nextOver.clientId, nextOver.matchId);

        Innings latestInnings = match.getLatestInnings();
        if (latestInnings == null) {
            return new InningsState(null, null, null, null, false, null); //TODO: return error
        }
        return this.inningsCalculator.calculateNextOver(latestInnings, bowler);
    }

    public UUID registerClient(RegisterClientDto registerClientDto) {
        return clientRepository.addClient(registerClientDto.clientBaseEndpoint);
    }

}
