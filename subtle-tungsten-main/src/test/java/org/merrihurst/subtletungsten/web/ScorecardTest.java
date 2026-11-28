package org.merrihurst.subtletungsten.web;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScorecardTest {

    private static Team team(String name, long id) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(new Player(name + i, new BattingAttributes(50), new BowlingAttributes(50)));
        }
        return new Team(players.build(), name, id);
    }

    @Test
    void formatsOversInCricketNotation() {
        assertEquals("0", Scorecard.formatOvers(0));
        assertEquals("0.1", Scorecard.formatOvers(1));
        assertEquals("1", Scorecard.formatOvers(6));
        assertEquals("19.1", Scorecard.formatOvers(115));
        assertEquals("19.5", Scorecard.formatOvers(119));
        assertEquals("20", Scorecard.formatOvers(120));
    }

    @Test
    void bowledIsShownAsBAndTheBowler() {
        Player batter = team("A", 1).players().get(0);
        Player bowler = team("B", 2).players().get(0);
        assertEquals("b B1", Scorecard.dismissal(new BallResult(0, true, batter, WicketType.BOWLED), bowler));
        assertEquals("lbw b B1", Scorecard.dismissal(new BallResult(0, true, batter, WicketType.LBW), bowler));
    }

    @Test
    void partialOverIsShownForTheInningsAndTheBowlerAndIsNotAMaiden() {
        Team batting = team("A", 1);
        Team bowling = team("B", 2);
        Player batter = batting.players().get(0);
        Player bowler1 = bowling.players().get(0);
        Player bowler2 = bowling.players().get(1);
        ImmutableList.Builder<BallResult> full = ImmutableList.builder();
        for (int i = 0; i < 6; i++) {
            full.add(new BallResult(1, false, batter, null));
        }
        // The innings ends three balls into the second over, with no runs off them
        ImmutableList<BallResult> partial = ImmutableList.of(
                new BallResult(0, false, batter, null), new BallResult(0, false, batter, null), new BallResult(0, false, batter, null));

        Innings innings = new Innings(bowling, batting, overs -> false, MatchType.TWENTY_OVER);
        innings.addOver(new Over(bowler1, full.build(), batter, batting.players().get(1)));
        innings.addOver(new Over(bowler2, partial, batter, batting.players().get(1)));

        Scorecard scorecard = Scorecard.of(innings);
        assertEquals("1.3", scorecard.overs());
        assertEquals("1", scorecard.bowlers().get(0).overs());
        assertEquals("0.3", scorecard.bowlers().get(1).overs());
        assertEquals(0, scorecard.bowlers().get(1).maidens());
    }

    @Test
    void anOverStoppedForAWicketIsShownWhileTheNextBatterIsChosen() {
        Team batting = team("A", 1);
        Team bowling = team("B", 2);
        Player out = batting.players().get(0);
        Player in = batting.players().get(1);
        Player bowler = bowling.players().get(0);
        Innings innings = new Innings(bowling, batting, overs -> false, MatchType.TEST);
        innings.setPartOver(new PartOver(bowler, ImmutableList.of(
                new BallResult(4, false, out, null), new BallResult(0, true, out, WicketType.BOWLED)), null, in));

        Scorecard scorecard = Scorecard.of(innings);
        assertEquals("0.2", scorecard.overs());
        assertEquals(4, scorecard.runs());
        assertEquals(1, scorecard.wickets());
        assertEquals("b B1", scorecard.batters().get(0).dismissal());
        assertEquals("not out", scorecard.batters().get(1).dismissal());
        assertEquals(1, scorecard.bowlers().getFirst().wickets());
        assertFalse(scorecard.declared());
    }

    @Test
    void battersAreListedInTheOrderTheyBatted() {
        Team batting = team("A", 1);
        Team bowling = team("B", 2);
        Player first = batting.players().get(1);   // A2 is planned to bat second but goes in first
        Player second = batting.players().get(0); // A1 is at the non-striker's end
        Player bowler = bowling.players().get(0);
        Innings innings = new Innings(bowling, batting, overs -> false, MatchType.TWENTY_OVER);
        innings.addOver(new Over(bowler, ImmutableList.of(new BallResult(0, false, first, null)), first, second));

        Scorecard scorecard = Scorecard.of(innings);
        assertEquals(List.of("A2", "A1"), scorecard.batters().stream().map(Scorecard.Batter::name).toList());
        assertEquals(List.of("A3", "A4", "A5", "A6", "A7", "A8", "A9", "A10", "A11"), scorecard.didNotBat());
    }

    @Test
    void showsADeclaration() {
        Innings innings = new Innings(team("B", 2), team("A", 1), overs -> false, MatchType.TEST);
        innings.declare();
        assertTrue(Scorecard.of(innings).declared());
    }
}
