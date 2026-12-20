package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScorecardTest {

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name);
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
    void runsPerOverAreToTwoPlaces() {
        assertEquals("-", Scorecard.formatRunsPerOver(0, 0));
        assertEquals("0.00", Scorecard.formatRunsPerOver(0, 12));
        assertEquals("7.50", Scorecard.formatRunsPerOver(15, 12));
        assertEquals("4.33", Scorecard.formatRunsPerOver(13, 18));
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
        assertEquals("6.00", scorecard.bowlers().get(0).economy());
        assertEquals("0.00", scorecard.bowlers().get(1).economy());
        assertEquals("66.67", scorecard.batters().get(0).strikeRate());
        assertEquals("-", scorecard.batters().get(1).strikeRate(), "the non-striker has faced nothing");
    }

    @Test
    void strikeRateIsRunsPerHundredBallsToTwoPlaces() {
        assertEquals("-", Scorecard.formatStrikeRate(0, 0));
        assertEquals("0.00", Scorecard.formatStrikeRate(0, 5));
        assertEquals("125.00", Scorecard.formatStrikeRate(5, 4));
        assertEquals("33.33", Scorecard.formatStrikeRate(1, 3));
    }

    @Test
    void economyGoesByTheFormatsOvers() {
        Team batting = team("A", 1);
        Team bowling = team("B", 2);
        Player batter = batting.players().get(0);
        ImmutableList.Builder<BallResult> balls = ImmutableList.builder();
        for (int i = 0; i < 5; i++) {
            balls.add(new BallResult(2, false, batter, null));
        }
        Innings innings = new Innings(bowling, batting, overs -> false, MatchType.HUNDRED);
        innings.addOver(new Over(bowling.players().get(0), balls.build(), batter, batting.players().get(1)));

        assertEquals("10.00", Scorecard.of(innings).bowlers().getFirst().economy(), "ten off a five-ball over");
    }

    @Test
    void figuresFromSixBallOversWorkOutTheirEconomy() {
        assertEquals("7.50", new Scorecard.Bowler("A", "2", 0, 15, 1).economy());
        assertEquals("6.00", new Scorecard.Bowler("A", "2.3", 0, 15, 1).economy());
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
        Player first = batting.players().get(0);  // A1 is on strike and faces the first ball
        Player second = batting.players().get(1); // A2 is at the non-striker's end, yet to face
        Player bowler = bowling.players().get(0);
        Innings innings = new Innings(bowling, batting, overs -> false, MatchType.TWENTY_OVER);
        innings.addOver(new Over(bowler, ImmutableList.of(new BallResult(0, false, first, null)), first, second));

        Scorecard scorecard = Scorecard.of(innings);
        assertEquals(List.of("A1", "A2"), scorecard.batters().stream().map(Scorecard.Batter::name).toList());
        assertEquals(List.of("A3", "A4", "A5", "A6", "A7", "A8", "A9", "A10", "A11"), scorecard.didNotBat());
    }

    @Test
    void aNewBatterIsListedAfterTheOpenerAtTheOtherEnd() {
        Team batting = team("A", 1);
        Team bowling = team("B", 2);
        Player opener = batting.players().get(0);
        Player nonStriker = batting.players().get(1);
        Player newBatter = batting.players().get(2);
        Player bowler = bowling.players().get(0);
        // The first ball is a wicket, so A3 comes in and faces the rest of the over while A2 is still at the other end
        ImmutableList<BallResult> balls = ImmutableList.of(
                new BallResult(0, true, opener, WicketType.BOWLED),
                new BallResult(0, false, newBatter, null), new BallResult(0, false, newBatter, null),
                new BallResult(0, false, newBatter, null), new BallResult(0, false, newBatter, null),
                new BallResult(0, false, newBatter, null));
        Innings innings = new Innings(bowling, batting, overs -> false, MatchType.TWENTY_OVER);
        innings.addOver(new Over(bowler, balls, newBatter, nonStriker));

        assertEquals(List.of("A1", "A2", "A3"), Scorecard.of(innings).batters().stream().map(Scorecard.Batter::name).toList());
    }

    @Test
    void aNonStrikerRunOutWithoutFacingIsShownAsOut() {
        Team batting = team("A", 1);
        Team bowling = team("B", 2);
        Player a1 = batting.players().get(0);
        Player a2 = batting.players().get(1);
        Player a3 = batting.players().get(2);
        Player a4 = batting.players().get(3);
        Player bowler = bowling.players().get(0);
        // A2 is run out backing up first ball, without facing. A3 comes in at the non-striker's end, then A1 is
        // bowled before A3 has faced, so A4 faces the rest
        ImmutableList<BallResult> balls = ImmutableList.of(
                BallResult.runOut(0, a1, true).withNonStriker(a2),
                new BallResult(0, true, a1, WicketType.BOWLED).withNonStriker(a3),
                new BallResult(0, false, a4, null).withNonStriker(a3), new BallResult(0, false, a4, null).withNonStriker(a3),
                new BallResult(0, false, a4, null).withNonStriker(a3), new BallResult(0, false, a4, null).withNonStriker(a3));
        Innings innings = new Innings(bowling, batting, overs -> false, MatchType.TWENTY_OVER);
        innings.addOver(new Over(bowler, balls, a3, a4));

        Scorecard scorecard = Scorecard.of(innings);
        assertEquals(List.of("A1", "A2", "A3", "A4"), scorecard.batters().stream().map(Scorecard.Batter::name).toList(),
                "in the order they came in, though A3 hasn't faced");
        assertEquals(new Scorecard.Batter("A2", "run out", 0, 0, 0, 0), scorecard.batters().get(1));
        assertEquals("b B1", scorecard.batters().get(0).dismissal());
        assertFalse(scorecard.didNotBat().contains("A2"));
        assertEquals(1, scorecard.bowlers().getFirst().wickets(), "the run out isn't the bowler's");
        assertEquals(List.of(), innings.yetToBat().stream().filter(p -> p.equals(a2) || p.equals(a3)).toList());
    }

    @Test
    void showsADeclaration() {
        Innings innings = new Innings(team("B", 2), team("A", 1), overs -> false, MatchType.TEST);
        innings.declare();
        assertTrue(Scorecard.of(innings).declared());
    }

    @Test
    void extrasAreKeptApartFromTheBattersRuns() {
        Team batting = team("A", 1);
        Team bowling = team("B", 2);
        Player striker = batting.players().get(0);
        Player nonStriker = batting.players().get(1);
        Player bowler = bowling.players().get(0);
        // A wide, a no-ball hit for four, then four byes, a leg-bye and four dots: eight deliveries, six legal
        ImmutableList<BallResult> balls = ImmutableList.of(
                BallResult.extra(Extra.WIDE, 1, striker), BallResult.extra(Extra.NO_BALL, 5, striker),
                BallResult.extra(Extra.BYE, 4, striker), BallResult.extra(Extra.LEG_BYE, 1, striker),
                new BallResult(0, false, nonStriker, null), new BallResult(0, false, nonStriker, null),
                new BallResult(0, false, nonStriker, null), new BallResult(0, false, nonStriker, null));
        Innings innings = new Innings(bowling, batting, overs -> false, MatchType.TWENTY_OVER);
        innings.addOver(new Over(bowler, balls, striker, nonStriker));

        Scorecard scorecard = Scorecard.of(innings);
        assertEquals(11, scorecard.runs());
        assertEquals("1", scorecard.overs());
        assertEquals(new Scorecard.Extras(7, "b 4, lb 1, w 1, nb 1"), scorecard.extras());
        assertEquals(new Scorecard.Batter("A1", "not out", 4, 3, 1, 0), scorecard.batters().get(0),
                "the no-ball's four, and every ball faced but the wide");
        assertEquals(new Scorecard.Bowler("B1", "1", 0, 6, 0), scorecard.bowlers().getFirst(),
                "charged the wide and no-ball, but not the byes or leg-byes");
    }

    @Test
    void byesDontSpoilAMaiden() {
        Team batting = team("A", 1);
        Player batter = batting.players().get(0);
        ImmutableList.Builder<BallResult> balls = ImmutableList.builder();
        balls.add(BallResult.extra(Extra.BYE, 4, batter), BallResult.extra(Extra.LEG_BYE, 2, batter));
        for (int i = 0; i < 4; i++) {
            balls.add(new BallResult(0, false, batter, null));
        }
        Innings innings = new Innings(team("B", 2), batting, overs -> false, MatchType.TEST);
        innings.addOver(new Over(team("B", 2).players().getFirst(), balls.build(), batting.players().get(1), batter));

        assertEquals(1, Scorecard.of(innings).bowlers().getFirst().maidens());
        assertEquals(6, Scorecard.of(innings).runs());
    }

    @Test
    void anInningsWithNoExtrasShowsNone() {
        Innings innings = new Innings(team("B", 2), team("A", 1), overs -> false, MatchType.TEST);
        assertEquals(Scorecard.Extras.NONE, Scorecard.of(innings).extras());
        assertEquals(new Scorecard.Extras(3, "w 3"), Scorecard.Extras.of(0, 0, 3, 0));
    }
}
