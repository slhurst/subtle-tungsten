package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;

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

    /**
     * Figures that don't depend on how the career is written out, whose order can vary from one run to the next.
     */
    private static String digest(Career career) {
        long balances = career.money().finances().values().stream().mapToLong(f -> f.balance()).sum();
        long wages = career.market().contracts().stream().mapToLong(c -> c.annualWage()).sum();
        return career.market().players().size() + " " + career.market().contracts().size() + " " + balances + " "
                + wages + " " + career.news().size();
    }

    private static final String PINNED_DIGEST = "1712 1604 137020126 174850000 40 16 14 {ONE=18, TWO=12, THREE=38, FOUR=49, NATIONAL_NORTH=45, NATIONAL_SOUTH=3}";
}
