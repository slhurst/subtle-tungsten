package org.merrihurst.subtletungsten.engine.moment;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Look;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Track;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.merrihurst.subtletungsten.engine.moment.MomentDirectorTest.QUICK;

class LooksTest {

    @Test
    void aSideOfPlayersDoesntAllLookAlike() {
        List<Look> looks = IntStream.range(0, 500).mapToObj(i -> Looks.of("Player " + i)).toList();
        for (Look look : looks) {
            assertTrue(Math.abs(look.height() - 1) <= Looks.HEIGHT_SPREAD, "height " + look.height());
            assertTrue(look.skin().matches("#[0-9a-f]{6}") && look.hair().matches("#[0-9a-f]{6}"));
        }
        assertEquals(1, looks.stream().mapToDouble(Look::height).average().orElseThrow(), 0.004);
        Map<String, Long> skins = looks.stream().collect(Collectors.groupingBy(Look::skin, Collectors.counting()));
        assertEquals(7, skins.size());
        assertTrue(skins.values().stream().allMatch(many -> many > 35), "each tone is as likely: " + skins);
        assertTrue(looks.stream().map(Look::hair).distinct().count() > 5);
    }

    @Test
    void aPlayerLooksTheSameInEveryMomentWhateverTheyDo() {
        MomentScript bowled = MomentDirectorTest.script(MomentDirectorTest.bowled(MomentDirectorTest.CHANNEL),
                QUICK);
        MomentScript six = MomentDirectorTest.script(MomentDirectorTest.six(), MomentDirectorTest.SPINNER);
        assertEquals(Looks.of("Right"), bowled.cast().looks().get("striker"));
        assertEquals(Looks.of("Quick"), bowled.cast().looks().get("bowler"));
        assertEquals(bowled.cast().looks().get("striker"), six.cast().looks().get("striker"));
        assertEquals(bowled.cast().looks().get("umpire"), six.cast().looks().get("umpire"), "the match is the same");
        // Everyone with a track but the ball has a look, in the same order
        assertEquals(bowled.tracks().stream().map(Track::actor).skip(1).toList(),
                List.copyOf(bowled.cast().looks().keySet()));
    }

    @Test
    void howHighABowlerLetsTheBallGoFollowsFromHowTallTheyAre() {
        BowlingAttributes bowling = QUICK.bowlingAttributes();
        for (int i = 0; i < 50; i++) {
            String name = "Bowler " + i;
            double arm = Math.toRadians(BowlingAction.look(bowling, name).armDeg());
            double usual = 1.95 - 0.56 * (1 - Math.cos(arm));
            assertEquals(usual * Looks.of(name).height(),
                    BowlingAction.of(bowling, Angle.OVER_THE_WICKET, name, Category.MEN).heightM(), 1e-9);
        }
    }
}
