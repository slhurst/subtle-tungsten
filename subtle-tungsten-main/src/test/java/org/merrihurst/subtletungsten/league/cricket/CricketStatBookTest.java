package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.sport.StatBook;
import org.merrihurst.career.sport.StatBook.Cell;
import org.merrihurst.career.sport.StatBook.Kind;
import org.merrihurst.career.sport.StatBook.Part;
import org.merrihurst.career.sport.StatBook.Rated;
import org.merrihurst.career.sport.StatBook.Style;
import org.merrihurst.career.sport.StatBook.Trait;
import org.merrihurst.career.squad.SquadFixtures;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingDetail;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    void aSpinnersDetailIsTheirTurnFlightAndVariation() {
        LeaguePlayer spinner = leaguePlayer(new Player("Spinner", new BattingAttributes(30),
                new BowlingAttributes(60, BowlingArm.LEFT, BowlingStyle.FINGER_SPIN, 52, 64, 70)
                        .withDetail(new BowlingDetail(0, 0, 0, 7, -3, 4))));
        List<StatBook.Detail> details = CricketStatBook.INSTANCE.details(spinner);

        assertEquals(List.of("Batting", "Bowling", "Fielding"), details.stream().map(StatBook.Detail::heading).toList());
        assertEquals(List.of("Accuracy 64", "Turn 70", "Flight 67", "Variation 57", "Under pressure 64",
                "Stamina 60", "Bowling at the death 60"), said(details.get(1)));
        assertFalse(said(details.get(2)).stream().anyMatch(s -> s.startsWith("Wicketkeeping")));
    }

    @Test
    void aSeamersDetailIsTheirMovementSwingSeamAndBounce() {
        LeaguePlayer seamer = leaguePlayer(new Player("Seamer", new BattingAttributes(30),
                new BowlingAttributes(60, BowlingArm.RIGHT, BowlingStyle.FAST, 88, 64, 70)
                        .withDetail(new BowlingDetail(5, -5, 8, 0, 0, 0)), true));
        List<StatBook.Detail> details = CricketStatBook.INSTANCE.details(seamer);

        assertEquals(List.of("Accuracy 64", "Movement 70", "Swing 75", "Seam 65", "Bounce 68", "Under pressure 60",
                "Stamina 60", "Bowling at the death 60"), said(details.get(1)));
        assertTrue(said(details.get(2)).stream().anyMatch(s -> s.startsWith("Wicketkeeping")));
    }

    private static LeaguePlayer leaguePlayer(Player player) {
        return new LeaguePlayer(1, new Cricketer(player), 25, "England", false, 70);
    }

    private static List<String> said(StatBook.Detail detail) {
        return detail.ratings().stream().map(r -> r.rating().title() + " " + r.value()).toList();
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

    @Test
    void aBowlerIsFoundByTheirPaceOrSpinAndTheirArm() {
        LeaguePlayer leftArmSeamer = styled(BattingHand.RIGHT, BowlingArm.LEFT, BowlingStyle.FAST_MEDIUM);
        assertEquals(List.of("PACE", "FAST", "LEFT_ARM_PACE"), kinds(leftArmSeamer, CricketStatBook.BOWLS));
        assertEquals(List.of("PACE", "MEDIUM"),
                kinds(styled(BattingHand.RIGHT, BowlingArm.RIGHT, BowlingStyle.MEDIUM_FAST), CricketStatBook.BOWLS));
        assertEquals(List.of("SPIN", "FINGER_SPIN"),
                kinds(styled(BattingHand.RIGHT, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN), CricketStatBook.BOWLS));
        assertEquals(List.of("SPIN", "WRIST_SPIN", "LEFT_ARM_SPIN"),
                kinds(styled(BattingHand.LEFT, BowlingArm.LEFT, BowlingStyle.WRIST_SPIN), CricketStatBook.BOWLS));
        assertFalse(CricketStatBook.INSTANCE.is(leftArmSeamer, CricketStatBook.BOWLS, "NO_SUCH_KIND"));
        assertFalse(CricketStatBook.INSTANCE.is(leftArmSeamer, CricketStatBook.BATTING_GAME, "NO_SUCH_KIND"));
        assertFalse(CricketStatBook.INSTANCE.is(leftArmSeamer,
                new Trait("NO_SUCH_TRAIT", "None", List.of(new Kind("PACE", "Pace"))), "PACE"));
        Player batter = Players.named("Batter").batting(70, BattingHand.LEFT).bowling(20, BowlingArm.LEFT,
                BowlingStyle.WRIST_SPIN).build();
        assertEquals(List.of(), kinds(new LeaguePlayer(9, new Cricketer(batter), 25, "English", false, 80),
                CricketStatBook.BOWLS), "a batter who'd rarely bowl isn't found as a bowler");
    }

    @Test
    void aBatterIsFoundByTheirHandAndWhetherTheyAttackOrDefend() {
        assertEquals(List.of("LEFT"),
                kinds(styled(BattingHand.LEFT, BowlingArm.RIGHT, BowlingStyle.MEDIUM), CricketStatBook.BATS));
        assertEquals(List.of("RIGHT"),
                kinds(styled(BattingHand.RIGHT, BowlingArm.RIGHT, BowlingStyle.MEDIUM), CricketStatBook.BATS));
        assertEquals(List.of("ATTACKING"), kinds(batting(60, 60 - CricketStatBook.BATTING_GAME_GAP),
                CricketStatBook.BATTING_GAME));
        assertEquals(List.of("DEFENSIVE"), kinds(batting(52, 60), CricketStatBook.BATTING_GAME));
        assertEquals(List.of(), kinds(batting(58, 60 - CricketStatBook.BATTING_GAME_GAP + 1),
                CricketStatBook.BATTING_GAME), "a batter about as good either way is neither");
        assertEquals(List.of(), kinds(styled(BattingHand.RIGHT, BowlingArm.RIGHT, BowlingStyle.MEDIUM),
                CricketStatBook.BATTING_GAME), "a player not picked to bat has no game of their own");
    }

    @Test
    void everyTraitCanBeFoundByItsKey() {
        assertEquals(List.of("BOWLS", "BATS", "BATTING"),
                CricketStatBook.INSTANCE.traits().stream().map(Trait::key).toList());
        assertEquals(Optional.of(CricketStatBook.BATS), CricketStatBook.INSTANCE.trait("BATS"));
        assertTrue(CricketStatBook.BOWLS.has("WRIST_SPIN"));
        assertFalse(CricketStatBook.BOWLS.has("LEFT"));
    }

    private static List<String> kinds(LeaguePlayer player, Trait trait) {
        return trait.kinds().stream().map(Kind::key).filter(k -> CricketStatBook.INSTANCE.is(player, trait, k))
                .toList();
    }

    private static LeaguePlayer batting(int attack, int defence) {
        Player player = Players.named("Batter").batting(new BattingAttributes(60, 60, 60, attack, defence,
                BattingHand.RIGHT, 50, 50, 50)).build();
        return new LeaguePlayer(9, new Cricketer(player), 25, "English", false, 80);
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
