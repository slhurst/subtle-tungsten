package org.merrihurst.subtletungsten.persistence;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.Outcome;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;
import org.merrihurst.subtletungsten.model.league.SideScore;
import org.merrihurst.subtletungsten.persistence.CareerStore.CareerStoreException;
import org.merrihurst.subtletungsten.persistence.CareerStore.StoredResult;
import org.merrihurst.subtletungsten.persistence.CareerStore.StoredSnapshot;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CareerMapperTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void aCareerReadsBackAsItWas() {
        Career career = Worlds.founded();
        StoredSnapshot snapshot = CareerMapper.encode(career);
        assertEquals(CareerMapper.FORMAT_VERSION, snapshot.formatVersion());
        assertEquals(career.season(), snapshot.season());
        assertTrue(snapshot.seasonStart(), "it's the pre-season");
        Career read = CareerMapper.decode(snapshot);
        assertEquals(JSON.writeValueAsString(career), JSON.writeValueAsString(read));
        assertEquals(career, read);
    }

    @Test
    void aSavedCareerIsSmallEnoughToWriteEveryWeek() {
        // A whole world compresses to well under a few megabytes
        assertTrue(CareerMapper.encode(Worlds.founded()).data().length() < 3_000_000);
    }

    @Test
    void aFixtureReadsBackAsItWas() {
        FixtureResult result = new FixtureResult(9, Outcome.HOME_WIN, new SideScore(200, 4, 120),
                new SideScore(150, 10, 120), List.of(new PlayerPerformance(1, 2, 1, 1, 50, 40, 50, 0, 0, 0, 0, 1, 0)),
                "Kent won by 50 runs", 1);
        StoredResult stored = CareerMapper.encode(2027, 3, result);
        assertEquals(9, stored.fixtureId());
        assertEquals(3, stored.week());
        assertEquals(result, CareerMapper.decode(stored));
    }

    @Test
    void aCareerFromANewerAppIsRefused() {
        StoredSnapshot newer = new StoredSnapshot(2027, 1, false, CareerMapper.FORMAT_VERSION + 1, "x");
        assertThrows(CareerStoreException.class, () -> CareerMapper.decode(newer));
        StoredResult newerResult = new StoredResult(1, 2027, 1, CareerMapper.FORMAT_VERSION + 1, "{}");
        assertThrows(CareerStoreException.class, () -> CareerMapper.decode(newerResult));
        assertThrows(CareerStoreException.class,
                () -> CareerMapper.decode(new StoredSnapshot(2027, 1, false, 0, "x")));
    }

    @Test
    void aDamagedCareerIsRefused() {
        assertThrows(CareerStoreException.class,
                () -> CareerMapper.decode(new StoredSnapshot(2027, 1, false, 1, "not base64!")));
        assertThrows(CareerStoreException.class,
                () -> CareerMapper.decode(new StoredSnapshot(2027, 1, false, 1, "bm90IGd6aXA=")));
        // Compressed text that isn't a career
        String notACareer = CareerMapper.encode(Worlds.founded()).data();
        assertThrows(CareerStoreException.class, () -> CareerMapper.decode(new StoredSnapshot(2027, 1, false, 1,
                notACareer.substring(0, 40))));
    }
}
