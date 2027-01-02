package org.merrihurst.subtletungsten.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.merrihurst.career.Career;
import org.merrihurst.career.Decision;
import org.merrihurst.career.Worlds;
import org.merrihurst.subtletungsten.match.CoinToss;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.career.store.CareerStore.StoredCareer;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.match.MatchSaver;
import org.merrihurst.subtletungsten.match.MatchService;
import org.merrihurst.subtletungsten.match.MatchSetup;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.persistence.CareerFileKey;
import org.merrihurst.subtletungsten.persistence.SqliteCareerStore;
import org.merrihurst.subtletungsten.persistence.SqliteMatchStore;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.repository.MatchRepository;

import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Two careers of one client, each with matches of its own, kept in the files the app keeps them in.
 */
class SeveralCareersTest {

    @TempDir
    Path directory;

    private final UUID client = UUID.randomUUID();
    private SqliteMatchStore matchStore;
    private CareerRepository careers;
    private MatchRepository repository;
    private MatchService matches;
    private MatchSetup setup;
    private CareerService service;
    private final Career first = Worlds.founded().withId(UUID.randomUUID());
    private final Career second = Worlds.founded().withId(UUID.randomUUID());

    @BeforeEach
    void openFiles() {
        matchStore = new SqliteMatchStore(directory.resolve("matches.db").toString());
        careers = new CareerRepository(new SqliteCareerStore(directory.resolve("careers.db").toString()));
        repository = new MatchRepository(matchStore);
        matches = new MatchService(repository, new InningsCalculator(new OverCalculator(
                d -> new BallResult(1, false, d.batter(), null))), new RulebookCaptain(),
                new MatchSaver(matchStore, 1, Runnable::run));
        setup = new MatchSetup(matches, repository, new CoinToss());
        service = new CareerService(careers, Worlds.QUICK, matches, setup, Worlds.own(Worlds.QUICK));
    }

    /**
     * @return the id of the match started for the user's next fixture in the career that's open
     */
    private long play() {
        Decision next = service.continueCareer(client);
        return service.playOwn(client, assertInstanceOf(Decision.OwnFixture.class, next).fixture().id());
    }

    private Set<Long> stored() {
        return new MatchRepository(matchStore).getMatches(client).stream().map(Match::id).collect(Collectors.toSet());
    }

    private static Innings innings(Match match, Team batting, int runs) {
        return InningsFixtures.innings(batting, match.opponentOf(batting), match.type()).runs(runs).wickets(10).build();
    }

    @Test
    void eachCareersMatchesAreItsOwnAndGoOnlyWithIt() {
        careers.start(client, first);
        long mine = play();
        Match started = matches.match(client, mine);
        Match single = repository.createMatch(client, started.playerTeam(), started.opposingTeam(), started.type());
        setup.setDifficulty(client, single.id(), Difficulty.HARD);
        careers.start(client, second);
        long others = play();

        assertNotEquals(mine, others, "the same fixture of another career is another match");
        assertEquals(first.id(), service.playsElsewhere(client, mine).map(StoredCareer::id).orElseThrow());
        assertTrue(service.playsElsewhere(client, others).isEmpty());
        assertTrue(service.playsElsewhere(client, single.id()).isEmpty());
        assertFalse(service.playsInCareer(client, mine));
        assertEquals(Set.of(mine, single.id(), others), stored());

        assertTrue(service.open(client, first.id()));
        assertTrue(service.playsInCareer(client, mine));
        assertTrue(service.playsElsewhere(client, others).isPresent());

        assertTrue(service.delete(client, first.id()));
        assertEquals(Set.of(single.id(), others), stored());
        assertEquals(second.id(), service.career(client).orElseThrow().id());
        assertTrue(service.playsInCareer(client, others));
        assertFalse(service.delete(client, first.id()));
    }

    @Test
    void aMatchWhoseWeekIsOverStillGoesWithItsCareer() {
        careers.start(client, first);
        long played = play();
        while (!matches.match(client, played).isComplete()) {
            Match now = matches.match(client, played);
            Team batting = now.inningses().isEmpty() ? now.playerTeam() : now.nextBattingTeam();
            // Close enough that nobody follows on, and never a tie
            repository.update(client, played,
                    m -> m.withInnings(innings(m, batting, 200 - 10 * m.inningses().size())));
        }
        Decision next = service.continueCareer(client);
        // Another fixture the same week holds it up until it's played too
        while (service.playsInCareer(client, played)) {
            next = service.simulateOwn(client, assertInstanceOf(Decision.OwnFixture.class, next).fixture().id());
        }
        assertFalse(service.playsInCareer(client, played), "the career has moved on from it");

        service.delete(client, first.id());

        assertEquals(Set.of(), stored());
        assertTrue(service.careers(client).isEmpty());
    }

    @Test
    void anUploadedCopyAndItsMatchAreDeletedApartFromTheOriginals() {
        careers.start(client, first);
        long original = play();
        CareerFiles files = new CareerFiles(careers, matches,
                new CareerFileKey(directory.resolve("careers.db").toString()));
        files.upload(client, files.download(client).orElseThrow()::file);
        UUID copy = service.career(client).orElseThrow().id();
        assertNotEquals(first.id(), copy);
        assertEquals(2, service.careers(client).size());
        assertEquals(2, stored().size());

        service.delete(client, copy);

        assertEquals(Set.of(original), stored());
        assertEquals(first.id(), service.career(client).orElseThrow().id());
        assertTrue(service.playsInCareer(client, original));
    }
}
