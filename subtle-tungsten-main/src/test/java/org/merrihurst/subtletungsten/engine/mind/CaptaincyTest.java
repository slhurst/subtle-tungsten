package org.merrihurst.subtletungsten.engine.mind;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.List;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures.innings;

class CaptaincyTest {

    private final Team batting = Teams.numbered("Bat", 1, "Bat", (i, b) -> b.keeper(i == 1));
    private final Team bowling = Teams.numbered("Bowl", 2, "Bowl", (i, b) -> b.keeper(i == 1));

    private static Player captain(int management, int tactics, int composureGap) {
        return Players.named("Bat3").batting(50).composure(50 + composureGap).captaincy(management, tactics).build();
    }

    private Team captainedBy(Player captain) {
        return batting.withEach(p -> p.equals(captain) ? captain : p).captainedBy(captain);
    }

    @Test
    void aSideWithNoCaptainLiftsNobody() {
        batting.players().forEach(p -> assertEquals(0, Captaincy.lift(batting, p)));
    }

    @Test
    void aGoodManagerLiftsTheRestOfTheSideAndAPoorOneLowersThem() {
        Player other = batting.players().getFirst();
        assertEquals(Captaincy.MANAGEMENT_POINTS, Captaincy.lift(captainedBy(captain(100, 50, 0)), other));
        assertEquals(-Captaincy.MANAGEMENT_POINTS, Captaincy.lift(captainedBy(captain(0, 50, 0)), other));
        assertEquals(0, Captaincy.lift(captainedBy(captain(50, 50, 0)), other));
    }

    @Test
    void aCaptainWhoHandlesPressureCarriesTheJobAndOneWhoDoesntIsWeighedDownByIt() {
        Player steady = captain(100, 50, 10);
        Player nervy = captain(100, 50, -30);
        // Their own management doesn't lift them: only how they carry the job counts
        assertEquals(Captaincy.BURDEN_POINTS / 2, Captaincy.lift(captainedBy(steady), steady));
        assertEquals(-Captaincy.BURDEN_POINTS, Captaincy.lift(captainedBy(nervy), nervy));
        assertEquals(0, Captaincy.lift(captainedBy(captain(100, 50, 0)), captain(100, 50, 0)));
    }

    @Test
    void theBestTacticianNeverMissesACallAndTheWorstMissesAQuarter() {
        assertEquals(0, Captaincy.lapseChance(captain(50, 100, 0), true));
        assertEquals(Captaincy.MOST_LAPSES, Captaincy.lapseChance(captain(50, 0, 0), false));
        assertEquals(Captaincy.MOST_LAPSES / 2, Captaincy.lapseChance(captain(50, 50, 0), false));
    }

    @Test
    void aCriticalMomentRattlesACaptainWhoFeelsPressureAndNotOneWhoThrivesOnIt() {
        double calmly = Captaincy.lapseChance(captain(50, 50, 0), false);
        assertEquals(calmly, Captaincy.lapseChance(captain(50, 50, 0), true));
        assertEquals(0, Captaincy.lapseChance(captain(50, 50, 20), true));
        assertEquals(calmly * 2, Captaincy.lapseChance(captain(50, 50, -20), true));
        assertEquals(calmly, Captaincy.lapseChance(captain(50, 50, -20), false));
    }

    @Test
    void aSideWithNoCaptainNeverMissesACall() {
        for (long situation = 0; situation < 200; situation++) {
            assertFalse(Captaincy.lapses(batting, Captaincy.Call.BOWLER, true, situation));
        }
    }

    @Test
    void aCaptainMissesAsManyCallsAsTheirTacticsSay() {
        Team side = captainedBy(captain(50, 20, 0));
        int missed = 0;
        int calls = 20_000;
        for (long situation = 0; situation < calls; situation++) {
            missed += Captaincy.lapses(side, Captaincy.Call.FIELD, false, situation) ? 1 : 0;
        }
        assertEquals(Captaincy.MOST_LAPSES * 0.8, missed / (double) calls, 0.01);
    }

    @Test
    void theSameCallOnTheSameSituationIsAlwaysMissedOrAlwaysMade() {
        Team side = captainedBy(captain(50, 0, -20));
        Innings innings = innings(side, bowling, MatchType.FIFTY_OVER).runs(80).overs(20).inProgress().build();
        for (Captaincy.Call call : Captaincy.Call.values()) {
            assertEquals(Captaincy.lapses(side, call, innings, null), Captaincy.lapses(side, call, innings, null));
        }
    }

    @Test
    void aCollapseIsCritical() {
        assertTrue(Captaincy.critical(innings(batting, bowling, MatchType.TEST).runs(100).wickets(3).overs(40)
                .inProgress().build()));
        assertFalse(Captaincy.critical(innings(batting, bowling, MatchType.TEST).runs(100).wickets(1).overs(40)
                .inProgress().build()));
    }

    @Test
    void aCloseFinishToAChaseIsCriticalButOneAlmostWonOrLostIsnt() {
        assertTrue(Captaincy.critical(chase(MatchType.TWENTY_OVER, 140, 16, 160)));
        // Too early to be close
        assertFalse(Captaincy.critical(chase(MatchType.TWENTY_OVER, 100, 10, 160)));
        // More than two runs a ball wanted
        assertFalse(Captaincy.critical(chase(MatchType.TWENTY_OVER, 100, 16, 160)));
        // Won
        assertFalse(Captaincy.critical(chase(MatchType.TWENTY_OVER, 150, 16, 140)));
        // Not a chase
        assertFalse(Captaincy.critical(innings(batting, bowling, MatchType.TWENTY_OVER).runs(140).overs(16)
                .inProgress().build()));
    }

