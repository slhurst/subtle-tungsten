package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Region;
import org.merrihurst.career.world.Nationality;
import org.merrihurst.career.world.PlayerBrief;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BattingPreference;
import org.merrihurst.subtletungsten.model.players.BattingRole;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BattingPreferencesTest {

    private static Player batter(int defensive, int seam, int spin, int aggressive, int power) {
        return new Player("B", new BattingAttributes(60, seam, spin, aggressive, defensive, BattingHand.RIGHT, 60,
                power, 60), new BowlingAttributes(20));
    }

    @Test
    void onlyThosePickedToBatMindWhereTheyBat() {
        Player bowler = new Player("Q", new BattingAttributes(25), new BowlingAttributes(70));
        assertSame(BattingPreference.NONE, BattingPreferences.of(7, bowler));
    }

    @Test
    void aPreferenceIsTheSameForTheSamePlayer() {
        Player batter = batter(70, 70, 50, 50, 50);
        assertEquals(BattingPreferences.of(12, batter), BattingPreferences.of(12, batter));
    }

    @Test
    void aBatterWhoDefendsLeansToOpeningAndOneWhoHitsToTheMiddleOrder() {
        Player defender = batter(75, 75, 55, 45, 45);
        Player hitter = batter(45, 50, 55, 75, 80);
        Map<BattingRole, Integer> defenders = new EnumMap<>(BattingRole.class);
        Map<BattingRole, Integer> hitters = new EnumMap<>(BattingRole.class);
        for (int id = 1; id <= 400; id++) {
            defenders.merge(BattingPreferences.of(id, defender).role(), 1, Integer::sum);
            hitters.merge(BattingPreferences.of(id, hitter).role(), 1, Integer::sum);
        }
        assertTrue(defenders.getOrDefault(BattingRole.OPENER, 0) > 200, defenders.toString());
        assertTrue(hitters.getOrDefault(BattingRole.MIDDLE_ORDER, 0) > 200, hitters.toString());
    }

    @Test
    void nobodyPickedToBatPrefersAPlaceBelowSeven() {
        Player hitter = batter(45, 50, 55, 75, 80);
        Player keeper = new Player("K", hitter.battingAttributes(), new BowlingAttributes(5), true);
        Player allRounder = new Player("A", hitter.battingAttributes(),
                new BowlingAttributes(70, BowlingArm.RIGHT, BowlingStyle.MEDIUM, 78, 72, 68));
        assertTrue(allRounder.bowlingAttributes().rated());
        for (int id = 1; id <= 400; id++) {
            for (Player player : List.of(hitter, keeper, allRounder)) {
                assertNotEquals(BattingRole.LOWER_ORDER, BattingPreferences.of(id, player).role());
            }
        }
    }

    @Test
    void aSavedPreferenceForTheLowerOrderBecomesOneForTheBestRoleAboveIt() {
        BattingPreference lower = new BattingPreference(BattingRole.LOWER_ORDER, 80);
        assertEquals(new BattingPreference(BattingRole.MIDDLE_ORDER, 80),
                BattingPreferences.corrected(batter(45, 50, 55, 75, 80).withPreference(lower)).preference());
        assertEquals(new BattingPreference(BattingRole.OPENER, 80),
                BattingPreferences.corrected(batter(75, 75, 55, 45, 45).withPreference(lower)).preference());
    }

    @Test
    void otherSavedPreferencesAreLeftAlone() {
        Player opener = batter(45, 50, 55, 75, 80).withPreference(new BattingPreference(BattingRole.OPENER, 30));
        assertSame(opener, BattingPreferences.corrected(opener));
        Player bowler = new Player("Q", new BattingAttributes(25), new BowlingAttributes(70));
        assertSame(bowler, BattingPreferences.corrected(bowler));
    }

    @Test
    void preferencesRangeFromMildToStrong() {
        Player batter = batter(62, 60, 60, 60, 60);
        int[] strengths = IntStream.rangeClosed(1, 500).map(id -> BattingPreferences.of(id, batter).strength())
                .toArray();
        assertTrue(IntStream.of(strengths).anyMatch(s -> s < 34));
        assertTrue(IntStream.of(strengths).anyMatch(s -> s >= 67));
        assertEquals(BattingPreferences.STRENGTH, IntStream.of(strengths).average().orElseThrow(), 5);
    }

    @Test
    void aCareersBatterIsMadeWithAPreference() {
        PlayerBrief brief = new PlayerBrief(PlayerRole.BATTER, Nationality.ENGLISH, Region.NORTH, 25, 70);
        SplittableRandom random = new SplittableRandom(3);
        Player player = ((Cricketer) CricketAthletes.INSTANCE.athlete(9, "A", brief, 70, Category.MEN, random))
                .player();
        assertEquals(BattingPreferences.of(9, player.withPreference(BattingPreference.NONE)), player.preference());
        assertFalse(player.preference().none());
    }
}
