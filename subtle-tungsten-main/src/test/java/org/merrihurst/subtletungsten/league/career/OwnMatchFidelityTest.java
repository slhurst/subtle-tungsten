package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.FixtureSetup;
import org.merrihurst.subtletungsten.league.FixtureSimulator;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.merrihurst.subtletungsten.league.career.Worlds.ENGINE;

class OwnMatchFidelityTest {

    @Test
    void aFixtureTheUserPlaysHasTheSimulationsWeatherPitchCoinAndType() {
        Career career = ENGINE.advance(Worlds.founded(), _ -> Optional.empty()).career();
        Fixture fixture = ENGINE.own(career).getFirst();
        CareerEngine.OwnMatch prepared = ENGINE.prepareOwn(career, fixture.id());
        FixtureSetup setup = ENGINE.setup(career, fixture, prepared.link());

        Match simulated = new FixtureSimulator(new org.merrihurst.subtletungsten.engine.RainForecast())
                .simulate(setup).match();

        assertEquals(simulated.weather(), prepared.weather());
        assertEquals(simulated.surface(), prepared.surface());
        assertEquals(simulated.toss().landed(), prepared.coin());
        assertEquals(setup.matchType(), prepared.type());
        // Whichever side the user is
        assertEquals(simulated.playerTeam().id() == prepared.playerTeam().id(),
                fixture.homeClubId() == prepared.playerTeam().id());
    }

    @Test
    void careersOfTheSameSeedDontShareMatches() {
        Career one = Worlds.founded().withId(UUID.randomUUID());
        Career other = Worlds.founded().withId(UUID.randomUUID());

        assertEquals(CareerService.tokenFor(one, 5), CareerService.tokenFor(one, 5));
        assertNotEquals(CareerService.tokenFor(one, 5), CareerService.tokenFor(other, 5));
        assertNotEquals(CareerService.tokenFor(one, 5), CareerService.tokenFor(one, 6));
    }

    @Test
    void rainTakesItsShareOfTheDaysItFallsOn() {
        MatchType type = MatchType.FOUR_DAY;
        MatchWeather weather = new MatchWeather(List.of(Weather.Sky.CLOUDY), false,
                List.of(new Stoppage(Stoppage.Cause.RAIN, 0, 10),
                        new Stoppage(Stoppage.Cause.RAIN, 2 * type.getOversPerDay(), 1000)));

        assertEquals(10.0 / type.getOversPerDay(), Weekly.rainShare(weather, type, 0), 1e-9);
        assertEquals(0, Weekly.rainShare(weather, type, 1), 1e-9);
        assertEquals(1, Weekly.rainShare(weather, type, 2), 1e-9);
        assertEquals(10.0 / MatchType.TWENTY_OVER.getMaxOvers(),
                Weekly.rainShare(weather, MatchType.TWENTY_OVER, 0), 1e-9);
    }

    @Test
    void goodPlayersMakeStarsOfAWeakerDivisionsClubs() {
        Career career = Worlds.founded();
        var book = org.merrihurst.subtletungsten.league.market.MarketBook.open(career.market(), 0);
        int club = book.clubs().getFirst().clubId();

        assertTrue(Weekly.stars(book, club, Division.NATIONAL_NORTH) >= Weekly.stars(book, club, Division.ONE));
        assertTrue(Weekly.stars(book, club, Division.NATIONAL_NORTH) > 0);
    }
}
