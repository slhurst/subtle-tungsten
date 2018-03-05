package org.merrihurst.gameengine.repository;

import com.google.common.base.Preconditions;
import com.google.common.collect.HashBasedTable;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.Table;
import com.google.common.eventbus.EventBus;
import com.google.common.eventbus.Subscribe;
import org.jooq.DSLContext;
import org.jooq.Result;
import org.merrihurst.gameengine.db.ConnectionManager;
import org.merrihurst.gameengine.eventbased.event.NewMatchCreatedEvent;
import org.merrihurst.gameengine.eventbased.event.NewMatchRequestEvent;
import org.merrihurst.gameengine.jooq.tables.records.InningsRecord;
import org.merrihurst.gameengine.jooq.tables.records.MatchRecord;
import org.merrihurst.gameengine.jooq.tables.records.OverRecord;
import org.merrihurst.gameengine.model.Match;
import org.merrihurst.gameengine.model.scorekeeping.Innings;
import org.merrihurst.gameengine.model.scorekeeping.Over;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.merrihurst.gameengine.jooq.Tables.INNINGS;
import static org.merrihurst.gameengine.jooq.Tables.MATCH;
import static org.merrihurst.gameengine.jooq.Tables.OVER;

public class MatchRepository {
    private final Table<UUID, Long, Match> matchesByClient;
    private final Map<UUID, AtomicLong> idCreator;
    private static final Logger logger = LoggerFactory.getLogger(MatchRepository.class);
    private EventBus reportingBus;
    private EventBus persistenceBus;
    private TeamRepository teamRepository;

    private MatchRepository(TeamRepository teamRepository) {
        this.teamRepository = teamRepository;
        matchesByClient = HashBasedTable.create();
        idCreator = new HashMap<>();
        // TODO: recovery here? Or pass the recovered values in? Bloody hell software is complicated
    }

    public static MatchRepository createAndInitialise(TeamRepository teamRepository) {
        MatchRepository matchRepository = new MatchRepository(teamRepository);
        matchRepository.initialise();
        return matchRepository;
    }

    private void initialise() {
        DSLContext context = ConnectionManager.getContext();
        Result<MatchRecord> matchRecords = context.selectFrom(MATCH).fetch();
        matchRecords.forEach(r -> {
            UUID clientId = UUID.fromString(r.getClientId());
            matchesByClient.put(
                    clientId,
                    r.getId(),
                    new Match(r.getId(),
                            recoverInnings(context, clientId, r.getId()),
                            teamRepository.getTeamById(r.getHomeTeamId()),
                            teamRepository.getTeamById(r.getAwayTeamId())));
        });
    }

    private ImmutableList<Innings> recoverInnings(DSLContext context, UUID clientId, Long matchId) {
        Result<InningsRecord> innings = context.selectFrom(INNINGS)
                .where(INNINGS.CLIENT_ID.eq(clientId.toString()))
                .and(INNINGS.MATCH_ID.eq(matchId))
                .orderBy(INNINGS.INNINGS_OF_MATCH)
                .fetch();
        return innings.stream()
                .map(r -> new Innings(r.getRuns(), r.getWickets(), recoverOvers(context, r.getId())))
                .collect(ImmutableList.toImmutableList());
    }

    private ImmutableList<Over> recoverOvers(DSLContext context, Long inningsId) {
        //TODO: Persist all necessary details of overs to recover them
        return ImmutableList.of();
    }

    @Subscribe
    public Match createMatch(NewMatchRequestEvent event) {
        long id = getNextIdForClient(event.getClientID());
        Match match = new Match(id, ImmutableList.of(), event.getTeam1(), event.getTeam2());
        matchesByClient.put(event.getClientID(), id, match);
        logger.info("Created new match {}", match);
        NewMatchCreatedEvent matchCreatedEvent = new NewMatchCreatedEvent(event.getClientID(), id, event.getTeam1().getId(), event.getTeam2().getId());
        if (reportingBus != null) {
            reportingBus.post(matchCreatedEvent);
        }
        if (persistenceBus != null) {
            persistenceBus.post(matchCreatedEvent);
        }
        return match;
    }

    private long getNextIdForClient(UUID clientID) {
        AtomicLong atomicLong = idCreator.get(clientID);
        if (atomicLong == null) {
            atomicLong = new AtomicLong();
            idCreator.put(clientID, atomicLong);
        }

        return atomicLong.getAndIncrement();
    }

    public Match getMatch(UUID clientId, long id) {
        return matchesByClient.get(clientId, id);
    }

    // Creates new immutable match with same id and added innings. Replaces in the map
    public Match addInnings(UUID clientId, long matchId, Innings innings) {
        Match match = matchesByClient.get(clientId, matchId);
        Preconditions.checkArgument(match != null, "Can't add innings to a match that doesn't exist");
        Match newMatch = match.withInnings(innings);
        matchesByClient.put(clientId, matchId, newMatch);
        return newMatch;
    }

    public void setReportingBus(EventBus reportingBus) {
        this.reportingBus = reportingBus;
    }

    public void setPersistenceBus(EventBus persistenceBus) {
        this.persistenceBus = persistenceBus;
    }
}
