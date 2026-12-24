package org.merrihurst.subtletungsten.engine.moment;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Brand;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Crowd;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Floodlights;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Kit;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Light;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentGround;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentSetting;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Sky;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.StandState;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OccasionTest {

    private static final Occasion.Colours BLUE = new Occasion.Colours("#1b4d8f", "#f2c200");
    private static final Occasion.Colours NAVY = new Occasion.Colours("#1f4e8c", "#ffffff");
    private static final Occasion.Colours MAROON = new Occasion.Colours("#7b1e3a", "#c9a227");

    private final Team you = team("You", 1);
    private final Team them = team("Them", 2);

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name, (i, b) -> b.keeper(i == 1));
    }

    private Innings innings(Team batting, MatchType type) {
        return new Innings(batting == you ? them : you, batting, overs -> false, type);
    }

    private Innings bowled(int overs) {
        return InningsFixtures.innings(you, them, MatchType.TEST).runs(100).wickets(2).overs(overs).inProgress().build();
    }

    private Match match(MatchType type, MatchWeather weather, Innings... inningses) {
        return new Match(1, ImmutableList.copyOf(inningses), you, them, type, null, weather);
    }

    private static Occasion league(Occasion.Colours player, Occasion.Colours opposition, boolean dayNight) {
        MomentGround ground = new MomentGround(71, Stands.around(71, List.of(
                new Stands.Sized("Members Stand", 1_900, StandState.OPEN, 0.6))),
                dayNight ? Floodlights.ON : Floodlights.NONE, new Crowd("#1b4d8f", "#7b1e3a", 0.9), null, null);
        return new Occasion(ground, player, opposition, dayNight, new Stakes(10));
    }

    @Test
    void aMatchOutsideACareerIsAtAPlainGroundUnderItsOwnSky() {
        MatchWeather clear = new MatchWeather(List.of(Weather.Sky.CLEAR), false);
        MomentSetting setting = Occasion.PLAIN.setting(match(MatchType.TWENTY_OVER, clear,
                innings(you, MatchType.TWENTY_OVER)));
        assertEquals(new MomentGround(MomentBall.DEFAULT_BOUNDARY_M, null, null, null, Sky.CLEAR, Light.DAY),
                setting.ground());
        assertNull(setting.batting(), "the page's own colours");
        assertNull(setting.fielding());
        assertEquals(Stakes.NONE, Occasion.PLAIN.stakes());
    }

    @Test
    void theGroundIsTheOccasionsUnderTheSkyOfTheDay() {
        Occasion occasion = league(BLUE, MAROON, false);
        MatchWeather weather = new MatchWeather(List.of(Weather.Sky.OVERCAST, Weather.Sky.CLOUDY), false);
        MomentGround ground = occasion.setting(match(MatchType.FOUR_DAY, weather, innings(you, MatchType.FOUR_DAY)))
                .ground();
        assertEquals(71, ground.boundaryM());
        assertEquals(occasion.ground().stands(), ground.stands());
        assertEquals(occasion.ground().crowd(), ground.crowd());
        assertEquals(Floodlights.NONE, ground.floodlights());
        assertEquals(Sky.OVERCAST, ground.sky());
        assertEquals(Light.DAY, ground.light());
    }

    @Test
    void rainThatStopsPlayTodayIsAbout() {
        MatchType type = MatchType.FOUR_DAY;
        MatchWeather laterRain = new MatchWeather(List.of(Weather.Sky.CLEAR), false,
                List.of(new Stoppage(Stoppage.Cause.RAIN, type.getOversPerDay() + 5, 10)));
        assertEquals(Sky.CLEAR, Occasion.PLAIN.setting(match(type, laterRain, innings(you, type))).ground().sky(),
                "tomorrow's rain isn't in today's sky");
        MatchWeather rainToday = new MatchWeather(List.of(Weather.Sky.CLEAR), false,
                List.of(new Stoppage(Stoppage.Cause.RAIN, 30, 10)));
        assertEquals(Sky.RAIN, Occasion.PLAIN.setting(match(type, rainToday, innings(you, type))).ground().sky());
        MatchWeather badLight = new MatchWeather(List.of(Weather.Sky.CLOUDY), false,
                List.of(new Stoppage(Stoppage.Cause.BAD_LIGHT, 30, 10)));
        assertEquals(Sky.CLOUDY, Occasion.PLAIN.setting(match(type, badLight, innings(you, type))).ground().sky());
        MatchWeather delayed = new MatchWeather(List.of(Weather.Sky.CLOUDY), false,
                List.of(new Stoppage(Stoppage.Cause.RAIN, 0, 4)));
        assertEquals(Sky.RAIN, Occasion.PLAIN.setting(match(MatchType.TWENTY_OVER, delayed,
                innings(you, MatchType.TWENTY_OVER))).ground().sky());
    }

    @Test
    void aDayNightMatchGoesFromEveningToNight() {
        Occasion occasion = league(BLUE, MAROON, true);
        MatchType type = MatchType.TWENTY_OVER;
        assertEquals(Light.EVENING, occasion.setting(match(type, MatchWeather.NEUTRAL, innings(you, type)))
                .ground().light());
        assertEquals(Light.NIGHT, occasion.setting(match(type, MatchWeather.NEUTRAL, innings(you, type),
                innings(them, type))).ground().light());
        assertEquals(Light.DAY, league(BLUE, MAROON, false).setting(match(type, MatchWeather.NEUTRAL,
                innings(you, type), innings(them, type))).ground().light());
    }

    @Test
    void aDayNightMultiDayMatchGoesFromDayToNightWithAPinkBall() {
        MatchType type = MatchType.TEST;
        Match before = match(type, MatchWeather.NEUTRAL).withDayNight(true);
        Occasion unlit = league(BLUE, MAROON, false);
        assertEquals(Light.DAY, unlit.setting(before).ground().light());
        assertEquals(Floodlights.OFF, unlit.setting(before).ground().floodlights(), "lights are brought in");
        assertEquals(Occasion.PINK, unlit.setting(before).ball());

        Match dusk = before.withInnings(bowled(50));
        assertEquals(Light.EVENING, unlit.setting(dusk).ground().light());
        assertEquals(Floodlights.ON, unlit.setting(dusk).ground().floodlights());
        Match dark = before.withInnings(bowled(70));
        assertEquals(Light.NIGHT, unlit.setting(dark).ground().light());

        assertNull(unlit.setting(match(type, MatchWeather.NEUTRAL)).ball(), "any other match's ball is the page's");
    }

    @Test
    void aMultiDayMatchIsPlayedInWhitesAndTheClubsCaps() {
        Occasion occasion = league(BLUE, MAROON, false);
        MatchType type = MatchType.FOUR_DAY;
        MomentSetting batting = occasion.setting(match(type, MatchWeather.NEUTRAL, innings(you, type)));
        assertEquals(new Kit(Occasion.WHITES, Occasion.WHITES, "#1b4d8f"), batting.batting());
        assertEquals(new Kit(Occasion.WHITES, Occasion.WHITES, "#7b1e3a"), batting.fielding());
        MomentSetting bowling = occasion.setting(match(type, MatchWeather.NEUTRAL, innings(you, type),
                innings(them, type)));
        assertEquals(batting.batting(), bowling.fielding(), "a side wears the same whichever it's doing");
        assertEquals(batting.fielding(), bowling.batting());
    }

    @Test
    void aLimitedOversMatchIsPlayedInTheClubsColours() {
        MatchType type = MatchType.TWENTY_OVER;
        MomentSetting setting = league(BLUE, MAROON, false)
                .setting(match(type, MatchWeather.NEUTRAL, innings(them, type)));
        assertEquals(new Kit("#7b1e3a", "#7b1e3a", "#c9a227"), setting.batting());
        assertEquals(new Kit("#1b4d8f", "#1b4d8f", "#f2c200"), setting.fielding());
    }

    @Test
    void theOppositionChangesWhenTheColoursClash() {
        MatchType type = MatchType.FIFTY_OVER;
        MomentSetting setting = league(BLUE, NAVY, false)
                .setting(match(type, MatchWeather.NEUTRAL, innings(you, type)));
        assertEquals(new Kit("#1b4d8f", "#1b4d8f", "#f2c200"), setting.batting());
        assertEquals(new Kit("#ffffff", "#ffffff", "#1f4e8c"), setting.fielding());
        assertTrue(Occasion.apart("#1b4d8f", "#7b1e3a") > Occasion.apart("#1b4d8f", "#1f4e8c"));
        assertEquals(3 * 255, Occasion.apart("blue", "#1f4e8c"), "a colour that can't be read clashes with nothing");
        assertEquals(3 * 255, Occasion.apart("", "#1f4e8c"));
    }

    @Test
    void aSideWithoutColoursKeepsThePagesOwn() {
        MatchType type = MatchType.TWENTY_OVER;
        MomentSetting setting = league(BLUE, null, false)
                .setting(match(type, MatchWeather.NEUTRAL, innings(you, type)));
        assertEquals(new Kit("#1b4d8f", "#1b4d8f", "#f2c200"), setting.batting());
        assertNull(setting.fielding());
    }

    @Test
    void beforeAnInningsStartsTheUsersSideIsTakenToBat() {
        MatchType type = MatchType.TWENTY_OVER;
        MomentSetting setting = league(BLUE, MAROON, false).setting(match(type, MatchWeather.NEUTRAL));
        assertEquals("#1b4d8f", setting.batting().shirt());
        assertEquals("#7b1e3a", setting.fielding().shirt());
    }

    @Test
    void theRopeIsNeverNearerThanAScriptCanBeMadeFor() {
        Occasion small = new Occasion(new MomentGround(30), null, null, false, Stakes.NONE);
        assertEquals(MomentBall.MIN_BOUNDARY_M, small.boundaryM());
        MatchType type = MatchType.TWENTY_OVER;
        assertEquals(MomentBall.MIN_BOUNDARY_M,
                small.setting(match(type, MatchWeather.NEUTRAL, innings(you, type))).ground().boundaryM());
        assertEquals(71, league(BLUE, MAROON, false).boundaryM());
    }

    @Test
    void anOccasionNeedsAGroundAndItsStakes() {
        assertThrows(NullPointerException.class, () -> new Occasion(null, null, null, false, Stakes.NONE));
        assertThrows(NullPointerException.class,
                () -> new Occasion(new MomentGround(68), null, null, false, null));
        assertThrows(NullPointerException.class, () -> new Occasion.Colours(null, "#ffffff"));
        assertThrows(NullPointerException.class, () -> new Occasion.Colours("#ffffff", null));
    }

    @Test
    void aSidesShirtSponsorIsOnWhateverItWears() {
        Brand brewery = new Brand("Quillgate Brewery", "#1d1d1b", "#e5b13a");
        Brand cider = new Brand("Amberholt Cider", "#f2c400", "#1d1d1b");
        Occasion.Colours blue = new Occasion.Colours(BLUE.colour(), BLUE.trim(), brewery);
        Occasion.Colours navy = new Occasion.Colours(NAVY.colour(), NAVY.trim(), cider);
        for (MatchType type : List.of(MatchType.TWENTY_OVER, MatchType.FOUR_DAY)) {
            // Navy changes its shirt beside blue in a T20, and both are in whites for four days, sponsors and all
            MomentSetting setting = league(blue, navy, false)
                    .setting(match(type, MatchWeather.NEUTRAL, innings(you, type)));
            assertEquals(brewery, setting.batting().sponsor(), type.name());
            assertEquals(cider, setting.fielding().sponsor(), type.name());
        }
        assertNull(league(BLUE, NAVY, false).setting(match(MatchType.TWENTY_OVER, MatchWeather.NEUTRAL,
                innings(you, MatchType.TWENTY_OVER))).batting().sponsor());
    }

    @Test
    void theSettingIsWrittenInTheContractsShape() {
        MatchType type = MatchType.TWENTY_OVER;
        MomentSetting setting = league(BLUE, MAROON, true)
                .setting(match(type, MatchWeather.NEUTRAL, innings(you, type)));
        JsonNode json = JsonMapper.builder().build().valueToTree(setting);
        assertEquals(List.of("ground", "batting", "fielding", "ball"), List.copyOf(json.propertyNames()));
        JsonNode ground = json.get("ground");
        assertEquals(List.of("boundaryM", "stands", "floodlights", "crowd", "sky", "light", "boards", "boundary"),
                List.copyOf(ground.propertyNames()));
        assertEquals(List.of("name", "fromDeg", "toDeg", "rows", "state", "fill"),
                List.copyOf(ground.get("stands").get(0).propertyNames()));
        assertEquals("OPEN", ground.get("stands").get(0).get("state").asString());
        assertEquals("ON", ground.get("floodlights").asString());
        assertEquals(List.of("home", "away", "homeShare"), List.copyOf(ground.get("crowd").propertyNames()));
        assertEquals("CLOUDY", ground.get("sky").asString());
        assertEquals("EVENING", ground.get("light").asString());
        assertEquals(List.of("shirt", "trousers", "cap", "sponsor"), List.copyOf(json.get("batting").propertyNames()));
        assertEquals("#1b4d8f", json.get("batting").get("shirt").asString());
    }
}
