package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.merrihurst.subtletungsten.model.MatchType.*;
import static org.merrihurst.subtletungsten.model.players.BattingAggression.*;
import static org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures.innings;

class SituationalBattingApproachChooserTest {

    private final SituationalBattingApproachChooser chooser = new SituationalBattingApproachChooser();
    private final Team batting = team("Bat", 1);
    private final Team bowling = team("Bowl", 2);

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name, (i, b) -> b.keeper(i == 1));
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
    void aSuperOverHasNoTailToProtect() {
        Innings first = new Innings(bowling, batting, _ -> false, SUPER_OVER).limitedTo(3, List.of());
        assertEquals(ATTACK, chooser.choose(first));
        Innings easy = new Innings(bowling, batting, _ -> false, SUPER_OVER).limitedTo(3, List.of());
        easy.setRunsToWin(2);
        assertEquals(NEUTRAL, chooser.choose(easy), "two to win, two wickets to lose");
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
        assertEquals(DEFEND, chooser.choose(chasing(TEST, 500, 90, 100, 2, 30)), "6.7 an over needed");
        assertEquals(DEFEND, chooser.choose(chasing(TEST, 250, 70, 100, 6, 30)), "too few wickets to go for 3.75");
        assertEquals(DEFEND, chooser.choose(chasing(TEST, 270, 90, 120, 8, 40)), "the tail needing 3 an over");
    }

    @Test
    void aFourDaySideWithWicketsInHandGoesForAGettableTarget() {
        assertEquals(ATTACK, chooser.choose(chasing(FOUR_DAY, 230, 78, 98, 1, 48)), "98/1 needing 132 off 30");
        assertEquals(ATTACK, chooser.choose(chasing(FOUR_DAY, 230, 75, 98, 1, 48)), "98/1 needing 132 off 27");
        assertEquals(ATTACK, chooser.choose(chasing(FOUR_DAY, 230, 75, 98, 2, 48)), "8 wickets in hand");
    }

    @Test
    void aFourDaySideBlocksForTheDrawWithTooFewWicketsOrTooFewOvers() {
        assertEquals(DEFEND, chooser.choose(chasing(FOUR_DAY, 230, 75, 98, 5, 48)), "only 5 wickets to go for 4.9");
        assertEquals(DEFEND, chooser.choose(chasing(FOUR_DAY, 230, 75, 98, 6, 48)), "only 4 wickets to go for 4.9");
        assertEquals(DEFEND, chooser.choose(chasing(FOUR_DAY, 230, 68, 98, 1, 48)), "6.6 an over is too many");
        assertEquals(DEFEND, chooser.choose(chasing(FOUR_DAY, 300, 78, 98, 0, 48)), "6.7 an over, even with 10");
    }

    @Test
    void eightWicketsInHandGoForUpToTwiceTheNormalRate() {
        assertEquals(ATTACK, chooser.choose(chasing(FOUR_DAY, 277, 78, 98, 2, 48)), "179 off 30");
        assertEquals(DEFEND, chooser.choose(chasing(FOUR_DAY, 279, 78, 98, 2, 48)), "181 off 30");
    }

    @Test
    void aChaseReachesFurtherWithEachWicketInHand() {
        assertEquals(SituationalBattingApproachChooser.OUT_OF_REACH, SituationalBattingApproachChooser.reach(3));
        assertEquals(SituationalBattingApproachChooser.OUT_OF_REACH,
                SituationalBattingApproachChooser.reach(SituationalBattingApproachChooser.WICKETS_TO_CHASE));
        assertTrue(SituationalBattingApproachChooser.reach(6) > SituationalBattingApproachChooser.reach(5));
        assertTrue(SituationalBattingApproachChooser.reach(7) > SituationalBattingApproachChooser.reach(6));
        assertEquals(SituationalBattingApproachChooser.FULL_REACH,
                SituationalBattingApproachChooser.reach(SituationalBattingApproachChooser.WICKETS_FOR_FULL_REACH));
        assertEquals(SituationalBattingApproachChooser.FULL_REACH, SituationalBattingApproachChooser.reach(10));
    }

    @Test
    void aMultiDaySideWithoutTheTimeToWinBatsItOut() {
        int bowlOut = SituationalBattingApproachChooser.OVERS_TO_BOWL_A_SIDE_OUT;
        Innings third = at(TEST, 100, 3, 30);
        third.setMaxOvers(30 + bowlOut + 50);
        assertEquals(NEUTRAL, chooser.choose(third, 0), "level, with time to bowl the other side out");
        assertEquals(NEUTRAL, chooser.choose(third, -149), "just time to make up 149 at 3 an over");
        assertEquals(DEFEND, chooser.choose(third, -151), "too far behind to get ahead in time");

        third.setMaxOvers(30 + bowlOut - 1);
        assertEquals(DEFEND, chooser.choose(third, 100), "ahead, but with no time to bowl the other side out");
        Innings fourDay = at(FOUR_DAY, 100, 3, 30);
        fourDay.setMaxOvers(30 + bowlOut - 1);
        assertEquals(DEFEND, chooser.choose(fourDay, 100));
    }

    @Test
    void anInningsOnItsOwnAlwaysHasTheTimeToWin() {
        assertEquals(NEUTRAL, chooser.choose(at(TEST, 100, 3, 30), -1000));
    }

    @Test
    void aTestChaseWithNoTimeLimitIsNeverBehind() {
        Innings innings = at(TEST, 100, 2, 30);
        innings.setRunsToWin(500);
        assertEquals(NEUTRAL, chooser.choose(innings));
    }

    @Test
    void everyBatterIsToldHowToPlayByTheLead() {
        Innings innings = at(TEST, 100, 3, 30);
        innings.setMaxOvers(100);
        chooser.applyTo(innings, -300);
        batting.players().forEach(batter -> assertEquals(DEFEND, innings.getAggression(batter), batter.name()));
    }

    @Test
    void everyBatterIsToldHowToPlay() {
        Innings innings = at(TWENTY_OVER, 140, 2, 17);
        chooser.applyTo(innings);
        batting.players().forEach(batter -> assertEquals(ATTACK, innings.getAggression(batter), batter.name()));
    }
}
