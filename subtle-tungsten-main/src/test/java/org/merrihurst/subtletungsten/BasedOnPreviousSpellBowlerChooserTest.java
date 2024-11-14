package org.merrihurst.subtletungsten;

import com.google.common.collect.ImmutableList;
import org.easymock.EasyMock;
import org.easymock.IMocksControl;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import static org.easymock.EasyMock.*;

class BasedOnPreviousSpellBowlerChooserTest {

    private final BasedOnPreviousSpellBowlerChooser objUnderTest = new BasedOnPreviousSpellBowlerChooser();
    private final ImmutableList<Player> players = ImmutableList.of(new Player("1", new BattingAttributes(0), new BowlingAttributes(90)),
            new Player("2", new BattingAttributes(0), new BowlingAttributes(80)),
            new Player("3", new BattingAttributes(0), new BowlingAttributes(70)),
            new Player("4", new BattingAttributes(0), new BowlingAttributes(70)),
            new Player("5", new BattingAttributes(0), new BowlingAttributes(60)),
            new Player("6", new BattingAttributes(0), new BowlingAttributes(50)),
            new Player("7", new BattingAttributes(0), new BowlingAttributes(40)),
            new Player("8", new BattingAttributes(0), new BowlingAttributes(30)),
            new Player("9", new BattingAttributes(0), new BowlingAttributes(20)),
            new Player("10", new BattingAttributes(0), new BowlingAttributes(10)),
            new Player("11", new BattingAttributes(0), new BowlingAttributes(10)));

    private final IMocksControl mocksControl = EasyMock.createControl();
    private Team team;
    private final Player batter = mocksControl.createMock(Player.class);

    @BeforeEach
    public void setup() {
        team = new Team(players, "Bob", 1);
    }

    @Test
    void testChoose_firstOver() {
        Player choose = objUnderTest.apply(team, ImmutableList.of());
        Assertions.assertEquals(players.get(0), choose, "Should choose the best bowler for over 1");
    }

    @Test
    void testChoose_secondOver() {
        Over over = mocksControl.createMock(Over.class);
        expect(over.getBowler()).andStubReturn(players.get(0));
        mocksControl.replay();

        Player choose = objUnderTest.apply(team, ImmutableList.of(over));
        Assertions.assertEquals(players.get(1), choose, "Should choose the best bowler for over 2");
    }

    @Test
    void testChoose_thirdOverAndFourthOvers() {
        Over overBowler1 = mocksControl.createMock(Over.class);
        expect(overBowler1.getBowler()).andStubReturn(players.get(0));
        expect(overBowler1.getBallResults()).andStubReturn(ImmutableList.of(new BallResult(4, false, batter, null)));
        Over overBowler2 = mocksControl.createMock(Over.class);
        expect(overBowler2.getBowler()).andStubReturn(players.get(1));
        expect(overBowler2.getBallResults()).andStubReturn(ImmutableList.of(new BallResult(4, false, batter, null)));
        mocksControl.replay();

        Player choose = objUnderTest.apply(team, ImmutableList.of(overBowler1, overBowler2));
        Assertions.assertEquals(players.get(0), choose, "Should choose the best bowler for over 3");

        Player choose2 = objUnderTest.apply(team, ImmutableList.of(overBowler1, overBowler2, overBowler1));
        Assertions.assertEquals(players.get(1), choose2, "Should choose the best bowler for over 4");
    }

    @Test
    void testChoose_endOfSpellNoWickets() {
        Over overBowler1 = mocksControl.createMock(Over.class);
        expect(overBowler1.getBowler()).andStubReturn(players.get(0));
        expect(overBowler1.getBallResults()).andStubReturn(ImmutableList.of(new BallResult(4, false, batter, null)));
        Over overBowler2 = mocksControl.createMock(Over.class);
        expect(overBowler2.getBowler()).andStubReturn(players.get(1));
        expect(overBowler2.getBallResults()).andStubReturn(ImmutableList.of(new BallResult(4, false, batter, null)));
        Over overBowler3 = mocksControl.createMock(Over.class);
        expect(overBowler3.getBowler()).andStubReturn(players.get(2));
        expect(overBowler3.getBallResults()).andStubReturn(ImmutableList.of(new BallResult(4, false, batter, null)));
        Over overBowler4 = mocksControl.createMock(Over.class);
        expect(overBowler4.getBowler()).andStubReturn(players.get(3));
        expect(overBowler4.getBallResults()).andStubReturn(ImmutableList.of(new BallResult(4, false, batter, null)));
        mocksControl.replay();

        Player choose = objUnderTest.apply(team, ImmutableList.of(overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2));
        Assertions.assertEquals(players.get(2), choose, "Should choose the best bowler for over 11");

        Player choose2 = objUnderTest.apply(team, ImmutableList.of(overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler3));
        Assertions.assertEquals(players.get(3), choose2, "Should choose the best bowler for over 12");

        Player choose3 = objUnderTest.apply(team, ImmutableList.of(overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler3, overBowler4));
        Assertions.assertEquals(players.get(2), choose3, "Should choose the best bowler for over 13");

        Player choose4 = objUnderTest.apply(team, ImmutableList.of(overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler3, overBowler4, overBowler3));
        Assertions.assertEquals(players.get(3), choose4, "Should choose the best bowler for over 14");
    }

    @Test
    void testChoose_endOfSpellOneWicket() {
        Over overBowler1 = mocksControl.createMock(Over.class);
        expect(overBowler1.getBowler()).andStubReturn(players.get(0));
        expect(overBowler1.getBallResults()).andReturn(ImmutableList.of(new BallResult(4, true, batter, WicketType.BOWLED)));
        expect(overBowler1.getBallResults()).andStubReturn(ImmutableList.of(new BallResult(4, false, batter, null)));
        Over overBowler2 = mocksControl.createMock(Over.class);
        expect(overBowler2.getBowler()).andStubReturn(players.get(1));
        expect(overBowler2.getBallResults()).andStubReturn(ImmutableList.of(new BallResult(4, false, batter, null)));
        Over overBowler3 = mocksControl.createMock(Over.class);
        expect(overBowler3.getBowler()).andStubReturn(players.get(2));
        expect(overBowler3.getBallResults()).andStubReturn(ImmutableList.of(new BallResult(4, false, batter, null)));
        Over overBowler4 = mocksControl.createMock(Over.class);
        expect(overBowler4.getBowler()).andStubReturn(players.get(3));
        expect(overBowler4.getBallResults()).andStubReturn(ImmutableList.of(new BallResult(4, false, batter, null)));
        mocksControl.replay();

        Player choose = objUnderTest.apply(team, ImmutableList.of(overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2));
        Assertions.assertEquals(players.get(0), choose, "Should choose the best bowler for over 11");

        Player choose2 = objUnderTest.apply(team, ImmutableList.of(overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler1));
        Assertions.assertEquals(players.get(2), choose2, "Should choose the best bowler for over 12");

        Player choose3 = objUnderTest.apply(team, ImmutableList.of(overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler2, overBowler1, overBowler3));
        Assertions.assertEquals(players.get(3), choose3, "Should choose the best bowler for over 13");
    }
}