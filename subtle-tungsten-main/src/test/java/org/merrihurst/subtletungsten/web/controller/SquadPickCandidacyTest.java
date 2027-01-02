package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.Candidate;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.CricketLine;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BattingPreference;
import org.merrihurst.subtletungsten.model.players.BattingRole;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the team sheet tells the user about each player they might pick.
 */
class SquadPickCandidacyTest {

    private static final SquadPickController.FormatRatings FOUR_DAY =
            SquadPickController.FormatRatings.of(CricketFormats.FOUR_DAY);

    @Test
    void aCandidateShowsTheirDisciplinesAndFigures() {
        LeaguePlayer player = Worlds.founded().market().players().getFirst();
        PlayerCondition condition = new PlayerCondition(3, 0, 1, 0, 4);
        CricketLine figures = new CricketLine(5, 8, 6, 240, 400, 90, 120, 90, 3, 2, 1, 0);
        SquadPickController.Candidacy candidacy = SquadPickController.candidacy(
                new Candidate(player, condition, true), new Selection(List.of(0), List.of(0), 0), 0, 1, figures, FOUR_DAY);
        assertEquals(Cricketer.player(player).battingAttributes().overallRating(), candidacy.batting());
        assertEquals(Cricketer.player(player).bowlingAttributes().overallRating(), candidacy.bowling());
        assertEquals(4, candidacy.appearances());
        assertEquals("240 at 40.00", candidacy.runs());
        assertEquals("3 at 30.00", candidacy.wickets());
        assertTrue(candidacy.styleInFull().startsWith(Cricketer.player(player).battingAttributes().hand().description() + ", "),
                candidacy.styleInFull());
        assertTrue(candidacy.style().matches("[LR]HB, [A-Z]{1,3}"), candidacy.style());
    }

    @Test
    void aPlayerAtWorkOrInjuredCantBePicked() {
        LeaguePlayer player = Worlds.founded().market().players().getFirst();
        Selection side = new Selection(List.of(player.id()), List.of(player.id()), player.id());
        Candidate atWork = new Candidate(player, new PlayerCondition(0, 0, 0, 0, 0), false);
        SquadPickController.Candidacy busy = SquadPickController.candidacy(atWork, side, null, 1, CricketLine.NONE,
                FOUR_DAY);
        assertFalse(busy.pickable());
        assertEquals("At work", busy.why());
        assertNull(busy.warning());
        Candidate hurt = new Candidate(player, new PlayerCondition(0, 0, 0, 100, 0), true);
        assertFalse(SquadPickController.candidacy(hurt, side, null, 1, CricketLine.NONE, FOUR_DAY).pickable());
    }

    @Test
    void aShortSideIsToldWhatItGoesWithout() {
        assertNull(SquadPickController.shortHanded(11));
        assertEquals("Only 9 of your players can play, so you're 2 short: with 8 wickets to lose, 7 fielders besides"
                + " the bowler and keeper, and fewer bowlers to turn to.", SquadPickController.shortHanded(9));
        assertEquals("As things stand only 7 of your players can play, and a side needs 8.",
                SquadPickController.shortHanded(7));
    }

    @Test
    void anybodyMayKeepWhenNoKeeperCan() {
        LeaguePlayer player = Worlds.founded().market().players().stream()
                .filter(p -> !Cricketer.player(p).wicketkeeper()).findFirst().orElseThrow();
        Selection side = new Selection(List.of(player.id()), List.of(player.id()), null);
        Candidate candidate = new Candidate(player, new PlayerCondition(0, 0, 0, 0, 0), true);
        SquadPickController.Candidacy usual = SquadPickController.candidacy(candidate, side, null, 1, CricketLine.NONE,
                FOUR_DAY);
        assertFalse(usual.canKeep());
        assertNull(usual.standInKeeping());
        SquadPickController.Candidacy standIn = SquadPickController.candidacy(candidate, true, 11,
                SquadPickController.Shown.of(side, null), 1,
                CricketLine.NONE, FOUR_DAY);
        assertTrue(standIn.canKeep());
        assertFalse(standIn.keeper(), "nobody has been chosen");
        assertEquals(Cricketer.player(player).fielding().standInKeeping(), standIn.standInKeeping());
    }

    @Test
    void aBatterNeverOutAndABowlerWithoutAWicketHaveNoAverage() {
        LeaguePlayer player = Worlds.founded().market().players().getFirst();
        CricketLine figures = new CricketLine(2, 2, 0, 75, 100, 50, 60, 40, 0, 0, 0, 0);
        SquadPickController.Candidacy candidacy = SquadPickController.candidacy(
                new Candidate(player, new PlayerCondition(0, 0, 1, 0, 2), true),
                new Selection(List.of(0), List.of(0), 0), 0, 1, figures, FOUR_DAY);
        assertEquals("75, never out", candidacy.runs());
        assertEquals("0", candidacy.wickets());
    }

