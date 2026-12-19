package org.merrihurst.career;

import org.merrihurst.career.choices.ComputerChoices;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.Matchmaking;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketLineUp;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.squad.Temperament;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.LeaguePlayer;

import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DerbyNervesTest {

    private static final Career CAREER = Worlds.founded();
    private static final Clubs CLUBS = new Clubs(Worlds.CLUBS, CAREER);
    private static final ComputerChoices COMPUTER = new ComputerChoices(Worlds.CLUBS, CricketLineUp.INSTANCE);

    private static FixtureSetup setup(boolean derby) {
        Fixture fixture = CAREER.competition().fixtures().stream()
                .filter(f -> !f.isCup() && (CLUBS.rivalry(Sides.home(f), Sides.away(f)) > 0) == derby)
                .findFirst().orElseThrow();
        Matchmaking matchmaking = new Matchmaking(CAREER, CLUBS, MarketBook.open(CAREER.market(), CricketSport.SQUADS, CAREER.week()),
                _ -> COMPUTER);
        return matchmaking.setup(fixture, CAREER.squads().conditions());
    }

    @Test
    void nobodyIsNervousOfAnOrdinaryFixture() {
        assertTrue(setup(false).nerves().isEmpty());
    }

    @Test
    void everyoneInADerbyFeelsItAsTheirTemperamentSays() {
        FixtureSetup derby = setup(true);
        int rivalry = CLUBS.rivalry(Sides.home(derby.fixture()), Sides.away(derby.fixture()));
        Map<Integer, Double> nerves = derby.nerves();
        Stream.concat(derby.home().xi().stream(), derby.away().xi().stream()).forEach(player -> {
            // Nobody has played a season for their club yet, so all are as new to it
            assertEquals(Temperament.nerves(rivalry, Temperament.loyalty(0), Temperament.susceptibility(player)),
                    nerves.get(player.id()), 1e-12);
            assertTrue(nerves.get(player.id()) <= Temperament.MOST_NERVES);
        });
        assertEquals(22, nerves.size());
    }

    @Test
    void theLongerAtTheClubTheMoreADerbyWeighs() {
        LeaguePlayer player = setup(true).home().xi().getFirst();
        double susceptibility = Temperament.susceptibility(player);
        assertTrue(Temperament.nerves(8, Temperament.loyalty(5), susceptibility)
                > Temperament.nerves(8, Temperament.loyalty(0), susceptibility));
    }
}
