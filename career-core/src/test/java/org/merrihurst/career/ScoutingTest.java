package org.merrihurst.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.motorsport.Careers;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScoutingTest {

    private final Career career = Careers.founded();

    /**
     * A team in the lowest series, which some drivers would turn down, unlike the first.
     */
    private final int club = clubIn(career.competition().divisions().values().stream()
            .mapToInt(d -> d.tier()).max().orElseThrow());

    private int clubIn(int tier) {
        return career.competition().divisions().entrySet().stream()
                .filter(e -> e.getValue().tier() == tier).findFirst().orElseThrow().getKey();
    }

    private MarketBook book(Career c) {
        return MarketBook.open(Treasury.sync(c), c.sport().squads(), c.week());
    }

    private List<LeaguePlayer> players() {
        return career.market().players();
    }

    @Test
    void anImpressionIsUsuallyRightButNotAlways() {
        MarketBook book = book(career);
        int right = 0;
        int wrong = 0;
        for (LeaguePlayer player : players()) {
            boolean unwilling = book.unwilling(player.id(), club).isPresent();
            boolean seemsUnwilling = Scouting.impression(career, book, player.id(), club)
                    == Scouting.Interest.UNLIKELY;
            if (unwilling == seemsUnwilling) {
                right++;
            } else {
                wrong++;
            }
        }
        // The bound is what this world's players give, rather than a law of the scouting
        assertTrue(wrong > 0, "a scout is wrong now and then");
        assertTrue(right > 9 * wrong, right + " right against " + wrong + " wrong");
    }

    @Test
    void aPlayerFarFromMakingUpHisMindIsReadRight() {
        MarketBook book = book(career);
        for (LeaguePlayer player : players()) {
            double willingness = book.willingness(player.id(), club);
            Scouting.Interest seen = Scouting.impression(career, book, player.id(), club);
            if (willingness >= Scouting.KEEN + Scouting.MOST_MISREAD) {
                assertEquals(Scouting.Interest.KEEN, seen);
            } else if (willingness < -Scouting.MOST_MISREAD) {
                assertEquals(Scouting.Interest.UNLIKELY, seen);
            }
        }
    }

    @Test
    void anImpressionLastsTheWindowAndIsFormedAfreshForTheNext() {
        MarketBook book = book(career);
        Career later = career.at(career.season(), 5);
        Career midSeason = career.at(career.season(), 12);
        int changed = 0;
        for (LeaguePlayer player : players()) {
            Scouting.Interest seen = Scouting.impression(career, book, player.id(), club);
            assertEquals(seen, Scouting.impression(career, book, player.id(), club), "looking again changes nothing");
            assertEquals(seen, Scouting.impression(later, book, player.id(), club), "nor does a week passing");
            if (seen != Scouting.impression(midSeason, book, player.id(), club)) {
                changed++;
            }
        }
        assertTrue(changed > 0, "the next window's reports are new");
    }

    @Test
    void aKeenPlayerIsKeenerThanOneWhoMightListen() {
        assertTrue(Scouting.Interest.KEEN.atLeast(Scouting.Interest.MIGHT_LISTEN));
        assertTrue(Scouting.Interest.MIGHT_LISTEN.atLeast(Scouting.Interest.MIGHT_LISTEN));
        assertFalse(Scouting.Interest.UNLIKELY.atLeast(Scouting.Interest.MIGHT_LISTEN));
    }

    @Test
    void everyoneIsKeenOnTheTopDivision() {
        MarketBook book = book(career);
        int top = clubIn(1);
        assertTrue(players().stream().allMatch(p -> Scouting.impression(career, book, p.id(), top)
                == Scouting.Interest.KEEN));
    }
}
