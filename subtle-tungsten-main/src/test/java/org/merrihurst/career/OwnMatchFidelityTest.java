package org.merrihurst.career;

import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.service.CareerService;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.RainForecast;
import org.merrihurst.subtletungsten.league.cricket.OwnMatches;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.FixtureSetup;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.cricket.MatchDayTakings;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.career.model.Fixture;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.merrihurst.career.Worlds.ENGINE;

class OwnMatchFidelityTest {

    @Test
    void aFixtureTheUserPlaysHasTheSimulationsWeatherPitchCoinAndType() {
        Career career = ENGINE.advance(Worlds.founded(), UserEvents.NONE).career();
        Fixture fixture = ENGINE.own(career).getFirst();
        OwnMatches.OwnMatch prepared = Worlds.own(ENGINE).prepare(career, fixture.id());
        FixtureSetup setup = Worlds.own(ENGINE).setup(career, fixture, prepared.link());

        Match simulated = new FixtureSimulator(new RainForecast())
                .simulate(setup).match();

        assertEquals(simulated.weather(), prepared.weather());
        assertEquals(simulated.surface(), prepared.surface());
        assertEquals(simulated.toss().landed(), prepared.coin());
        assertEquals(setup.matchType(), prepared.type());
        assertEquals(Worlds.founded().userClub().getAsInt(), prepared.playerTeam().id());
    }

    @Test
    void theUsersTeamComesFirstWhetherTheyreAtHomeOrAway() {
        Career career = Worlds.founded();
        int user = career.userClub().getAsInt();
        boolean home = false;
        boolean away = false;
        for (int week = 0; week < 6 && !(home && away); week++) {
            career = ENGINE.advance(career, UserEvents.NONE).career();
            for (Fixture fixture : ENGINE.own(career)) {
                OwnMatches.OwnMatch prepared = Worlds.own(ENGINE).prepare(career, fixture.id());
                assertEquals(user, prepared.playerTeam().id());
                assertEquals(fixture.opponents(user).getFirst().intValue(), prepared.opposition().id());
                if (fixture.entrants().getFirst() == user) {
                    home = true;
                } else {
                    away = true;
                }
            }
            career = career.withOwn(ENGINE.own(career).stream().map(f -> OwnFixture.simulated(f.id())).toList());
        }
        assertTrue(home && away, "The user played no fixture " + (home ? "away" : "at home"));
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

        assertEquals(10.0 / type.getOversPerDay(), MatchDayTakings.rainShare(weather, type, 0), 1e-9);
        assertEquals(0, MatchDayTakings.rainShare(weather, type, 1), 1e-9);
        assertEquals(1, MatchDayTakings.rainShare(weather, type, 2), 1e-9);
        assertEquals(10.0 / MatchType.TWENTY_OVER.getMaxOvers(),
                MatchDayTakings.rainShare(weather, MatchType.TWENTY_OVER, 0), 1e-9);
    }

    @Test
    void goodPlayersMakeStarsOfAWeakerDivisionsClubs() {
        Career career = Worlds.founded();
        var book = MarketBook.open(career.market(), CricketSport.SQUADS, 0);
        int club = book.clubs().getFirst().clubId();

        assertTrue(WeeklyBoards.stars(book, club, CountyPyramid.NATIONAL_NORTH) >= WeeklyBoards.stars(book, club, CountyPyramid.ONE));
        assertTrue(WeeklyBoards.stars(book, club, CountyPyramid.NATIONAL_NORTH) > 0);
    }
}
