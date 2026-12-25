package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.engine.mind.UserCaptain;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ForfeitureRuleTest {

    private static final Team US = Teams.numbered("Us", 1, "Us");
    private static final Team THEM = Teams.numbered("Them", 2, "Them");

    private static Innings innings(Team batting, Team bowling, int runs) {
        return InningsFixtures.innings(batting, bowling, MatchType.TEST).runs(runs).wickets(10).overs(100).build();
    }

    /**
     * @return a Test in which we lead on first innings, with so many overs of it lost to rain
     */
    private static Match leading(int lead, int lost) {
        return new Match(1, ImmutableList.of(innings(US, THEM, 200 + lead), innings(THEM, US, 200)), US, THEM,
                MatchType.TEST, null, MatchWeather.NEUTRAL.withStoppages(
                        lost == 0 ? List.of() : List.of(new Stoppage(Stoppage.Cause.RAIN, 100, lost))));
    }

    @Test
    void aSideWithAWinningLeadAndLittleTimeForfeits() {
        // Forty-odd overs are left, in which 200 is out of reach
        Match match = leading(199, 205);
        assertTrue(ForfeitureRule.shouldForfeit(match, US));
        assertTrue(new RulebookCaptain().forfeits(match, US));
        assertFalse(new UserCaptain(new RulebookCaptain()).forfeits(match, US), "the user decides for their own side");
    }

    @Test
    void aSideWithTimeToBatDoes() {
        assertFalse(ForfeitureRule.shouldForfeit(leading(140, 0), US));
    }

    @Test
    void aSideWithTooSmallALeadBats() {
        assertFalse(ForfeitureRule.shouldForfeit(leading(20, 190), US));
        assertFalse(ForfeitureRule.shouldForfeit(leading(-20, 190), US));
    }

    @Test
    void aSideThatCanEnforceTheFollowOnDoesThatOrBats() {
        Match match = leading(279, 190);
        assertTrue(match.isFollowOnAvailable());
        assertTrue(new RulebookCaptain().followOn(match).enforce(), "there's no time to bat again");
        assertFalse(ForfeitureRule.shouldForfeit(match, US));
        assertFalse(new RulebookCaptain().forfeits(leading(500, 0), US), "nor if it chose to bat");
    }

    @Test
    void aFirstInningsIsNeverForfeited() {
        Match match = new Match(1, ImmutableList.of(innings(THEM, US, 300)), US, THEM, MatchType.TEST);
        assertTrue(match.canForfeit(US));
        assertFalse(ForfeitureRule.shouldForfeit(match, US));
    }

    @Test
    void anEveningUnderTheLightsMakesALittleLessOfALeadEnough() {
        // The change of innings takes play into the last day at twilight, with thirty-odd overs left
        Match byDay = leading(135, 210);
        assertFalse(ForfeitureRule.shouldForfeit(byDay, US), "the overs left: " + byDay.maxOversForNextInnings());
        assertTrue(ForfeitureRule.shouldForfeit(byDay.withDayNight(true), US));
        assertFalse(ForfeitureRule.shouldForfeit(leading(40, 210).withDayNight(true), US), "but not too little of one");
    }
}
