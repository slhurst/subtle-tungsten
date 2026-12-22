package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.finance.BuildingProject;
import org.merrihurst.career.coaches.Coaching;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.squad.PlayerModel;
import org.merrihurst.career.squad.SquadFixtures;
import org.merrihurst.subtletungsten.model.players.BowlingDetail;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DevelopmentTest {
    private static LeaguePlayer after(LeaguePlayer player, int winters, int appearances, int facilities,
                                      boolean fullTime, Random random) {
        for (int i = 0; i < winters; i++) {
            player = Development.winter(player, appearances, facilities, fullTime, random);
        }
        return player;
    }

    /** The average main rating over many careers, so luck evens out. */
    private static double average(LeaguePlayer player, int winters, int appearances, int facilities,
                                  boolean fullTime) {
        Random random = new Random(1);
        double total = 0;
        for (int i = 0; i < 300; i++) {
            LeaguePlayer grown = after(player, winters, appearances, facilities, fullTime, random);
            total += Math.max(Cricketer.player(grown).battingAttributes().overallRating(),
                    Cricketer.player(grown).bowlingAttributes().overallRating());
        }
        return total / 300;
    }

    @Test
    void finerAttributesKeepTheirGapFromTheirHeadlines() {
        LeaguePlayer player = SquadFixtures.player(1, 50, 60, BowlingStyle.FAST_MEDIUM, false, 21, false);
        Player rated = Cricketer.player(player);
        rated = new Player(rated.name(), rated.battingAttributes().withComposure(55),
                rated.bowlingAttributes().withStaminaAndDeath(64, 52).withDetail(new BowlingDetail(3, -3, 5, 0, 0, -2)),
                false, 0,
                new FieldingAttributes(60, 0, 70, 66, 61));
        LeaguePlayer grown = Development.winter(new LeaguePlayer(1, new Cricketer(rated), 21, "English", false, 75), 24, 3, true,
                new Random(4));

        var batting = Cricketer.player(grown).battingAttributes();
        var bowling = Cricketer.player(grown).bowlingAttributes();
        var fielding = Cricketer.player(grown).fielding();
        assertEquals(5, batting.composure() - batting.overallRating());
        assertEquals(4, bowling.stamina() - bowling.overallRating());
        assertEquals(-8, bowling.death() - bowling.overallRating());
        assertEquals(6, fielding.closeCatching() - fielding.fielding());
        assertEquals(-9, fielding.throwing() - fielding.speed());
        assertEquals(new BowlingDetail(3, -3, 5, 0, 0, -2), bowling.detail(), "a bowler's detail is held as gaps");
    }

    @Test
    void youngPlayersGrowTowardsTheirCeilingAndNotPastIt() {
        LeaguePlayer youngster = SquadFixtures.player(1, 40, 10, BowlingStyle.MEDIUM, false, 18, false);
        Random random = new Random(1);
        LeaguePlayer grown = after(youngster, 8, 30, 5, true, random);
        assertEquals(26, grown.age());
        assertTrue(Cricketer.player(grown).battingAttributes().overallRating() > 60);
        assertTrue(Cricketer.player(grown).battingAttributes().overallRating() <= Development.ceiling(youngster));
        assertTrue(Cricketer.player(grown).bowlingAttributes().overallRating() < 45);
        assertEquals(youngster.id(), grown.id());
    }

    @Test
    void cricketFacilitiesAndProfessionalismSpeedGrowth() {
        LeaguePlayer youngster = SquadFixtures.player(1, 20, 40, BowlingStyle.FINGER_SPIN, false, 18, false);
        double best = average(youngster, 3, 24, 5, true);
        assertTrue(best > average(youngster, 3, 0, 5, true) + 2);
        assertTrue(best > average(youngster, 3, 24, 1, true) + 2);
        assertTrue(best > average(youngster, 3, 24, 5, false) + 2);
    }

    @Test
    void aYoungRegularGrowsMuchFasterThanAYoungsterLeftOut() {
        LeaguePlayer youngster = SquadFixtures.player(1, 40, 10, BowlingStyle.MEDIUM, false, 18, false);
        double regular = average(youngster, 3, Development.FULL_SEASON, 3, true);
        double half = average(youngster, 3, Development.FULL_SEASON / 2, 3, true);
        double leftOut = average(youngster, 3, 0, 3, true);
        assertTrue(regular > half + 2 && half > leftOut + 2, regular + " " + half + " " + leftOut);
    }

    @Test
    void playingCountsForMoreWhileYoungAndAHalfSeasonAsBefore() {
        int young = Development.YOUNG_UNTIL;
        int grown = Development.GROWN_BY;
        assertEquals(0.4, Development.playing(young, 0), 1e-9);
        assertEquals(1.3, Development.playing(young, Development.FULL_SEASON), 1e-9);
        assertEquals(0.6, Development.playing(grown, 0), 1e-9);
        assertEquals(1.0, Development.playing(grown, Development.FULL_SEASON * 2), 1e-9);
        // A year in an academy at the standard spending is worth half a season, which grows anyone as it did before
        for (int age = young - 2; age <= grown + 2; age++) {
            assertEquals(0.8, Development.playing(age, Development.FULL_SEASON / 2), 1e-9, "at " + age);
        }
    }

    @Test
    void whatPlayingIsWorthTapersYearByYearBetweenYoungAndGrown() {
        double before = Development.playing(Development.YOUNG_UNTIL, Development.FULL_SEASON);
        for (int age = Development.YOUNG_UNTIL + 1; age <= Development.GROWN_BY; age++) {
            double now = Development.playing(age, Development.FULL_SEASON);
            assertTrue(now < before && before - now < 0.1, age + ": " + before + " to " + now);
            before = now;
        }
        assertEquals(1, Development.youth(Development.YOUNG_UNTIL - 3), 1e-9);
        assertEquals(0.4, Development.youth(Development.YOUNG_UNTIL + 3), 1e-9);
        assertEquals(0, Development.youth(Development.GROWN_BY + 3), 1e-9);
    }

    @Test
    void aYoungRegularGetsMoreThanTheirAppearancesAlone() {
        int age = Development.YOUNG_UNTIL;
        double justShort = Development.playing(age, Development.REGULAR - 1);
        double regular = Development.playing(age, Development.REGULAR);
        assertEquals(0.8 / Development.FULL_SEASON + Development.REGULAR_BONUS, regular - justShort, 1e-9);
        // A grown regular gets only what their appearances bring
        assertEquals(0.4 / Development.FULL_SEASON, Development.playing(Development.GROWN_BY, Development.REGULAR)
                - Development.playing(Development.GROWN_BY, Development.REGULAR - 1), 1e-9);
    }

    @Test
    void onlyAYoungstersRegularOrSatOutSeasonIsWorthTelling() {
        int young = Development.YOUNG_UNTIL;
        assertEquals(PlayerModel.PlayingTime.REGULAR, Development.playingTime(young, Development.REGULAR));
        assertEquals(PlayerModel.PlayingTime.SAT_OUT, Development.playingTime(young, Development.SAT_OUT - 1));
        assertEquals(PlayerModel.PlayingTime.UNREMARKABLE, Development.playingTime(young, Development.SAT_OUT));
        assertEquals(PlayerModel.PlayingTime.UNREMARKABLE,
                Development.playingTime(Development.GROWN_BY - 1, Development.FULL_SEASON));
        assertEquals(PlayerModel.PlayingTime.UNREMARKABLE, Development.playingTime(Development.GROWN_BY - 1, 0));
    }

    @Test
    void aCeilingIsAboutThePotentialAndTheSameEveryTimeItsWorkedOut() {
        int below = 0;
        int at = 0;
        int above = 0;
        double total = 0;
        for (int id = 1; id <= 4000; id++) {
            int promise = Development.promise(id, "Player " + id);
            assertEquals(promise, Development.promise(id, "Player " + id));
            assertTrue(Math.abs(promise) <= Development.PROMISE_LIMIT);
            total += promise;
            if (promise < 0) {
                below++;
            } else if (promise == 0) {
                at++;
            } else {
                above++;
            }
        }
        assertEquals(Development.PROMISE_MEAN, total / 4000, 0.2);
        assertTrue(below > above && above > 1000 && at > 300, below + " " + at + " " + above);
        // Another career's player with the same id is another player
        long differ = IntStream.rangeClosed(1, 100)
                .filter(id -> Development.promise(id, "Player " + id) != Development.promise(id, "Other " + id)).count();
        assertTrue(differ > 50, String.valueOf(differ));
    }

    @Test
    void aCeilingStaysWithinTheRatingsRange() {
        for (int id = 1; id <= 200; id++) {
            LeaguePlayer player = SquadFixtures.player(id, 40, 10, BowlingStyle.MEDIUM, false, 18, false);
            LeaguePlayer best = new LeaguePlayer(id, player.athlete(), 18, "English", false, 100);
            LeaguePlayer worst = new LeaguePlayer(id, player.athlete(), 18, "English", false, 0);
            assertTrue(Development.ceiling(best) <= 100 && Development.ceiling(worst) >= 0);
        }
    }

    @Test
    void someYoungstersFallShortOfTheirPotentialAndAFewGoPastIt() {
        int fellShort = 0;
        int past = 0;
        Random random = new Random(3);
        for (int id = 1; id <= 300; id++) {
            LeaguePlayer youngster = SquadFixtures.player(id, 45, 10, BowlingStyle.MEDIUM, false, 18, false);
            youngster = new LeaguePlayer(id, youngster.athlete(), 18, "English", false, 70);
            int grown = Cricketer.player(after(youngster, 10, Development.FULL_SEASON, 5, true, random))
                    .battingAttributes().overallRating();
            if (grown < 70 - 3) {
                fellShort++;
            } else if (grown > 70) {
                past++;
            }
        }
        assertTrue(fellShort > 30, "some fall well short: " + fellShort);
        assertTrue(past > 15 && past < 150, "a few go past it: " + past);
    }

    @Test
    void theUsualCoachesDevelopAPlayerAsBefore() {
        LeaguePlayer youngster = SquadFixtures.player(1, 40, 30, BowlingStyle.MEDIUM, true, 19, false);
        assertEquals(Development.winter(youngster, 12, 3, true, new Random(5)),
                Development.winter(youngster, 12, 3, true, Coaching.STANDARD, new Random(5)));
    }

    @Test
    void betterCoachesBringPlayersOnFasterAndOnlyInWhatTheyCoach() {
        LeaguePlayer batter = SquadFixtures.player(1, 30, 30, BowlingStyle.MEDIUM, false, 18, false);
        LeaguePlayer bowler = SquadFixtures.player(2, 30, 30, BowlingStyle.FAST, false, 18, false);
        Coaching batting = new Coaching(CricketCoaches.HEAD, Map.of(CricketCoaches.BATTING, 50));
        double usualBatter = 0;
        double coachedBatter = 0;
        double usualBowler = 0;
        double coachedBowler = 0;
        for (int seed = 0; seed < 200; seed++) {
            usualBatter += Cricketer.player(Development.winter(batter, 24, 3, true, new Random(seed))).battingAttributes()
                    .overallRating();
            coachedBatter += Cricketer.player(Development.winter(batter, 24, 3, true, batting, new Random(seed)))
                    .battingAttributes().overallRating();
            usualBowler += Cricketer.player(Development.winter(bowler, 24, 3, true, new Random(seed))).bowlingAttributes()
                    .overallRating();
            coachedBowler += Cricketer.player(Development.winter(bowler, 24, 3, true, batting, new Random(seed)))
                    .bowlingAttributes().overallRating();
        }
        assertTrue(coachedBatter > usualBatter + 200, coachedBatter + " " + usualBatter);
        assertEquals(usualBowler, coachedBowler);
    }

    @Test
    void quickBowlersFadeFirst() {
        LeaguePlayer quick = SquadFixtures.player(1, 20, 70, BowlingStyle.FAST, false, 30, false);
        LeaguePlayer spinner = SquadFixtures.player(2, 20, 70, BowlingStyle.FINGER_SPIN, false, 30, false);
        assertTrue(average(quick, 4, 20, 3, true) + 3 < average(spinner, 4, 20, 3, true));
        LeaguePlayer old = after(quick, 5, 20, 3, true, new Random(1));
        assertTrue(Cricketer.player(old).speedInMph() < Cricketer.player(quick).speedInMph());
    }

    @Test
    void keepersAndMediumPacersDevelopToo() {
        Random random = new Random(1);
        for (LeaguePlayer player : List.of(SquadFixtures.keeper(1, 50), SquadFixtures.player(2, 20, 50,
                BowlingStyle.MEDIUM, false, 33, false))) {
            assertEquals(player.age() + 1, Development.winter(player, 10, 3, true, random).age());
        }
    }

    @Test
    void onlyTheOldRetireAndEveryoneDoesEventually() {
        Random random = new Random(1);
        LeaguePlayer young = SquadFixtures.batter(1, 40);
        LeaguePlayer veteran = SquadFixtures.player(2, 60, 10, BowlingStyle.MEDIUM, false, 35, false);
        LeaguePlayer ancient = SquadFixtures.player(3, 90, 10, BowlingStyle.MEDIUM, false, 44, false);
        assertFalse(Development.retires(young, 1, random));
        assertTrue(Development.retires(ancient, 0, random));
        assertTrue(Development.retirementChance(veteran, true) > 0);
        assertTrue(Development.retirementChance(veteran, false) > Development.retirementChance(veteran, true));
    }

    @Test
    void theLongerWithoutAClubTheLikelierAPlayerIsToDriftOut() {
        LeaguePlayer youngster = SquadFixtures.batter(1, 40);
        assertEquals(0, Development.driftChance(youngster, 0));
        assertEquals(0, Development.driftChance(youngster, 1));
        assertTrue(Development.driftChance(youngster, 2) > 0);
        assertTrue(Development.driftChance(youngster, 3) > Development.driftChance(youngster, 2));
        assertEquals(1, Development.driftChance(youngster, 4));
    }

    @Test
    void goodPlayersHoldOnLongerWithoutAClubButNotForever() {
        LeaguePlayer good = SquadFixtures.batter(1, 90);
        assertTrue(Development.driftChance(good, 2) > 0);
        assertTrue(Development.driftChance(good, 2) < Development.driftChance(SquadFixtures.batter(2, 40), 2));
        assertEquals(1, Development.driftChance(good, 4));
        assertTrue(Development.retires(good, 4, new Random(1)));
    }

    @Test
    void quickBowlersRetireBeforeBattersWhoRetireBeforeSpinners() {
        double quick = Development.retirementChance(
                SquadFixtures.player(1, 20, 60, BowlingStyle.FAST, false, 35, false), true);
        double batter = Development.retirementChance(
                SquadFixtures.player(2, 60, 10, BowlingStyle.FAST, false, 35, false), true);
        double spinner = Development.retirementChance(
                SquadFixtures.player(3, 20, 60, BowlingStyle.FINGER_SPIN, false, 35, false), true);
        assertTrue(quick > batter);
        assertTrue(batter > spinner);
    }

    @Test
    void anAllRounderAgesByTheBowlingTheyDo() {
        assertEquals(Ageing.QUICK, Ageing.of(
                Cricketer.player(SquadFixtures.player(1, 60, 55, BowlingStyle.FAST_MEDIUM, false, 30, false))));
        assertEquals(Ageing.BATTER, Ageing.of(
                Cricketer.player(SquadFixtures.player(2, 60, 20, BowlingStyle.FAST_MEDIUM, false, 30, false))));
        assertEquals(Ageing.KEEPER, Ageing.of(Cricketer.player(SquadFixtures.keeper(3, 50))));
    }

    @Test
    void bowlingCountsForTheBodyUpToTenPointsBehindTheBatting() {
        assertEquals(Ageing.SPINNER, Ageing.of(
                Cricketer.player(SquadFixtures.player(1, 60, 50, BowlingStyle.WRIST_SPIN, false, 30, false))));
        assertEquals(Ageing.BATTER, Ageing.of(
                Cricketer.player(SquadFixtures.player(2, 60, 49, BowlingStyle.WRIST_SPIN, false, 30, false))));
    }

    @Test
    void keepersFadeMoreSlowlyThanBatters() {
        LeaguePlayer keeper = SquadFixtures.keeper(1, 70);
        LeaguePlayer old = new LeaguePlayer(1, keeper.athlete(), 33, keeper.nationality(), false, 70);
        LeaguePlayer batter = SquadFixtures.player(2, 70, 10, BowlingStyle.MEDIUM, false, 33, false);
        Random random = new Random(1);
        assertTrue(Cricketer.player(after(old, 4, 20, 3, true, random)).battingAttributes().overallRating()
                > Cricketer.player(after(batter, 4, 20, 3, true, random)).battingAttributes().overallRating());
    }

    @Test
    void aSeasonAsCaptainBringsOnTheirCaptaincy() {
        assertEquals(new CaptaincyAttributes(54, 47),
                Development.captaincy(new CaptaincyAttributes(50, 43), Development.FULL_SEASON));
        // Half a season, half as much
        assertEquals(new CaptaincyAttributes(52, 48),
                Development.captaincy(new CaptaincyAttributes(50, 46), Development.FULL_SEASON / 2));
        // More than a season's fixtures teach no more than a season's
        assertEquals(Development.captaincy(new CaptaincyAttributes(50, 50), Development.FULL_SEASON),
                Development.captaincy(new CaptaincyAttributes(50, 50), Development.FULL_SEASON * 2));
    }

    @Test
    void captaincyIsLearntOverYearsAndNeverPastTheCeiling() {
        CaptaincyAttributes captaincy = new CaptaincyAttributes(50, 20);
        int lastGain = Integer.MAX_VALUE;
        for (int season = 0; season < 40; season++) {
            CaptaincyAttributes next = Development.captaincy(captaincy, Development.FULL_SEASON);
            int gain = next.management() - captaincy.management();
            assertTrue(gain >= 0 && gain <= lastGain, "season " + season + ": " + gain);
            assertTrue(next.tactics() >= captaincy.tactics());
            lastGain = gain;
            captaincy = next;
        }
        assertTrue(captaincy.management() <= Development.CAPTAINCY_CEILING);
        assertTrue(captaincy.tactics() <= Development.CAPTAINCY_CEILING);
        assertTrue(captaincy.management() >= Development.CAPTAINCY_CEILING - 5, captaincy.toString());
    }

    @Test
    void aNaturalLeaderAboveTheCeilingStaysWhereTheyAre() {
        assertEquals(new CaptaincyAttributes(92, 85),
                Development.captaincy(new CaptaincyAttributes(92, 85), Development.FULL_SEASON));
    }

    @Test
    void captaincyIsLeftAloneByThoseWhoDidNotCaptain() {
        CaptaincyAttributes captaincy = new CaptaincyAttributes(30, 70);
        assertSame(captaincy, Development.captaincy(captaincy, 0));
        // Nor does a stand-in's game or two show
        assertEquals(captaincy, Development.captaincy(captaincy, 1));
    }

    @Test
    void captainingDrawsNothingMoreInTheWinter() {
        LeaguePlayer player = SquadFixtures.batter(1, 55);
        player = new LeaguePlayer(1, new Cricketer(Cricketer.player(player).withCaptaincy(new CaptaincyAttributes(50, 50))), 33, "English",
                false, 70);
        LeaguePlayer uncaptained = Development.winter(player, 24, 0, 3, true, Coaching.STANDARD, new Random(8));
        LeaguePlayer captained = Development.winter(player, 24, 24, 3, true, Coaching.STANDARD, new Random(8));

        assertEquals(new CaptaincyAttributes(50, 50), Cricketer.player(uncaptained).captaincy());
        assertEquals(new CaptaincyAttributes(54, 54), Cricketer.player(captained).captaincy());
        assertEquals(Cricketer.player(uncaptained).battingAttributes(), Cricketer.player(captained).battingAttributes());
        assertEquals(Cricketer.player(uncaptained).bowlingAttributes(), Cricketer.player(captained).bowlingAttributes());
        assertEquals(Cricketer.player(uncaptained).fielding(), Cricketer.player(captained).fielding());
        assertEquals(uncaptained.age(), captained.age());
    }

    @Test
    void facilitiesBeyondTheGradedBestEachDoHalfAsMuchAsTheLast() {
        int best = BuildingProject.BEST_FACILITIES;
        assertEquals(0.85, Development.facilities(1), 1e-9);
        assertEquals(1.15, Development.facilities(best), 1e-9);
        double step = Development.facilities(best) - Development.facilities(best - 1);
        for (int standard = best + 1; standard <= best + 6; standard++) {
            double gain = Development.facilities(standard) - Development.facilities(standard - 1);
            assertEquals(step / 2, gain, 1e-9);
            step = gain;
        }
        assertTrue(Development.facilities(100) < 1.225 + 1e-9);
        double far = Development.facilities(1_000);
        assertTrue(Double.isFinite(far) && far >= Development.facilities(best), "a standard nobody reaches still helps");
    }
}
