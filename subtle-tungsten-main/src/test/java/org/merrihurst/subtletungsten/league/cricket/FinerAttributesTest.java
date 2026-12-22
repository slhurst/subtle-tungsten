package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.world.PlayerGenerator;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.squad.Temperament;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.model.Region;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingDetail;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.HashSet;
import java.util.List;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class FinerAttributesTest {

    private static final BattingAttributes RATED_BATTING = new BattingAttributes(60, 62, 58, 61, 59,
            BattingHand.RIGHT, 63, 57, 60);
    private static final BowlingAttributes RATED_BOWLING = new BowlingAttributes(65, BowlingArm.RIGHT,
            BowlingStyle.FAST_MEDIUM, 82, 68, 62);
    private static final FieldingAttributes FIELDING = new FieldingAttributes(60, 0, 66);

    private static Player player(BattingAttributes batting, BowlingAttributes bowling) {
        return new Player("A Player", batting, bowling, false, 0, FIELDING);
    }

    @Test
    void theTailAndThePartTimersKeepTheirHeadlines() {
        Player derived = FinerAttributes.of(7, player(new BattingAttributes(20), new BowlingAttributes(30)));

        assertEquals(20, derived.battingAttributes().composure());
        assertEquals(30, derived.bowlingAttributes().stamina());
        assertEquals(30, derived.bowlingAttributes().death());
        assertEquals(BowlingDetail.NEUTRAL, derived.bowlingAttributes().detail());
    }

    @Test
    void aSeamerLeansToSwingOrToSeamAndHasABounceOfTheirOwn() {
        Player seamer = player(RATED_BATTING, RATED_BOWLING);
        List<BowlingDetail> details = IntStream.range(0, 200)
                .mapToObj(id -> FinerAttributes.of(id, seamer).bowlingAttributes().detail()).toList();

        details.forEach(d -> {
            assertEquals(-d.swing(), d.seam());
            assertEquals(0, d.flight());
            assertEquals(0, d.variation());
            assertTrue(Math.abs(d.swing()) <= FinerAttributes.MOST_DETAIL);
        });
        assertTrue(details.stream().anyMatch(d -> d.swing() > 0) && details.stream().anyMatch(d -> d.swing() < 0));
        assertTrue(details.stream().anyMatch(d -> d.bounce() != 0));
    }

    @Test
    void aSpinnerFlightsAndVariesItButNeitherSwingsNorSeamsIt() {
        Player spinner = player(RATED_BATTING, new BowlingAttributes(65, BowlingArm.LEFT, BowlingStyle.FINGER_SPIN,
                52, 68, 62));
        List<BowlingDetail> details = IntStream.range(0, 200)
                .mapToObj(id -> FinerAttributes.of(id, spinner).bowlingAttributes().detail()).toList();

        details.forEach(d -> assertEquals(0, d.swing() + d.seam() + d.bounce()));
        assertTrue(details.stream().anyMatch(d -> d.flight() != 0));
        assertTrue(details.stream().anyMatch(d -> d.variation() != 0));
    }

    @Test
    void aPlayerKeepsTheirHeadWithBatAndBallAlike() {
        Player player = player(RATED_BATTING, RATED_BOWLING);
        IntStream.range(0, 100).forEach(id -> {
            Player derived = FinerAttributes.of(id, player);
            assertEquals(derived.battingAttributes().composure() - RATED_BATTING.overallRating(),
                    derived.bowlingAttributes().detail().composure());
        });
    }

    @Test
    void theSamePlayerIsAlwaysGivenTheSame() {
        Player player = player(RATED_BATTING, RATED_BOWLING);

        assertEquals(FinerAttributes.of(11, player).toString(), FinerAttributes.of(11, player).toString());
    }

    @Test
    void everythingElseIsKept() {
        Player player = player(RATED_BATTING, RATED_BOWLING);
        Player derived = FinerAttributes.of(11, player);

        assertEquals(RATED_BATTING, derived.battingAttributes().withComposure(RATED_BATTING.overallRating()));
        assertEquals(RATED_BOWLING, derived.bowlingAttributes().withStaminaAndDeath(65, 65)
                .withDetail(BowlingDetail.NEUTRAL));
        assertEquals(FIELDING, derived.fielding().withCloseCatchingAndThrowing(60, 66));
    }

    @Test
    void composureFollowsTheNatureThatDerbiesWeighOn() {
        Player player = player(RATED_BATTING, RATED_BOWLING);
        List<Integer> ids = IntStream.range(0, 200).boxed().toList();
        // The steadiest natures are the most composed
        int mostComposed = ids.stream().max((a, b) -> Integer.compare(
                FinerAttributes.of(a, player).battingAttributes().composure(),
                FinerAttributes.of(b, player).battingAttributes().composure())).orElseThrow();
        int leastComposed = ids.stream().min((a, b) -> Integer.compare(
                FinerAttributes.of(a, player).battingAttributes().composure(),
                FinerAttributes.of(b, player).battingAttributes().composure())).orElseThrow();
        assertTrue(Temperament.nature(mostComposed) < 0.1);
        assertTrue(Temperament.nature(leastComposed) > 0.9);
    }

    @Test
    void theGapsAverageOutAtNothing() {
        Player player = player(RATED_BATTING, RATED_BOWLING);
        int n = 4000;
        double composure = 0;
        double stamina = 0;
        double death = 0;
        double close = 0;
        double throwing = 0;
        for (int id = 0; id < n; id++) {
            Player derived = FinerAttributes.of(id, player);
            composure += derived.battingAttributes().composure() - 60;
            stamina += derived.bowlingAttributes().stamina() - 65;
            death += derived.bowlingAttributes().death() - 65;
            close += derived.fielding().closeCatching() - 60;
            throwing += derived.fielding().throwing() - 66;
            assertTrue(Math.abs(derived.battingAttributes().composure() - 60) <= FinerAttributes.COMPOSURE_SPREAD);
        }
        for (double total : new double[]{composure, stamina, death, close, throwing}) {
            assertEquals(0, total / n, 0.5);
        }
    }

    @Test
    void ratingsStayInRange() {
        Player best = new Player("Best", new BattingAttributes(100, 100, 100, 100, 99, BattingHand.LEFT),
                new BowlingAttributes(100, BowlingArm.LEFT, BowlingStyle.FAST, 95, 100, 99), false, 0,
                new FieldingAttributes(100, 0, 100));
        for (int id = 0; id < 200; id++) {
            // The constructors refuse anything out of range
            assertTrue(FinerAttributes.of(id, best).battingAttributes().composure() <= 100);
        }
    }

    @Test
    void generatedPlayersHaveThem() {
        PlayerGenerator generator = new PlayerGenerator(CricketAthletes.INSTANCE);
        SplittableRandom random = new SplittableRandom(3);
        var taken = new HashSet<String>();
        int rated = 0;
        for (int id = 1; id <= 50; id++) {
            LeaguePlayer player = generator.youth(id, Region.NORTH, false, 60, taken, random);
            assertEquals(Cricketer.player(FinerAttributes.of(player)).toString(), Cricketer.player(player).toString());
            rated += Cricketer.player(player).fielding().closeCatching() != Cricketer.player(player).fielding().fielding() ? 1 : 0;
        }
        assertTrue(rated > 30, "most fielders' close catching is their own: " + rated);
    }

    @Test
    void captaincyComesFromTheIdAloneAboutAnAverageCaptain() {
        Player rated = FinerAttributes.of(5, player(RATED_BATTING, RATED_BOWLING));
        Player tail = FinerAttributes.of(5, player(new BattingAttributes(20), new BowlingAttributes(30)));
        assertEquals(FinerAttributes.captaincy(5), rated.captaincy());
        assertEquals(rated.captaincy(), tail.captaincy());

        int n = 4000;
        double management = 0;
        double tactics = 0;
        for (int id = 0; id < n; id++) {
            management += FinerAttributes.captaincy(id).management();
            tactics += FinerAttributes.captaincy(id).tactics();
        }
        assertEquals(CaptaincyAttributes.AVERAGE_RATING, management / n, 1);
        assertEquals(CaptaincyAttributes.AVERAGE_RATING, tactics / n, 1);
    }
}
