package org.merrihurst.subtletungsten.repository;

import com.google.common.base.Preconditions;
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
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Squad;
import org.merrihurst.subtletungsten.model.players.Team;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import static org.merrihurst.subtletungsten.jooq.Tables.*;

@Component
public class TeamRepository {

    private final PlayerRepository playerRepository;
    private final Map<Long, Squad> squadsById;
    private final Map<String, Squad> squadsByName;
    private final AtomicLong idCreator;
    private final DSLContext create;

    public TeamRepository(PlayerRepository playerRepository, DSLContext create) {
        this.playerRepository = playerRepository;
        this.create = create;
        squadsById = new ConcurrentHashMap<>();
        squadsByName = new ConcurrentHashMap<>();
        idCreator = new AtomicLong();
        loadTeamsAndPlayers();
    }


    public void loadTeamsAndPlayers() {
        Result<PlayerRecord> playerRecords = create.selectFrom(PLAYER).fetch();
        playerRecords.forEach(record -> playerRepository.createPlayer(record.getName(),
                battingAttributes(record),
                bowlingAttributes(record),
                record.getWicketkeeper() != 0,
                fieldingAttributes(record)));

        Result<TeamPlayerRecord> teamPlayerRecords = create.selectFrom(TEAM_PLAYER).orderBy(TEAM_PLAYER.SQUAD_POSITION).fetch();
        Result<TeamRecord> teamRecords = create.selectFrom(TEAM).fetch();

        teamRecords.forEach(tr -> {
            List<TeamPlayerRecord> members = teamPlayerRecords.stream()
                    .filter(teamPlayerRecord -> teamPlayerRecord.getTeamName().equals(tr.getName()))
                    .toList();
            createSquad(tr.getName(), tr.getDisplayName(),
                    members.stream().map(m -> playerRepository.getPlayerByName(m.getPlayerName())).toList(),
                    members.stream().filter(m -> m.getDefaultXi() != 0).map(TeamPlayerRecord::getPlayerName).collect(Collectors.toSet()));
        });
    }

    private static BattingAttributes battingAttributes(PlayerRecord record) {
        // Only regular batters have their traits rated; anyone else's equal their overall rating, which leaves their
        // batting unadjusted
        int ability = record.getBattingAbility();
        return new BattingAttributes(ability,
                record.getBattingSeamAbility(),
                record.getBattingSpinAbility(),
                record.getBattingAggressiveAbility(),
                record.getBattingDefensiveAbility(),
                BattingHand.valueOf(record.getBattingHand()),
                Objects.requireNonNullElse(record.getBattingRunningAbility(), ability),
                Objects.requireNonNullElse(record.getBattingPowerAbility(), ability),
                Objects.requireNonNullElse(record.getBattingShortBallAbility(), ability),
                Objects.requireNonNullElse(record.getBattingComposure(), ability));
    }

    private static BowlingAttributes bowlingAttributes(PlayerRecord record) {
        BowlingArm arm = BowlingArm.valueOf(record.getBowlingArm());
        BowlingStyle style = BowlingStyle.valueOf(record.getBowlingStyle());
        // Only regular bowlers have a recorded speed, accuracy and movement; anyone else bowls at their style's typical
        // speed, with accuracy and movement equal to their overall rating, which leaves their bowling unadjusted
        int ability = record.getBowlingAbility();
        int speed = Objects.requireNonNullElse(record.getBowlingSpeedMph(), style.typicalSpeedInMph());
        return new BowlingAttributes(ability, arm, style, speed,
                Objects.requireNonNullElse(record.getBowlingAccuracy(), ability),
                Objects.requireNonNullElse(record.getBowlingMovement(), ability),
                Objects.requireNonNullElse(record.getBowlingStamina(), ability),
                Objects.requireNonNullElse(record.getBowlingDeath(), ability));
    }

    private static FieldingAttributes fieldingAttributes(PlayerRecord record) {
        // Close catching and throwing nobody has rated equal catching and speed, which leaves the fielder unadjusted
        return new FieldingAttributes(record.getFieldingAbility(), record.getKeepingAbility(), record.getFieldingSpeed(),
                Objects.requireNonNullElse(record.getFieldingCloseCatching(), record.getFieldingAbility()),
                Objects.requireNonNullElse(record.getFieldingThrowing(), record.getFieldingSpeed()));
    }

    /**
     * @param name        the squad's key, which {@link #getTeamByName} looks it up by
     * @param displayName the name shown to people
     */
    public synchronized void createSquad(String name, String displayName, List<Player> players, Set<String> defaultXi) {
        Preconditions.checkArgument(!squadsByName.containsKey(name), "Can't create a squad that already exists!");
        long id = idCreator.incrementAndGet();

        Squad squad = new Squad(players, displayName, id, defaultXi);
        squadsById.put(id, squad);
        squadsByName.put(name, squad);
    }

    public Squad getSquadById(long id) {
        return squadsById.get(id);
    }

    /**
     * @return the named squad's default XI, or {@code null} if there's no such squad
     */
    public Team getTeamByName(String name) {
        Squad squad = squadsByName.get(name);
        return squad == null ? null : squad.defaultTeam();
    }

    public List<Squad> getAllSquads() {
        return squadsById.values().stream().sorted(Comparator.comparingLong(Squad::id)).toList();
    }
}
