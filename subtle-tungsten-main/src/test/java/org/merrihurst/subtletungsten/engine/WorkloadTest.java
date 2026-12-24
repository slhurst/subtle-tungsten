package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.engine.ball.Breeze;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.MatchWeather;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsFixtures;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkloadTest {

    private static final Player QUICK = bowler("Quick", BowlingStyle.FAST);
    private static final Player SPINNER = bowler("Spinner", BowlingStyle.FINGER_SPIN);
    private static final Player OTHER = bowler("Other", BowlingStyle.MEDIUM);

    private static Player bowler(String name, BowlingStyle style) {
        return Players.named(name).batting(10).bowling(70, BowlingArm.RIGHT, style).build();
    }

    private static Over over(Player bowler) {
        return new Over(bowler, ImmutableList.of(), null, null);
    }

    /** A spell of {@code overs} by the bowler from one end, with {@link #OTHER} bowling from the other. */
    private static List<Over> spell(Player bowler, int overs) {
        List<Over> spell = new ArrayList<>();
        for (int i = 0; i < overs; i++) {
            spell.add(over(bowler));
            spell.add(over(OTHER));
        }
        return spell;
    }

    private static List<Over> then(List<Over> overs, List<Over> more) {
        List<Over> all = new ArrayList<>(overs);
        all.addAll(more);
        return all;
    }

    private static List<Over> rest(int overs) {
        return IntStream.range(0, overs).mapToObj(_ -> over(OTHER)).toList();
    }

    @Test
    void aFreshBowlerLosesNothing() {
        assertEquals(0, Workload.NONE.ratingCost(QUICK, List.of()));
        assertEquals(0, Workload.NONE.ratingCost(QUICK, spell(QUICK, 2)), "third over of a spell");
    }

    @Test
    void aFastBowlerTiresThroughASpell() {
        double fifth = Workload.NONE.ratingCost(QUICK, spell(QUICK, 4));
        double seventh = Workload.NONE.ratingCost(QUICK, spell(QUICK, 6));
        assertTrue(fifth > 0, "fifth over " + fifth);
        assertTrue(seventh > fifth + 3, "seventh over " + seventh + " vs fifth " + fifth);
    }

    @Test
    void aSpinnerTiresMoreSlowlyThanAFastBowler() {
        assertTrue(Workload.NONE.tiredness(SPINNER, spell(SPINNER, 6)).total()
                < Workload.NONE.tiredness(QUICK, spell(QUICK, 6)).total());
        assertEquals(0, Workload.NONE.ratingCost(SPINNER, spell(SPINNER, 5)), "sixth over of a spinner's spell");
    }

    @Test
    void restingWearsOffTheSpellButNotTheDaysWork() {
        Workload.Tiredness afterSpell = Workload.NONE.tiredness(QUICK, spell(QUICK, 6));
        Workload.Tiredness rested = Workload.NONE.tiredness(QUICK, then(spell(QUICK, 6), rest(20)));
        assertTrue(rested.spell() < afterSpell.spell());
        assertEquals(0, rested.spell());
        assertEquals(6, rested.workload(), 1e-9);
    }

    @Test
    void lunchWearsOffASpell() {
        // The spell ends with the 30th over, after which a Test breaks for lunch
        List<Over> toLunch = then(rest(18), spell(QUICK, 6));
        Workload test = Workload.freshAtStartOf(MatchType.TEST);
        assertEquals(0, test.tiredness(QUICK, toLunch).spell());
        assertTrue(Workload.NONE.tiredness(QUICK, toLunch).spell() > 0, "no break outside a match");
    }

    @Test
    void theNextMorningSomeOfTheDaysWorkIsStillFelt() {
        List<Over> day = then(spell(QUICK, 20), rest(50));
        Workload test = Workload.freshAtStartOf(MatchType.TEST);
        Workload.Tiredness nextMorning = test.tiredness(QUICK, day);
        assertEquals(0, nextMorning.spell());
        assertEquals(12, nextMorning.workload(), 1e-9);
    }

    @Test
    void limitedOversMatchesHaveNoBreaks() {
        assertEquals(Workload.NONE, Workload.freshAtStartOf(MatchType.FIFTY_OVER));
        assertEquals(0, Workload.freshAtStartOf(MatchType.TEST).startElapsed());
    }

    @Test
    void battersCanTellWhenTheLatestBreakFell() {
        Workload test = Workload.freshAtStartOf(MatchType.TEST);
        assertEquals(0, test.oversBeforeLatestBreak(29), "no break yet");
        assertEquals(30, test.oversBeforeLatestBreak(30), "lunch");
        assertEquals(60, test.oversBeforeLatestBreak(75), "tea");
        // An innings starting 20 overs into a session gets to its first break after 10 overs
        Workload later = new Workload(ImmutableMap.of(), 20, 30);
        assertEquals(0, later.oversBeforeLatestBreak(9));
        assertEquals(10, later.oversBeforeLatestBreak(10));
        assertEquals(0, Workload.NONE.oversBeforeLatestBreak(100), "no breaks outside a match");
    }

    private static Team team(String name, long id) {
        return Teams.numbered(name, id, name);
    }

    @Test
    void aMatchStartsWithEveryoneFresh() {
        Match match = new Match(1, ImmutableList.of(), team("A", 1), team("B", 2), MatchType.TEST);
        assertEquals(Workload.freshAtStartOf(MatchType.TEST), Workload.of(match));
    }

    @Test
    void bowlersCarryTheirWorkFromEarlierInningsIntoTheNextOne() {
        Team a = team("A", 1);
        Team b = team("B", 2);
        MatchType t = MatchType.TEST;
        // B's last two players bowl all 20 overs of the first innings, ten each. With the change of innings, B's
        // batting takes them past lunch, which wears off their spells
        Match match = new Match(1, ImmutableList.of(
                InningsFixtures.innings(a, b, t).runs(50).wickets(10).overs(20).build(),
                InningsFixtures.innings(b, a, t).runs(30).wickets(10).overs(10).build(),
                InningsFixtures.innings(a, b, t).inProgress().overs(0).build()), a, b, t);
        Workload workload = Workload.of(match);

        assertEquals(34, workload.startElapsed());
        Workload.Tiredness carried = workload.carried().get(b.players().get(10));
        assertEquals(0, carried.spell());
        assertEquals(10 * Workload.effort(BowlingStyle.MEDIUM_FAST), carried.workload(), 1e-9);
        assertFalse(workload.carried().containsKey(b.players().get(0)), "didn't bowl, so is fresh");
        assertEquals(workload.carried().get(b.players().get(10)), workload.tiredness(b.players().get(10), List.of()));
    }

    private static Workload rainedOffAfter(int from, int overs) {
        return new Workload(ImmutableMap.of(), 0, 30, List.of(new Stoppage(Stoppage.Cause.RAIN, from, overs)));
    }

    @Test
    void timeLostToRainRestsABowler() {
        List<Over> spell = spell(QUICK, 5);
        Workload dry = Workload.freshAtStartOf(MatchType.TEST);
        assertTrue(rainedOffAfter(10, 10).tiredness(QUICK, spell).spell() < dry.tiredness(QUICK, spell).spell());
    }

    @Test
    void aStoppageForRainIsABreakForTheBatters() {
        Workload wet = rainedOffAfter(10, 5);
        assertEquals(0, wet.oversBeforeLatestBreak(9));
        assertEquals(10, wet.oversBeforeLatestBreak(12));
        // Lunch comes after 30 overs of time, 5 of them lost
        assertEquals(25, wet.oversBeforeLatestBreak(27));
    }

    @Test
    void theClockCountsTimeLostDuringTheInnings() {
        assertEquals(9, rainedOffAfter(10, 5).elapsedAfter(9));
        assertEquals(17, rainedOffAfter(10, 5).elapsedAfter(12));
    }

    @Test
    void rainInEarlierInningsRestsTheBowlersWhoCarryOn() {
        Team a = team("A", 1);
        Team b = team("B", 2);
        MatchType t = MatchType.TEST;
        MatchWeather wet = MatchWeather.NEUTRAL.withStoppages(List.of(new Stoppage(Stoppage.Cause.RAIN, 20, 15)));
        Match match = new Match(1, ImmutableList.of(
                InningsFixtures.innings(a, b, t).runs(50).wickets(10).overs(20).build(),
                InningsFixtures.innings(b, a, t).inProgress().overs(0).build()), a, b, t, null, wet);

        Workload workload = Workload.of(match);

        assertEquals(35, workload.startElapsed());
        assertEquals(wet.stoppages(), workload.stoppages());
        assertEquals(0, workload.tiredness(b.players().get(10), List.of()).spell());
    }

    @Test
    void aWholeSidesTirednessIsEachBowlersOwn() {
        List<Player> side = List.of(QUICK, SPINNER, OTHER);
        // Spells either side of lunch and of rain, by bowlers who start the innings carrying different work
        List<Over> overs = then(then(spell(QUICK, 14), spell(SPINNER, 9)), then(rest(3), spell(QUICK, 6)));
        Workload workload = new Workload(ImmutableMap.of(QUICK, new Workload.Tiredness(1.5, 12)), 7, 30,
                List.of(new Stoppage(Stoppage.Cause.RAIN, 25, 8)));

        for (int bowled = 0; bowled <= overs.size(); bowled++) {
            List<Over> soFar = overs.subList(0, bowled);
            Map<Player, Workload.Tiredness> together = workload.tiredness(side, soFar);
            for (Player bowler : side) {
                assertEquals(workload.tiredness(bowler, soFar), together.get(bowler),
                        bowler.name() + " after " + bowled);
            }
        }
    }

    private static void assertFollows(Workload.Following following, Workload workload, List<Player> side,
                                      List<Over> overs) {
        assertEquals(workload.tiredness(side, overs), workload.tiredness(side, overs, following),
                "after " + overs.size() + " overs");
    }

    @Test
    void followedTirednessIsWhatReadingEveryOverGives() {
        List<Player> side = List.of(QUICK, SPINNER, OTHER);
        List<Over> overs = then(then(spell(QUICK, 14), spell(SPINNER, 9)), then(rest(3), spell(QUICK, 6)));
        Workload workload = new Workload(ImmutableMap.of(QUICK, new Workload.Tiredness(1.5, 12)), 7, 30,
                List.of(new Stoppage(Stoppage.Cause.RAIN, 25, 8)));
        Workload.Following following = new Workload.Following();

        for (int bowled = 0; bowled <= overs.size(); bowled++) {
            assertFollows(following, workload, side, overs.subList(0, bowled));
        }
    }

    @Test
    void aBowlerWithStaminaTiresMoreSlowly() {
        Player stayer = Players.named("Stayer").batting(10).bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST)
                .stamina(86).build();
        Player flagger = Players.named("Flagger").batting(10).bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST)
                .stamina(54).build();
        double usual = Workload.NONE.tiredness(QUICK, List.of(over(QUICK))).total();
        assertEquals(usual * 0.5, Workload.NONE.tiredness(stayer, List.of(over(stayer))).total(), 1e-9);
        assertEquals(usual * 1.5, Workload.NONE.tiredness(flagger, List.of(over(flagger))).total(), 1e-9);
        double spell = Workload.NONE.tiredness(QUICK, spell(QUICK, 6)).total();
        assertTrue(Workload.NONE.tiredness(stayer, spell(stayer, 6)).total() < spell);
        assertTrue(Workload.NONE.tiredness(flagger, spell(flagger, 6)).total() > spell);
        assertEquals(1, Workload.staminaFactor(QUICK.bowlingAttributes()));
        assertEquals(0.5, Workload.staminaFactor(new BowlingAttributes(50).withStaminaAndDeath(100, 50)));
    }

    @Test
    void followedTirednessAllowsForStamina() {
        Player stayer = Players.named("Stayer").batting(10).bowling(70, BowlingArm.RIGHT, BowlingStyle.FAST)
                .stamina(80).build();
        List<Player> side = List.of(stayer, SPINNER, OTHER);
        List<Over> overs = then(spell(stayer, 8), spell(SPINNER, 5));
        Workload workload = new Workload(ImmutableMap.of(), 0, 30);
        Workload.Following following = new Workload.Following();
        for (int bowled = 0; bowled <= overs.size(); bowled++) {
            assertFollows(following, workload, side, overs.subList(0, bowled));
        }
    }

    @Test
    void aFollowerStartsAgainWhenTheOversDontCarryOn() {
        List<Player> side = List.of(QUICK, SPINNER, OTHER);
        Workload workload = new Workload(ImmutableMap.of(), 0, 30);
        Workload.Following following = new Workload.Following();
        assertFollows(following, workload, side, spell(QUICK, 6));

        // As many overs, but other ones; then fewer; then another side, and another workload
        assertFollows(following, workload, side, spell(SPINNER, 6));
        assertFollows(following, workload, side, spell(SPINNER, 2));
        assertFollows(following, workload, List.of(SPINNER, QUICK), spell(SPINNER, 4));
        assertFollows(following, new Workload(ImmutableMap.of(), 20, 30), List.of(SPINNER, QUICK), spell(SPINNER, 4));
    }

    @Test
    void aNamesakeTiresFromTheOversOfTheBowlerTheyShareANameWith() {
        // Players are equal by name, so an over by one is an over by the other, and the later of them is the one
        // found under the name
        Player namesake = bowler("Quick", BowlingStyle.FINGER_SPIN);
        List<Player> side = List.of(QUICK, namesake, OTHER);
        Workload workload = new Workload(ImmutableMap.of(), 0, 30);

        Map<Player, Workload.Tiredness> together = workload.tiredness(side, spell(QUICK, 5));

        assertEquals(workload.tiredness(namesake, spell(QUICK, 5)), together.get(QUICK));
        assertEquals(workload.tiredness(OTHER, spell(QUICK, 5)), together.get(OTHER));
    }

    @Test
    void theLatestBreakIsWhereGoingThroughEveryOverFindsIt() {
        Random random = new Random(9);
        for (int trial = 0; trial < 2_000; trial++) {
            List<Stoppage> stoppages = new ArrayList<>();
            int from = random.nextInt(40);
            for (int i = random.nextInt(4); i > 0; i--) {
                Stoppage stoppage = new Stoppage(Stoppage.Cause.RAIN, from, 1 + random.nextInt(25));
                stoppages.add(stoppage);
                from = stoppage.end() + (random.nextBoolean() ? 0 : random.nextInt(60));
            }
            int start = random.nextInt(100);
            int oversPerSession = 5 + random.nextInt(30);
            Workload workload = new Workload(ImmutableMap.of(), start, oversPerSession, stoppages);
            int overs = random.nextInt(150);
            // Every over in turn: a break is a stoppage it ran into, or the end of a session
            int elapsed = start;
            int latest = 0;
            for (int over = 1; over <= overs; over++) {
                int resumes = Stoppage.playResumes(stoppages, elapsed + 1);
                if (resumes > elapsed + 1 || resumes / oversPerSession > elapsed / oversPerSession) {
                    latest = over;
                }
                elapsed = resumes;
            }

            assertEquals(latest, workload.oversBeforeLatestBreak(overs),
                    overs + " overs from " + start + ", " + oversPerSession + " a session, through " + stoppages);
            assertEquals(elapsed, workload.elapsedAfter(overs));
        }
    }

    private static Workload inWind(Wind... winds) {
        return new Workload(ImmutableMap.of(), 0, 30, List.of(), MatchWeather.NEUTRAL.withWinds(List.of(winds)));
    }

    @Test
    void aQuickTiresSoonerIntoTheWindThanWithIt() {
        // The first over of a spell is from end A, towards bearing 180
        double calm = inWind(Wind.CALM).tiredness(QUICK, spell(QUICK, 6)).total();
        double with = inWind(new Wind(15, 180)).tiredness(QUICK, spell(QUICK, 6)).total();
        double into = inWind(new Wind(15, 0)).tiredness(QUICK, spell(QUICK, 6)).total();
        assertTrue(with < calm && calm < into, with + ", " + calm + ", " + into);
        assertEquals(inWind(Wind.CALM).tiredness(SPINNER, spell(SPINNER, 6)),
                inWind(new Wind(15, 0)).tiredness(SPINNER, spell(SPINNER, 6)));
    }

    @Test
    void followedTirednessAllowsForEachDaysWind() {
        List<Player> side = List.of(QUICK, SPINNER, OTHER);
        List<Over> overs = then(spell(QUICK, 30), then(rest(25), spell(QUICK, 10)));
        Workload workload = inWind(new Wind(15, 180), new Wind(20, 10));
        Workload.Following following = new Workload.Following();
        for (int bowled = 0; bowled <= overs.size(); bowled++) {
            assertFollows(following, workload, side, overs.subList(0, bowled));
        }
        assertNotEquals(inWind(new Wind(15, 180)).tiredness(QUICK, overs), workload.tiredness(QUICK, overs));
    }

    @Test
    void aBowlerTiresInTheWindEachOverWasBowledIn() {
        List<Wind> winds = List.of(new Wind(10, 0), new Wind(14, 200), new Wind(18, 30), new Wind(12, 150),
                new Wind(16, 0));
        Team first = team("A", 1);
        Team second = team("B", 2);
        // Rain, and an innings given up, move the clock on in ways of their own
        Innings forfeited = new Innings(second, first, _ -> false, MatchType.TEST);
        forfeited.forfeit();
        Match match = new Match(1, ImmutableList.of(
                InningsFixtures.innings(first, second, MatchType.TEST).overs(101).wickets(10).build(), forfeited,
                new Innings(first, second, _ -> false, MatchType.TEST)), first, second, MatchType.TEST, null,
                new MatchWeather(List.of(Weather.Sky.CLOUDY), false,
                        List.of(new Stoppage(Stoppage.Cause.RAIN, 40, 25), new Stoppage(Stoppage.Cause.RAIN, 200, 17)),
                        1, winds));
        Workload workload = Workload.of(match);
        double calm = Workload.effort(BowlingStyle.FAST) * Workload.staminaFactor(QUICK.bowlingAttributes());

        int compared = 0;
        for (int over = 0; over < 200; over++) {
            Wind wind = match.windFor(2, over);
            // A night's rest between them takes some of the day's work off
            if (!wind.equals(match.windFor(2, over + 1))) {
                continue;
            }
            double effort = workload.tiredness(QUICK, Collections.nCopies(over + 1, over(QUICK))).workload()
                    - workload.tiredness(QUICK, Collections.nCopies(over, over(QUICK))).workload();
            assertEquals(calm * Breeze.of(wind, End.of(over).opposite()).effort(BowlingStyle.FAST), effort, 1e-9,
                    "over " + over);
            compared++;
        }
        assertTrue(compared > 190, compared + " overs compared");
    }
}
