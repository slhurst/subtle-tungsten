package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.UserMarket;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.league.market.MarketState;
import org.merrihurst.subtletungsten.model.league.Contract;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The hub names the user's players whose contracts are running out, and near the end of the season says so at its top.
 */
class ContractRemindersTest {

    private static Career twoExpiring(int week) {
        return expiring(2, week);
    }

    /**
     * The founded career with exactly so many of the user's players' contracts ending this season, in the given week.
     */
    private static Career expiring(int count, int week) {
        Career founded = Worlds.founded();
        int club = founded.userClub().orElseThrow();
        int season = founded.season();
        int[] mine = {0};
        List<Contract> contracts = founded.market().contracts().stream().map(c -> {
            if (c.clubId() != club) {
                return c;
            }
            int expiry = mine[0]++ < count ? season : season + 2;
            return new Contract(c.playerId(), c.clubId(), c.annualWage(), expiry, c.fullTime());
        }).toList();
        MarketState market = founded.market();
        return founded.withMarket(new MarketState(market.season(), market.players(), market.clubs(), contracts,
                market.loans())).at(season, week);
    }

    @Test
    void businessNamesThePlayersWithALinkToEach() {
        Career career = twoExpiring(5);
        ClubPages.Business business = ClubPages.business(career, new Clubs(Worlds.CLUBS, career));
        assertEquals("2 of your players' contracts run", business.expiringContracts());
        assertEquals(UserMarket.expiring(career), business.expiringPlayers().size());
        assertEquals(2, business.expiringPlayers().size());
        assertTrue(business.expiringPlayers().stream().allMatch(p -> p.href().startsWith("/career/squad/player?id=")
                && !p.name().isBlank()), business.expiringPlayers().toString());
        assertTrue(business.anyBusiness());
    }

    @Test
    void thePreSeasonHasNothingToRenewYet() {
        Career career = twoExpiring(0);
        assertNull(ClubPages.business(career, new Clubs(Worlds.CLUBS, career)).expiringContracts());
        assertTrue(ClubPages.contractAlert(career).isEmpty());
    }

    @Test
    void theSeasonsLastWeeksPutItAtTheTop() {
        assertTrue(ClubPages.contractAlert(twoExpiring(20)).isEmpty(), "not yet");
        MoneyAlerts.Alert alert = ClubPages.contractAlert(twoExpiring(21)).orElseThrow();
        assertTrue(alert.serious());
        assertEquals("/career/squad", alert.href());
        assertTrue(alert.text().startsWith("2 players' contracts run out"), alert.text());
        assertTrue(MoneyAlerts.alerts(twoExpiring(24)).contains(alert));
    }

    @Test
    void oneContractIsSpokenOfAsOne() {
        Career career = expiring(1, 22);
        assertEquals("One of your players' contracts runs",
                ClubPages.business(career, new Clubs(Worlds.CLUBS, career)).expiringContracts());
        assertEquals("1 player's contract runs out at the end of the season, and they leave unless you renew it.",
                ClubPages.contractAlert(career).orElseThrow().text());
    }

    @Test
    void theAlertIsDismissedForTheSeasonUntilAnotherContractJoinsIt() {
        Career career = twoExpiring(22);
        MoneyAlerts.Alert alert = ClubPages.contractAlert(career).orElseThrow();
        assertTrue(alert.dismissible());
        assertEquals("dismissed:contracts:" + career.id() + ":" + career.season(), alert.dismissKey());
        assertEquals(UserMarket.expiringPlayers(career).stream().sorted().map(String::valueOf).toList(),
                List.of(alert.dismissItems().split(" ")));
        assertEquals(alert.dismissKey(), ClubPages.contractAlert(twoExpiring(24)).orElseThrow().dismissKey(),
                "it's the same alert all through the season's last weeks");
        assertNotEquals(alert.dismissItems(), ClubPages.contractAlert(expiring(3, 22)).orElseThrow().dismissItems(),
                "another contract running out brings it back");
    }

    @Test
    void otherAlertsCantBeDismissed() {
        assertFalse(new MoneyAlerts.Alert("The club is in administration.", "/career/finances", true).dismissible());
    }
}
