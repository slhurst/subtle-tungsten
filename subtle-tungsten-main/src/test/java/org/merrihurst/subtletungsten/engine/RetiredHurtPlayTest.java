package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Reserves;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.random.RandomGenerator;

import static org.junit.jupiter.api.Assertions.*;

class RetiredHurtPlayTest {

    private final Team batting = Teams.numbered("Bat", 1, "Bat");
    private final Team bowling = Teams.numbered("Bowl", 2, "Bowl");
    private final Player opener = batting.players().getFirst();
    private final Player bowler1 = bowling.players().get(9);
    private final Player bowler2 = bowling.players().get(10);
    private final Player batter = Players.named("Batter").batting(60).bowling(10).build();
    private final Player keeper = Players.named("Keeper").batting(60).bowling(10).keeper(true).build();

    /** Every ball is a single unless the test says otherwise. */
    private BallCalculator ballCalculator = d -> new BallResult(1, false, d.batter(), null);

    /**
     * @return knocks that hurt the batter whenever a draw is below the chance, drawing these numbers in turn and then
     * ones that never hurt anybody
     */
    private static Knocks scripted(double... draws) {
        AtomicInteger next = new AtomicInteger();
        return Knocks.seeded(new RandomGenerator() {
            @Override
            public long nextLong() {
                throw new UnsupportedOperationException();
            }

            @Override
            public double nextDouble() {
                int i = next.getAndIncrement();
                return i < draws.length ? draws[i] : 0.999;
            }
        });
    }

    /** Knocks that fail the test if anything is drawn. */
    private static final Knocks NEVER_DRAWN = Knocks.seeded(new RandomGenerator() {
        @Override
        public long nextLong() {
            throw new AssertionError("Nothing should be drawn");
        }
    });

    private static final double CONCUSSION = 0.0;
    private static final double SERIOUS = Knocks.SERIOUS * Knocks.CONCUSSED + 0.01;
    private static final double KNOCK = Knocks.SERIOUS + 0.01;

    private InningsCalculator calculator(Knocks knocks, List<Player> reserves) {
        return new InningsCalculator(new OverCalculator(d -> ballCalculator.calculateBall(d), Fielding.unseeded(),
                Umpiring.perfect(), Delivering.unseeded(), Strokeplay.unseeded(), knocks))
                .knocking(0.5)
                .replacingFrom(new Reserves(Map.of(batting.id(), reserves)));
    }

    private Innings innings() {
        return new Innings(bowling, batting, _ -> false, MatchType.TEST);
    }

    private static OverOutcome over(InningsCalculator calculator, Innings innings, Player bowler,
                                    InningsCalculator.Captains captains) {
        return calculator.calculateNextOver(innings, bowler, captains, PitchAttributes.MIDWAY, Workload.NONE,
                Weather.NEUTRAL);
    }

    @Test
    void withNoRiskNothingIsDrawn() {
        Innings innings = innings();
        InningsCalculator calculator = calculator(NEVER_DRAWN, List.of()).knocking(0);

        over(calculator, innings, bowler1, TestCaptains.COMPUTER);

        assertEquals(6, innings.getRuns());
    }

    @Test
    void aWicketAWideOrTheWinningBallHurtsNobody() {
        BallResult single = new BallResult(1, false, opener, null);
        assertSame(single, NEVER_DRAWN.strike(single, 0, bowler1, false));
        BallResult out = new BallResult(0, true, opener, WicketType.BOWLED);
        assertSame(out, NEVER_DRAWN.strike(out, 0.5, bowler1, false));
        BallResult wide = new BallResult(1, false, opener, null, null, Extra.WIDE, null, false, null, null, null,
                null);
        assertSame(wide, NEVER_DRAWN.strike(wide, 0.5, bowler1, false));
        assertSame(single, NEVER_DRAWN.strike(single, 0.5, bowler1, true));
    }

    @Test
    void quickBowlersHurtMoreOftenAndGoodHookersLess() {
        Player quick = Players.named("Quick").bowling(80, BowlingArm.RIGHT, BowlingStyle.FAST, 90).build();
        Player spinner = Players.named("Spinner").bowling(80, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN, 50).build();

        assertTrue(Knocks.chance(0.001, quick, opener) > 1.5 * Knocks.chance(0.001, bowler1, opener));
        assertTrue(Knocks.chance(0.001, spinner, opener) < 0.2 * Knocks.chance(0.001, bowler1, opener));
        // An average batter against a bowler of the reference speed
        assertEquals(0.001, Knocks.chance(0.001, bowler1, opener), 1e-12);
        Player hooker = Players.named("Hooker").shortBall(100).build();
        assertEquals(0.0005, Knocks.chance(0.001, bowler1, hooker), 1e-12);
    }

