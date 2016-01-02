package org.merrihurst.gameengine;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import org.easymock.EasyMock;
import org.easymock.IMocksControl;
import org.junit.Before;
import org.junit.Test;
import org.merrihurst.gameengine.model.Result;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.model.players.Team;
import org.merrihurst.gameengine.model.scorekeeping.Innings;
import org.merrihurst.gameengine.model.scorekeeping.Over;

import static org.easymock.EasyMock.anyObject;
import static org.easymock.EasyMock.expect;
import static org.junit.Assert.*;

public class InningsCalculatorTest {

    private InningsCalculator objUnderTest;
    private OverCalculator overCalculator;
    private final IMocksControl mocksControl = EasyMock.createControl();
    private Team battingTeam;
    private Team bowlingTeam;

    @Before
    public void setup() {
        overCalculator = mocksControl.createMock(OverCalculator.class);
        objUnderTest = new InningsCalculator(overCalculator);

        ImmutableList.Builder<Player> builder = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            builder.add(new Player("Player " + i));
        }
        battingTeam = new Team(builder.build());
        ImmutableList.Builder<Player> builder2 = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            builder2.add(new Player("Bowler " + i));
        }
        bowlingTeam = new Team(builder2.build());
    }

    @Test
    public void testCalculateInnings_allOut_for5_in2Overs() throws Exception {
        expect(overCalculator.calculateOver(anyObject(Team.class), anyObject(Player.class), anyObject(Player.class), anyObject(Player.class)))
                .andReturn(new Over(new Player("AN Bowler"),
                        ImmutableList.of(new Player("Player 1"), new Player("Player 3"), new Player("Player 3"), new Player("Player 4"), new Player("Player 5"), new Player("Player 6")),
                        ImmutableList.of(new Result(0, true), new Result(2, false), new Result(0, true), new Result(0, true), new Result(0, true), new Result(0, true)),
                        ImmutableSet.of(new Player("Player 2"), new Player("Player 7"))));
        expect(overCalculator.calculateOver(anyObject(Team.class), anyObject(Player.class), anyObject(Player.class), anyObject(Player.class)))
                .andReturn(new Over(new Player("AN Bowler"),
                        ImmutableList.of(new Player("Player 2"), new Player("Player 8"), new Player("Player 9"), new Player("Player 7"), new Player("Player 10"), new Player("Player 11")),
                        ImmutableList.of(new Result(0, true), new Result(0, true), new Result(3, false), new Result(0, true), new Result(0, true), new Result(0, true)),
                        ImmutableSet.of(new Player("Player 9"))));
        mocksControl.replay();

        Innings innings = objUnderTest.calculateNewInnings(bowlingTeam, battingTeam, (a, b) -> new Player("AN Bowler"));
        assertEquals("Wrong number of runs", 5, innings.runs);
        assertEquals("Wrong number of wickets", 10, innings.wickets);
        assertEquals("Wrong number of overs", 2, innings.overs.size());

    }
}