package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.model.HeadToHead;
import org.merrihurst.subtletungsten.model.Dismissals;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.engine.moment.MomentThreshold;
import org.merrihurst.subtletungsten.match.InningsView;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingDetail;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InningsPageTest {

    private static final Scorecard SCORECARD = new Scorecard("England", "South Africa", 10, 0, "2", "5.00",
            List.of(new Scorecard.Batter("AN Cook", "not out", 8, 9, 1, 0),
                    new Scorecard.Batter("AD Hales", "not out", 2, 3, 0, 0)),
            List.of(), Scorecard.Extras.NONE, List.of(), false, null);

    private final Team you = Teams.numbered("You", 1, "You", (i, b) -> b.keeper(i == 1));
    private final Team them = Teams.numbered("Them", 2, "Them", (i, b) -> b.keeper(i == 1));

    private InningsPage page(Innings innings) {
        Match match = new Match(1, ImmutableList.of(innings), you, them, MatchType.TEST);
        return InningsPage.of(InningsView.of(match, new RulebookCaptain()), false);
    }

    private static BallResult ball(int runs, Player batter) {
        return new BallResult(runs, false, batter, null);
    }

    @Test
    void ballsFacedFollowTheRunsInBrackets() {
        assertEquals("(9)", InningsPage.ballsFaced(SCORECARD, "AN Cook"));
        assertEquals("(3)", InningsPage.ballsFaced(SCORECARD, "AD Hales"));
    }

    @Test
    void aBatterNotOnTheCardHasFacedNoBalls() {
        assertEquals("(0)", InningsPage.ballsFaced(SCORECARD, "JE Root"));
    }

    @Test
    void whileTheUserBatsTheyFaceABowlerAndChooseNone() {
        InningsPage page = page(new Innings(them, you, overs -> false, MatchType.TEST));
        assertNotNull(page.batting());
        assertTrue(page.batting().playerBatting());
        assertNull(page.bowlers(), "only the side in the field chooses a bowler");
        assertEquals("", page.requiredRunRate(), "there's no target in the first innings, but the page always shows one");
    }

    @Test
    void anInningsWithoutABallHasNoRateToShow() {
        assertEquals(InningsPage.NO_RATE, Scorecard.formatRunsPerOver(0, 0),
                "the page knows a ball has been bowled by the scorecard's rate");
        InningsPage page = page(new Innings(them, you, overs -> false, MatchType.TEST));
        assertFalse(page.bowled());
        assertFalse(page.chasing());
    }

    @Test
    void whileTheUserBowlsTheyChooseABowlerAndFaceNone() {
        InningsPage page = page(new Innings(you, them, overs -> false, MatchType.TEST));
        assertNull(page.batting());
        assertEquals(10, page.bowlers().size(), "everyone but the keeper");
    }

    @Test
    void thePageIsGivenEveryChoiceOfMomentsWithItsWeight() {
        List<InningsPage.MomentChoice> choices = page(new Innings(them, you, overs -> false, MatchType.TEST)).moments();
        assertEquals(List.of("OFF", "BIG_MOMENTS", "EVERY_WICKET_AND_SIX"),
                choices.stream().map(InningsPage.MomentChoice::name).toList(),
                "the names are what the page sends back, so the server must know each");
        assertEquals(List.of("Off", "Big moments", "Every wicket and six"),
                choices.stream().map(InningsPage.MomentChoice::label).toList());
        for (InningsPage.MomentChoice choice : choices) {
            MomentThreshold threshold = MomentThreshold.valueOf(choice.name());
            assertEquals(threshold.weight(), choice.weight());
            assertEquals(threshold == MomentThreshold.DEFAULT, choice.standard());
        }
    }

    @Test
    void theBattersShowTheirScoresAndBallsFaced() {
        Innings innings = new Innings(them, you, overs -> false, MatchType.TEST);
        Player first = you.players().get(0);
        Player second = you.players().get(1);
        // An odd number of runs, then the change of ends at the over, leaves the second batter on strike
        innings.addOver(new Over(them.players().get(10), ImmutableList.of(ball(1, first), ball(4, second),
                ball(0, second), ball(0, second), ball(1, second), ball(0, first)), second, first));
        InningsPage page = page(innings);
        assertEquals(List.of("You2", "5", "(4)"), List.of(page.striker().striker(), page.striker().strikerScore(),
                page.striker().strikerBalls()));
        assertEquals(List.of("You1", "1", "(2)"), List.of(page.nonStriker().nonStriker(),
                page.nonStriker().nonStrikerScore(), page.nonStriker().nonStrikerBalls()));
    }

    @Test
    void aWicketWaitingForTheNextBatterShowsANewBatter() {
        Innings innings = new Innings(them, you, overs -> false, MatchType.TEST);
        Player first = you.players().get(0);
        Player second = you.players().get(1);
        innings.setPartOver(new PartOver(them.players().get(10), ImmutableList.of(ball(1, first),
                new BallResult(0, true, second, WicketType.BOWLED)), null, first));
        InningsPage.Striker striker = page(innings).striker();
        assertEquals(new InningsPage.Striker("New batter", "", "", ""), striker);
    }

    @Test
    void bothSidesAreDescribedPlayerByPlayerInBattingOrder() {
        InningsPage page = page(new Innings(them, you, overs -> false, MatchType.TEST));
        assertEquals(you.players().stream().map(Player::name).toList(),
                page.battingXi().stream().map(PlayerCard::name).toList());
        assertEquals(them.players().stream().map(Player::name).toList(),
                page.bowlingXi().stream().map(PlayerCard::name).toList());
        PlayerCard keeper = page.battingXi().getFirst();
        assertTrue(keeper.keeper());
        assertEquals("You", keeper.team());
        assertEquals("+0", keeper.form(), "form is signed, as it adds to or takes from the player's ratings");
    }

    @Test
    void aCardSaysHowSureOfThemselvesAPlayerIsOnlyIfTheyBroughtAnyConfidence() {
        Player player = Players.named("JM Anderson").build();
        assertNull(PlayerCard.of(player, them).confidence(), "nobody brings any outside a career");
        assertEquals("confident", PlayerCard.of(player, them, Map.of("JM Anderson", 0.6)).confidence());
        assertEquals("out of touch", PlayerCard.of(player, them, Map.of("JM Anderson", -0.6)).confidence());
    }

    @Test
    void aCardShowsThePlayersAbilities() {
        Player player = Players.named("JM Anderson").batting(30).bowling(85).accuracy(90).build().withForm(-2);
        PlayerCard card = PlayerCard.of(player, them);
        assertEquals(30, card.batting());
        assertEquals(85, card.bowling());
        assertEquals(90, card.accuracy());
        assertEquals("-2", card.form());
        assertEquals(player.bowlingAttributes().bowlingType(), card.bowlingType());
        assertFalse(card.keeper());
    }

    @Test
    void aCardShowsTheDetailOfTheKindOfBowlerTheyAre() {
        BowlingDetail detail = new BowlingDetail(6, -6, 4, 9, -3, 5);
        PlayerCard seamer = PlayerCard.of(new Player("Seamer", new BattingAttributes(20),
                new BowlingAttributes(70, BowlingArm.RIGHT, BowlingStyle.FAST, 88, 70, 60).withDetail(detail)), them);
        assertFalse(seamer.spinner());
        assertEquals(List.of(66, 54, 74, 75), List.of(seamer.swing(), seamer.seamMovement(), seamer.bounce(),
                seamer.nerve()));
        PlayerCard spinner = PlayerCard.of(new Player("Spinner", new BattingAttributes(20),
                new BowlingAttributes(70, BowlingArm.LEFT, BowlingStyle.WRIST_SPIN, 50, 70, 60).withDetail(detail)),
                them);
        assertTrue(spinner.spinner());
        assertEquals(List.of(79, 67, 75), List.of(spinner.flight(), spinner.variation(), spinner.nerve()));
        assertEquals("slower ball, cutter", seamer.alsoBowls());
        assertEquals("googly, top-spinner", spinner.alsoBowls());
        assertNull(PlayerCard.of(Players.player("Part-timer"), them).alsoBowls());
    }

    @Test
    void aCardSaysWhoHasGotThePlayerOutAndWhomTheyHaveGotOut() {
        Player player = Players.named("JM Anderson").build();
        HeadToHead history = new HeadToHead(Map.of("JM Anderson", Map.of("B Bowler", new Dismissals(1, 0)),
                "A Batter", Map.of("JM Anderson", new Dismissals(4, 2))));

        assertEquals(List.of("Out to B Bowler once", "Has got A Batter out 4 times"),
                PlayerCard.of(player, them, Map.of(), history).history());
    }
}
