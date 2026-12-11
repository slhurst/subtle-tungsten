package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.persistence.CareerMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pins what a season's rollover makes of a seeded career, so that a change that alters how random numbers are drawn
 * (or in what order) shows up here and not as a career that quietly plays differently. The fixtures are
 * {@link QuickFixtures}'s, so what's pinned is the engine's: the draws for the market, money, ageing, the youth intake,
 * the cup and the movement of clubs. Change the values only when a change means to alter them.
 */
class SeasonRolloverDeterminismTest {

    @Test
    void aSeasonRolloverMakesTheSameWorldForTheSameSeed() {
        Career next = Worlds.afterFirstSeason();
        Honour honour = next.competition().honours().getLast();
        assertEquals(PINNED_DIGEST, digest(next) + " " + honour.moves().size() + " " + honour.cupWinner() + " "
                + new java.util.TreeMap<>(honour.champions()));
    }

    private static String digest(Career career) {
        return Integer.toHexString(CareerMapper.encode(career).data().hashCode());
    }

    private static final String PINNED_DIGEST = "2c010b50 16 5 {ONE=33, TWO=19, THREE=37, FOUR=4, NATIONAL_NORTH=63, NATIONAL_SOUTH=69}";
}
