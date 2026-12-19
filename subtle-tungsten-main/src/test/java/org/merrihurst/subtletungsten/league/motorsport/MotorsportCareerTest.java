package org.merrihurst.subtletungsten.league.motorsport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Tables;
import org.merrihurst.subtletungsten.league.competition.LeagueTable;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.league.competition.Standings;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.LedgerEntry;
import org.merrihurst.subtletungsten.model.league.Division;

/**
 * Founds a career with the minimal motorsport and plays whole seasons of it through the career's engine, with the
 * market, the board and the money running as they do for cricket: the proof that the core runs a sport unlike cricket
 * without the versus layer.
 */
class MotorsportCareerTest {

    private static final int SEASONS = 2;
    private static final Careers.Seasons SEASONS_PLAYED = Careers.play(SEASONS);
    private static final List<Career> PLAYED = SEASONS_PLAYED.played();
    private static final List<Career> ROLLED = SEASONS_PLAYED.rolled();
    private static final Career FOUNDED = SEASONS_PLAYED.founded();

    @Test
    void aCareerIsFoundedWithTheMotorsport() {
        assertEquals(Motorsport.SPORT, FOUNDED.sport());
        assertEquals(Founding.FIRST_SEASON, FOUNDED.season());
    }

    @Test
    void wholeSeasonsArePlayed() {
        assertEquals(SEASONS, PLAYED.size());
        for (Career season : PLAYED) {
            Map<Division, LeagueTable> tables = Tables.all(season);
            assertEquals(Set.copyOf(Ladder.PYRAMID.divisions()), tables.keySet());
            for (LeagueTable table : tables.values()) {
                assertEquals(Paddock.TEAMS_PER_SERIES, table.standings().size());
                table.standings().forEach(s -> assertEquals(RaceCalendar.ROUNDS, s.played(), table.division().label()));
                // A race always pays points to somebody, so a series' teams have scored between them
                assertTrue(table.standings().stream().mapToInt(Standing::points).sum() > 0);
            }
        }
    }

    @Test
    void theDriversChampionshipIsWorkedOutFromTheSameRaces() {
        for (Career season : PLAYED) {
            for (Division series : Ladder.PYRAMID.divisions()) {
                Standings drivers = Tables.players(season, series).orElseThrow();
                // Two cars a team in every race
                assertTrue(drivers.order().size() >= 2 * Paddock.TEAMS_PER_SERIES, series.label());
            }
        }
    }

    @Test
    void theMoneyRunsOnTheSportsOwnLines() {
        Career season = PLAYED.getLast();
        // Only the user's club keeps the detail of its ledger; the others keep their balances
        List<LedgerEntry> mine = season.money().finances().get(season.userClub().orElseThrow()).ledger().entries();
        assertTrue(mine.stream().anyMatch(e -> e.category() == MotorsportLine.CAR_DEVELOPMENT));
        assertTrue(mine.stream().anyMatch(e -> e.category() == LedgerCategory.PRIZE));
        assertTrue(mine.stream().anyMatch(e -> e.category() == LedgerCategory.WAGES));
        for (int team : season.competition().divisions().keySet()) {
            assertNotEquals(Founding.OPENING_BALANCE, season.money().finances().get(team).balance(), "team " + team);
        }
    }

    @Test
    void theCarsAreDevelopedWeekByWeek() {
        Garage garage = PLAYED.getLast().extension(Garage.SLOT);
        assertEquals(Ladder.PYRAMID.divisions().size() * Paddock.TEAMS_PER_SERIES, garage.cars().size());
        assertTrue(garage.cars().values().stream().allMatch(car -> car > 50));
    }

    @Test
    void driversClimbTheLadderWhileTheTeamsStay() {
        Career first = PLAYED.getFirst();
        Career next = ROLLED.getFirst();
        assertEquals(first.competition().divisions(), next.competition().divisions());
        int champion = Tables.players(first, Ladder.FORMULA_B).orElseThrow().order().getFirst();
        String name = first.market().players().stream().filter(p -> p.id() == champion).findFirst().orElseThrow()
                .name();
        assertTrue(next.news().stream().anyMatch(n -> n.text().startsWith(name + " moves from ")), name);
    }

    @Test
    void theMarketTradesDrivers() {
        Map<Integer, Integer> before = new HashMap<>();
        FOUNDED.market().contracts().forEach(c -> before.put(c.playerId(), c.clubId()));
        Career last = ROLLED.getLast();
        long moved = last.market().contracts().stream()
                .filter(c -> !Integer.valueOf(c.clubId()).equals(before.get(c.playerId()))).count();
        assertTrue(moved > 0);
    }
}
