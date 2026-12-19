package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.board.ManagementState;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.LedgerCategory;
import org.merrihurst.subtletungsten.league.finance.LedgerEntry;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The owners of the computer's clubs take out the cash their clubs can't use, and leave the user's club's alone.
 */
class DividendsTest {

    private static final long RICH = 1_000_000_000;

    @Test
    void computerClubsPayTheirOwnersAndTheUsersClubKeepsItsMoney() {
        Career career = rich(Worlds.founded());
        int user = career.userBusiness().orElseThrow();
        // One with a women's side, whose wages count towards the reserve too
        int computer = career.women().market().contracts().stream().map(c -> ClubIds.clubOf(c.clubId()))
                .filter(c -> c != user && career.competition().divisions().get(c) == CountyPyramid.ONE)
                .sorted().findFirst().orElseThrow();
        int amateur = clubIn(career, CountyPyramid.NATIONAL_NORTH, user);

        Career paid = RolloverMoney.dividends(career);

        assertEquals(RICH, paid.money().finances().get(user).balance());
        assertTrue(dividends(paid, user).isEmpty());
        assertEquals(RICH, paid.money().finances().get(amateur).balance());
        List<LedgerEntry> computers = dividends(paid, computer);
        assertEquals(1, computers.size());
        assertEquals(career.season(), computers.getFirst().season());
        // The reserve is two seasons of the wages of both the club's sides
        long wages = Stream.concat(career.market().contracts().stream(), career.women().market().contracts().stream())
                .filter(c -> ClubIds.clubOf(c.clubId()) == computer).mapToLong(Contract::annualWage).sum();
        assertEquals(-(RICH - 2 * wages) / 2, computers.getFirst().amount(), 1);
        assertTrue(paid.money().finances().get(computer).balance() < RICH);
    }

    @Test
    void aClubTheUserHasLeftPaysItsOwnersAgain() {
        Career career = rich(Worlds.founded());
        int left = career.userBusiness().orElseThrow();

        ManagementState held = career.management();
        ManagementState out = new ManagementState(held.season(), held.userManagerId(), held.managers(),
                held.appointments().stream().filter(a -> a.managerId() != held.userManagerId()).toList(),
                held.targets(), held.vacancies(), held.offers(), held.jobs(), held.seasons());

        Career paid = RolloverMoney.dividends(career.withManagement(out));

        assertFalse(dividends(paid, left).isEmpty());
    }

    private static Career rich(Career career) {
        Map<Integer, ClubFinances> finances = new HashMap<>();
        career.money().finances().forEach((club, held) -> finances.put(club, ClubFinances.opening(club, RICH)));
        return career.withMoney(career.money().withFinances(finances));
    }

    private static int clubIn(Career career, Division division, int not) {
        return career.competition().divisions().entrySet().stream()
                .filter(e -> e.getValue() == division && e.getKey() != not)
                .map(Map.Entry::getKey).sorted().findFirst().orElseThrow();
    }

    private static List<LedgerEntry> dividends(Career career, int club) {
        return Optional.ofNullable(career.money().finances().get(club)).map(f -> f.ledger().entries().stream()
                .filter(e -> e.category() == LedgerCategory.DIVIDEND).toList()).orElse(List.of());
    }
}
