package org.merrihurst.subtletungsten.match;

import com.google.common.base.Preconditions;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.merrihurst.subtletungsten.repository.CareerRepository;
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
 * Drops the careers of clients that have stopped playing from memory, on the same idle time as their matches, so memory
 * holds the careers in use. A career that hasn't been saved is kept.
 */
@Component
public class IdleCareerEvictor {

    private static final Logger logger = LoggerFactory.getLogger(IdleCareerEvictor.class);

    private final CareerRepository repository;
    private final Duration idle;
    private final ScheduledExecutorService timer;

    @Autowired
    public IdleCareerEvictor(CareerRepository repository,
                             @Value("${subtletungsten.idle-client-minutes:30}") int idleMinutes) {
        this(repository, Duration.ofMinutes(idleMinutes), Executors.newSingleThreadScheduledExecutor(
                Thread.ofPlatform().name("idle-career-evictor").daemon().factory()));
    }

    /**
     * @param timer shut down along with this, or {@code null} if a test calls {@link #evictIdleCareers} itself
     */
    IdleCareerEvictor(CareerRepository repository, Duration idle, ScheduledExecutorService timer) {
        Preconditions.checkArgument(idle.isPositive(), "subtletungsten.idle-client-minutes must be at least 1");
        this.repository = repository;
        this.idle = idle;
        this.timer = timer;
    }

    @PostConstruct
    public void start() {
        if (timer != null) {
            timer.scheduleWithFixedDelay(this::evictIdleCareers, 1, 1, TimeUnit.MINUTES);
        }
    }

    void evictIdleCareers() {
        // A scheduled task that throws is never run again, so nothing may escape
        try {
            int evicted = 0;
            for (UUID client : repository.idleClients(idle)) {
                if (repository.evictIfIdle(client, idle)) {
                    evicted++;
                }
            }
            if (evicted > 0) {
                logger.debug("Dropped the careers of {} idle clients from memory", evicted);
            }
        } catch (RuntimeException e) {
            logger.warn("Couldn't drop idle clients' careers from memory", e);
        }
    }

    @PreDestroy
    public void close() {
        if (timer != null) {
            timer.shutdownNow();
        }
    }
}
