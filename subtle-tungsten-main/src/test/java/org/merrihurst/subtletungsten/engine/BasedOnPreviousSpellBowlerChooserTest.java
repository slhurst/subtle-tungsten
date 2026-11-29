package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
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

class BasedOnPreviousSpellBowlerChooserTest {

    private static final int[] BOWLING_RATINGS = {90, 80, 70, 70, 60, 50, 40, 30, 20, 10, 10};

    private final BasedOnPreviousSpellBowlerChooser objUnderTest = new BasedOnPreviousSpellBowlerChooser();
    private final ImmutableList<Player> players = IntStream.range(0, BOWLING_RATINGS.length)
            .mapToObj(i -> new Player(Integer.toString(i + 1), new BattingAttributes(0), new BowlingAttributes(BOWLING_RATINGS[i])))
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

    @Test
    void testChoose_firstOver() {
        assertEquals(players.get(0), objUnderTest.choose(team, ImmutableList.of(), MatchStage.NO_MATCH), "Should choose the best bowler for over 1");
    }

    @Test
    void testChoose_secondOver() {
        assertEquals(players.get(1), objUnderTest.choose(team, ImmutableList.of(overBowler1), MatchStage.NO_MATCH), "Should choose the best bowler for over 2");
    }

    @Test
    void testChoose_thirdOverAndFourthOvers() {
        assertEquals(players.get(0), objUnderTest.choose(team, ImmutableList.of(overBowler1, overBowler2), MatchStage.NO_MATCH),
                "Should choose the best bowler for over 3");
        assertEquals(players.get(1), objUnderTest.choose(team, ImmutableList.of(overBowler1, overBowler2, overBowler1), MatchStage.NO_MATCH),
                "Should choose the best bowler for over 4");
    }

    @Test
    void testChoose_endOfSpellNoWickets() {
        ImmutableList<Over> tenOvers = twoFiveOverSpells(overBowler1);

        assertEquals(players.get(2), objUnderTest.choose(team, tenOvers, MatchStage.NO_MATCH), "Should choose the best bowler for over 11");
        assertEquals(players.get(3), objUnderTest.choose(team, append(tenOvers, overBowler3), MatchStage.NO_MATCH), "Should choose the best bowler for over 12");
        assertEquals(players.get(2), objUnderTest.choose(team, append(tenOvers, overBowler3, overBowler4), MatchStage.NO_MATCH), "Should choose the best bowler for over 13");
        assertEquals(players.get(3), objUnderTest.choose(team, append(tenOvers, overBowler3, overBowler4, overBowler3), MatchStage.NO_MATCH), "Should choose the best bowler for over 14");
    }

    @Test
    void testChoose_endOfSpellOneWicket() {
        // Bowler 1's most recent over took a wicket, which earns one more over in the spell
        ImmutableList<Over> tenOvers = append(twoFiveOverSpells(overBowler1).subList(0, 8), over(0, true), overBowler2);

        assertEquals(players.get(0), objUnderTest.choose(team, tenOvers, MatchStage.NO_MATCH), "Should choose the best bowler for over 11");
        assertEquals(players.get(2), objUnderTest.choose(team, append(tenOvers, overBowler1), MatchStage.NO_MATCH), "Should choose the best bowler for over 12");
        assertEquals(players.get(3), objUnderTest.choose(team, append(tenOvers, overBowler1, overBowler3), MatchStage.NO_MATCH), "Should choose the best bowler for over 13");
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
        assertEquals("Seamer", objUnderTest.choose(side, ImmutableList.of(), afterLunch(0)).name());
    }

    @Test
    void spinnerIsPreferredLateInTheMatchAheadOfABetterSeamer() {
        Team side = seamerAndSpinner(70, 65);
        assertEquals("Spinner", objUnderTest.choose(side, ImmutableList.of(), afterLunch(1)).name());
    }

    @Test
    void halfwayThroughTheBetterRatedBowlerIsPreferred() {
        assertEquals("Spinner", objUnderTest.choose(seamerAndSpinner(69, 70), ImmutableList.of(), afterLunch(0.5)).name());
        assertEquals("Seamer", objUnderTest.choose(seamerAndSpinner(70, 69), ImmutableList.of(), MatchStage.NO_MATCH).name());
    }

    @Test
    void aMuchBetterSpinnerStillOpensOnAFreshPitch() {
        assertEquals("Spinner", objUnderTest.choose(seamerAndSpinner(60, 85), ImmutableList.of(), afterLunch(0)).name());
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
        assertEquals("Seamer", objUnderTest.choose(side, ImmutableList.of(), new MatchStage(0.5, true)).name());
        assertEquals("Spinner", objUnderTest.choose(side, ImmutableList.of(), afterLunch(0.5)).name());
    }

    @Test
    void theMorningDoesNotOutweighAWornPitch() {
        Team side = seamerAndSpinner(70, 65);
        assertEquals("Spinner", objUnderTest.choose(side, ImmutableList.of(), new MatchStage(1, true)).name());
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
