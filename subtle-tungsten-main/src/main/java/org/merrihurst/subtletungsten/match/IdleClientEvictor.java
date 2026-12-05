package org.merrihurst.subtletungsten.match;

import com.google.common.base.Preconditions;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Drops the matches of clients that have stopped playing from memory, so it holds the matches in use rather than every
 * match ever saved. They're loaded from the store again if the client comes back. A client whose matches have changes
 * still to be written, or whose last save failed, is kept, as dropping it would lose that play.
 */
@Component
public class IdleClientEvictor {

    private static final Logger logger = LoggerFactory.getLogger(IdleClientEvictor.class);

    private final MatchRepository repository;
    private final MatchSaver saver;
    private final Duration idle;
    private final ScheduledExecutorService timer;

    /**
     * Checks for idle clients every minute, once started.
     *
     * @param idleMinutes how long a client must go unused before its matches are dropped
     */
    @Autowired
    public IdleClientEvictor(MatchRepository repository, MatchSaver saver,
                             @Value("${subtletungsten.idle-client-minutes:30}") int idleMinutes) {
        this(repository, saver, Duration.ofMinutes(idleMinutes), Executors.newSingleThreadScheduledExecutor(
                Thread.ofPlatform().name("idle-client-evictor").daemon().factory()));
    }

    /**
     * Starts checking once this is fully made, rather than from the constructor, so the timer never sees it half made.
     */
    @PostConstruct
    public void start() {
        if (timer != null) {
            timer.scheduleWithFixedDelay(this::evictIdleClients, 1, 1, TimeUnit.MINUTES);
        }
    }

    /**
     * @param timer shut down along with this, or {@code null} if a test calls {@link #evictIdleClients} itself
     */
    IdleClientEvictor(MatchRepository repository, MatchSaver saver, Duration idle, ScheduledExecutorService timer) {
        Preconditions.checkArgument(idle.isPositive(), "subtletungsten.idle-client-minutes must be at least 1");
        this.repository = repository;
        this.saver = saver;
        this.idle = idle;
        this.timer = timer;
    }

    /**
     * Drops each idle client whose matches have all been saved. A client that's used again in the meantime is kept, as
     * {@link MatchRepository#evictIfIdle} checks again.
     */
    void evictIdleClients() {
        // A scheduled task that throws is never run again, so nothing may escape
        try {
            int evicted = 0;
            for (UUID client : repository.idleClients(idle)) {
                if (saver.settled(client) && repository.evictIfIdle(client, idle)) {
                    saver.forget(client);
                    evicted++;
                }
            }
            if (evicted > 0) {
                logger.debug("Dropped the matches of {} idle clients from memory", evicted);
            }
        } catch (RuntimeException e) {
            logger.warn("Couldn't drop idle clients' matches from memory", e);
        }
    }

    @PreDestroy
    public void close() {
        if (timer != null) {
            timer.shutdownNow();
        }
    }
}