    @Test
    void aBatterWhoMindsWhereTheyBatHasTheirPlacesMarked() {
        LeaguePlayer founded = Worlds.founded().market().players().getFirst();
        BattingPreference middle = new BattingPreference(BattingRole.MIDDLE_ORDER, 80);
        LeaguePlayer player = new LeaguePlayer(founded.id(),
                new Cricketer(Cricketer.player(founded).withPreference(middle)), founded.age(),
                founded.nationality(), founded.overseas(), founded.potential());
        SquadPickController.Candidacy candidacy = SquadPickController.candidacy(
                new Candidate(player, new PlayerCondition(0, 0, 1, 0, 2), true),
                new Selection(List.of(0), List.of(0), 0), 0, 1, CricketLine.NONE, FOUR_DAY);
        assertEquals("middle order", candidacy.prefers());
        assertEquals("Strong preference for batting in the middle order", candidacy.prefersInFull());
        List<String> labels = candidacy.slots().stream().map(SquadPickController.Slot::label).toList();
        assertTrue(labels.contains("Bats 5 (preferred)") && labels.contains("Bats 7 (preferred)"), labels.toString());
        assertTrue(labels.contains("Bats 4") && labels.contains("Bats 8"), labels.toString());
    }

    @Test
    void aBatterWhoDoesNotMindWhereTheyBatHasNoPlacesMarked() {
        LeaguePlayer founded = Worlds.founded().market().players().getFirst();
        LeaguePlayer player = new LeaguePlayer(founded.id(),
                new Cricketer(Cricketer.player(founded).withPreference(BattingPreference.NONE)), founded.age(),
                founded.nationality(), founded.overseas(), founded.potential());
        SquadPickController.Candidacy candidacy = SquadPickController.candidacy(
                new Candidate(player, new PlayerCondition(0, 0, 1, 0, 2), true),
                new Selection(List.of(0), List.of(0), 0), 0, 1, CricketLine.NONE, FOUR_DAY);
        assertNull(candidacy.prefers());
        assertTrue(candidacy.slots().stream().noneMatch(s -> s.label().contains("preferred")));
    }

    @Test
    void stylesAreInAScorebooksShorthand() {
        assertEquals("LHB, SLA", SquadPickController.style(Players.named("A").batting(50, BattingHand.LEFT)
                .bowling(50, BowlingArm.LEFT, BowlingStyle.FINGER_SPIN).build()));
        assertEquals("RHB, RFM", SquadPickController.style(Players.named("B").batting(50)
                .bowling(50, BowlingArm.RIGHT, BowlingStyle.FAST_MEDIUM).build()));
        assertEquals("RHB, LWS", SquadPickController.style(Players.named("C").batting(50)
                .bowling(50, BowlingArm.LEFT, BowlingStyle.WRIST_SPIN).build()), "as the squad and market have it");
    }

    @Test
    void aCandidateWhoHasNotPlayedTheFormatHasNoFigures() {
        LeaguePlayer player = Worlds.founded().market().players().getFirst();
        SquadPickController.Candidacy candidacy = SquadPickController.candidacy(
                new Candidate(player, new PlayerCondition(0, 0, 1, 0, 0), true),
                new Selection(List.of(0), List.of(0), 0), 0, 1, CricketLine.NONE, FOUR_DAY);
        assertEquals("-", candidacy.runs());
        assertEquals("-", candidacy.wickets());
    }

    @Test
    void eachFormatShowsWhatItAsksMostOf() {
        LeaguePlayer player = Worlds.founded().market().players().getFirst();
        var attributes = Cricketer.player(player);
        Candidate candidate = new Candidate(player, new PlayerCondition(0, 0, 1, 0, 0), true);
        Selection side = new Selection(List.of(0), List.of(0), 0);
        SquadPickController.Candidacy fourDay = SquadPickController.candidacy(candidate, side, 0, 1, CricketLine.NONE,
                FOUR_DAY);
        assertEquals(attributes.battingAttributes().defensiveAbility(), fourDay.formatBatting());
        assertEquals(attributes.bowlingAttributes().stamina(), fourDay.formatBowling());
        SquadPickController.FormatRatings t20 = SquadPickController.FormatRatings.of(CricketFormats.T20);
        SquadPickController.Candidacy shortest = SquadPickController.candidacy(candidate, side, 0, 1, CricketLine.NONE,
                t20);
        assertEquals(attributes.battingAttributes().aggressiveAbility(), shortest.formatBatting());
        assertEquals(attributes.bowlingAttributes().death(), shortest.formatBowling());
        SquadPickController.FormatRatings oneDay = SquadPickController.FormatRatings.of(CricketFormats.ONE_DAY);
        assertNull(oneDay.batting(), "a one-day innings asks for the overall batting, which has a column already");
        assertNull(SquadPickController.candidacy(candidate, side, 0, 1, CricketLine.NONE, oneDay).formatBatting());
        assertEquals("Death", oneDay.bowling());
    }

    @Test
    void anExhaustedPlayerInTheSideIsFlagged() {
        LeaguePlayer player = Worlds.founded().market().players().getFirst();
        int id = player.id();
        Candidate worn = new Candidate(player, new PlayerCondition(0, 40, 1, 0, 6), true);
        SquadPickController.Candidacy picked = SquadPickController.candidacy(worn,
                new Selection(List.of(id), List.of(id), id), null, 1, CricketLine.NONE, FOUR_DAY);
        assertEquals("Exhausted", picked.warning());
        SquadPickController.Candidacy left = SquadPickController.candidacy(worn,
                new Selection(List.of(0), List.of(0), 0), null, 1, CricketLine.NONE, FOUR_DAY);
        assertNull(left.warning(), "one left out is no risk to the side");
    }
}
