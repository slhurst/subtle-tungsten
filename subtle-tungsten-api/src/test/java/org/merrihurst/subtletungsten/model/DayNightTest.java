package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DayNightTest {

    private static final Team A = Teams.numbered("A", 1, "A");
    private static final Team B = Teams.numbered("B", 2, "B");

    private static Match test() {
        return new Match(1, ImmutableList.of(), A, B, MatchType.TEST);
    }

    private static Match after(Match match, int overs) {
        return match.withInnings(InningsFixtures.innings(A, B, match.type()).runs(100).wickets(2).overs(overs)
                .inProgress().build());
    }

    @Test
    void theLightGoesThroughTheLastTwoSessions() {
        assertEquals(PlayingLight.AFTERNOON, DayNight.lightAt(0, 90));
        assertEquals(PlayingLight.AFTERNOON, DayNight.lightAt(49, 90));
        assertEquals(PlayingLight.TWILIGHT, DayNight.lightAt(50, 90));
        assertEquals(PlayingLight.TWILIGHT, DayNight.lightAt(69, 90));
        assertEquals(PlayingLight.FLOODLIT, DayNight.lightAt(70, 90));
        assertEquals(PlayingLight.FLOODLIT, DayNight.lightAt(89, 90));
        assertEquals(PlayingLight.AFTERNOON, DayNight.lightAt(90, 90), "the next day starts in daylight");
        // A four-day match's day doesn't divide evenly, so each goes to the nearest over
        assertEquals(PlayingLight.AFTERNOON, DayNight.lightAt(96 + 52, 96));
        assertEquals(PlayingLight.TWILIGHT, DayNight.lightAt(96 + 53, 96));
        assertEquals(PlayingLight.TWILIGHT, DayNight.lightAt(96 + 74, 96));
        assertEquals(PlayingLight.FLOODLIT, DayNight.lightAt(96 + 75, 96));
    }

    @Test
    void aCaptainCanSeeHowFarOffTheLightsAre() {
        DayNight evenings = new DayNight(20, 90, List.of());
        assertEquals(30, evenings.oversUntilLights(0));
        assertEquals(0, evenings.oversUntilLights(35));
        assertEquals(PlayingLight.TWILIGHT, evenings.lightAfter(30));
        assertEquals(50, evenings.oversUntilLights(70), "the next day's");
        assertEquals(40, DayNight.oversLeftUnderLights(20, 90));
        assertEquals(15, DayNight.oversLeftUnderLights(75, 90));

        DayNight rained = new DayNight(20, 90, List.of(new Stoppage(Stoppage.Cause.RAIN, 30, 20)));
        assertEquals(PlayingLight.TWILIGHT, rained.lightAfter(10), "the sun goes down while it rains");
        assertThrows(IllegalArgumentException.class, () -> new DayNight(0, 0, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new DayNight(-1, 90, List.of()));
    }

    @Test
    void onlyAMultiDayMatchCanBeOne() {
        Match t20 = new Match(1, ImmutableList.of(), A, B, MatchType.TWENTY_OVER);
        assertThrows(IllegalArgumentException.class, () -> t20.withDayNight(true));
        assertThrows(IllegalArgumentException.class, () -> new Match(1, ImmutableList.of(), A, B, MatchType.SUPER_OVER)
                .withDayNight(true));
        assertFalse(t20.withDayNight(false).dayNight());
        assertEquals("Test, day-night", test().withDayNight(true).formatLabel());
        assertEquals("Test", test().formatLabel());
    }

    @Test
    void badLightNeverStopsItButRainDoes() {
        Stoppage rain = new Stoppage(Stoppage.Cause.RAIN, 40, 10);
        MatchWeather both = MatchWeather.NEUTRAL.withStoppages(List.of(rain,
                new Stoppage(Stoppage.Cause.BAD_LIGHT, 80, 10)));
        Match match = new Match(1, ImmutableList.of(), A, B, MatchType.TEST, null, both);
        assertEquals(both, match.weather());
        assertEquals(List.of(rain), match.withDayNight(true).weather().stoppages());
        assertEquals(0, match.withDayNight(true).weather().badLight(), "and none is to be expected");
    }

    @Test
    void theWindBlowsOnUnderTheLights() {
        List<Wind> winds = List.of(new Wind(10, 90), new Wind(14, 110));
        Match match = new Match(1, ImmutableList.of(), A, B, MatchType.TEST, null, MatchWeather.NEUTRAL.withWinds(winds))
                .withDayNight(true);
        assertEquals(winds, match.weather().winds());
        assertEquals(new Weather(Weather.Sky.CLOUDY, false, PlayingLight.AFTERNOON, winds.getFirst()),
                match.weatherNow());
    }

    @Test
    void theWeatherSaysWhatLightItIs() {
        assertEquals(PlayingLight.ORDINARY, after(test(), 60).weatherNow().light());
        Match match = test().withDayNight(true);
        assertEquals(PlayingLight.AFTERNOON, match.weatherNow().light());
        assertEquals(PlayingLight.TWILIGHT, after(match, 60).weatherNow().light());
        assertEquals(PlayingLight.FLOODLIT, after(match, 80).weatherNow().light());
    }

    @Test
    void theFirstBreakIsDinnerAndThereIsNoMorning() {
        Match match = test().withDayNight(true);
        assertEquals("Dinner on day 1", after(match, 30).currentInterval().title());
        assertEquals("Tea on day 1", after(match, 60).currentInterval().title());
        assertEquals("Stumps on day 1", after(match, 90).currentInterval().title());
        assertEquals("Lunch on day 1", after(test(), 30).currentInterval().title());
        assertTrue(match.nextBreakSummary().startsWith("Dinner in"), match.nextBreakSummary());
        assertTrue(test().isFirstSessionOfDay());
        assertFalse(match.isFirstSessionOfDay());
    }

    @Test
    void anInningsIsToldWhenItsEveningsAre() {
        Match match = test().withDayNight(true)
                .withInnings(InningsFixtures.innings(A, B, MatchType.TEST).runs(100).wickets(10).overs(40).build());
        Innings second = new Innings(A, B, _ -> false, MatchType.TEST);
        match.withInnings(second);
        assertEquals(new DayNight(42, 90, List.of()), second.getDayNight(), "after the change of innings");
        assertEquals(second.getDayNight(), second.copyAt(0, null, _ -> false).getDayNight());

        Innings byDay = new Innings(A, B, _ -> false, MatchType.TEST);
        test().withInnings(byDay);
        assertNull(byDay.getDayNight());
    }

    @Test
    void everythingAboutTheMatchIsKeptUnderAnotherId() {
        Match match = test().withDayNight(true).withDifficulty(Difficulty.EASY);
        assertEquals(match.withId(5).withId(1), match);
    }
}
