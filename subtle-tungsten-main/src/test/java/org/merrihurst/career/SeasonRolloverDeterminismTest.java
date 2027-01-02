package org.merrihurst.career;

import org.merrihurst.career.honours.Honour;
import org.merrihurst.subtletungsten.league.cricket.SeasonAwards;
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

    // Repinned when a founded world's clubs were given the following their stars bring (CareerEngine.withStarsFollowing),
    // as an established club has: they take as much in their first season as later, and end it with more in the bank
    // Repinned again when the women's money was posted to their clubs (WomensMoney)
    // Repinned when the women's fixtures gave way to the men's at shared grounds and double-headers shared a crowd
    // Repinned again when computer clubs with money to spare began paying above the going rate (ComputerMarket.premium)
    // Repinned when computer clubs began spending a surplus on their grounds and staff, and paying their players up to
    // two and a half times the going rate (ComputerClubPolicy.surplus, ComputerMarket.MOST_PREMIUM)
    // Repinned when selection began weighing a bowler's stamina and death bowling (SquadSelector.style), which changes
    // who plays and so who's kept on
    // Repinned when wages rose more steeply for the best players (PlayerValuation.wage)
    // Repinned when the computer clubs' owners began taking dividends (ComputerClubPolicy.dividend), which leaves less
    // in the bank and so less in the boards' wage budgets
    // Repinned when season awards began raising what their winners ask to be paid (SeasonAwards)
    // Repinned when a good captain began to be worth more (PlayerValuation.worth) and clubs without one to look for one
    // (ComputerMarket.seekCaptain)
    // Repinned when the owners stopped taking dividends, players and sellers began asking rich clubs more
    // (market.Wealth), sponsors and concessions paid less at the top and a pavilion could be raised beyond the graded
    // best (BuildingProject.BEST_FACILITIES)
    // Repinned when playing time began to count for more in a young player's growth (Development.playing) and each
    // player to grow towards a hidden ceiling about their potential (Development.ceiling)
    // Repinned when what playing is worth began to taper from 21 to 26, not stop at 23, and a young regular to get a
    // little more for being one (Development.youth, Development.REGULAR_BONUS)
    // Repinned when the club on top of each format's table began to be paid a prize for it (PrizeMoney.formatWinner),
    // which leaves more in the bank and so more in the boards' wage budgets
    // Repinned when the selectors began arranging the batting order by where batters prefer to bat
    // (SquadSelector.inTheirPlaces, as it then was), which moves who scores the quick fixtures' runs and so who is worth what
    // Repinned when a fixture's month began to shape the weather its crowds go by, and the selectors to lean to seamers
    // in spring and spinners late on (TimeOfYear)
    // Repinned when the Championship was given a day-night round (DayNightRounds), whose crowds are bigger, which leaves
    // more in the bank and so a little more in the boards' wage budgets
    // Repinned when the selectors stopped calling on players who were at work or hurt (SquadSelector), which moves who plays
    // in a few cup ties and so who is worth what
    // Repinned when batters stopped preferring the lower order (BattingPreferences) and the selectors began sharing out
    // the first seven places by preference (PreferredOrder), which moves who scores the quick fixtures' runs
    // Repinned when each part-timer's day at work began to be drawn for them alone (Availability), not in the order of the
    // squad, which moves who plays for the non-league clubs and so who is worth what and kept on
    private static final String PINNED_DIGEST = "1731 1576 284820716 218893100 40 16 4 {ONE=4, TWO=47, THREE=58, FOUR=15, NATIONAL_NORTH=45, NATIONAL_SOUTH=3}";
}