    @Test
    void aKnockedBatterRetiresAndTheNextComesIn() {
        Innings innings = innings();
        InningsCalculator calculator = calculator(scripted(0.0, KNOCK), List.of());

        assertInstanceOf(OverOutcome.Bowled.class, over(calculator, innings, bowler1, TestCaptains.COMPUTER));

        RetiredHurt retired = innings.getOvers().getFirst().ballResults().getFirst().retired();
        assertEquals(RetiredHurt.Injury.KNOCK, retired.injury());
        assertEquals(0, innings.getWickets());
        assertFalse(innings.battersAtTheCrease().contains(opener));
        assertEquals(Set.of(), innings.getHurt());
        assertEquals("retired hurt", Scorecard.of(innings).batters().getFirst().dismissal());
    }

    @Test
    void aSeriouslyHurtBatterIsHurtForTheMatch() {
        Innings innings = innings();
        over(calculator(scripted(0.0, SERIOUS), List.of()), innings, bowler1, TestCaptains.COMPUTER);

        assertEquals(Set.of(opener), innings.getHurt());
    }

    @Test
    void theComputerBringsOnTheReserveMostLikeTheConcussedBatter() {
        Innings innings = innings();
        InningsCalculator calculator = calculator(scripted(0.0, CONCUSSION), List.of(keeper, batter));

        assertInstanceOf(OverOutcome.Bowled.class, over(calculator, innings, bowler1, TestCaptains.COMPUTER));

        assertEquals(batter, innings.getBattingTeam().players().getFirst());
        assertEquals(Set.of(opener), innings.getHurt());
        assertEquals("retired hurt (concussed; replaced by Batter)",
                Scorecard.of(innings).batters().getFirst().dismissal());
        // The replacement bats, in the concussed batter's place, so goes in next
        assertTrue(innings.battersAtTheCrease().contains(batter));
    }

    @Test
    void theUserIsAskedWhoReplacesAConcussedBatter() {
        Innings innings = innings();
        InningsCalculator calculator = calculator(scripted(0.0, CONCUSSION), List.of(keeper, batter));

        OverOutcome.NeedsReplacement needs = assertInstanceOf(OverOutcome.NeedsReplacement.class,
                over(calculator, innings, bowler1, TestCaptains.USER_BATTING));

        assertEquals(opener, needs.partOver().awaitingReplacement());
        assertInstanceOf(OverOutcome.Rejected.class, calculator.sendInBatter(innings,
                innings.yetToBat().getFirst(), null, TestCaptains.USER_BATTING, PitchAttributes.MIDWAY,
                Workload.NONE, Weather.NEUTRAL));
        assertInstanceOf(OverOutcome.Rejected.class, over(calculator, innings, bowler2, TestCaptains.USER_BATTING));
        assertInstanceOf(OverOutcome.Rejected.class, replace(calculator, innings, batting.players().get(5)));

        // Then who goes in next, as after a wicket
        assertInstanceOf(OverOutcome.NeedsBatter.class, replace(calculator, innings, keeper));

        assertEquals(keeper, innings.getBattingTeam().players().getFirst());
        assertInstanceOf(OverOutcome.Rejected.class, replace(calculator, innings, batter));
        assertEquals(keeper, innings.yetToBat().getFirst());
    }

    @Test
    void aStandInChoosesTheReplacementForAUserWhoIsAway() {
        Innings innings = innings();
        InningsCalculator calculator = calculator(scripted(0.0, CONCUSSION), List.of(keeper, batter));
        over(calculator, innings, bowler1, TestCaptains.USER_BATTING);

        OverOutcome outcome = calculator.captainDecides(innings, TestCaptains.USER_BATTING, new RulebookCaptain(),
                PitchAttributes.MIDWAY, Workload.NONE, Weather.NEUTRAL);

        assertInstanceOf(OverOutcome.NeedsBatter.class, outcome);
        assertEquals(batter, innings.getBattingTeam().players().getFirst());
    }

    @Test
    void aSoleReserveComesOnWithoutAsking() {
        Innings innings = innings();
        InningsCalculator calculator = calculator(scripted(0.0, CONCUSSION), List.of(keeper));

        assertInstanceOf(OverOutcome.NeedsBatter.class, over(calculator, innings, bowler1,
                TestCaptains.USER_BATTING));

        assertEquals(keeper, innings.getBattingTeam().players().getFirst());
    }

