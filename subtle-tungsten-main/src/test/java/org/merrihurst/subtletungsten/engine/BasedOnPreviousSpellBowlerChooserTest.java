package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BasedOnPreviousSpellBowlerChooserTest {

    private static final int[] BOWLING_RATINGS = {90, 80, 70, 70, 60, 50, 40, 30, 20, 10, 10};

    private final BasedOnPreviousSpellBowlerChooser objUnderTest = new BasedOnPreviousSpellBowlerChooser();
    private final ImmutableList<Player> players = IntStream.range(0, BOWLING_RATINGS.length)
            // Fast bowlers, who tire after a five-over spell
            .mapToObj(i -> new Player(Integer.toString(i + 1), new BattingAttributes(0),
                    new BowlingAttributes(BOWLING_RATINGS[i], BowlingArm.RIGHT, BowlingStyle.FAST)))
            .collect(ImmutableList.toImmutableList());
    private final Team team = new Team(players, "Bob", 1);
    private final Player batter = new Player("Batter", new BattingAttributes(0), new BowlingAttributes(0));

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
        return objUnderTest.choose(side, previousOvers, Integer.MAX_VALUE, stage);
    }

    /** Overs by {@code players.get(i)} for each index, in order. */
    private ImmutableList<Over> overs(int... bowlerIndexes) {
        return IntStream.of(bowlerIndexes).mapToObj(i -> over(i, false)).collect(ImmutableList.toImmutableList());
    }

    @Test
    void computerRestsBowlerWhoHasBowledFourOversInT20() {
        ImmutableList<Over> eightOvers = overs(0, 1, 0, 1, 0, 1, 0, 1);
        assertEquals(players.get(0), unlimited(team, eightOvers, MatchStage.NO_MATCH), "four overs into a spell");
        assertEquals(players.get(2), objUnderTest.choose(team, eightOvers, 4, MatchStage.NO_MATCH),
                "the spell ends early once the bowler has bowled out");
    }

    @Test
    void partTimerBowlsOnceTheFrontLineHaveBowledOut() {
        ImmutableList<Over> overs = overs(0, 1, 0, 1, 0, 1, 0, 1, 2, 3, 2, 3, 2, 3, 2, 3, 4);
        assertEquals(players.get(5), objUnderTest.choose(team, overs, 4, MatchStage.NO_MATCH),
                "the best bowler left who didn't bowl either of the last two overs");
    }

    @Test
    void bowlerComesStraightBackWhenNobodyFreshHasOversLeft() {
        // Everyone but the second-best bowler has bowled both their overs, and they bowled the last over but one from
        // this end, so would normally be rested
        ImmutableList<Over> overs = overs(0, 0, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 10, 1, 9, 10);
        assertEquals(players.get(1), objUnderTest.choose(team, overs, 2, MatchStage.NO_MATCH));
    }

    @Test
    void runningOutOfBowlersFailsLoudly() {
        // A real innings can't get here, but if it did, a null bowler would only fail later and less clearly
        ImmutableList<Over> everyoneOnce = overs(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
        assertThrows(IllegalStateException.class, () -> objUnderTest.choose(team, everyoneOnce, 1, MatchStage.NO_MATCH));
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

    /** A side with one seamer and one spinner worth bowling, and nine others who barely bowl. */
    private Team seamerAndSpinner(int seamerRating, int spinnerRating) {
        Player seamer = new Player("Seamer", new BattingAttributes(0), new BowlingAttributes(seamerRating));
        Player spinner = new Player("Spinner", new BattingAttributes(0),
                new BowlingAttributes(spinnerRating, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN));
        ImmutableList.Builder<Player> side = ImmutableList.<Player>builder().add(seamer, spinner);
        IntStream.range(0, 9).forEach(i -> side.add(new Player("Rest " + i, new BattingAttributes(0), new BowlingAttributes(0))));
        return new Team(side.build(), "Bob", 1);
    }

    @Test
    void seamerOpensOnAFreshPitchAheadOfABetterSpinner() {
        Team side = seamerAndSpinner(65, 70);
        assertEquals("Seamer", unlimited(side, ImmutableList.of(), afterLunch(0)).name());
    }

    @Test
    void spinnerIsPreferredLateInTheMatchAheadOfABetterSeamer() {
        Team side = seamerAndSpinner(70, 65);
        assertEquals("Spinner", unlimited(side, ImmutableList.of(), afterLunch(1)).name());
    }

    @Test
    void halfwayThroughTheBetterRatedBowlerIsPreferred() {
        assertEquals("Spinner", unlimited(seamerAndSpinner(69, 70), ImmutableList.of(), afterLunch(0.5)).name());
        assertEquals("Seamer", unlimited(seamerAndSpinner(70, 69), ImmutableList.of(), MatchStage.NO_MATCH).name());
    }

    @Test
    void aMuchBetterSpinnerStillOpensOnAFreshPitch() {
        assertEquals("Spinner", unlimited(seamerAndSpinner(60, 85), ImmutableList.of(), afterLunch(0)).name());
    }

    @Test
    void progressOutsideTheMatchIsTreatedAsItsStartOrEnd() {
        Player spinner = seamerAndSpinner(50, 50).players().get(1);
        assertEquals(BasedOnPreviousSpellBowlerChooser.expectedRating(spinner, afterLunch(0)),
                BasedOnPreviousSpellBowlerChooser.expectedRating(spinner, afterLunch(-1)));
        assertEquals(BasedOnPreviousSpellBowlerChooser.expectedRating(spinner, afterLunch(1)),
                BasedOnPreviousSpellBowlerChooser.expectedRating(spinner, afterLunch(2)));
    }

    @Test
    void seamerIsPreferredFirstThingInTheMorningIfNearlyAsGood() {
        Team side = seamerAndSpinner(66, 70);
        assertEquals("Seamer", unlimited(side, ImmutableList.of(), new MatchStage(0.5, true)).name());
        assertEquals("Spinner", unlimited(side, ImmutableList.of(), afterLunch(0.5)).name());
    }

    @Test
    void theMorningDoesNotOutweighAWornPitch() {
        Team side = seamerAndSpinner(70, 65);
        assertEquals("Spinner", unlimited(side, ImmutableList.of(), new MatchStage(1, true)).name());
    }

    @Test
    void outsideAMatchEveryBowlerIsJudgedByRatingAlone() {
        Team side = seamerAndSpinner(60, 70);
        assertEquals(60, BasedOnPreviousSpellBowlerChooser.expectedRating(side.players().get(0), MatchStage.NO_MATCH));
        assertEquals(70, BasedOnPreviousSpellBowlerChooser.expectedRating(side.players().get(1), MatchStage.NO_MATCH));
    }

    private static MatchStage afterLunch(double progress) {
        return new MatchStage(progress, false);
    }
}
