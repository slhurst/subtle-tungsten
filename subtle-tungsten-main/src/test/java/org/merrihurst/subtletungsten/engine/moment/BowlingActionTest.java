package org.merrihurst.subtletungsten.engine.moment;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.BowlerAction;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.BowlerStyle;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BowlingActionTest {

    private static final BowlingAttributes FAST = new BowlingAttributes(60, BowlingArm.RIGHT, BowlingStyle.FAST);
    private static final BowlingAttributes FINGER =
            new BowlingAttributes(60, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN);
    private static final BowlingAttributes WRIST = new BowlingAttributes(60, BowlingArm.RIGHT, BowlingStyle.WRIST_SPIN);

    private static List<BowlerAction> looks(BowlingAttributes bowling) {
        return IntStream.range(0, 200).mapToObj(i -> BowlingAction.look(bowling, "Bowler " + i)).toList();
    }

    @Test
    void aBowlerAlwaysBowlsAlike() {
        assertEquals(BowlingAction.look(FAST, "Jones"), BowlingAction.look(FAST, "Jones"));
        assertNotEquals(BowlingAction.look(FAST, "Jones"), BowlingAction.look(FAST, "Smith"));
    }

    @Test
    void mostArmsAreHighButSomeAreWellRound() {
        List<BowlerAction> looks = looks(FAST);
        long high = looks.stream().filter(look -> look.armDeg() < 15).count();
        long round = looks.stream().filter(look -> look.armDeg() > 30).count();
        assertTrue(high > looks.size() / 2, high + " high");
        assertTrue(round > 0 && round < looks.size() / 5, round + " round");
    }

    @Test
    void aWristSpinnerIsMoreChestOnThanAFingerSpinner() {
        double finger = looks(FINGER).stream().mapToDouble(BowlerAction::openness).average().orElseThrow();
        double wrist = looks(WRIST).stream().mapToDouble(BowlerAction::openness).average().orElseThrow();
        assertTrue(wrist > finger + 0.3, wrist + " against " + finger);
        assertEquals(BowlerStyle.WRIST_SPIN, BowlingAction.look(WRIST, "Jones").style());
    }

    @Test
    void anArmWellRoundLetsGoLowerAndWider() {
        List<String> names = IntStream.range(0, 200).mapToObj(i -> "Bowler " + i).toList();
        String high = names.stream().filter(name -> BowlingAction.look(FAST, name).armDeg() < 3).findFirst()
                .orElseThrow();
        String round = names.stream().filter(name -> BowlingAction.look(FAST, name).armDeg() > 30).findFirst()
                .orElseThrow();
        BowlingAction upright = BowlingAction.of(FAST, Angle.OVER_THE_WICKET, high, Category.MEN);
        BowlingAction slung = BowlingAction.of(FAST, Angle.OVER_THE_WICKET, round, Category.MEN);
        assertTrue(slung.heightM() < upright.heightM() - 0.05);
        // A right-armer over the wicket has the arm on -x of the body
        assertTrue(slung.handX() < upright.handX() - 0.2);
        assertEquals(upright.bodyX(), slung.bodyX());
    }

    @Test
    void theQuickerTheBowlerTheHigherTheyLetGo() {
        BowlingAttributes medium = new BowlingAttributes(60, BowlingArm.RIGHT, BowlingStyle.MEDIUM);
        // A bowler whose arm is upright at each pace, so that only the pace tells their releases apart
        String name = IntStream.range(0, 200).mapToObj(i -> "Bowler " + i)
                .filter(n -> BowlingAction.look(FAST, n).armDeg() < 3 && BowlingAction.look(medium, n).armDeg() < 3
                        && BowlingAction.look(FINGER, n).armDeg() < 3)
                .findFirst().orElseThrow();
        double fast = BowlingAction.of(FAST, Angle.OVER_THE_WICKET, name, Category.MEN).heightM();
        double steady = BowlingAction.of(medium, Angle.OVER_THE_WICKET, name, Category.MEN).heightM();
        double spun = BowlingAction.of(FINGER, Angle.OVER_THE_WICKET, name, Category.MEN).heightM();
        assertTrue(fast > steady && steady > spun, fast + ", " + steady + ", " + spun);
    }

    @Test
    void aWomanLetsGoLowerAsHerFigureIsSmaller() {
        assertTrue(BowlingAction.of(FAST, Angle.OVER_THE_WICKET, "Jones", Category.WOMEN).heightM()
                < BowlingAction.of(FAST, Angle.OVER_THE_WICKET, "Jones", Category.MEN).heightM());
    }
}
