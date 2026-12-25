package org.merrihurst.subtletungsten.engine.ball;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PlayingLight;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PinkBallTest {

    private static BowlingAttributes bowler(BowlingStyle style) {
        return Players.named("Bowler").bowling(70, BowlingArm.RIGHT, style).build().bowlingAttributes();
    }

    @Test
    void anOrdinaryMatchsBallIsWorthNothing() {
        for (BowlingStyle style : BowlingStyle.values()) {
            for (int age = 0; age < 100; age += 10) {
                assertEquals(0, PinkBall.rating(bowler(style), age, PlayingLight.ORDINARY));
                assertEquals(0, PinkBall.lightRating(bowler(style), age, PlayingLight.ORDINARY));
            }
        }
    }

    @Test
    void itHelpsTheSeamersMostAtTwilightAndWhenNew() {
        BowlingAttributes seamer = bowler(BowlingStyle.FAST_MEDIUM);
        assertEquals(0, PinkBall.rating(seamer, 20, PlayingLight.AFTERNOON), 1e-9);
        double dark = PinkBall.rating(seamer, 20, PlayingLight.FLOODLIT);
        double twilight = PinkBall.rating(seamer, 20, PlayingLight.TWILIGHT);
        assertTrue(dark > 0);
        assertTrue(twilight > dark);
        assertTrue(PinkBall.rating(seamer, 0, PlayingLight.TWILIGHT) > twilight);
    }

    @Test
    void itHardlyReversesAndTheCaptainKnowsBetterThanToBlameTheBowler() {
        BowlingAttributes quick = bowler(BowlingStyle.FAST);
        double lost = PinkBall.rating(quick, 70, PlayingLight.AFTERNOON);
        assertTrue(lost < 0);
        assertTrue(lost + AttributeBasedBallCalculator.reverseSwingRating(BowlingStyle.FAST, 70) > 0, "a little stays");
        assertEquals(0, PinkBall.lightRating(quick, 70, PlayingLight.AFTERNOON), 1e-9);
    }

    @Test
    void itTurnsALittleLess() {
        for (PlayingLight light : PlayingLight.values()) {
            double rating = PinkBall.rating(bowler(BowlingStyle.FINGER_SPIN), 40, light);
            assertEquals(light.pinkBall(), rating < 0);
        }
    }

    @Test
    void theUserIsToldWhatTheLightIsDoing() {
        Match day = new Match(1, ImmutableList.of(), Teams.numbered("A", 1, "A"), Teams.numbered("B", 2, "B"),
                MatchType.TEST);
        assertEquals("", LightCondition.of(day));
        Match match = day.withDayNight(true);
        assertTrue(LightCondition.of(match).contains("50 overs away"), LightCondition.of(match));
        assertTrue(LightCondition.of(after(match, 49)).contains("1 over away"));
        assertTrue(LightCondition.of(after(match, 55)).contains("twilight"));
        assertTrue(LightCondition.of(after(match, 80)).contains("floodlights"));
    }

    private static Match after(Match match, int overs) {
        return match.withInnings(InningsFixtures.innings(match.playerTeam(), match.opposingTeam(), match.type())
                .runs(100).wickets(2).overs(overs).inProgress().build());
    }

    @Test
    void anOldPinkBallIsNotSaidToReverse() {
        assertEquals("Reversing", BallCondition.of(MatchType.TEST, 70, 0, 70, false).name());
        BallCondition pink = BallCondition.of(MatchType.TEST, 70, 0, 70, true);
        assertFalse(pink.name().contains("Revers"));
        assertEquals(BallCondition.of(MatchType.TEST, 5, 0, 5), BallCondition.of(MatchType.TEST, 5, 0, 5, true));
    }
}
