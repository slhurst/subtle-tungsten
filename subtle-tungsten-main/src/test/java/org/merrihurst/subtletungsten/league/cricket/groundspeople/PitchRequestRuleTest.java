package org.merrihurst.subtletungsten.league.cricket.groundspeople;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.pitch.PitchRequest;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.List;
import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PitchRequestRuleTest {

    private static int names;

    private static Player bowler(BowlingStyle style, int rating) {
        return new Player("Bowler " + names++, new BattingAttributes(20),
                new BowlingAttributes(rating, BowlingArm.RIGHT, style));
    }

    private static List<Player> squad(int seam, int spin) {
        return List.of(bowler(BowlingStyle.FAST, seam), bowler(BowlingStyle.MEDIUM, seam),
                bowler(BowlingStyle.FINGER_SPIN, spin), bowler(BowlingStyle.WRIST_SPIN, spin));
    }

    private static final OptionalDouble HALF_FULL = OptionalDouble.of(0.5);

    @Test
    void aClubWithTheBetterSpinnersAsksForADustbowl() {
        assertEquals(PitchRequest.of(PitchType.DUSTBOWL), PitchRequestRule.request(CricketFormats.FOUR_DAY,
                squad(60, 75), squad(60, 60), HALF_FULL, false));
    }

    @Test
    void aClubWithTheBetterSeamersAsksForAGreenSeamer() {
        assertEquals(PitchRequest.of(PitchType.GREEN_SEAMER), PitchRequestRule.request(CricketFormats.ONE_DAY,
                squad(75, 60), squad(60, 60), HALF_FULL, false));
        // Whichever edge is the bigger
        assertEquals(PitchRequest.of(PitchType.GREEN_SEAMER), PitchRequestRule.request(CricketFormats.ONE_DAY,
                squad(80, 70), squad(60, 60), HALF_FULL, false));
    }

    @Test
    void aT20WithSeatsToSellGetsARoad() {
        assertEquals(PitchRequest.of(PitchType.ROAD), PitchRequestRule.request(CricketFormats.T20,
                squad(60, 60), squad(60, 60), HALF_FULL, false));
        assertEquals(PitchRequest.of(PitchType.ROAD), PitchRequestRule.request(CricketFormats.T20,
                squad(60, 60), squad(60, 60), OptionalDouble.empty(), false));
        assertEquals(PitchRequest.AS_IT_COMES, PitchRequestRule.request(CricketFormats.T20,
                squad(60, 60), squad(60, 60), OptionalDouble.of(0.95), false));
    }

    @Test
    void aClubMarkedDownThisSeasonAsksForNothingExtreme() {
        assertEquals(PitchRequest.AS_IT_COMES, PitchRequestRule.request(CricketFormats.FOUR_DAY,
                squad(60, 75), squad(60, 60), HALF_FULL, true));
        assertEquals(PitchRequest.of(PitchType.ROAD), PitchRequestRule.request(CricketFormats.T20,
                squad(75, 60), squad(60, 60), HALF_FULL, true));
    }

    @Test
    void evenlyMatchedSidesTakeThePitchAsItComes() {
        assertEquals(PitchRequest.AS_IT_COMES, PitchRequestRule.request(CricketFormats.FOUR_DAY,
                squad(65, 62), squad(60, 60), HALF_FULL, false));
    }

    @Test
    void aSquadWithoutSpinnersHasNoSpinToSpeakOf() {
        assertEquals(0, PitchRequestRule.strength(List.of(bowler(BowlingStyle.FAST, 70)), true));
        assertEquals(35, PitchRequestRule.strength(List.of(bowler(BowlingStyle.FAST, 70)), false));
    }
}
