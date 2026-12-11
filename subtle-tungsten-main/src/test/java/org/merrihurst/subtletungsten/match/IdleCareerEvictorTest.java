package org.merrihurst.subtletungsten.match;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.persistence.CareerStore;
import org.merrihurst.subtletungsten.repository.CareerRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import static org.junit.jupiter.api.Assertions.*;

class IdleCareerEvictorTest {

    private Instant now = Instant.parse("2027-04-01T10:00:00Z");
    private final Clock clock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    };
    private final CareerRepository repository = new CareerRepository(CareerStore.NONE, clock);
    private final UUID client = UUID.randomUUID();

    @Test
    void anIdleCareerIsDropped() {
        repository.start(client, Worlds.founded());
        IdleCareerEvictor evictor = new IdleCareerEvictor(repository, Duration.ofMinutes(30), null);
        evictor.evictIdleCareers();
        assertEquals(List.of(), repository.idleClients(Duration.ofMinutes(30)));
        now = now.plus(Duration.ofMinutes(31));
        assertEquals(List.of(client), repository.idleClients(Duration.ofMinutes(30)));
        evictor.evictIdleCareers();
        assertEquals(List.of(), repository.idleClients(Duration.ofMinutes(30)));
        assertEquals(Optional.empty(), repository.get(client), "the store keeps nothing");
        evictor.close();
    }

    @Test
    void aFailureDoesNotStopTheTimer() {
        CareerRepository broken = new CareerRepository(CareerStore.NONE, clock) {
            @Override
            public List<UUID> idleClients(Duration idle) {
                throw new IllegalStateException("broken");
            }
        };
        assertDoesNotThrow(() -> new IdleCareerEvictor(broken, Duration.ofMinutes(1), null).evictIdleCareers());
    }

    @Test
    void theTimerStartsAndStopsWithTheApp() {
        ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
        IdleCareerEvictor evictor = new IdleCareerEvictor(repository, Duration.ofMinutes(1), timer);
        evictor.start();
        evictor.close();
        assertTrue(timer.isShutdown());
        assertThrows(IllegalArgumentException.class,
                () -> new IdleCareerEvictor(repository, Duration.ZERO, null));
    }
}
