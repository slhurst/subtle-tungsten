package org.merrihurst.subtletungsten.engine.chance;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What the chances of winning know of a match's weather: what anyone at the ground does, and nothing of what's to come.
 */
class WinSimulatorWeatherTest {

    private static final Wind FIRST = new Wind(10, 90);
    private static final Wind SECOND = new Wind(14, 110);
    private static final Wind THIRD = new Wind(20, 130);

    private final Team us = Teams.numbered("Us", 1, "Us", (i, b) -> b.keeper(i == 1));
    private final Team them = Teams.numbered("Them", 2, "Them", (i, b) -> b.keeper(i == 1));

    @Test
    void todaysSkyAndWindAreTakenToLastAndTheRainToComeIsnt() {
        MatchWeather weather = new MatchWeather(
                List.of(Weather.Sky.CLEAR, Weather.Sky.OVERCAST, Weather.Sky.CLEAR), false,
                List.of(new Stoppage(Stoppage.Cause.RAIN, 300, 20)), 1.5, List.of(FIRST, SECOND, THIRD));
        Match match = new Match(1, ImmutableList.of(
                InningsFixtures.innings(us, them, MatchType.TEST).runs(300).wickets(5).overs(100).build()),
                us, them, MatchType.TEST, null, weather);

        Match known = WinSimulator.at(match, 0, 600);

        assertEquals(new MatchWeather(List.of(Weather.Sky.CLEAR, Weather.Sky.OVERCAST, Weather.Sky.OVERCAST), false,
                List.of(), 1.5, List.of(FIRST, SECOND, SECOND)), known.weather());
        assertEquals(match.weatherNow(), known.weatherNow());
    }
}
