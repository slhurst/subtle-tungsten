package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.honours.Honour;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.board.UserSeason;
import org.merrihurst.career.competition.ClubMove;
import org.merrihurst.subtletungsten.league.cricket.records.Bests;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;

class SeasonWriteUpTest {

    private final Career founded = Worlds.founded();
    private final Clubs names = new Clubs(Worlds.CLUBS, founded);
    private final List<Integer> one = founded.competition().members(CountyPyramid.PYRAMID).get(CountyPyramid.ONE);
    private final List<Integer> two = founded.competition().members(CountyPyramid.PYRAMID).get(CountyPyramid.TWO);

    private String name(int club) {
        return names.club(club).name();
    }

    private Honour honour(int cupWinner, int secondPoints) {
        SeasonReview review = new SeasonReview(Map.of(CountyPyramid.ONE, List.of(
                new SeasonReview.Row(1, one.get(0), 14, 9, 2, 3, 200),
                new SeasonReview.Row(2, one.get(1), 14, 8, 3, 3, secondPoints))),
                List.of(new SeasonReview.Award("Top run-scorer", "A Batter", one.get(0), "900 runs"),
                        new SeasonReview.Award("Top wicket-taker", "A Bowler", 0, "60 wickets")),
                List.of(), List.of());
        return new Honour(2030, Map.of(CountyPyramid.ONE, one.get(0)), cupWinner,
                List.of(new ClubMove(two.get(0), CountyPyramid.TWO, CountyPyramid.ONE, ClubMove.Reason.PROMOTED),
                        new ClubMove(one.get(9), CountyPyramid.ONE, CountyPyramid.TWO, ClubMove.Reason.RELEGATED)), review);
    }

    private static String text(List<String> paragraphs) {
        return String.join("\n", paragraphs);
    }

    @Test
    void aSeasonIsReviewedFromItsHonours() {
        String text = text(SeasonWriteUp.of(honour(one.get(1), 188), Optional.empty(), names));

        assertTrue(text.contains(name(one.get(0)) + " are county champions, 12 points clear of "
                + name(one.get(1))), text);
        assertTrue(text.contains(name(one.get(1)) + " lifted the Challenge Cup"), text);
        assertTrue(text.contains("Going up: " + name(two.get(0))), text);
        assertTrue(text.contains("Going down: " + name(one.get(9))), text);
        assertTrue(text.contains("leading run-scorer with 900 runs"), text);
        assertTrue(text.contains("A Bowler led the bowlers with 60 wickets"), text);
    }

    @Test
    void theUsersSeasonIsJudgedAgainstTheBoardsAim() {
        UserSeason season = new UserSeason(2030, one.get(0), CountyPyramid.ONE, 1, 10, 3, true, false, false, true);

        String text = text(SeasonWriteUp.of(honour(one.get(0), 200), Optional.of(season), names));

        assertTrue(text.contains("level on points"), text);
        assertTrue(text.contains("completed the double"), text);
        assertTrue(text.contains("finished 1st of 10"), text);
        assertTrue(text.contains("winning 9 and losing 2 of 14"), text);
        assertTrue(text.contains("beat what the board asked for"), text);
    }

    @Test
    void theSeasonsAndTheUsersSidesBestsAreToldOf() {
        UserSeason season = new UserSeason(2030, one.get(0), CountyPyramid.ONE, 1, 10, 3, true, false, false, true);
        SeasonReview review = SeasonReview.of(honour(0, 188)).withBests(List.of(
                best(Bests.Kind.SCORE, 0, new SeasonReview.Best("A Batter", 187, 1, 0, one.get(1), one.get(2), 4)),
                best(Bests.Kind.FIGURES, 0, new SeasonReview.Best("A Bowler", 8, 34, 0, one.get(2), one.get(1), 5)),
                best(Bests.Kind.PARTNERSHIP, 0, new SeasonReview.Best("A and B", 245, 0, 3, one.get(1), one.get(2),
                        6)),
                best(Bests.Kind.SCORE, one.get(0), new SeasonReview.Best("C Batter", 150, 0, 0, one.get(0),
                        one.get(1), 7))));
        Honour honour = new Honour(2030, Map.of(), 0, List.of(), review);

        String text = text(SeasonWriteUp.of(honour, Optional.of(season), names));

        assertTrue(text.contains("The best four-day innings was A Batter's 187 not out for " + name(one.get(1))
                + " against " + name(one.get(2)) + "."), text);
        assertTrue(text.contains("A Bowler had the best figures, 8 for 34 for " + name(one.get(2))), text);
        assertTrue(text.contains("A and B put on the biggest stand, 245 for the 3rd wicket."), text);
        assertTrue(text.contains("Their best four-day innings was C Batter's 150."), text);
    }

    private static SeasonReview.BestList best(Bests.Kind kind, int club, SeasonReview.Best best) {
        return new SeasonReview.BestList(kind, CricketFormats.FOUR_DAY, club, List.of(best));
    }

    @Test
    void aSeasonThatKeptNoReviewHasNone() {
        assertTrue(SeasonWriteUp.of(new Honour(2000, Map.of(), 0, List.of()), Optional.empty(), names).isEmpty());
    }

    @Test
    void aSeasonWithNothingToTellOfHasNoEmptyParagraph() {
        SeasonReview review = new SeasonReview(Map.of(), List.of(), List.of(), List.of());
        Honour honour = new Honour(2030, Map.of(), 0, List.of(), review);

        assertTrue(SeasonWriteUp.of(honour, Optional.empty(), names).isEmpty());
    }
}
