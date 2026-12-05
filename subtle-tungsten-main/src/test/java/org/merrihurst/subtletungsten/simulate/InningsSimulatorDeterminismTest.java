package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;
import static org.merrihurst.subtletungsten.model.players.BattingHand.LEFT;
import static org.merrihurst.subtletungsten.model.players.BattingHand.RIGHT;
import static org.merrihurst.subtletungsten.model.players.BowlingStyle.*;

/**
 * The aim is to notice if algorithmic changes affect determinism/results. As long as they're sensible cricket numbers it's OK to just update the assertions
 */
@SpringBootTest
class InningsSimulatorDeterminismTest {
    // Declared before the teams that use them. Batting hands and bowling arms share the names LEFT and RIGHT
    private static final BowlingArm LEFT_ARM = BowlingArm.LEFT;
    private static final BowlingArm RIGHT_ARM = BowlingArm.RIGHT;

    // The teams are fixed here, rather than read from the squads in the database, so editing the squads or their ratings
    // doesn't move the numbers. These are England 2016 and South Africa 2016 as they were when the squads were added.
    // They have no fielding ratings, so everyone fields at the average 70, a little worse than the rated squads the
    // wicket odds were tuned against, so they miss a few more chances and score a little more than those squads.
    static final Team ENGLAND = new Team(List.of(
            player("AN Cook", 95, LEFT, 10, RIGHT_ARM, FINGER_SPIN),
            player("AD Hales", 70, RIGHT, 10, RIGHT_ARM, MEDIUM),
            player("NRD Compton", 80, RIGHT, 5, RIGHT_ARM, FINGER_SPIN),
            player("JE Root", 95, RIGHT, 40, RIGHT_ARM, FINGER_SPIN),
            player("JWA Taylor", 85, RIGHT, 5, RIGHT_ARM, WRIST_SPIN),
            player("BA Stokes", 85, LEFT, 70, RIGHT_ARM, FAST_MEDIUM),
            keeper("JM Bairstow", 85, RIGHT, 2, RIGHT_ARM, MEDIUM),
            player("MM Ali", 75, LEFT, 60, RIGHT_ARM, FINGER_SPIN),
            player("CR Woakes", 60, RIGHT, 70, RIGHT_ARM, FAST_MEDIUM),
            player("SCJ Broad", 45, LEFT, 90, RIGHT_ARM, FAST_MEDIUM),
            player("ST Finn", 10, RIGHT, 85, RIGHT_ARM, FAST)), "England 2016", 1);
    static final Team SOUTH_AFRICA = new Team(List.of(
            player("S van Zyl", 70, LEFT, 50, RIGHT_ARM, MEDIUM),
            player("D Elgar", 85, LEFT, 45, LEFT_ARM, FINGER_SPIN),
            player("HM Amla", 95, RIGHT, 10, RIGHT_ARM, MEDIUM),
            keeper("AB de Villiers", 98, RIGHT, 35, RIGHT_ARM, MEDIUM),
            player("F du Plessis", 80, RIGHT, 35, RIGHT_ARM, WRIST_SPIN),
            player("T Bavuma", 70, RIGHT, 10, RIGHT_ARM, MEDIUM),
            player("JP Duminy", 70, LEFT, 40, RIGHT_ARM, FINGER_SPIN),
            player("KJ Abbott", 40, RIGHT, 10, RIGHT_ARM, FAST_MEDIUM),
            player("DW Steyn", 35, RIGHT, 95, RIGHT_ARM, FAST),
            player("DL Piedt", 10, RIGHT, 75, RIGHT_ARM, FINGER_SPIN),
            player("M Morkel", 10, LEFT, 85, RIGHT_ARM, FAST)), "South Africa 2016", 2);

    private static Player player(String name, int batting, BattingHand hand, int bowling, BowlingArm arm, BowlingStyle style) {
        return new Player(name, new BattingAttributes(batting, hand), new BowlingAttributes(bowling, arm, style), false);
    }

    private static Player keeper(String name, int batting, BattingHand hand, int bowling, BowlingArm arm, BowlingStyle style) {
        return new Player(name, new BattingAttributes(batting, hand), new BowlingAttributes(bowling, arm, style), true);
    }

    @Autowired
    InningsSimulator inningsSimulator;

    @Test
    void test_test() throws ExecutionException, InterruptedException {
        InningsSimulator.InningsSimulatorResultWrapper inningsSimulatorResultWrapper = inningsSimulator.massAnalysis(1000, MatchType.TEST, SOUTH_AFRICA, ENGLAND);
        assertNotNull(inningsSimulatorResultWrapper);
        int[] runs = inningsSimulatorResultWrapper.runs();
        int[] overs = inningsSimulatorResultWrapper.overs();
        assertEquals(342.033, Arrays.stream(runs).average().getAsDouble());
        assertEquals(104.149, Arrays.stream(overs).average().getAsDouble());
        assertEquals(540, Arrays.stream(runs).max().getAsInt());
        assertEquals(172, Arrays.stream(overs).max().getAsInt());
        assertEquals(60, Arrays.stream(runs).min().getAsInt());
        assertEquals(29, Arrays.stream(overs).min().getAsInt());
    }

    @Test
    void test_f50() throws ExecutionException, InterruptedException {
        InningsSimulator.InningsSimulatorResultWrapper inningsSimulatorResultWrapper = inningsSimulator.massAnalysis(1000, MatchType.FIFTY_OVER, SOUTH_AFRICA, ENGLAND);
        assertNotNull(inningsSimulatorResultWrapper);
        int[] runs = inningsSimulatorResultWrapper.runs();
        int[] overs = inningsSimulatorResultWrapper.overs();
        assertEquals(306.872, Arrays.stream(runs).average().getAsDouble());
        assertEquals(47.678, Arrays.stream(overs).average().getAsDouble());
        assertEquals(427, Arrays.stream(runs).max().getAsInt());
        assertEquals(50, Arrays.stream(overs).max().getAsInt());
        assertEquals(41, Arrays.stream(runs).min().getAsInt());
        assertEquals(13, Arrays.stream(overs).min().getAsInt());
    }

    @Test
    void test_t20() throws ExecutionException, InterruptedException {
        InningsSimulator.InningsSimulatorResultWrapper inningsSimulatorResultWrapper = inningsSimulator.massAnalysis(1000, MatchType.TWENTY_OVER, SOUTH_AFRICA, ENGLAND);
        assertNotNull(inningsSimulatorResultWrapper);
        int[] runs = inningsSimulatorResultWrapper.runs();
        int[] overs = inningsSimulatorResultWrapper.overs();
        assertEquals(157.642, Arrays.stream(runs).average().getAsDouble());
        assertEquals(19.457, Arrays.stream(overs).average().getAsDouble());
        assertEquals(241, Arrays.stream(runs).max().getAsInt());
        assertEquals(20, Arrays.stream(overs).max().getAsInt());
        assertEquals(13, Arrays.stream(runs).min().getAsInt());
        assertEquals(7, Arrays.stream(overs).min().getAsInt());
    }

}