    @Test
    void aMultiDayChaseIsCriticalOnceTheTailIsExposed() {
        assertTrue(Captaincy.critical(steadied(Captaincy.TAIL_EXPOSED, 250)));
        assertFalse(Captaincy.critical(steadied(Captaincy.TAIL_EXPOSED - 1, 250)));
        assertFalse(Captaincy.critical(steadied(Captaincy.TAIL_EXPOSED, null)));
    }

    /**
     * A multi-day innings whose wickets fell together, and whose new pair has since batted long enough to steady it.
     */
    private Innings steadied(int wickets, Integer target) {
        Innings innings = innings(batting, bowling, MatchType.TEST).runs(200).wickets(wickets).overs(80).inProgress()
                .build();
        Player striker = innings.nextStriker();
        Player nonStriker = innings.nextNonStriker();
        for (int over = 0; over < 4; over++) {
            ImmutableList.Builder<BallResult> balls = ImmutableList.builder();
            for (int ball = 0; ball < 6; ball++) {
                balls.add(new BallResult(0, false, striker, null));
            }
            innings.addOver(new Over(bowling.players().get(2 + over % 2), balls.build(), striker, nonStriker));
        }
        innings.setRunsToWin(target);
        return innings;
    }

    private Innings chase(MatchType type, int runs, int overs, int target) {
        Innings innings = innings(batting, bowling, type).runs(runs).overs(overs).inProgress().build();
        innings.setRunsToWin(target);
        return innings;
    }

    @Test
    void overRealInningsACaptainMissesAsManyCallsAsTheirTacticsSay() {
        Team side = captainedBy(captain(50, 0, 0));
        int missed = 0;
        int calls = 0;
        for (int overs = 1; overs <= 40; overs++) {
            for (int runs = 0; runs < 4 * overs; runs += 1 + overs / 10) {
                Innings innings = innings(side, bowling, MatchType.FIFTY_OVER).runs(runs).overs(overs)
                        .inProgress().build();
                for (Captaincy.Call call : Captaincy.Call.values()) {
                    missed += Captaincy.lapses(side, call, innings, null) ? 1 : 0;
                    calls++;
                }
            }
        }
        // Nobody is out, so no moment is critical, and the chance is the captain's own
        assertEquals(Captaincy.MOST_LAPSES, missed / (double) calls, 0.02);
    }

    @Test
    void anEasyGameMissesAboutItsShareOfCalls() {
        Team side = Teams.numbered("Side", 7, "Side", (i, b) -> b.keeper(i == 1));
        long missed = LongStream.range(0, 10_000)
                .filter(situation -> Captaincy.easedOff(side, Captaincy.Call.BOWLER, situation))
                .count();

        assertEquals(Captaincy.EASY_LAPSES, missed / 10_000.0, 0.02);
    }

    @Test
    void anAppealIsJudgedAtTheSameJunctureHoweverTheOverReachedIt() {
        Team side = captainedBy(captain(50, 0, 0));
        Player bowler = bowling.players().get(5);
        Player striker = side.players().get(3);
        Player next = side.players().get(4);
        Player nonStriker = side.players().get(5);
        BallResult single = new BallResult(1, false, striker, null);
        BallResult bowled = new BallResult(0, true, nonStriker, WicketType.BOWLED);
        BallResult four = new BallResult(4, false, next, null);
        BallResult appealed = new BallResult(0, true, next, WicketType.LBW);

        // Bowled in one go, as OverCalculator judges an appeal: the over from its start, with the balls since added
        Innings oneGo = innings(side, bowling, MatchType.TEST).overs(40).runs(150).wickets(3).inProgress().build();
        Captaincy.Juncture inOneGo = Captaincy.juncture(oneGo, PartOver.start(bowler, striker, nonStriker))
                .after(List.of(single, bowled, four, appealed));

        // Resumed after the wicket, with the innings holding the over as it stopped
        Innings resumed = innings(side, bowling, MatchType.TEST).overs(40).runs(150).wickets(3).inProgress().build();
        resumed.setPartOver(new PartOver(bowler, ImmutableList.of(single, bowled), null, striker));
        Captaincy.Juncture afterTheWicket = Captaincy.juncture(resumed,
                        new PartOver(bowler, ImmutableList.of(single, bowled), next, striker))
                .after(List.of(four, appealed));

        // Stopped for the review, as InningsCalculator.captainDecides judges it for auto-play's stand-in
        Innings stopped = innings(side, bowling, MatchType.TEST).overs(40).runs(150).wickets(3).inProgress().build();
        PartOver awaiting = new PartOver(bowler, ImmutableList.of(single, bowled, four, appealed), null, striker);
        stopped.setPartOver(awaiting);
        Captaincy.Juncture forTheStandIn = Captaincy.juncture(stopped, awaiting);

        assertEquals(inOneGo, afterTheWicket);
        assertEquals(inOneGo, forTheStandIn);
        // Without a captain it's never critical, but still has a situation, which an easy game's lapses are seeded from
        Captaincy.Juncture uncaptained = Captaincy.juncture(innings(batting, bowling, MatchType.TEST).overs(40)
                .wickets(9).inProgress().build(), awaiting);
        assertFalse(uncaptained.critical());
        assertTrue(uncaptained.situation() != Captaincy.Juncture.NONE.after(awaiting.balls()).situation());
    }
}
