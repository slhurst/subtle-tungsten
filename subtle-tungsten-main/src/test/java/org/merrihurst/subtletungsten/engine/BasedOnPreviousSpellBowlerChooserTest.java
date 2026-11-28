package org.merrihurst.subtletungsten.engine;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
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
        assertEquals(players.get(0), objUnderTest.apply(team, ImmutableList.of()), "Should choose the best bowler for over 1");
    }

    @Test
    void testChoose_secondOver() {
        assertEquals(players.get(1), objUnderTest.apply(team, ImmutableList.of(overBowler1)), "Should choose the best bowler for over 2");
    }

    @Test
    void testChoose_thirdOverAndFourthOvers() {
        assertEquals(players.get(0), objUnderTest.apply(team, ImmutableList.of(overBowler1, overBowler2)),
                "Should choose the best bowler for over 3");
        assertEquals(players.get(1), objUnderTest.apply(team, ImmutableList.of(overBowler1, overBowler2, overBowler1)),
                "Should choose the best bowler for over 4");
    }

    @Test
    void testChoose_endOfSpellNoWickets() {
        ImmutableList<Over> tenOvers = twoFiveOverSpells(overBowler1);

        assertEquals(players.get(2), objUnderTest.apply(team, tenOvers), "Should choose the best bowler for over 11");
        assertEquals(players.get(3), objUnderTest.apply(team, append(tenOvers, overBowler3)), "Should choose the best bowler for over 12");
        assertEquals(players.get(2), objUnderTest.apply(team, append(tenOvers, overBowler3, overBowler4)), "Should choose the best bowler for over 13");
        assertEquals(players.get(3), objUnderTest.apply(team, append(tenOvers, overBowler3, overBowler4, overBowler3)), "Should choose the best bowler for over 14");
    }

    @Test
    void testChoose_endOfSpellOneWicket() {
        // Bowler 1's most recent over took a wicket, which earns one more over in the spell
        ImmutableList<Over> tenOvers = append(twoFiveOverSpells(overBowler1).subList(0, 8), over(0, true), overBowler2);

        assertEquals(players.get(0), objUnderTest.apply(team, tenOvers), "Should choose the best bowler for over 11");
        assertEquals(players.get(2), objUnderTest.apply(team, append(tenOvers, overBowler1)), "Should choose the best bowler for over 12");
        assertEquals(players.get(3), objUnderTest.apply(team, append(tenOvers, overBowler1, overBowler3)), "Should choose the best bowler for over 13");
    }
}
