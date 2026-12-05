package org.merrihurst.subtletungsten.repository;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.persistence.MatchMapper;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredMatch;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class MatchRepositoryLoadTest {

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);
    private final UUID client = UUID.randomUUID();

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50), i == 1));
        }
        return new Team(players.build(), name, id);
    }

    private StoredMatch row(long id, String formToken) {
        Match match = new Match(id, ImmutableList.of(), you, them, MatchType.TEST);
        return MatchMapper.encode(client.toString(), formToken, match, MatchStore.Progress.NOTHING);
    }

    /**
     * @return a repository loading these rows, which fails the test if it writes anything back
     */
    private static MatchRepository load(StoredMatch... rows) {
        return new MatchRepository(new MatchStore() {
            @Override
            public List<StoredMatch> loadAll() {
                return new ArrayList<>(List.of(rows));
            }

            @Override
            public void write(StoredMatch match) {
                fail("Loading mustn't write");
            }
        });
    }

    private static Set<Long> ids(MatchRepository repository, UUID client) {
        return repository.getMatches(client).stream().map(Match::id).collect(Collectors.toSet());
    }

    private long nextId(MatchRepository repository) {
        return repository.createMatch(client, you, them, MatchType.TEST).id();
    }

    @Test
    void loadsEachClientsMatchesAndCarriesOnNumberingThem() {
        UUID other = UUID.randomUUID();
        StoredMatch theirs = row(1, null);
        MatchRepository repository = load(row(7, null), row(2, null),
                new StoredMatch(other.toString(), 1, null, theirs.formatVersion(), theirs.json(), List.of()));

        assertEquals(Set.of(2L, 7L), ids(repository, client));
        assertEquals(Set.of(1L), ids(repository, other));
        assertEquals(8, nextId(repository));
        assertEquals(2, repository.createMatch(other, you, them, MatchType.TEST).id());
    }

    @Test
    void aFormThatStartedAMatchStillCantStartAnother() {
        UUID form = UUID.randomUUID();
        MatchRepository repository = load(row(3, form.toString()));

        assertEquals(3, repository.createMatchOnce(client, form, you, them, MatchType.TEST).id());
        assertEquals(form, repository.formToken(client, 3));
        assertEquals(Set.of(3L), ids(repository, client));
    }

    @Test
    void remembersWhichFormStartedANewMatch() {
        MatchRepository repository = load();
        UUID form = UUID.randomUUID();

        long started = repository.createMatchOnce(client, form, you, them, MatchType.TEST).id();

        assertEquals(form, repository.formToken(client, started));
        assertNull(repository.formToken(client, nextId(repository)));
        assertNull(repository.formToken(UUID.randomUUID(), started));
    }

    @Test
    void theLaterOfAFormsTwoMatchesIsTheOneItStarted() {
        UUID form = UUID.randomUUID();

        MatchRepository repository = load(row(5, form.toString()), row(4, form.toString()));

        assertEquals(5, repository.createMatchOnce(client, form, you, them, MatchType.TEST).id());
    }

    @Test
    void skipsRowsThatCantBeReadButKeepsTheirIds() {
        UUID form = UUID.randomUUID();
        StoredMatch good = row(1, null);
        String id = client.toString();

        MatchRepository repository = load(good,
                new StoredMatch(id, 2, form.toString(), MatchMapper.FORMAT_VERSION, "not JSON", List.of()),
                new StoredMatch(id, 3, null, MatchMapper.FORMAT_VERSION + 1, good.json(), List.of()),
                // The JSON is for match 1, not this row's match
                new StoredMatch(id, 4, null, MatchMapper.FORMAT_VERSION, good.json(), List.of()),
                new StoredMatch(id, 5, "not a token", MatchMapper.FORMAT_VERSION, row(5, null).json(), List.of()),
                new StoredMatch(id, 6, null, MatchMapper.FORMAT_VERSION, "null", List.of()),
                // Left behind in the old format, as it couldn't be moved to the new one
                new StoredMatch(id, 10, null, 1, "{}", List.of()),
                new StoredMatch("not a client", 9, null, MatchMapper.FORMAT_VERSION, row(9, null).json(), List.of()));

        assertEquals(Set.of(1L), ids(repository, client));
        // The form whose match can't be read may start another
        assertEquals(11, repository.createMatchOnce(client, form, you, them, MatchType.TEST).id());
        assertEquals(12, nextId(repository));
    }
}
