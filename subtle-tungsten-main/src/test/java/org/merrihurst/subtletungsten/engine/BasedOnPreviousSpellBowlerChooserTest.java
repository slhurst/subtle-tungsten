package org.merrihurst.subtletungsten.engine;

import java.util.Map;
import org.merrihurst.subtletungsten.model.HeadToHead;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BasedOnPreviousSpellBowlerChooserTest {

    private static final int[] BOWLING_RATINGS = {90, 80, 70, 70, 60, 50, 40, 30, 20, 10, 10};

    /** For choices where who's batting doesn't matter, so no matchup can tip them. */
    private static final List<Player> NO_BATTERS = List.of();

    private final BasedOnPreviousSpellBowlerChooser objUnderTest = new BasedOnPreviousSpellBowlerChooser();
    private final ImmutableList<Player> players = IntStream.range(0, BOWLING_RATINGS.length)
            // Fast bowlers, who tire after a five-over spell
            .mapToObj(i -> Players.named(Integer.toString(i + 1)).batting(0)
                    .bowling(BOWLING_RATINGS[i], BowlingArm.RIGHT, BowlingStyle.FAST).build())
            .collect(ImmutableList.toImmutableList());
    private final Team team = new Team(players, "Bob", 1);
    private final Player batter = Players.named("Batter").batting(0).bowling(0).build();

    private final Over overBowler1 = over(0, false);
    private final Over overBowler2 = over(1, false);
    private final Over overBowler3 = over(2, false);
    private final Over overBowler4 = over(3, false);

    /** An over by {@code players.get(bowlerIndex)} that went for a boundary and took a wicket if {@code wicket}. */
    private Over over(int bowlerIndex, boolean wicket) {
        BallResult ball = wicket
                ? new BallResult(0, true, batter, WicketType.BOWLED)
                : new BallResult(4, false, batter, null);
        return new Over(players.get(bowlerIndex), ImmutableList.of(ball), batter, batter);
    }

    /** Ten overs alternating between the best two bowlers, i.e. both have bowled a five-over spell. */
    private ImmutableList<Over> twoFiveOverSpells(Over bowler1Over) {
        return ImmutableList.of(bowler1Over, overBowler2, bowler1Over, overBowler2, bowler1Over, overBowler2,
                bowler1Over, overBowler2, bowler1Over, overBowler2);
    }

    private ImmutableList<Over> append(ImmutableList<Over> overs, Over... more) {
        return ImmutableList.<Over>builder().addAll(overs).add(more).build();
    }

    /** Chooses as in a Test, where a bowler can bowl any number of overs. */
    private Player unlimited(Team side, ImmutableList<Over> previousOvers, MatchStage stage) {
        return objUnderTest.choose(side, previousOvers, Integer.MAX_VALUE, stage, NO_BATTERS);
    }

    /** Overs by {@code players.get(i)} for each index, in order. */
    private ImmutableList<Over> overs(int... bowlerIndexes) {
        return IntStream.of(bowlerIndexes).mapToObj(i -> over(i, false)).collect(ImmutableList.toImmutableList());
    }

    @Test
    void computerRestsBowlerWhoHasBowledFourOversInT20() {
        ImmutableList<Over> eightOvers = overs(0, 1, 0, 1, 0, 1, 0, 1);
        assertEquals(players.get(0), unlimited(team, eightOvers, MatchStage.NO_MATCH), "four overs into a spell");
        assertEquals(players.get(2), objUnderTest.choose(team, eightOvers, 4, MatchStage.NO_MATCH, NO_BATTERS),
                "the spell ends early once the bowler has bowled out");
    }

    @Test
    void aBowlerIsBowledOutAsSoonAsThereHaveBeenOversEnoughForIt() {
        // The fewest overs after which a bowler can have bowled out and still be due at this end: all two of theirs,
        // and one from the other end
        ImmutableList<Over> overs = overs(0, 0, 1);
        assertEquals(players.get(0), objUnderTest.choose(team, overs, 3, MatchStage.NO_MATCH, NO_BATTERS),
                "an over left, so the spell goes on");
        assertEquals(players.get(2), objUnderTest.choose(team, overs, 2, MatchStage.NO_MATCH, NO_BATTERS));
    }

    @Test
    void partTimerBowlsOnceTheFrontLineHaveBowledOut() {
        ImmutableList<Over> overs = overs(0, 1, 0, 1, 0, 1, 0, 1, 2, 3, 2, 3, 2, 3, 2, 3, 4);
        assertEquals(players.get(5), objUnderTest.choose(team, overs, 4, MatchStage.NO_MATCH, NO_BATTERS),
                "the best bowler left who didn't bowl either of the last two overs");
    }

    @Test
    void bowlerComesStraightBackWhenNobodyFreshHasOversLeft() {
        // Everyone but the second-best bowler has bowled both their overs, and they bowled the last over but one from
        // this end, so would normally be rested
        ImmutableList<Over> overs = overs(0, 0, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 10, 1, 9, 10);
        assertEquals(players.get(1), objUnderTest.choose(team, overs, 2, MatchStage.NO_MATCH, NO_BATTERS));
    }

    @Test
    void runningOutOfBowlersFailsLoudly() {
        // A real innings can't get here, but if it did, a null bowler would only fail later and less clearly
        ImmutableList<Over> everyoneOnce = overs(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
        assertThrows(IllegalStateException.class, () -> objUnderTest.choose(team, everyoneOnce, 1, MatchStage.NO_MATCH, NO_BATTERS));
    }

    @Test
    void bowlersRatedAlikeAreTakenInTheOrderOfTheSide() {
        ImmutableList<Player> alike = IntStream.range(0, 11)
                .mapToObj(i -> Players.named("Alike " + i).batting(0)
                        .bowling(60, BowlingArm.RIGHT, BowlingStyle.FAST).build())
                .collect(ImmutableList.toImmutableList());
        Team side = new Team(alike, "Alike", 2);
        Over first = new Over(alike.get(0), ImmutableList.of(new BallResult(0, false, batter, null)), batter, batter);

        assertEquals(alike.get(0), unlimited(side, ImmutableList.of(), MatchStage.NO_MATCH));
        // The first is at the other end, so the next of them in the side
        assertEquals(alike.get(1), unlimited(side, ImmutableList.of(first), MatchStage.NO_MATCH));
    }

    @Test
    void testChoose_firstOver() {
        assertEquals(players.get(0), unlimited(team, ImmutableList.of(), MatchStage.NO_MATCH), "Should choose the best bowler for over 1");
    }

    @Test
    void testChoose_secondOver() {
        assertEquals(players.get(1), unlimited(team, ImmutableList.of(overBowler1), MatchStage.NO_MATCH), "Should choose the best bowler for over 2");
    }

    @Test
    void testChoose_thirdOverAndFourthOvers() {
        assertEquals(players.get(0), unlimited(team, ImmutableList.of(overBowler1, overBowler2), MatchStage.NO_MATCH),
                "Should choose the best bowler for over 3");
        assertEquals(players.get(1), unlimited(team, ImmutableList.of(overBowler1, overBowler2, overBowler1), MatchStage.NO_MATCH),
                "Should choose the best bowler for over 4");
    }

    @Test
    void testChoose_endOfSpellNoWickets() {
        ImmutableList<Over> tenOvers = twoFiveOverSpells(overBowler1);

        assertEquals(players.get(2), unlimited(team, tenOvers, MatchStage.NO_MATCH), "Should choose the best bowler for over 11");
        assertEquals(players.get(3), unlimited(team, append(tenOvers, overBowler3), MatchStage.NO_MATCH), "Should choose the best bowler for over 12");
        assertEquals(players.get(2), unlimited(team, append(tenOvers, overBowler3, overBowler4), MatchStage.NO_MATCH), "Should choose the best bowler for over 13");
        assertEquals(players.get(3), unlimited(team, append(tenOvers, overBowler3, overBowler4, overBowler3), MatchStage.NO_MATCH), "Should choose the best bowler for over 14");
    }

    @Test
    void testChoose_endOfSpellOneWicket() {
        // Bowler 1's most recent over took a wicket, which earns one more over in the spell
        ImmutableList<Over> tenOvers = append(twoFiveOverSpells(overBowler1).subList(0, 8), over(0, true), overBowler2);

        assertEquals(players.get(0), unlimited(team, tenOvers, MatchStage.NO_MATCH), "Should choose the best bowler for over 11");
        assertEquals(players.get(2), unlimited(team, append(tenOvers, overBowler1), MatchStage.NO_MATCH), "Should choose the best bowler for over 12");
        assertEquals(players.get(3), unlimited(team, append(tenOvers, overBowler1, overBowler3), MatchStage.NO_MATCH), "Should choose the best bowler for over 13");
    }

    @Test
    void aSpinnerBowlsALongerSpellThanASeamer() {
        Team side = seamerAndSpinner(70, 70);
        ImmutableList.Builder<Over> builder = ImmutableList.builder();
        for (int i = 0; i < 8; i++) {
            builder.add(new Over(side.players().get(0), ImmutableList.of(), batter, batter),
                    new Over(side.players().get(1), ImmutableList.of(), batter, batter));
        }
        ImmutableList<Over> eightEach = builder.build();
        assertEquals("Spinner", unlimited(side, eightEach.subList(0, 15), MatchStage.NO_MATCH).name(),
                "the spinner carries on into a ninth over");
        assertEquals("Rest 0", unlimited(side, eightEach, MatchStage.NO_MATCH).name(),
                "the seamer comes off after eight");
    }

    @Test
    void aBowlerStillTiredFromTheirLastSpellIsRested() {
        Workload tiredBest = new Workload(ImmutableMap.of(players.get(0), new Workload.Tiredness(2, 0)), 0, 0);
        assertEquals(players.get(1), unlimited(team, ImmutableList.of(), MatchStage.NO_MATCH.withWorkload(tiredBest)));
    }

    @Test
    void aHeavilyWorkedBowlerStillGetsThreeOversBeforeBeingRested() {
        Workload heavy = new Workload(ImmutableMap.of(players.get(0), new Workload.Tiredness(0, 60)), 0, 0);
        MatchStage stage = MatchStage.NO_MATCH.withWorkload(heavy);
        assertEquals(players.get(0), unlimited(team, overs(0, 1, 0, 1), stage), "third over");
        assertNotEquals(players.get(0), unlimited(team, overs(0, 1, 0, 1, 0, 1), stage), "fourth over");
    }

    /** A side with one seamer and one spinner worth bowling, and nine others who barely bowl. */
    private Team seamerAndSpinner(int seamerRating, int spinnerRating) {
        Player seamer = Players.named("Seamer").batting(0).bowling(seamerRating).build();
        Player spinner = Players.named("Spinner").batting(0)
                .bowling(spinnerRating, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN).build();
        ImmutableList.Builder<Player> side = ImmutableList.<Player>builder().add(seamer, spinner);
        IntStream.range(0, 9).forEach(i -> side.add(Players.named("Rest " + i).batting(0).bowling(0).build()));
        return new Team(side.build(), "Bob", 1);
    }

    @Test
    void seamerOpensOnAFreshPitchAheadOfABetterSpinner() {
        Team side = seamerAndSpinner(65, 70);
        assertEquals("Seamer", unlimited(side, ImmutableList.of(), afterLunch(0)).name());
    }

    /**
     * Twenty overs by two of the side's part-timers, so the ball is no longer new and nobody worth bowling is tired.
     */
    private static ImmutableList<Over> oldBall(Team side) {
        List<Player> rest = side.players().subList(side.players().size() - 2, side.players().size());
        return IntStream.range(0, 20).mapToObj(i -> new Over(rest.get(i % 2), ImmutableList.of(), rest.get(0),
                rest.get(1))).collect(ImmutableList.toImmutableList());
    }

    @Test
    void spinnerIsPreferredLateInTheMatchAheadOfABetterSeamer() {
        Team side = seamerAndSpinner(70, 65);
        assertEquals("Spinner", unlimited(side, oldBall(side), afterLunch(1)).name());
    }

    @Test
    void halfwayThroughTheBetterRatedBowlerIsPreferred() {
        Team side = seamerAndSpinner(69, 70);
        assertEquals("Spinner", unlimited(side, oldBall(side), afterLunch(0.5)).name());
        assertEquals("Seamer", unlimited(seamerAndSpinner(70, 69), ImmutableList.of(), MatchStage.NO_MATCH).name());
    }

    @Test
    void aMuchBetterSpinnerStillOpensOnAFreshPitch() {
        assertEquals("Spinner", unlimited(seamerAndSpinner(40, 85), ImmutableList.of(), afterLunch(0)).name());
    }

    @Test
    void seamersOpenLateInAFourDayMatchAheadOfABetterSpinner() {
        Team side = seamerAndSpinner(65, 75);
        MatchStage thirdInnings = afterLunch(0.8).withMatchType(MatchType.FOUR_DAY);
        assertEquals("Seamer", unlimited(side, ImmutableList.of(), thirdInnings).name(), "the new ball");
        Player other = side.players().getLast();
        ImmutableList<Over> one = ImmutableList.of(new Over(other, ImmutableList.of(), batter, batter));
        assertEquals("Seamer", unlimited(side, one, thirdInnings).name(), "the other end");
        assertEquals("Spinner", unlimited(side, oldBall(side), thirdInnings).name(), "once it's old");
    }

    @Test
    void aSpinnerOpensOnADustbowl() {
        Team side = seamerAndSpinner(65, 75);
        MatchStage dustbowl = afterLunch(0.8).withMatchType(MatchType.FOUR_DAY)
                .withPitch(new PitchSurface(PitchType.DUSTBOWL, List.of()));
        assertEquals("Spinner", unlimited(side, ImmutableList.of(), dustbowl).name());
    }

    @Test
    void outsideAMatchTheNewBallGoesByRating() {
        assertEquals("Spinner", unlimited(seamerAndSpinner(65, 75), ImmutableList.of(), MatchStage.NO_MATCH).name());
        assertEquals(0, BasedOnPreviousSpellBowlerChooser.newBallPreference(
                seamerAndSpinner(65, 75).players().getFirst().bowlingAttributes(), MatchStage.NO_MATCH, 0));
    }

    @Test
    void progressOutsideTheMatchIsTreatedAsItsStartOrEnd() {
        Player spinner = seamerAndSpinner(50, 50).players().get(1);
        assertEquals(BasedOnPreviousSpellBowlerChooser.expectedRating(spinner, afterLunch(0), NO_BATTERS),
                BasedOnPreviousSpellBowlerChooser.expectedRating(spinner, afterLunch(-1), NO_BATTERS));
        assertEquals(BasedOnPreviousSpellBowlerChooser.expectedRating(spinner, afterLunch(1), NO_BATTERS),
                BasedOnPreviousSpellBowlerChooser.expectedRating(spinner, afterLunch(2), NO_BATTERS));
    }

    @Test
    void seamerIsPreferredFirstThingInTheMorningIfNearlyAsGood() {
        Team side = seamerAndSpinner(66, 70);
        assertEquals("Seamer", unlimited(side, oldBall(side), new MatchStage(0.5, true)).name());
        assertEquals("Spinner", unlimited(side, oldBall(side), afterLunch(0.5)).name());
    }

    @Test
    void theMorningDoesNotOutweighAWornPitch() {
        Team side = seamerAndSpinner(68, 65);
        assertEquals("Spinner", unlimited(side, oldBall(side), new MatchStage(1, true)).name());
    }

    @Test
    void outsideAMatchEveryBowlerIsJudgedByRatingAlone() {
        Team side = seamerAndSpinner(60, 70);
        assertEquals(60, BasedOnPreviousSpellBowlerChooser.expectedRating(side.players().get(0), MatchStage.NO_MATCH, NO_BATTERS));
        assertEquals(70, BasedOnPreviousSpellBowlerChooser.expectedRating(side.players().get(1), MatchStage.NO_MATCH, NO_BATTERS));
    }

    private static Player batter(String name, BattingHand hand) {
        return Players.named(name).batting(50, hand).bowling(0).build();
    }

    private static final Player LEFT_HANDER = batter("Lefty", BattingHand.LEFT);
    private static final Player OTHER_LEFT_HANDER = batter("Other lefty", BattingHand.LEFT);
    private static final Player RIGHT_HANDER = batter("Righty", BattingHand.RIGHT);

    private static Player against(String name, int seam, int spin) {
        return Players.named(name).batting(new BattingAttributes(70, seam, spin, 70, 70, BattingHand.RIGHT))
                .bowling(0).build();
    }

    private static final Player WEAK_AGAINST_SPIN = against("Weak against spin", 75, 40);
    private static final Player WEAK_AGAINST_SEAM = against("Weak against seam", 40, 75);

    @Test
    void theBowlerABatterIsWeakAgainstComesOn() {
        Team side = seamerAndSpinner(76, 70);
        assertEquals("Seamer", objUnderTest.choose(side, ImmutableList.of(), Integer.MAX_VALUE, MatchStage.NO_MATCH,
                List.of(RIGHT_HANDER, RIGHT_HANDER)).name());
        assertEquals("Spinner", objUnderTest.choose(side, ImmutableList.of(), Integer.MAX_VALUE, MatchStage.NO_MATCH,
                List.of(WEAK_AGAINST_SPIN, WEAK_AGAINST_SPIN)).name());
        Team spinFirst = seamerAndSpinner(70, 76);
        assertEquals("Seamer", objUnderTest.choose(spinFirst, ImmutableList.of(), Integer.MAX_VALUE,
                MatchStage.NO_MATCH, List.of(WEAK_AGAINST_SEAM, WEAK_AGAINST_SEAM)).name());
    }

    @Test
    void eachBatterWeakAgainstABowlersKindCountsForHalfWhatItCostsThem() {
        Team side = seamerAndSpinner(50, 50);
        Player seamer = side.players().get(0);
        Player spinner = side.players().get(1);
        // 30 points weaker than their overall rating, half of which counts in each edge, and half of that for one end
        assertEquals(57.5, BasedOnPreviousSpellBowlerChooser.expectedRating(spinner, MatchStage.NO_MATCH,
                List.of(WEAK_AGAINST_SPIN, RIGHT_HANDER)), 1e-9);
        assertEquals(65, BasedOnPreviousSpellBowlerChooser.expectedRating(spinner, MatchStage.NO_MATCH,
                List.of(WEAK_AGAINST_SPIN, WEAK_AGAINST_SPIN)), 1e-9);
        assertEquals(50, BasedOnPreviousSpellBowlerChooser.expectedRating(seamer, MatchStage.NO_MATCH,
                List.of(WEAK_AGAINST_SPIN, WEAK_AGAINST_SPIN)), 1e-9, "a strength costs nothing");
        assertEquals(57.5, BasedOnPreviousSpellBowlerChooser.expectedRating(seamer, MatchStage.NO_MATCH,
                List.of(WEAK_AGAINST_SEAM, RIGHT_HANDER)), 1e-9);
    }

    @Test
    void offSpinnerIsPreferredToLeftHandersAheadOfASlightlyBetterSeamer() {
        // The test side's spinner is a right-arm off-spinner, who turns the ball away from left-handers
        Team side = seamerAndSpinner(72, 70);
        assertEquals("Seamer", objUnderTest.choose(side, ImmutableList.of(), Integer.MAX_VALUE, MatchStage.NO_MATCH,
                List.of(RIGHT_HANDER, RIGHT_HANDER)).name());
        assertEquals("Spinner", objUnderTest.choose(side, ImmutableList.of(), Integer.MAX_VALUE, MatchStage.NO_MATCH,
                List.of(LEFT_HANDER, OTHER_LEFT_HANDER)).name());
    }

    @Test
    void eachBatterTheBallTurnsAwayFromCountsForHalfTheMatchup() {
        Player offSpinner = seamerAndSpinner(50, 50).players().get(1);
        double none = BasedOnPreviousSpellBowlerChooser.expectedRating(offSpinner, MatchStage.NO_MATCH,
                List.of(RIGHT_HANDER, RIGHT_HANDER));
        double one = BasedOnPreviousSpellBowlerChooser.expectedRating(offSpinner, MatchStage.NO_MATCH,
                List.of(LEFT_HANDER, RIGHT_HANDER));
        double both = BasedOnPreviousSpellBowlerChooser.expectedRating(offSpinner, MatchStage.NO_MATCH,
                List.of(LEFT_HANDER, OTHER_LEFT_HANDER));
        assertEquals(50, none);
        assertEquals(50 + BasedOnPreviousSpellBowlerChooser.TURNING_AWAY_PREFERENCE / 2, one);
        assertEquals(50 + BasedOnPreviousSpellBowlerChooser.TURNING_AWAY_PREFERENCE, both);
    }

    @Test
    void seamersAreJudgedTheSameWhicheverHandTheBattersUse() {
        Player seamer = seamerAndSpinner(50, 50).players().getFirst();
        assertEquals(50, BasedOnPreviousSpellBowlerChooser.expectedRating(seamer, MatchStage.NO_MATCH,
                List.of(LEFT_HANDER, OTHER_LEFT_HANDER)));
    }

    @Test
    void aMatchupDoesNotEndASpellEarly() {
        // The seamer is two overs into a spell from this end when two left-handers come together
        Team side = seamerAndSpinner(72, 70);
        Player seamer = side.players().get(0);
        Player rest = side.players().get(2);
        ImmutableList<Over> overs = ImmutableList.of(
                new Over(seamer, ImmutableList.of(), LEFT_HANDER, OTHER_LEFT_HANDER),
                new Over(rest, ImmutableList.of(), LEFT_HANDER, OTHER_LEFT_HANDER),
                new Over(seamer, ImmutableList.of(), LEFT_HANDER, OTHER_LEFT_HANDER),
                new Over(rest, ImmutableList.of(), LEFT_HANDER, OTHER_LEFT_HANDER));
        assertEquals(seamer, objUnderTest.choose(side, overs, Integer.MAX_VALUE, MatchStage.NO_MATCH,
                List.of(LEFT_HANDER, OTHER_LEFT_HANDER)));
    }

    private static Player againstTheShortBall(String name, int shortBall) {
        return Players.named(name).batting(70).shortBall(shortBall).bowling(0).build();
    }

    private static final Player WEAK_AGAINST_BOUNCERS = againstTheShortBall("Weak", 30);
    private static final Player STRONG_AGAINST_BOUNCERS = againstTheShortBall("Strong", 100);

    private static Player bowler(String name, BowlingStyle style, int rating, int speed) {
        return Players.named(name).batting(0).bowling(rating, BowlingArm.RIGHT, style, speed).build();
    }

    @Test
    void theQuickestBowlerComesOnToABatterWeakAgainstTheShortBall() {
        Player slower = bowler("Slower", BowlingStyle.FAST_MEDIUM, 74, 80);
        Player quickest = bowler("Quickest", BowlingStyle.FAST, 70, 90);
        ImmutableList.Builder<Player> builder = ImmutableList.<Player>builder().add(slower, quickest);
        IntStream.range(0, 9).forEach(i -> builder.add(bowler("Rest " + i, BowlingStyle.MEDIUM, 0, 70)));
        Team side = new Team(builder.build(), "Pace", 1);
        assertEquals(slower, objUnderTest.choose(side, ImmutableList.of(), Integer.MAX_VALUE, MatchStage.NO_MATCH,
                List.of(STRONG_AGAINST_BOUNCERS, STRONG_AGAINST_BOUNCERS)));
        assertEquals(quickest, objUnderTest.choose(side, ImmutableList.of(), Integer.MAX_VALUE, MatchStage.NO_MATCH,
                List.of(WEAK_AGAINST_BOUNCERS, STRONG_AGAINST_BOUNCERS)));
    }

    @Test
    void eachBatterWeakAgainstTheShortBallCountsForHalfWhatItIsWorth() {
        Player quick = bowler("Quick", BowlingStyle.FAST, 50, 90);
        // 40 points weaker than their overall rating, half of which counts at full pace, and half of that for one end
        assertEquals(60, BasedOnPreviousSpellBowlerChooser.expectedRating(quick, MatchStage.NO_MATCH,
                List.of(WEAK_AGAINST_BOUNCERS, STRONG_AGAINST_BOUNCERS)));
        assertEquals(70, BasedOnPreviousSpellBowlerChooser.expectedRating(quick, MatchStage.NO_MATCH,
                List.of(WEAK_AGAINST_BOUNCERS, WEAK_AGAINST_BOUNCERS)));
        assertEquals(50, BasedOnPreviousSpellBowlerChooser.expectedRating(quick, MatchStage.NO_MATCH,
                List.of(STRONG_AGAINST_BOUNCERS, STRONG_AGAINST_BOUNCERS)), "a strength costs nothing");
    }

    @Test
    void theShortBallIsNoThreatFromSpinOrGentlePace() {
        List<Player> weak = List.of(WEAK_AGAINST_BOUNCERS, WEAK_AGAINST_BOUNCERS);
        for (Player gentle : List.of(bowler("Medium", BowlingStyle.MEDIUM, 50, 70),
                bowler("Spinner", BowlingStyle.FINGER_SPIN, 50, 90))) {
            assertEquals(BasedOnPreviousSpellBowlerChooser.expectedRating(gentle, MatchStage.NO_MATCH, NO_BATTERS),
                    BasedOnPreviousSpellBowlerChooser.expectedRating(gentle, MatchStage.NO_MATCH, weak),
                    gentle.name());
        }
    }

    @Test
    void aOneDaySpinnerBowlsTheMiddleOversAndASeamerTheDeath() {
        MatchStage t20 = afterLunch(0.5).withMatchType(MatchType.TWENTY_OVER);
        assertEquals(0, BasedOnPreviousSpellBowlerChooser.phasePreference(t20, 3), "the powerplay");
        assertEquals(BasedOnPreviousSpellBowlerChooser.MIDDLE_OVERS_SPIN_PREFERENCE,
                BasedOnPreviousSpellBowlerChooser.phasePreference(t20, 10));
        assertEquals(-BasedOnPreviousSpellBowlerChooser.MIDDLE_OVERS_SPIN_PREFERENCE,
                BasedOnPreviousSpellBowlerChooser.phasePreference(t20, 18));
        assertEquals(0, BasedOnPreviousSpellBowlerChooser.phasePreference(afterLunch(0.5), 10), "a Test");
        assertEquals(0, BasedOnPreviousSpellBowlerChooser.phasePreference(
                MatchStage.NO_MATCH.withMatchType(MatchType.TWENTY_OVER), 10), "an innings outside a match");
    }

    @Test
    void deathBowlersAreCreditedAtTheDeath() {
        MatchStage t20 = afterLunch(0.5).withMatchType(MatchType.TWENTY_OVER);
        BowlingAttributes death = new BowlingAttributes(70).withStaminaAndDeath(70, 90);
        assertEquals(20 * AttributeBasedBallCalculator.DEATH_WEIGHT,
                BasedOnPreviousSpellBowlerChooser.deathPreference(death, t20, 18), 1e-9);
        assertEquals(0, BasedOnPreviousSpellBowlerChooser.deathPreference(death, t20, 10), "the middle overs");
        assertEquals(0, BasedOnPreviousSpellBowlerChooser.deathPreference(death, afterLunch(0.5), 10), "a Test");
        assertEquals(0, BasedOnPreviousSpellBowlerChooser.deathPreference(death,
                MatchStage.NO_MATCH.withMatchType(MatchType.TWENTY_OVER), 18), "an innings outside a match");
    }

    private static MatchStage afterLunch(double progress) {
        return new MatchStage(progress, false);
    }

    @Test
    void aSpinnerBowlsAtTheEndWithRoughOutsideTheOffStump() {
        Player seamer = bowler("Seamer", BowlingStyle.MEDIUM, 55, 70);
        Player spinner = bowler("Spinner", BowlingStyle.FINGER_SPIN, 50, 55);
        ImmutableList.Builder<Player> builder = ImmutableList.<Player>builder().add(seamer, spinner);
        IntStream.range(0, 9).forEach(i -> builder.add(bowler("Rest " + i, BowlingStyle.MEDIUM, 0, 70)));
        Team side = new Team(builder.build(), "Rough", 1);
        // Left-handers, whom an off-spinner turns away from, are left out so that only the rough tells
        List<Player> batters = List.of(STRONG_AGAINST_BOUNCERS, STRONG_AGAINST_BOUNCERS);
        // The first over is bowled from end A, so lands at end B; a right-hander's off side is negative there
        Footmarks atB = new Footmarks(List.of(new Footmarks.Rough(End.B, new PitchSpot(3.5, -40), 0.5)));
        Footmarks atA = new Footmarks(List.of(new Footmarks.Rough(End.A, new PitchSpot(3.5, -40), 0.5)));

        assertEquals(spinner, objUnderTest.choose(side, ImmutableList.of(), Integer.MAX_VALUE,
                MatchStage.NO_MATCH.withFootmarks(atB), batters));
        assertEquals(seamer, objUnderTest.choose(side, ImmutableList.of(), Integer.MAX_VALUE,
                MatchStage.NO_MATCH.withFootmarks(atA), batters));
        // The second over comes from the other end, so it's the rough at end A that it lands in
        Player other = side.players().getLast();
        ImmutableList<Over> one = ImmutableList.of(new Over(other, ImmutableList.of(), batters.get(0), batters.get(1)));
        assertEquals(spinner, objUnderTest.choose(side, one, Integer.MAX_VALUE,
                MatchStage.NO_MATCH.withFootmarks(atA), batters));
        assertEquals(seamer, objUnderTest.choose(side, one, Integer.MAX_VALUE,
                MatchStage.NO_MATCH.withFootmarks(atB), batters));
    }

    @Test
    void aChooserThatFollowsTheInningsChoosesAsOneThatReadsAllOfIt() {
        BasedOnPreviousSpellBowlerChooser following =
                new BasedOnPreviousSpellBowlerChooser(new Workload.Following());
        // A day of a Test with lunch and tea, so that spells, rests and breaks all come into it
        MatchStage stage = new MatchStage(0.3, false, new Workload(ImmutableMap.of(), 0, 30));
        ImmutableList<Over> overs = ImmutableList.of();
        for (int over = 0; over < 90; over++) {
            Player chosen = objUnderTest.choose(team, overs, Integer.MAX_VALUE, stage, NO_BATTERS);

            assertEquals(chosen, following.choose(team, overs, Integer.MAX_VALUE, stage, NO_BATTERS),
                    "after " + over + " overs");
            overs = append(overs, over(players.indexOf(chosen), over % 7 == 0));
        }
    }

    @Test
    void theBowlerWhoKeepsGettingABatterOutIsBroughtOn() {
        Team side = seamerAndSpinner(70, 65);
        MatchStage fresh = afterLunch(0.5);
        assertEquals("Seamer", objUnderTest.choose(side, oldBall(side), 100, fresh, List.of(batter)).name());

        MatchStage remembering = fresh.withHistory(new HeadToHead(
                Map.of(batter.name(), Map.of("Spinner", new Dismissals(4, 0)))));

        assertEquals("Spinner", objUnderTest.choose(side, oldBall(side), 100, remembering, List.of(batter)).name());
    }

    @Test
    void onceProvesNothingAndALongHistoryCountsOnlySoFar() {
        Player spinner = seamerAndSpinner(70, 65).players().get(1);

        assertEquals(0, history(spinner, 1));
        assertEquals(BasedOnPreviousSpellBowlerChooser.HISTORY_PREFERENCE, history(spinner, 2));
        assertEquals(history(spinner, 4), history(spinner, 12));
    }

    private double history(Player bowler, int times) {
        MatchStage stage = afterLunch(0.5).withHistory(new HeadToHead(
                Map.of(batter.name(), Map.of(bowler.name(), new Dismissals(times, 0)))));
        return BasedOnPreviousSpellBowlerChooser.historyPreference(bowler, stage, List.of(batter));
    }
}
