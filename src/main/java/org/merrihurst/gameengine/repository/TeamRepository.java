package org.merrihurst.gameengine.repository;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.jooq.DSLContext;
import org.jooq.Result;
import org.merrihurst.gameengine.db.ConnectionManager;
import org.merrihurst.gameengine.jooq.tables.records.PlayerRecord;
import org.merrihurst.gameengine.jooq.tables.records.TeamPlayerRecord;
import org.merrihurst.gameengine.jooq.tables.records.TeamRecord;
import org.merrihurst.gameengine.model.players.BattingAttributes;
import org.merrihurst.gameengine.model.players.BowlingAttributes;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.model.players.Team;
import org.sqlite.JDBC;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

import static java.util.stream.Collectors.collectingAndThen;
import static java.util.stream.Collectors.toMap;
import static org.merrihurst.gameengine.jooq.Tables.*;

//TODO: generalise - player, match, etc repos
public class TeamRepository {

    private final PlayerRepository playerRepository;
    private final Map<Long, Team> teamsById;
    private final Map<String, Team> teamsByName;

    public TeamRepository() {
        teamsById = new HashMap<>();
        teamsByName = new HashMap<>();
        playerRepository = new PlayerRepository();
    }

    private void loadDriver() {
        try {
            DriverManager.registerDriver(new JDBC());
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }


    public void loadTeamsAndPlayers() {
        loadDriver();

        //TODO: make this less shitty
        DSLContext create = ConnectionManager.getContext();
        Result<PlayerRecord> playerRecords = create.selectFrom(PLAYER).fetch();
        playerRecords.forEach(record -> playerRepository.createPlayer(record.getId(), record.getName(),
                new BattingAttributes(record.getBattingAbility()),
                new BowlingAttributes(record.getBowlingAbility())));

        Result<TeamPlayerRecord> teamPlayerRecords = create.selectFrom(TEAM_PLAYER).fetch();
        Result<TeamRecord> teamRecords = create.selectFrom(TEAM).fetch();

        teamRecords.forEach(tr ->
                createTeam(tr.getId(), tr.getName(),
                        teamPlayerRecords.stream()
                                .filter(teamPlayerRecord -> teamPlayerRecord.getTeamId().equals(tr.getId()))
                                .map(teamPlayerRecord -> playerRepository.getPlayerById(teamPlayerRecord.getPlayerId()))
                                .collect(ImmutableList.toImmutableList())
                ));

    }

    public void createTeam(Long id, String name, ImmutableList<Player> players) {
        Preconditions.checkArgument(!teamsByName.containsKey(name), "Can't create a team with a name that already exists!");
        Preconditions.checkArgument(!teamsById.containsKey(id), "Can't create a team with an id that already exists!");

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
