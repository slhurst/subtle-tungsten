package org.merrihurst.gameengine;

import com.google.common.eventbus.EventBus;
import org.merrihurst.gameengine.api.dto.toserver.PlayerDto;
import org.merrihurst.gameengine.api.dto.toserver.RegisterClientDto;
import org.merrihurst.gameengine.api.dto.toserver.StartInnings;
import org.merrihurst.gameengine.api.dto.toserver.StartMatch;
import org.merrihurst.gameengine.eventbased.ShouldDeclare;
import org.merrihurst.gameengine.eventbased.event.ChooseBowlerEvent;
import org.merrihurst.gameengine.eventbased.event.NewInningsEvent;
import org.merrihurst.gameengine.eventbased.event.NewMatchRequestEvent;
import org.merrihurst.gameengine.model.Match;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.model.players.Team;
import org.merrihurst.gameengine.repository.ClientRepository;
import org.merrihurst.gameengine.repository.MatchRepository;
import org.merrihurst.gameengine.repository.PlayerRepository;
import org.merrihurst.gameengine.repository.TeamRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;


@RestController
public class Controller {

    private final TeamRepository teamRepository;
    private final MatchRepository matchRepository;
    private final ClientRepository clientRepository;
    private final EventBus eventBus;
    private final PlayerRepository playerRepository;

    @Autowired
    public Controller(TeamRepository teamRepository, MatchRepository matchRepository, ClientRepository clientRepository, BowlerChooser bowlerChooser, ShouldDeclare shouldDeclare, InningsCalculator inningsCalculator, EventBus eventBus, PlayerRepository playerRepository) {
        this.teamRepository = teamRepository;
        this.matchRepository = matchRepository;
        this.clientRepository = clientRepository;
        this.playerRepository = playerRepository;

        this.eventBus = eventBus;

        this.eventBus.register(teamRepository);
        this.eventBus.register(matchRepository);
        this.eventBus.register(bowlerChooser);
        this.eventBus.register(shouldDeclare);
        this.eventBus.register(inningsCalculator);

    }

    @GetMapping("/teams")
    public Map<Long, String> getTeams() {
        return teamRepository.getAllTeams();
    }
    @PostMapping("/startmatch")
    public String startMatch(@RequestBody StartMatch startMatch) {
            Team playerTeam = teamRepository.getTeamById(startMatch.playerTeamId);
            Team oppositionTeam = teamRepository.getTeamById(startMatch.oppositionTeamId);
            //TODO: somewhere, validate that the client exists - document imagined handshake contract with clients
            eventBus.post(new NewMatchRequestEvent(startMatch.clientId, playerTeam, oppositionTeam));
            //TODO: add post to client to tell it about the created match
            return "Received new match request";
    }

    @PostMapping("/startinnings")
    public String startInnings(@RequestBody StartInnings startInnings) {
            Match match = matchRepository.getMatch(startInnings.clientId, startInnings.matchId);

            Team bowlingTeam = teamRepository.getTeamById(startInnings.bowlingTeamId);
            Team battingTeam = teamRepository.getTeamById(startInnings.battingTeamId);
            eventBus.post(new NewInningsEvent(startInnings.clientId, match.getId(), bowlingTeam, battingTeam));
            return "Success";
    }

    @PostMapping("/choosebowler")
    public String chooseBowler(@RequestBody PlayerDto playerDto) {
            Player player = playerRepository.getPlayerByName(playerDto.name);
            eventBus.post(new ChooseBowlerEvent(playerDto.clientId, player));
            return "Sam rules";
    }

    @PostMapping("/registerclient")
    public UUID registerClient(@RequestBody RegisterClientDto registerClientDto) {
            UUID clientId = clientRepository.addClient(registerClientDto.clientBaseEndpoint);
            return clientId;
    }

}