    @Test
    void withNobodyToReplaceThemAConcussedBatterLeavesLikeAnyOther() {
        Innings innings = innings();
        InningsCalculator calculator = calculator(scripted(0.0, CONCUSSION), List.of());

        assertInstanceOf(OverOutcome.Bowled.class, over(calculator, innings, bowler1, TestCaptains.COMPUTER));

        assertEquals(opener, innings.getBattingTeam().players().getFirst());
        assertEquals(Set.of(opener), innings.getHurt());
        assertInstanceOf(OverOutcome.Rejected.class, replace(calculator, innings, keeper));
    }

    @Test
    void aLastBatterWhoRetiresEndsTheInnings() {
        AtomicInteger balls = new AtomicInteger();
        // Nine wickets, then a single off which the batter is concussed
        ballCalculator = d -> balls.incrementAndGet() <= 9 ? new BallResult(0, true, d.batter(), WicketType.BOWLED)
                : new BallResult(1, false, d.batter(), null);
        Innings innings = innings();
        InningsCalculator calculator = calculator(scripted(0.0, CONCUSSION), List.of());

        over(calculator, innings, bowler1, TestCaptains.COMPUTER);
        assertInstanceOf(OverOutcome.Complete.class, over(calculator, innings, bowler2, TestCaptains.COMPUTER));

        assertEquals(InningsStatus.COMPLETE, innings.getStatus());
        assertEquals(9, innings.getWickets());
        assertTrue(innings.isAllOut());
    }

    @Test
    void theLastPairsConcussedBatterCanStillBeReplacedAndTheReplacementBat() {
        AtomicInteger balls = new AtomicInteger();
        ballCalculator = d -> balls.incrementAndGet() <= 9 ? new BallResult(0, true, d.batter(), WicketType.BOWLED)
                : new BallResult(1, false, d.batter(), null);
        Innings innings = innings();
        InningsCalculator calculator = calculator(scripted(0.0, CONCUSSION), List.of(batter));

        over(calculator, innings, bowler1, TestCaptains.COMPUTER);
        over(calculator, innings, bowler2, TestCaptains.COMPUTER);

        assertEquals(InningsStatus.IN_PROGRESS, innings.getStatus());
        assertTrue(innings.battersAtTheCrease().contains(batter));
    }

    @Test
    void theLikestReserveDoesTheConcussedPlayersJob() {
        Player quick = Players.named("Quick").batting(20).bowling(80, BowlingArm.RIGHT, BowlingStyle.FAST, 88).build();
        Player spinner = Players.named("Spinner").batting(20).bowling(80, BowlingArm.LEFT, BowlingStyle.FINGER_SPIN,
                55).build();
        Player seamer = Players.named("Seamer").batting(20).bowling(65, BowlingArm.RIGHT, BowlingStyle.MEDIUM_FAST,
                78).build();
        List<Player> eleven = new java.util.ArrayList<>(batting.players().subList(0, 9));
        eleven.addAll(List.of(quick, keeper));
        Team side = new Team(eleven, "Side", 3, keeper);

        assertEquals(seamer, ConcussionReplacement.likeForLike(side, quick, List.of(spinner, seamer)));
        Player gloves = Players.named("Gloves").batting(20).bowling(10).keeper(true).build();
        assertEquals(gloves, ConcussionReplacement.likeForLike(side, keeper, List.of(batter, gloves)));
        assertThrows(IllegalArgumentException.class, () -> ConcussionReplacement.likeForLike(side, quick, List.of()));
    }

    private static OverOutcome replace(InningsCalculator calculator, Innings innings, Player replacement) {
        return calculator.replaceConcussed(innings, replacement, TestCaptains.USER_BATTING, PitchAttributes.MIDWAY,
                Workload.NONE, Weather.NEUTRAL);
    }

    @Test
    void nobodyIsReplacedOnceTheInningsIsOver() {
        Innings innings = innings();
        innings.declare();

        assertSame(OverOutcome.COMPLETE, replace(calculator(NEVER_DRAWN, List.of(keeper)), innings, keeper));
    }

    @Test
    void aReplacementIsAskedForBeforeAnotherOver() {
        Innings innings = innings();
        InningsCalculator calculator = calculator(scripted(0.0, CONCUSSION), List.of(keeper, batter));
        over(calculator, innings, bowler1, TestCaptains.USER_BATTING);
        PartOver waiting = innings.getPartOver();

        OverOutcome.Rejected rejected = assertInstanceOf(OverOutcome.Rejected.class,
                over(calculator, innings, bowler1, TestCaptains.USER_BATTING));

        assertTrue(rejected.reason().contains("concussed"), rejected.reason());
        assertSame(waiting, innings.getPartOver());
    }
}
