package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.Honour;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.board.UserSeason;
import org.merrihurst.subtletungsten.league.competition.ClubMove;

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
