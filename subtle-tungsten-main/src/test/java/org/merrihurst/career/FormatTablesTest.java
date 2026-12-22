package org.merrihurst.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.competition.ClubMove;
import org.merrihurst.career.competition.LeagueTable;
import org.merrihurst.career.competition.Standing;
import org.merrihurst.career.finance.LedgerEntry;
import org.merrihurst.career.finance.PrizeMoney;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.CompetitionFormat;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FormatTablesTest {

    private static final int KENT = 18;

    @Test
    void aDivisionHasATableForEachOfItsFormats() {
        Career career = Worlds.endOfFirstSeason();
        Division division = CountyPyramid.TWO;
        assertEquals(CricketFormats.ALL, Tables.formats(career, division));
        LeagueTable whole = Tables.of(career, division);
        for (Standing standing : whole.standings()) {
            int played = 0;
            int points = 0;
            for (CompetitionFormat format : CricketFormats.ALL) {
                Standing ofFormat = Tables.of(career, division, format).standingOf(standing.clubId());
                played += ofFormat.played();
                points += ofFormat.points();
            }
            assertEquals(standing.played(), played, "each match counts in its format's table alone");
            assertEquals(standing.points() + standing.deducted(), points);
        }
        LeagueTable t20 = Tables.of(career, division, CricketFormats.T20);
        assertEquals(0, t20.standings().stream().mapToInt(Standing::drawn).sum(), "a T20 is never drawn");
    }

    @Test
    void eachFormatsWinnerIsTheTopOfItsTable() {
        Career career = Worlds.endOfFirstSeason();
        Map<Division, Map<CompetitionFormat, Integer>> winners = Tables.formatWinners(career,
                CountyPyramid.PYRAMID.of(Category.MEN));
        assertEquals(CountyPyramid.PYRAMID.of(Category.MEN).size(), winners.size());
        winners.forEach((division, tops) -> {
            assertEquals(CricketFormats.ALL, List.copyOf(tops.keySet()));
            tops.forEach((format, club) -> assertEquals(club,
                    Tables.of(career, division, format).clubIds().getFirst()));
        });
    }

    @Test
    void aFormatsWinnerIsPaidATenthOfTheChampionsPrize() {
        Career held = Worlds.endOfFirstSeason();
        Career next = Worlds.afterFirstSeason();
        Map<Division, Map<CompetitionFormat, Integer>> winners = Tables.formatWinners(held,
                CountyPyramid.PYRAMID.of(Category.MEN));
        winners.forEach((division, tops) -> tops.forEach((format, club) -> {
            List<LedgerEntry> paid = next.money().finances().get(club).ledger().entries().stream()
                    .filter(e -> e.season() == held.season() && e.side() == Category.MEN
                            && e.note().equals(format.traits().label() + " table"))
                    .toList();
            assertEquals(1, paid.size(), club + " is paid once for the " + format);
            assertEquals(PrizeMoney.champions(division) / 10, paid.getFirst().amount());
        }));
    }

    @Test
    void theNewsSaysWhichFormatTablesTheUsersSideTopped() {
        assertEquals(java.util.Optional.empty(), RolloverMoney.formatNews(List.of(), "Kent", CountyPyramid.TWO));
        assertEquals("T20 table: Kent finish top in League Division One and win £15,000",
                RolloverMoney.formatNews(List.of(CricketFormats.T20), "Kent", CountyPyramid.TWO).orElseThrow());
        assertEquals("Four-day, One-day and T20 tables: Kent finish top in League Division One and win £45,000",
                RolloverMoney.formatNews(CricketFormats.ALL, "Kent", CountyPyramid.TWO).orElseThrow());
    }

    @Test
    void aWomensSideTopsAFormatTableForItsClubsBooks() {
        Career career = Worlds.founded();
        int side = ClubIds.sideOf(KENT, Category.WOMEN);
        Division division = career.women().divisions().get(side);
        Map<Division, LeagueTable> tables = Tables.all(WomensSeason.view(career), Category.WOMEN);
        Career paid = WomensMoney.prizes(career, Map.of(division, tables.get(division)),
                Map.of(division, Map.of(CricketFormats.T20, side)), List.<ClubMove>of());
        assertTrue(paid.money().finances().get(KENT).ledger().entries().stream()
                .anyMatch(e -> e.note().equals("T20 table") && e.side() == Category.WOMEN
                        && e.amount() == PrizeMoney.formatWinner(division)));
    }
}
