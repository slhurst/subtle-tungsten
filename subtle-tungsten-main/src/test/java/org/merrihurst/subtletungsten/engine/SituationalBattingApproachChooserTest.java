package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.merrihurst.subtletungsten.model.MatchType.*;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.*;
import static org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures.innings;

class SituationalBattingApproachChooserTest {

    private final SituationalBattingApproachChooser chooser = new SituationalBattingApproachChooser();
    private final Team batting = team("Bat", 1);
    private final Team bowling = team("Bowl", 2);

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50), i == 1));
        }
        return new Team(players.build(), name, id);
    }

    /** An innings in progress at {@code runs}/{@code wickets} after {@code overs} overs. */
    private Innings at(MatchType type, int runs, int wickets, int overs) {
        return innings(batting, bowling, type).runs(runs).wickets(wickets).overs(overs).inProgress().build();
    }

    /** A chase of {@code target} with {@code maxOvers} to get them in, at {@code runs}/{@code wickets} after {@code overs}. */
    private Innings chasing(MatchType type, int target, int maxOvers, int runs, int wickets, int overs) {
        Innings innings = at(type, runs, wickets, overs);
        innings.setRunsToWin(target);
        innings.setMaxOvers(maxOvers);
        return innings;
    }

    @Test
    void limitedOversSidesPlayNormallyThroughTheMiddleOvers() {
        assertEquals(NEUTRAL, chooser.choose(at(FIFTY_OVER, 100, 2, 20)));
        assertEquals(NEUTRAL, chooser.choose(at(TWENTY_OVER, 50, 0, 6)), "just after the powerplay");
    }

    @Test
    void t20OpenersAttackThePowerplayUntilTheyArePartedAndFiftyOverOpenersPlayNormally() {
        assertEquals(ATTACK, chooser.choose(at(TWENTY_OVER, 0, 0, 0)), "the first ball");
        assertEquals(ATTACK, chooser.choose(at(TWENTY_OVER, 45, 0, 5)), "the last over of the powerplay");
        assertEquals(NEUTRAL, chooser.choose(at(TWENTY_OVER, 20, 1, 3)), "a wicket down");
        assertEquals(NEUTRAL, chooser.choose(at(FIFTY_OVER, 0, 0, 0)), "a 50-over innings is too long to risk it");
    }

    @Test
    void limitedOversSidesAttackInTheDeathOvers() {
        assertEquals(NEUTRAL, chooser.choose(at(FIFTY_OVER, 250, 4, 39)));
        assertEquals(ATTACK, chooser.choose(at(FIFTY_OVER, 250, 4, 40)), "the last 10 of 50");
        assertEquals(ATTACK, chooser.choose(at(TWENTY_OVER, 140, 9, 16)), "the last 4 of 20, even with the tail in");
    }

    @Test
    void limitedOversSidesProtectTheTailUntilTheDeath() {
        assertEquals(NEUTRAL, chooser.choose(at(FIFTY_OVER, 150, 6, 25)));
        assertEquals(DEFEND, chooser.choose(at(FIFTY_OVER, 150, 7, 25)), "three wickets left");
    }

    @Test
    void chasingSidesAttackWhenFallingBehindTheRate() {
        assertEquals(ATTACK, chooser.choose(chasing(FIFTY_OVER, 300, 50, 100, 2, 30)), "10 an over needed");
        assertEquals(ATTACK, chooser.choose(chasing(TWENTY_OVER, 200, 20, 40, 1, 8)), "13.3 an over needed");
        assertEquals(NEUTRAL, chooser.choose(chasing(FIFTY_OVER, 250, 50, 100, 2, 25)), "6 an over needed");
    }

    @Test
    void aLimitedOversChaseHasTimeToCatchUpBeforeItAttacks() {
        assertEquals(NEUTRAL, chooser.choose(chasing(TWENTY_OVER, 180, 20, 40, 1, 8)), "11.7 an over needed");
        assertEquals(ATTACK, chooser.choose(chasing(TEST, 250, 70, 100, 2, 30)), "3.75 an over needed in a Test");
    }

    @Test
    void chasingSidesComfortablyAheadDontHurry() {
        assertEquals(NEUTRAL, chooser.choose(chasing(FIFTY_OVER, 200, 50, 190, 2, 45)), "even in the death overs");
        assertEquals(DEFEND, chooser.choose(chasing(FIFTY_OVER, 200, 50, 150, 7, 30)), "with only the tail left");
    }

    @Test
    void testSidesPlayNormallyUnlessChasing() {
        assertEquals(NEUTRAL, chooser.choose(at(TEST, 300, 2, 150)));
        assertEquals(NEUTRAL, chooser.choose(at(TEST, 200, 9, 80)), "the last pair");
    }

    @Test
    void testSidesGoForATargetWithinReach() {
        assertEquals(ATTACK, chooser.choose(chasing(TEST, 250, 70, 100, 2, 30)), "3.75 an over needed");
        assertEquals(NEUTRAL, chooser.choose(chasing(TEST, 200, 90, 100, 2, 30)), "1.7 an over needed");
        assertEquals(NEUTRAL, chooser.choose(chasing(TEST, 200, 90, 120, 8, 40)), "the tail needs only 1.6 an over");
    }

    @Test
    void testSidesBatOutForADraw() {
        assertEquals(DEFEND, chooser.choose(chasing(TEST, 400, 90, 100, 2, 30)), "5 an over needed");
        assertEquals(DEFEND, chooser.choose(chasing(TEST, 250, 70, 100, 6, 30)), "too few wickets to go for 3.75");
        assertEquals(DEFEND, chooser.choose(chasing(TEST, 270, 90, 120, 8, 40)), "the tail needing 3 an over");
    }

    @Test
    void aTestChaseWithNoTimeLimitIsNeverBehind() {
        Innings innings = at(TEST, 100, 2, 30);
        innings.setRunsToWin(500);
        assertEquals(NEUTRAL, chooser.choose(innings));
    }

    @Test
    void everyBatterIsToldHowToPlay() {
        Innings innings = at(TWENTY_OVER, 140, 2, 17);
        chooser.applyTo(innings);
        batting.players().forEach(batter -> assertEquals(ATTACK, innings.getAggression(batter), batter.name()));
    }
}
