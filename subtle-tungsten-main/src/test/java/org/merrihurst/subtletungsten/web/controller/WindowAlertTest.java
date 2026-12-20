package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Career;
import org.merrihurst.career.Worlds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The top of the hub says when the transfer window is open.
 */
class WindowAlertTest {

    private static Career at(int week) {
        Career founded = Worlds.founded();
        return founded.at(founded.season(), week);
    }

    @Test
    void anOpenWindowIsSaidAtTheTopWithALinkToTheMarket() {
        MoneyAlerts.Alert alert = ClubPages.windowAlert(at(12)).orElseThrow();
        assertTrue(alert.text().startsWith("The mid-season window is open"), alert.text());
        assertEquals("/career/market", alert.href());
        assertFalse(alert.serious());
        assertTrue(MoneyAlerts.alerts(at(12)).contains(alert));
        assertTrue(ClubPages.windowAlert(at(0)).orElseThrow().text().startsWith("The pre-season window is open"));
    }

    @Test
    void aShutWindowIsntSaid() {
        assertTrue(ClubPages.windowAlert(at(5)).isEmpty());
        assertTrue(ClubPages.windowAlert(at(14)).isEmpty());
    }

    @Test
    void dismissedItComesBackForTheNextWindow() {
        MoneyAlerts.Alert opening = ClubPages.windowAlert(at(12)).orElseThrow();
        MoneyAlerts.Alert closing = ClubPages.windowAlert(at(13)).orElseThrow();
        assertTrue(opening.dismissible());
        assertEquals(opening.dismissKey(), closing.dismissKey());
        assertEquals(opening.dismissItems(), closing.dismissItems(), "dismissed once, it stays away the whole window");
        assertNotEquals(opening.dismissItems(), ClubPages.windowAlert(at(0)).orElseThrow().dismissItems());
    }
}
