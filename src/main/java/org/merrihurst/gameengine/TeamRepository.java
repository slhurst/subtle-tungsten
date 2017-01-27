package org.merrihurst.gameengine;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.merrihurst.gameengine.model.players.BattingAttributes;
import org.merrihurst.gameengine.model.players.BowlingAttributes;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.model.players.Team;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import static java.util.stream.Collectors.*;

//TODO: generalise - player, match, etc repos
public class TeamRepository {

    private final PlayerRepository playerRepository;
    private final Map<Long, Team> teamsById;
    private final Map<String, Team> teamsByName;
    private final AtomicLong idCreator;

    public TeamRepository() {
        teamsById = new HashMap<>();
        teamsByName = new HashMap<>();
        idCreator = new AtomicLong();
        playerRepository = new PlayerRepository();
        createDefaultTeams();
    }

    private void createDefaultTeams() {
        ImmutableList.Builder<Player> builder = ImmutableList.builder();
        builder.add(playerRepository.createPlayer("AN Cook", new BattingAttributes(95), new BowlingAttributes(10)));
        builder.add(playerRepository.createPlayer("AD Hales", new BattingAttributes(70), new BowlingAttributes(10)));
        builder.add(playerRepository.createPlayer("NRD Compton", new BattingAttributes(80), new BowlingAttributes(5)));
        builder.add(playerRepository.createPlayer("JE Root", new BattingAttributes(95), new BowlingAttributes(40)));
        builder.add(playerRepository.createPlayer("JWA Taylor", new BattingAttributes(85), new BowlingAttributes(5)));
        builder.add(playerRepository.createPlayer("BA Stokes", new BattingAttributes(85), new BowlingAttributes(70)));
        builder.add(playerRepository.createPlayer("JM Bairstow", new BattingAttributes(85), new BowlingAttributes(2)));
        builder.add(playerRepository.createPlayer("MM Ali", new BattingAttributes(75), new BowlingAttributes(60)));
        builder.add(playerRepository.createPlayer("CR Woakes", new BattingAttributes(60), new BowlingAttributes(70)));
        builder.add(playerRepository.createPlayer("SCJ Broad", new BattingAttributes(45), new BowlingAttributes(90)));
        builder.add(playerRepository.createPlayer("ST Finn", new BattingAttributes(10), new BowlingAttributes(85)));
        createTeam("eng2016", builder.build());
        
        ImmutableList.Builder<Player> builder2 = ImmutableList.builder();
        builder2.add(playerRepository.createPlayer("S van Zyl", new BattingAttributes(70), new BowlingAttributes(50)));
        builder2.add(playerRepository.createPlayer("D Elgar", new BattingAttributes(85), new BowlingAttributes(45)));
        builder2.add(playerRepository.createPlayer("HM Amla", new BattingAttributes(95), new BowlingAttributes(10)));
        builder2.add(playerRepository.createPlayer("AB de Villiers", new BattingAttributes(98), new BowlingAttributes(35)));
        builder2.add(playerRepository.createPlayer("F du Plessis", new BattingAttributes(80), new BowlingAttributes(35)));
        builder2.add(playerRepository.createPlayer("T Bavuma", new BattingAttributes(70), new BowlingAttributes(10)));
        builder2.add(playerRepository.createPlayer("JP Duminy", new BattingAttributes(70), new BowlingAttributes(40)));
        builder2.add(playerRepository.createPlayer("KJ Abbott", new BattingAttributes(40), new BowlingAttributes(10)));
        builder2.add(playerRepository.createPlayer("DW Steyn", new BattingAttributes(35), new BowlingAttributes(95)));
        builder2.add(playerRepository.createPlayer("DL Piedt", new BattingAttributes(10), new BowlingAttributes(75)));
        builder2.add(playerRepository.createPlayer("M Morkel", new BattingAttributes(10), new BowlingAttributes(85)));
        createTeam("sa2016", builder2.build());
    }

    public void createTeam(String name, ImmutableList<Player> players) {
        Preconditions.checkArgument(!teamsByName.containsKey(name), "Can't create a team that already exists!");
        long id = idCreator.incrementAndGet();
        Team team = new Team(players, name, id);
        teamsById.put(id, team);
        teamsByName.put(name, team);
    }

    public Team getTeamByName(String name) {
        return teamsByName.get(name);
    }
    public Team getTeamById(Long id) {
        return teamsById.get(id);
    }
    //FIXME: this is particularly wank
    public PlayerRepository getPlayerRepository() {
        return playerRepository;
    }

    public ImmutableMap<Long, String> getAllTeams() {
        return teamsById.entrySet().stream()
                .collect(
                        collectingAndThen(
                                toMap(Map.Entry::getKey, entry -> entry.getValue().getName()),
                                ImmutableMap::copyOf));

    }

}
