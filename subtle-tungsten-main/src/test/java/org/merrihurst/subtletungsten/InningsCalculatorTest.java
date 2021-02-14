package org.merrihurst.subtletungsten;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import org.easymock.Capture;
import org.easymock.EasyMock;
import org.easymock.IMocksControl;
import org.junit.Before;
import org.junit.Test;
import org.merrihurst.subtletungsten.eventbased.ShouldDeclare;
import org.merrihurst.subtletungsten.eventbased.event.NewInningsEvent;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.repository.MatchRepository;

import java.util.UUID;

import static org.easymock.EasyMock.*;
import static org.junit.Assert.assertEquals;

public class InningsCalculatorTest {

    private InningsCalculator objUnderTest;
    private OverCalculator overCalculator;
    private final IMocksControl mocksControl = EasyMock.createControl();
    private Team battingTeam;
    private Team bowlingTeam;
    private BattingAttributes battingAttributes = new BattingAttributes(0);
    private BowlingAttributes bowlingAttributes = new BowlingAttributes(0);
    private MatchRepository matchRepository;
    private Capture<Innings> inningsCapture;
    private Match match;
    private UUID clientId;

    @Before
    public void setup() {
        overCalculator = mocksControl.createMock(OverCalculator.class);
        BowlerChooser bowlerChooser = mocksControl.createMock(BowlerChooser.class);
        ShouldDeclare shouldDeclare = mocksControl.createMock(ShouldDeclare.class);
        matchRepository = mocksControl.createMock(MatchRepository.class);
        match = mocksControl.createMock(Match.class);
        inningsCapture = newCapture();
        objUnderTest = new InningsCalculator(overCalculator, bowlerChooser, shouldDeclare, matchRepository, null);
        clientId = UUID.randomUUID();

        expect(shouldDeclare.apply(isA(ImmutableList.class))).andReturn(false).anyTimes();
        expect((bowlerChooser.apply(isA(Team.class), isA(ImmutableList.class)))).andReturn(new Player("AN Bowler", battingAttributes, bowlingAttributes)).anyTimes();

        ImmutableList.Builder<Player> builder = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            builder.add(new Player("Player " + i, battingAttributes, bowlingAttributes));
        }
        battingTeam = new Team(builder.build(), "name", 1);
        ImmutableList.Builder<Player> builder2 = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            builder2.add(new Player("Bowler " + i, battingAttributes, bowlingAttributes));
        }
        bowlingTeam = new Team(builder2.build(), "name", 1);
    }

    @Test
    public void testCalculateInnings_allOut_for5_in2Overs() throws Exception {
        expect(overCalculator.calculateOver(anyObject(Team.class), anyObject(Player.class), eq(battingTeam.getPlayers().get(0)), eq(battingTeam.getPlayers().get(1))))
                .andReturn(new Over(new Player("AN Bowler", battingAttributes, bowlingAttributes),
                        ImmutableList.of(new BallResult(0, true, battingTeam.getPlayers().get(0)),
                                new BallResult(2, false, battingTeam.getPlayers().get(2)),
                                new BallResult(0, true, battingTeam.getPlayers().get(2)),
                                new BallResult(0, true, battingTeam.getPlayers().get(3)),
                                new BallResult(0, true, battingTeam.getPlayers().get(4)),
                                new BallResult(0, true, battingTeam.getPlayers().get(5))),
                        ImmutableSet.of(battingTeam.getPlayers().get(1), battingTeam.getPlayers().get(6))));
        expect(overCalculator.calculateOver(anyObject(Team.class), anyObject(Player.class), eq(battingTeam.getPlayers().get(1)), eq(battingTeam.getPlayers().get(6))))
                .andReturn(new Over(new Player("AN Bowler", battingAttributes, bowlingAttributes),
                        ImmutableList.of(new BallResult(0, true, battingTeam.getPlayers().get(1)),
                                new BallResult(0, true, battingTeam.getPlayers().get(7)),
                                new BallResult(3, false, battingTeam.getPlayers().get(8)),
                                new BallResult(0, true, battingTeam.getPlayers().get(6)),
                                new BallResult(0, true, battingTeam.getPlayers().get(9)),
                                new BallResult(0, true, battingTeam.getPlayers().get(10))),
                        ImmutableSet.of(battingTeam.getPlayers().get(8))));
        expect(matchRepository.addInnings(eq(clientId), eq(1L), capture(inningsCapture))).andReturn(match);
        expectLastCall().anyTimes();
        mocksControl.replay();

        objUnderTest.calculateNewInnings(new NewInningsEvent(clientId, 1L, bowlingTeam, battingTeam));
        Innings innings = inningsCapture.getValue();
        assertEquals("Wrong number of runs", 5, innings.getRuns());
        assertEquals("Wrong number of wickets", 10, innings.getWickets());
        assertEquals("Wrong number of overs", 2, innings.getOvers().size());

    }
}