package org.merrihurst.subtletungsten.model;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.pitch.RollerEffect;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * When the side batting may have the pitch rolled. A Test has days of 90 overs.
 */
class MatchRollerTest {

    private final Team a = Teams.numbered("A", 1, "A");
    private final Team b = Teams.numbered("B", 2, "B");

    private Match match(MatchType type, List<Stoppage> stoppages, Innings... inningses) {
        return new Match(1, ImmutableList.copyOf(inningses), a, b, type, null,
                MatchWeather.NEUTRAL.withStoppages(stoppages));
    }

    private Match match(Innings... inningses) {
        return match(MatchType.TEST, List.of(), inningses);
    }

    private Innings going(int overs) {
        return InningsFixtures.innings(a, b, MatchType.TEST).overs(overs).inProgress().build().offerRollers();
    }

    private Innings allOut(int overs) {
        return InningsFixtures.innings(b, a, MatchType.TEST).runs(200).wickets(10).overs(overs).build();
    }

    private Innings notStarted() {
        return new Innings(b, a, _ -> false, MatchType.TEST).offerRollers();
    }

    @Test
    void thePitchIsRolledBeforeEveryInningsButTheFirst() {
        assertFalse(match().isRollerOnOffer(), "before the match");
        assertFalse(match(notStarted()).isRollerOnOffer());
        assertTrue(match(allOut(50), notStarted()).isRollerOnOffer());
        assertFalse(match(allOut(50)).isRollerOnOffer(), "the innings is over");
    }

    @Test
    void thePitchIsRolledBeforeEachLaterDaysPlay() {
        assertFalse(match(going(89)).isRollerOnOffer());
        assertTrue(match(going(90)).isRollerOnOffer());
        assertFalse(match(going(91)).isRollerOnOffer());
        int rest = 90 - 50 - Match.CHANGEOVER_OVERS;
        assertTrue(match(allOut(50), going(rest)).isRollerOnOffer());
        assertFalse(match(allOut(50), going(rest + 1)).isRollerOnOffer());
        assertFalse(match(going(450)).isRollerOnOffer(), "the match is over");
    }

    @Test
    void aDayThatRainEndedEarlyIsFollowedByAnother() {
        assertTrue(match(MatchType.TEST, List.of(new Stoppage(Stoppage.Cause.RAIN, 70, 20)), going(70))
                .isRollerOnOffer());
        assertFalse(match(MatchType.TEST, List.of(new Stoppage(Stoppage.Cause.RAIN, 70, 10)), going(70))
                .isRollerOnOffer(), "play goes on that day");
        assertTrue(match(MatchType.TEST, List.of(new Stoppage(Stoppage.Cause.RAIN, 90, 30)), going(90))
                .isRollerOnOffer(), "a day that starts late");
    }

    @Test
    void aChoiceStaysOnOfferUntilTheOverBegins() {
        Match match = match(going(90));
        match.getLatestInnings().roll(Roller.HEAVY, 90);
        assertTrue(match.isRollerOnOffer());
        match.getLatestInnings().setPartOver(new PartOver(b.players().getLast(), ImmutableList.of(),
                a.players().get(0), a.players().get(1)));
        assertFalse(match.isRollerOnOffer());
    }

    @Test
    void onlyMatchesWithDaysAndInningsThatOfferItAreRolled() {
        assertFalse(match(InningsFixtures.innings(a, b, MatchType.TEST).overs(90).inProgress().build())
                .isRollerOnOffer(), "from before there were rollers");
        Innings limited = new Innings(b, a, _ -> false, MatchType.FIFTY_OVER).offerRollers();
        assertFalse(match(MatchType.FIFTY_OVER, List.of(),
                InningsFixtures.innings(b, a, MatchType.FIFTY_OVER).overs(50).build(), limited).isRollerOnOffer());
    }

    @Test
    void aRollerChangesHowThePitchPlays() {
        Match match = match(allOut(100), allOut(100), notStarted());
        PitchAttributes unrolled = match.pitch();
        PitchSpot spot = new PitchSpot(6, 0);
        assertSame(RollerEffect.NONE, match.rolled());
        assertEquals(unrolled, match.unrolledPitch());

        match.getLatestInnings().roll(Roller.HEAVY, match.oversElapsed());

        assertEquals(1, match.rolled().flattening());
        assertTrue(match.pitch().unevenBounce() < unrolled.unevenBounce());
        assertTrue(match.pitchAt(End.A, spot).unevenBounce() < unrolled.unevenBounce());
        assertEquals(unrolled, match.unrolledPitch());
    }
}
