package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.DayNight;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BattingOrderCaptainTest {

    private static final int OPENER = 0;
    private static final int NEXT_IN = 2;
    private static final int HITTER = 5;
    private static final int DEFENDER = 9;

    private static Player batter(int i, int overall, int defence, int power) {
        return Players.named("Bat" + i).batting(new BattingAttributes(overall, overall, overall, overall, defence,
                BattingHand.RIGHT, overall, power, overall)).build();
    }

    /**
     * Six specialists then five tail-enders, with a hitter at 6 and the best defender of the tail at 10.
     */
    private static Team batting(boolean withHitter) {
        List<Player> players = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            int overall = i < 6 ? 70 : 20;
            int power = i == HITTER && withHitter ? 95 : overall;
            players.add(batter(i, overall, i == DEFENDER ? 45 : overall == 20 ? 25 : overall, power));
        }
        return new Team(players, "Bat", 1);
    }

    private static final Team BOWLING = new Team(java.util.stream.IntStream.range(0, 11)
            .mapToObj(i -> Players.player("Bowl" + i))
            .toList(), "Bowl", 2);

    private static Innings innings(Team batting, MatchType type) {
        return new Innings(BOWLING, batting, _ -> false, type);
    }

    /**
     * @return who comes in when the first opener is out first ball of the next over
     */
    private static Player sentIn(Innings innings, Workload workload) {
        List<Player> faced = new ArrayList<>();
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(d -> {
            faced.add(d.batter());
            return faced.size() == 1 ? new BallResult(0, true, d.batter(), WicketType.BOWLED)
                    : new BallResult(0, false, d.batter(), null);
        }));
        calculator.calculateNextOver(innings, BOWLING.players().get(10), TestCaptains.COMPUTER, PitchAttributes.MIDWAY,
                workload, Weather.NEUTRAL);
        return faced.get(1);
    }

    private static Workload elapsed(int overs) {
        return new Workload(ImmutableMap.of(), overs, 30);
    }

    @Test
    void nightwatchmanGoesInBeforeStumps() {
        Team team = batting(false);
        assertEquals(team.players().get(DEFENDER), sentIn(innings(team, MatchType.TEST), elapsed(85)));
    }

    @Test
    void nightwatchmanGoesInEarlierUnderTheLights() {
        Team team = batting(false);
        Player next = team.players().get(NEXT_IN);
        assertEquals(next, sentIn(innings(team, MatchType.TEST), elapsed(79)), "by day there's time to settle");
        Innings underLights = innings(team, MatchType.TEST).withDayNight(new DayNight(79, 90, List.of()));
        assertEquals(team.players().get(DEFENDER), sentIn(underLights, elapsed(79)));
    }

    @Test
    void theWicketkeeperIsNeverTheNightwatchman() {
        List<Player> players = new ArrayList<>(batting(false).players());
        // A better defender than the usual nightwatchman, but the keeper
        players.set(DEFENDER - 1, Players.named("Keeper").keeper().build());
        Team team = new Team(players, "Bat", 1);
        assertEquals(team.players().get(DEFENDER), sentIn(innings(team, MatchType.TEST), elapsed(85)));
    }

    @Test
    void nobodyIsProtectedEarlierInTheDayOrOnTheLastOne() {
        Team team = batting(false);
        Player next = team.players().get(NEXT_IN);
        assertEquals(next, sentIn(innings(team, MatchType.TEST), elapsed(70)));
        assertEquals(next, sentIn(innings(team, MatchType.TEST), elapsed(445)));
        assertEquals(next, sentIn(innings(team, MatchType.TEST), Workload.NONE));
    }

    @Test
    void noSecondNightwatchmanWhileATailEnderIsIn() {
        Team team = batting(false);
        Innings innings = innings(team, MatchType.TEST);
        Player opener = team.players().get(OPENER);
        PartOver stopped = PartOver.start(BOWLING.players().get(10), null, team.players().get(DEFENDER));
        assertEquals(opener, BattingOrderCaptain.nextBatter(innings, stopped, elapsed(85)));
    }

    @Test
    void aHitterIsPromotedWhenAChaseNeedsRunsQuickly() {
        Team team = batting(true);
        Innings innings = innings(team, MatchType.TWENTY_OVER);
        innings.setRunsToWin(200);
        assertEquals(team.players().get(HITTER), sentIn(innings, Workload.NONE));
    }

    @Test
    void theOrderStandsWhenThereIsNoHurry() {
        Team team = batting(true);
        Innings innings = innings(team, MatchType.TWENTY_OVER);
        innings.setRunsToWin(100);
        assertEquals(team.players().get(NEXT_IN), sentIn(innings, Workload.NONE));
    }

    @Test
    void aSideWithoutHittersKeepsItsOrder() {
        Team team = batting(false);
        Innings innings = innings(team, MatchType.TWENTY_OVER);
        innings.setRunsToWin(200);
        assertEquals(team.players().get(NEXT_IN), sentIn(innings, Workload.NONE));
    }

    @Test
    void aHitterIsPromotedInTheDeathOvers() {
        Team team = batting(true);
        Innings innings = innings(team, MatchType.TWENTY_OVER);
        Player opener = team.players().get(0);
        Player other = team.players().get(1);
        for (int i = 0; i < 16; i++) {
            ImmutableList<BallResult> dots = ImmutableList.copyOf(java.util.Collections.nCopies(6,
                    new BallResult(0, false, opener, null)));
            innings.addOver(new Over(BOWLING.players().get(9 + i % 2), dots, opener, other));
        }
        PartOver stopped = PartOver.start(BOWLING.players().get(9), null, other);
        assertEquals(team.players().get(HITTER), BattingOrderCaptain.nextBatter(innings, stopped, Workload.NONE));
    }

    @Test
    void aTestChaseOnlyPromotesAHitterWhileTheTargetIsInReach() {
        Team team = batting(true);
        PartOver stopped = PartOver.start(BOWLING.players().get(9), null, team.players().get(1));
        Innings inReach = innings(team, MatchType.TEST);
        inReach.setMaxOvers(20);
        inReach.setRunsToWin(80);
        assertEquals(team.players().get(HITTER), BattingOrderCaptain.nextBatter(inReach, stopped, Workload.NONE));
        Innings outOfReach = innings(team, MatchType.TEST);
        outOfReach.setMaxOvers(20);
        outOfReach.setRunsToWin(200);
        assertEquals(team.players().get(OPENER), BattingOrderCaptain.nextBatter(outOfReach, stopped, Workload.NONE));
    }

    @Test
    void theUsersSideStillChoosesItsOwnBatter() {
        Team team = batting(true);
        Innings innings = innings(team, MatchType.TWENTY_OVER);
        innings.setRunsToWin(200);
        InningsCalculator calculator = new InningsCalculator(new OverCalculator(
                d -> new BallResult(0, true, d.batter(), WicketType.BOWLED)));
        assertInstanceOf(OverOutcome.NeedsBatter.class,
                calculator.calculateNextOver(innings, BOWLING.players().get(10), TestCaptains.USER_BATTING,
                        PitchAttributes.MIDWAY, Workload.NONE, Weather.NEUTRAL));
    }
}
