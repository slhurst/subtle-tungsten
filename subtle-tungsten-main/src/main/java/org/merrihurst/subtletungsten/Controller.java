package org.merrihurst.subtletungsten;

import com.google.common.collect.ImmutableList;
import com.google.common.eventbus.AsyncEventBus;
import com.google.common.eventbus.EventBus;
import org.merrihurst.subtletungsten.api.dto.toclient.InningsState;
import org.merrihurst.subtletungsten.api.dto.toclient.MatchStarted;
import org.merrihurst.subtletungsten.api.dto.toserver.*;
import org.merrihurst.subtletungsten.eventbased.ShouldDeclare;
import org.merrihurst.subtletungsten.eventbased.event.ChooseBowlerEvent;
import org.merrihurst.subtletungsten.eventbased.event.NewInningsEvent;
import org.merrihurst.subtletungsten.eventbased.event.NextOverEvent;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.repository.ClientRepository;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.repository.PlayerRepository;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;


@RestController
public class Controller {

    private final TeamRepository teamRepository;
    private final MatchRepository matchRepository;
    private final ClientRepository clientRepository;
    private final EventBus eventBus;
    private final InningsCalculator inningsCalculator;
    private final PlayerRepository playerRepository;

    @Autowired
    public Controller(TeamRepository teamRepository, MatchRepository matchRepository, ClientRepository clientRepository, BowlerChooser bowlerChooser, ShouldDeclare shouldDeclare, InningsCalculator inningsCalculator, PlayerRepository playerRepository) {
        this.teamRepository = teamRepository;
        this.matchRepository = matchRepository;
        this.clientRepository = clientRepository;
        this.inningsCalculator = inningsCalculator;
        this.playerRepository = playerRepository;

        Executor executor = Executors.newFixedThreadPool(5);
        this.eventBus = new AsyncEventBus(executor);

        this.eventBus.register(teamRepository);
        this.eventBus.register(matchRepository);
        this.eventBus.register(bowlerChooser);
        this.eventBus.register(shouldDeclare);
        this.eventBus.register(inningsCalculator);

    }

    @GetMapping("/teams")
    public List<Team> getTeams() {
        return teamRepository.getAllTeams();
    }

    @GetMapping("/teams/{id}")
    public Team getTeams(@PathVariable Long id) {
        return teamRepository.getTeamById(id);
    }

    @PostMapping("/startmatch")
    public MatchStarted startMatch(@RequestBody StartMatch startMatch) {
        Team playerTeam = teamRepository.getTeamById(startMatch.playerTeamId);
        Team oppositionTeam = teamRepository.getTeamById(startMatch.oppositionTeamId);
        //TODO: somewhere, validate that the client exists - document imagined handshake contract with clients
        Match match = matchRepository.createMatch(startMatch.clientId, playerTeam, oppositionTeam);
        return new MatchStarted(match.getId(), match.getPlayerTeam(), match.getOpposingTeam());
    }

    @PostMapping("/startinnings")
    public String startInnings(@RequestBody StartInnings startInnings) {
        Match match = matchRepository.getMatch(startInnings.clientId, startInnings.matchId);

        Team bowlingTeam = teamRepository.getTeamById(startInnings.bowlingTeamId);
        Team battingTeam = teamRepository.getTeamById(startInnings.battingTeamId);
        Innings innings = new Innings(ImmutableList.of(), bowlingTeam, battingTeam);
        matchRepository.addInnings(startInnings.clientId, match.getId(), innings);
        return "Success";
    }

    @PostMapping("/choosebowler")
    public String chooseBowler(@RequestBody PlayerDto playerDto) {
        Player player = playerRepository.getPlayerByName(playerDto.name);
        eventBus.post(new ChooseBowlerEvent(playerDto.clientId, player));
        return "Sam rules";
    }

    @PostMapping("/nextover")
    public String nextOver(@RequestBody NextOver nextOver) {
        Player bowler = playerRepository.getPlayerByName(nextOver.bowlerName);
        Match match = matchRepository.getMatch(nextOver.clientId, nextOver.matchId);

        Innings latestInnings = match.getLatestInnings();
        if (latestInnings == null) {
            return "Boooo"; //TODO: return error
        }
        eventBus.post(new NextOverEvent(nextOver.clientId, nextOver.matchId, latestInnings, bowler));
        return "Woooo";
    }

    @PostMapping("/registerclient")
    public UUID registerClient(@RequestBody RegisterClientDto registerClientDto) {
        UUID clientId = clientRepository.addClient(registerClientDto.clientBaseEndpoint);
        return clientId;
    }

}
