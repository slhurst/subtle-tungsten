package org.merrihurst.subtletungsten.repository;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;
import org.jooq.DSLContext;
import org.jooq.Result;
import org.merrihurst.subtletungsten.jooq.tables.records.PlayerRecord;
import org.merrihurst.subtletungsten.jooq.tables.records.TeamPlayerRecord;
import org.merrihurst.subtletungsten.jooq.tables.records.TeamRecord;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.merrihurst.subtletungsten.jooq.Tables.*;

@Component
public class TeamRepository {

    private final PlayerRepository playerRepository;
    private final Map<Long, Team> teamsById;
    private final Map<String, Team> teamsByName;
    private final AtomicLong idCreator;
    private final DSLContext create;

    public TeamRepository(PlayerRepository playerRepository, DSLContext create) {
        this.playerRepository = playerRepository;
        this.create = create;
        teamsById = new ConcurrentHashMap<>();
        teamsByName = new ConcurrentHashMap<>();
        idCreator = new AtomicLong();
        loadTeamsAndPlayers();
    }


    public void loadTeamsAndPlayers() {
        Result<PlayerRecord> playerRecords = create.selectFrom(PLAYER).fetch();
        playerRecords.forEach(record -> playerRepository.createPlayer(record.getName(),
                new BattingAttributes(record.getBattingAbility(),
                        BattingHand.valueOf(record.getBattingHand())),
                new BowlingAttributes(record.getBowlingAbility(),
                        BowlingArm.valueOf(record.getBowlingArm()),
                        BowlingStyle.valueOf(record.getBowlingStyle())),
                record.getWicketkeeper() != 0));

        Result<TeamPlayerRecord> teamPlayerRecords = create.selectFrom(TEAM_PLAYER).fetch();
        Result<TeamRecord> teamRecords = create.selectFrom(TEAM).fetch();

        teamRecords.forEach(tr -> createTeam(tr.getName(),
                teamPlayerRecords.stream()
                        .filter(teamPlayerRecord -> teamPlayerRecord.getTeamName().equals(tr.getName()))
                        .map(teamPlayerRecord -> playerRepository.getPlayerByName(teamPlayerRecord.getPlayerName()))
                        .collect(ImmutableList.toImmutableList())));
    }

    public synchronized void createTeam(String name, ImmutableList<Player> players) {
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

    public List<Team> getAllTeams() {
        return new ArrayList<>(teamsById.values());
    }
}
