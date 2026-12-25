package org.merrihurst.subtletungsten.model.players;

import org.merrihurst.career.model.Category;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PlayerAndTeamTest {

    private static Player player(String name, int batting, boolean keeper) {
        return Players.named(name).batting(batting).keeper(keeper).build();
    }

    private static List<Player> players(boolean withKeeper) {
        ImmutableList.Builder<Player> players = ImmutableList.builder();
        for (int i = 1; i <= 11; i++) {
            players.add(player("P" + i, 50, withKeeper && i == 7));
        }
        return players.build();
    }

    @Test
    void playersAreEqualByNameAlone() {
        Player a = player("JE Root", 95, false);
        Player b = player("JE Root", 10, true);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, player("BA Stokes", 95, false));
        assertNotEquals(a, "JE Root");
    }

    @Test
    void unratedPlayersFieldAndKeepAverageAndKeepTheirFieldingInForm() {
        Player player = player("JE Root", 95, false);
        assertEquals(FieldingAttributes.AVERAGE, player.fielding());
        Player rated = player.withFielding(new FieldingAttributes(85, 10)).withForm(5);
        assertEquals(new FieldingAttributes(85, 10), rated.fielding());
        assertEquals(FieldingAttributes.AVERAGE_RATING, rated.fielding().speed(), "speed unrated is average");
        assertEquals(5, rated.form());
        assertEquals(player.battingAttributes(), rated.battingAttributes());
    }

    @Test
    void aStandInKeepsHalfAsWellAsTheyCatchClose() {
        Player batter = player("JE Root", 95, false).withFielding(new FieldingAttributes(60, 0, 70, 80, 50)).withForm(3);
        Player standIn = batter.withTheGloves();
        assertTrue(standIn.wicketkeeper());
        assertEquals(new FieldingAttributes(60, 40, 70, 80, 50), standIn.fielding());
        assertEquals(3, standIn.form());
        Player keeper = player("JM Bairstow", 80, true);
        assertSame(keeper, keeper.withTheGloves(), "a keeper keeps as well as ever");
    }

    @Test
    void fieldingRatingsAreOutOf100() {
        assertThrows(IllegalArgumentException.class, () -> new FieldingAttributes(101, 50));
        assertThrows(IllegalArgumentException.class, () -> new FieldingAttributes(-1, 50));
        assertThrows(IllegalArgumentException.class, () -> new FieldingAttributes(50, 101));
        assertThrows(IllegalArgumentException.class, () -> new FieldingAttributes(50, -1));
        assertThrows(IllegalArgumentException.class, () -> new FieldingAttributes(50, 50, 101));
        assertThrows(IllegalArgumentException.class, () -> new FieldingAttributes(50, 50, -1));
        assertThrows(NullPointerException.class, () -> player("JE Root", 95, false).withFielding(null));
    }

    @Test
    void formChangesNothingElseAboutAPlayer() {
        Player player = player("JE Root", 95, true);
        assertEquals(0, player.form());
        Player inForm = player.withForm(7);
        assertEquals(7, inForm.form());
        assertEquals(player, inForm);
        assertEquals(player.battingAttributes(), inForm.battingAttributes());
        assertEquals(player.bowlingAttributes(), inForm.bowlingAttributes());
        assertTrue(inForm.wicketkeeper());
    }

    @Test
    void playerSpeedComesFromBowlingAttributes() {
        assertEquals(new BowlingAttributes(50).speedInMph(), player("P", 50, false).speedInMph());
    }

    @Test
    void battersDefaultToRightHanded() {
        assertEquals(BattingHand.RIGHT, new BattingAttributes(50).hand());
        assertEquals(BattingHand.LEFT, new BattingAttributes(50, BattingHand.LEFT).hand());
        assertEquals("Left-handed", BattingHand.LEFT.description());
    }

    @Test
    void battingAttributesNeedAHand() {
        assertThrows(NullPointerException.class, () -> new BattingAttributes(50, null));
    }

    @Test
    void bowlersDefaultToRightArmMediumFast() {
        BowlingAttributes attributes = new BowlingAttributes(50);
        assertEquals(BowlingArm.RIGHT, attributes.arm());
        assertEquals(BowlingStyle.MEDIUM_FAST, attributes.style());
        assertEquals(80, attributes.speedInMph());
    }

    @Test
    void bowlersBowlAtTheirStylesTypicalSpeedUnlessGivenOne() {
        assertEquals(BowlingStyle.FAST.typicalSpeedInMph(), new BowlingAttributes(50, BowlingArm.RIGHT, BowlingStyle.FAST).speedInMph());
        assertEquals(93, new BowlingAttributes(50, BowlingArm.RIGHT, BowlingStyle.FAST, 93).speedInMph());
        assertTrue(BowlingStyle.FAST.typicalSpeedInMph() > BowlingStyle.MEDIUM.typicalSpeedInMph());
        assertTrue(BowlingStyle.MEDIUM.typicalSpeedInMph() > BowlingStyle.FINGER_SPIN.typicalSpeedInMph());
    }

    @Test
    void implausibleSpeedsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new BowlingAttributes(50, BowlingArm.RIGHT, BowlingStyle.FAST, 0));
        assertThrows(IllegalArgumentException.class, () -> new BowlingAttributes(50, BowlingArm.RIGHT, BowlingStyle.FAST, 150));
    }

    @Test
    void unratedBowlersAreAsAccurateAndMoveTheBallAsMuchAsTheirOverallRating() {
        BowlingAttributes bowling = new BowlingAttributes(65, BowlingArm.LEFT, BowlingStyle.FAST, 90);
        assertEquals(65, bowling.accuracy());
        assertEquals(65, bowling.movement());
        BowlingAttributes rated = new BowlingAttributes(65, BowlingArm.LEFT, BowlingStyle.FAST, 90, 80, 50);
        assertEquals(80, rated.accuracy());
        assertEquals(50, rated.movement());
    }

    @Test
    void accuracyAndMovementAreOutOf100() {
        assertThrows(IllegalArgumentException.class, () -> new BowlingAttributes(50, BowlingArm.RIGHT, BowlingStyle.FAST, 90, -1, 50));
        assertThrows(IllegalArgumentException.class, () -> new BowlingAttributes(50, BowlingArm.RIGHT, BowlingStyle.FAST, 90, 101, 50));
        assertThrows(IllegalArgumentException.class, () -> new BowlingAttributes(50, BowlingArm.RIGHT, BowlingStyle.FAST, 90, 50, -1));
        assertThrows(IllegalArgumentException.class, () -> new BowlingAttributes(50, BowlingArm.RIGHT, BowlingStyle.FAST, 90, 50, 101));
    }

    @Test
    void bowlingTypeIsDescribed() {
        assertEquals("Left-arm finger spin", new BowlingAttributes(50, BowlingArm.LEFT, BowlingStyle.FINGER_SPIN).bowlingType());
        assertEquals("Right-arm fast-medium", new BowlingAttributes(50, BowlingArm.RIGHT, BowlingStyle.FAST_MEDIUM).bowlingType());
    }

    @Test
    void onlyFingerAndWristSpinAreSpin() {
        for (BowlingStyle style : BowlingStyle.values()) {
            assertEquals(style == BowlingStyle.FINGER_SPIN || style == BowlingStyle.WRIST_SPIN, style.isSpin(), style.name());
        }
    }

    @Test
    void fingerSpinTurnsAwayFromBattersOfTheOtherHand() {
        BowlingAttributes offSpinner = new BowlingAttributes(50, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN);
        BowlingAttributes slowLeftArmer = new BowlingAttributes(50, BowlingArm.LEFT, BowlingStyle.FINGER_SPIN);
        assertTrue(offSpinner.turnsAwayFrom(BattingHand.LEFT));
        assertFalse(offSpinner.turnsAwayFrom(BattingHand.RIGHT));
        assertTrue(slowLeftArmer.turnsAwayFrom(BattingHand.RIGHT));
        assertFalse(slowLeftArmer.turnsAwayFrom(BattingHand.LEFT));
    }

    @Test
    void wristSpinTurnsAwayFromBattersOfTheSameHand() {
        BowlingAttributes legSpinner = new BowlingAttributes(50, BowlingArm.RIGHT, BowlingStyle.WRIST_SPIN);
        BowlingAttributes leftArmWristSpinner = new BowlingAttributes(50, BowlingArm.LEFT, BowlingStyle.WRIST_SPIN);
        assertTrue(legSpinner.turnsAwayFrom(BattingHand.RIGHT));
        assertFalse(legSpinner.turnsAwayFrom(BattingHand.LEFT));
        assertTrue(leftArmWristSpinner.turnsAwayFrom(BattingHand.LEFT));
        assertFalse(leftArmWristSpinner.turnsAwayFrom(BattingHand.RIGHT));
    }

    @Test
    void seamersDoNotTurnTheBall() {
        for (BowlingStyle style : BowlingStyle.values()) {
            if (!style.isSpin()) {
                for (BowlingArm arm : BowlingArm.values()) {
                    for (BattingHand hand : BattingHand.values()) {
                        assertFalse(new BowlingAttributes(50, arm, style).turnsAwayFrom(hand), arm + " " + style + " to " + hand);
                    }
                }
            }
        }
    }

    @Test
    void bowlingAttributesNeedAnArmAndStyle() {
        assertThrows(NullPointerException.class, () -> new BowlingAttributes(50, null, BowlingStyle.FAST));
        assertThrows(NullPointerException.class, () -> new BowlingAttributes(50, BowlingArm.LEFT, null));
    }

    @Test
    void teamsNeedEightToElevenPlayers() {
        assertEquals(6, new Team(players(false).subList(0, 8), "short", 1).fielders());
        List<Player> seven = players(false).subList(0, 7);
        assertThrows(IllegalArgumentException.class, () -> new Team(seven, "too short", 1));
        List<Player> twelve = new ArrayList<>(players(false));
        twelve.add(player("P12", 50, false));
        assertThrows(IllegalArgumentException.class, () -> new Team(twelve, "long", 1));
    }

    @Test
    void teamFindsItsWicketkeeper() {
        assertEquals("P7", new Team(players(true), "t", 1).wicketkeeper().name());
        assertNull(new Team(players(false), "t", 1).wicketkeeper());
    }

    @Test
    void aTeamsKeeperIsOneOfItsOwnWicketkeepers() {
        List<Player> players = players(true);
        Player keeper = players.get(6);
        assertSame(keeper, new Team(players, "t", 1, keeper.withForm(5)).wicketkeeper(), "the team's own copy");
        assertThrows(IllegalArgumentException.class, () -> new Team(players, "t", 1, players.get(0)), "not a keeper");
        assertThrows(IllegalArgumentException.class, () -> new Team(players, "t", 1, player("P99", 50, true)),
                "not in the team");
    }

    @Test
    void teamsAreEqualByIdAlone() {
        Team a = new Team(players(false), "England", 1);
        Team renamed = new Team(players(true), "England XI", 1);
        assertEquals(a, renamed);
        assertEquals(a.hashCode(), renamed.hashCode());
        assertNotEquals(a, new Team(players(false), "England", 2));
        assertNotEquals(a, Collections.emptyList());
    }

    @Test
    void aWomansSpeedIsJudgedAgainstHerOwnGame() {
        BowlingAttributes quickWoman = new BowlingAttributes(70, BowlingArm.RIGHT, BowlingStyle.FAST, 75);
        assertEquals(92, quickWoman.speedAsMensInMph(Category.WOMEN));
        assertEquals(75, quickWoman.speedAsMensInMph(Category.MEN));
        for (BowlingStyle style : BowlingStyle.values()) {
            assertEquals(style.typicalSpeedInMph(), style.typicalSpeedInMph(Category.MEN));
            assertTrue(style.typicalSpeedInMph(Category.WOMEN) < style.typicalSpeedInMph(), style.toString());
        }
    }

    @Test
    void finerAttributesNobodyHasRatedEqualTheirHeadlines() {
        BattingAttributes batting = new BattingAttributes(60, 62, 58, 61, 59, BattingHand.LEFT, 63, 57, 60);
        assertEquals(60, batting.composure());
        BowlingAttributes bowling = new BowlingAttributes(65, BowlingArm.LEFT, BowlingStyle.FAST, 90, 70, 60);
        assertEquals(65, bowling.stamina());
        assertEquals(65, bowling.death());
        FieldingAttributes fielding = new FieldingAttributes(55, 0, 75);
        assertEquals(55, fielding.closeCatching());
        assertEquals(75, fielding.throwing());
        assertEquals(new FieldingAttributes(70, 70, 70, 70, 70), FieldingAttributes.AVERAGE);
    }

    @Test
    void finerAttributesCanBeGiven() {
        BattingAttributes batting = new BattingAttributes(60).withComposure(70);
        assertEquals(70, batting.composure());
        assertEquals(60, batting.overallRating());
        BowlingAttributes bowling = new BowlingAttributes(65).withStaminaAndDeath(55, 75);
        assertEquals(55, bowling.stamina());
        assertEquals(75, bowling.death());
        assertEquals(55, bowling.atWomensSpeed().stamina(), "a woman's speed keeps the rest");
        FieldingAttributes fielding = new FieldingAttributes(60, 0, 70).withCloseCatchingAndThrowing(80, 50);
        assertEquals(new FieldingAttributes(60, 0, 70, 80, 50), fielding);
    }

    @Test
    void finerRatingsAreOutOf100() {
        BowlingAttributes bowling = new BowlingAttributes(50);
        assertThrows(IllegalArgumentException.class, () -> bowling.withStaminaAndDeath(-1, 50));
        assertThrows(IllegalArgumentException.class, () -> bowling.withStaminaAndDeath(50, 101));
        FieldingAttributes fielding = new FieldingAttributes(50, 50);
        assertThrows(IllegalArgumentException.class, () -> fielding.withCloseCatchingAndThrowing(101, 50));
        assertThrows(IllegalArgumentException.class, () -> fielding.withCloseCatchingAndThrowing(50, -1));
    }

    @Test
    void onlyBattersAndBowlersWithTraitsOfTheirOwnAreRated() {
        assertFalse(new BattingAttributes(60).rated());
        assertFalse(new BattingAttributes(60).withComposure(70).rated(), "composure alone doesn't count");
        assertTrue(new BattingAttributes(60, 61, 60, 60, 60, BattingHand.RIGHT).rated());
        assertTrue(new BattingAttributes(60, 60, 59, 60, 60, BattingHand.RIGHT).rated());
        assertTrue(new BattingAttributes(60, 60, 60, 61, 60, BattingHand.RIGHT).rated());
        assertTrue(new BattingAttributes(60, 60, 60, 60, 61, BattingHand.RIGHT).rated());
        assertTrue(new BattingAttributes(60, 60, 60, 60, 60, BattingHand.RIGHT, 61, 60, 60).rated());
        assertTrue(new BattingAttributes(60, 60, 60, 60, 60, BattingHand.RIGHT, 60, 61, 60).rated());
        assertTrue(new BattingAttributes(60, 60, 60, 60, 60, BattingHand.RIGHT, 60, 60, 61).rated());
        assertFalse(new BowlingAttributes(60).rated());
        assertFalse(new BowlingAttributes(60).withStaminaAndDeath(50, 70).rated(), "stamina and death don't count");
        assertTrue(new BowlingAttributes(60, BowlingArm.RIGHT, BowlingStyle.FAST, 90, 61, 60).rated());
        assertTrue(new BowlingAttributes(60, BowlingArm.RIGHT, BowlingStyle.FAST, 90, 60, 61).rated());
    }
}
