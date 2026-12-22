package org.merrihurst.subtletungsten.engine.moment;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RecordBreaksTest {

    // The user's side bats first in each of these matches
    private final Team batting = Teams.numbered("Batting", 1, "Bat");
    private final Team bowling = Teams.numbered("Bowling", 2, "Bowl");
    private final Player striker = batting.players().get(0);
    private final Player partner = batting.players().get(1);
    private final Player bowler = bowling.players().get(10);

    private Innings innings(Team in, Team out) {
        return new Innings(out, in, _ -> false, MatchType.TEST);
    }

    private Match match(Innings... inningses) {
        return new Match(1, ImmutableList.copyOf(inningses), batting, bowling, MatchType.TEST);
    }

    private BallResult runs(int runs) {
        return new BallResult(runs, false, striker, null).withNonStriker(partner);
    }

    private BallResult byes(int runs) {
        return BallResult.extra(Extra.BYE, runs, striker).withNonStriker(partner);
    }

    private BallResult bowled() {
        return new BallResult(0, true, striker, WicketType.BOWLED).withNonStriker(partner);
    }

    private void over(Innings innings, Player by, BallResult... balls) {
        innings.addOver(new Over(by, ImmutableList.copyOf(balls), partner, striker));
    }

    private static RecordBars bars(int score, int wickets, int runs, List<Integer> partnerships, int total) {
        return new RecordBars(score, wickets, runs, partnerships, total);
    }

    private static RecordReach game(RecordBars bars) {
        return new RecordReach("the game's", "four-day", RecordReach.Side.EITHER, true, bars);
    }

    private static RecordReach club(RecordReach.Side side, RecordBars bars) {
        return new RecordReach("Kent's", "four-day", side, false, bars);
    }

    private List<List<String>> told(List<RecordReach> reaches, BallResult... balls) {
        Innings innings = innings(batting, bowling);
        over(innings, bowler, balls);
        return RecordBreaks.of(match(innings), innings, reaches).getLast();
    }

    @Test
    void theBallThatGoesPastAScoreIsToldOfOnce() {
        List<List<String>> told = told(List.of(game(bars(7, 0, 0, List.of(), 0))), runs(6), runs(2), runs(4));

        assertEquals(List.of(List.of(), List.of("Bat1 goes past the game's highest four-day score"), List.of()),
                told);
    }

    @Test
    void aBallThatBreaksSeveralReachesIsToldOfForTheWidest() {
        RecordBars low = bars(5, 0, 0, List.of(), 0);

        List<List<String>> told = told(List.of(game(low), club(RecordReach.Side.PLAYER, low)), runs(6), runs(1));

        assertEquals(List.of(List.of("Bat1 goes past the game's highest four-day score"), List.of()), told);
    }

    @Test
    void aClubsBattingRecordsAreOnlyItsOwnBatters() {
        RecordBars low = bars(5, 0, 0, List.of(), 0);

        assertEquals(List.of(List.of()), told(List.of(club(RecordReach.Side.OPPOSITION, low)), runs(6)));
        assertEquals(List.of(List.of("Bat1 goes past Kent's highest four-day score")),
                told(List.of(club(RecordReach.Side.PLAYER, low)), runs(6)));
    }

    @Test
    void aClubsBowlingRecordsAreOnlyItsOwnBowlers() {
        RecordBars one = bars(0, 1, 0, List.of(), 0);

        assertEquals(List.of(List.of(), List.of()),
                told(List.of(club(RecordReach.Side.PLAYER, one)), bowled(), bowled()));
        assertEquals(List.of(List.of(), List.of("Bowl11's 2 for 0 are Kent's best four-day figures")),
                told(List.of(club(RecordReach.Side.OPPOSITION, one)), bowled(), bowled()));
    }

    @Test
    void figuresAreToldOfOnceForEachBowler() {
        List<List<String>> told = told(List.of(game(bars(0, 1, 0, List.of(), 0))), bowled(), bowled(), bowled());

        assertEquals(List.of(List.of(), List.of("Bowl11's 2 for 0 are the game's best four-day figures"),
                List.of()), told);
    }

    @Test
    void aPartnershipSaysItsWicketOnlyWhereThatsHowTheyreKept() {
        List<Integer> stands = Collections.nCopies(10, 5);

        assertEquals(List.of("Bat1 and Bat2 go past the game's highest four-day partnership for the 1st wicket"),
                told(List.of(game(bars(0, 0, 0, stands, 0))), byes(4), byes(2)).get(1));
        assertEquals(List.of("Bat1 and Bat2 go past Kent's highest four-day partnership"),
                told(List.of(club(RecordReach.Side.PLAYER, bars(0, 0, 0, stands, 0))), byes(4), byes(2)).get(1));
    }

    @Test
    void aTotalIsTheSides() {
        assertEquals(List.of("Batting go past the game's highest four-day total"),
                told(List.of(game(bars(0, 0, 0, List.of(), 5))), byes(4), byes(2)).get(1));
    }

    @Test
    void anEarlierInningsOfTheMatchRaisesTheBar() {
        Innings first = innings(batting, bowling);
        over(first, bowler, runs(6), runs(4));
        Innings second = innings(bowling, batting);
        over(second, striker, new BallResult(6, false, bowler, null).withNonStriker(partner),
                new BallResult(6, false, bowler, null).withNonStriker(partner));
        Innings third = innings(batting, bowling);
        over(third, bowler, runs(6), runs(4), runs(1));
        // Kent is the user's side, so the other side's 12 in between doesn't count against its record
        List<RecordReach> reaches = List.of(club(RecordReach.Side.PLAYER, bars(7, 0, 0, List.of(), 0)));

        assertEquals(List.of(List.of(), List.of(), List.of("Bat1 goes past Kent's highest four-day score")),
                RecordBreaks.of(match(first, second, third), third, reaches).getLast());
        // The game's counts both sides, so the third innings must beat the second's 12
        assertEquals(List.of(List.of(), List.of(), List.of()), RecordBreaks.of(match(first, second, third), third,
                List.of(game(bars(7, 0, 0, List.of(), 0)))).getLast());
    }

    @Test
    void anEarlierInningsRaisesEveryBar() {
        Innings first = innings(batting, bowling);
        over(first, bowler, byes(8), bowled(), bowled());
        Innings second = innings(batting, bowling);
        over(second, bowler, byes(8), bowled(), bowled());
        List<RecordReach> reaches = List.of(game(bars(0, 1, 0, Collections.nCopies(10, 5), 5)),
                club(RecordReach.Side.PLAYER, bars(0, 0, 0, Collections.nCopies(10, 5), 0)));

        // The first innings took the first wicket's stand to 8, the total to 8 and the figures to 2 for 0, which the second
        // only equals
        assertEquals(List.of(List.of(), List.of(), List.of()),
                RecordBreaks.of(match(first, second), second, reaches).getLast());
    }

    @Test
    void theOverInProgressIsToldOfLast() {
        Innings innings = innings(batting, bowling);
        over(innings, bowler, runs(1));
        innings.setPartOver(new PartOver(bowler, ImmutableList.of(runs(6)), partner, striker));

        assertEquals(List.of(List.of(List.of()), List.of(List.of("Bat1 goes past the game's highest four-day score"))),
                RecordBreaks.of(match(innings), innings, List.of(game(bars(5, 0, 0, List.of(), 0)))));
    }

    @Test
    void nothingIsToldWithoutARecord() {
        assertEquals(List.of(List.of(), List.of()), told(List.of(game(RecordBars.NONE)), runs(6), bowled()));
        assertEquals(List.of(List.of(), List.of()), told(List.of(), runs(6), bowled()));
    }
}
