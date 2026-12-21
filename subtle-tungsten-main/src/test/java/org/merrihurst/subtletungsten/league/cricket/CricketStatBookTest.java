package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.sport.StatBook.Cell;
import org.merrihurst.career.sport.StatBook.Part;
import org.merrihurst.career.sport.StatBook.Rated;
import org.merrihurst.career.sport.StatBook.Style;
import org.merrihurst.career.squad.SquadFixtures;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CricketStatBookTest {

    @Test
    void aPlayersPartIsTheirRoleAndEveryRoleCanBeSearchedFor() {
        LeaguePlayer keeper = SquadFixtures.player(2, 50, 10, BowlingStyle.MEDIUM, true, 26, false);
        assertEquals(new Part("KEEPER", "Keeper"), CricketStatBook.INSTANCE.part(keeper));
        assertEquals(Role.of(Cricketer.player(keeper)).part(), CricketStatBook.INSTANCE.part(keeper));
        assertEquals(Arrays.stream(Role.values()).map(Role::name).toList(),
                CricketStatBook.INSTANCE.parts().stream().map(Part::key).toList());
        assertEquals(Optional.of(new Part("SPIN", "Spin bowler")), CricketStatBook.INSTANCE.part("SPIN"));
        assertEquals(Optional.empty(), CricketStatBook.INSTANCE.part("DRIVER"));
    }

    @Test
    void aCricketerIsRatedForBattingThenBowling() {
        assertEquals(List.of("BATTING", "BOWLING"),
                CricketStatBook.INSTANCE.ratings().stream().map(r -> r.key()).toList());
        LeaguePlayer player = SquadFixtures.player(1, 45, 50, BowlingStyle.FAST_MEDIUM, false, 21, false);
        Player cricketer = Cricketer.player(player);
        assertEquals(List.of(new Rated(CricketStatBook.BATTING, cricketer.battingAttributes().overallRating()),
                        new Rated(CricketStatBook.BOWLING, cricketer.bowlingAttributes().overallRating())),
                CricketStatBook.INSTANCE.rate(player));
    }

    @Test
    void aWicketkeeperIsSaidToBeOneAndTheirKeepingCounts() {
        LeaguePlayer keeper = SquadFixtures.player(2, 50, 10, BowlingStyle.MEDIUM, true, 26, false);
        Player cricketer = Cricketer.player(keeper);
        assertEquals("wicketkeeper", CricketStatBook.INSTANCE.speciality(keeper));
        assertEquals(List.of("batting " + cricketer.battingAttributes().overallRating(),
                        "bowling " + cricketer.bowlingAttributes().overallRating(),
                        cricketer.bowlingAttributes().bowlingType(), "keeping " + cricketer.fielding().keeping()),
                CricketStatBook.INSTANCE.summary(keeper));
    }

    @Test
    void anyoneElseHasNoSpecialityAndTheirKeepingGoesUnsaid() {
        LeaguePlayer bowler = SquadFixtures.player(3, 20, 60, BowlingStyle.FAST_MEDIUM, false, 24, false);
        assertEquals(null, CricketStatBook.INSTANCE.speciality(bowler));
        assertEquals(3, CricketStatBook.INSTANCE.summary(bowler).size());
    }

    @Test
    void aStyleIsTheBattingHandAndBowlingAsAScorecardWritesThem() {
        assertEquals(new Style("RHB RFM", "Right-handed batter, right-arm fast-medium"),
                CricketStatBook.INSTANCE.style(styled(BattingHand.RIGHT, BowlingArm.RIGHT, BowlingStyle.FAST_MEDIUM)));
        assertEquals("LHB LF", brief(BattingHand.LEFT, BowlingArm.LEFT, BowlingStyle.FAST));
        assertEquals("RHB RMF", brief(BattingHand.RIGHT, BowlingArm.RIGHT, BowlingStyle.MEDIUM_FAST));
        assertEquals("RHB LM", brief(BattingHand.RIGHT, BowlingArm.LEFT, BowlingStyle.MEDIUM));
        assertEquals("RHB OB", brief(BattingHand.RIGHT, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN));
        assertEquals("LHB SLA", brief(BattingHand.LEFT, BowlingArm.LEFT, BowlingStyle.FINGER_SPIN));
        assertEquals("RHB LB", brief(BattingHand.RIGHT, BowlingArm.RIGHT, BowlingStyle.WRIST_SPIN));
        assertEquals("LHB LWS", brief(BattingHand.LEFT, BowlingArm.LEFT, BowlingStyle.WRIST_SPIN));
    }

    private static String brief(BattingHand hand, BowlingArm arm, BowlingStyle style) {
        return CricketStatBook.INSTANCE.style(styled(hand, arm, style)).brief();
    }

    private static LeaguePlayer styled(BattingHand hand, BowlingArm arm, BowlingStyle style) {
        Player player = Players.named("Styled").batting(50, hand).bowling(50, arm, style).build();
        return new LeaguePlayer(9, new Cricketer(player), 25, "English", false, 80);
    }

    @Test
    void aLineInBriefIsItsRunsAndWickets() {
        CricketLine line = new CricketLine(4, 6, 4, 200, 300, 90, 125, 80, 5, 3, 2, 0);
        assertEquals(List.of("200", "5"), CricketStatBook.INSTANCE.brief(line).stream().map(Cell::text).toList());
        assertEquals(CricketStatBook.INSTANCE.briefColumns().size(), CricketStatBook.INSTANCE.brief(line).size());
    }

    @Test
    void aTablesRowHasAnEntryInEachOfItsColumnsAndNoRateWithoutOne() {
        CricketTable.Row row = new CricketTable.Row(2, null);
        assertEquals(CricketTable.RULES.columns().size(), row.cells().size());
        assertEquals(List.of("2", ""), row.cells().stream().map(Cell::text).toList());
        assertEquals("-0.25", new CricketTable.Row(0, -0.25).cells().get(1).text());
    }

    @Test
    void aSeasonsLeadersAreListedUnderTheirHeadingsAndARetirementSaysWhatTheyDid() {
        SeasonReview.Leaders leaders = new SeasonReview.Leaders(null, List.of(), List.of(), List.of());
        assertEquals(List.of("Runs", "Wickets", "Catches"),
                leaders.boards().stream().map(SeasonReview.Board::heading).toList());
        assertEquals("120 matches, 4100 runs, 12 wickets",
                new SeasonReview.Retirement("A Player", 36, 0, 120, 4100, 12).figures());
    }
}
