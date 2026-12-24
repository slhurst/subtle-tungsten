package org.merrihurst.subtletungsten.engine;

import org.merrihurst.subtletungsten.model.Wind;
import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BowlerStrengthsTest {

    private static final Player BATTER = Players.named("Batter").bowling(0).build();
    private static final Player SWINGER = seamer("Swinger", 70, 60, 80);
    private static final Player METRONOME = seamer("Metronome", 72, 84, 60);
    private static final Player PLAIN = Players.named("Plain").batting(0).bowling(70).build();
    private static final Player TIGHT = seamer("Tight", 66, 90, 66);
    /** An old ball that has stopped helping, but isn't yet soft or reversing, is this many overs old. */
    private static final int OLDER_BALL = 15;

    private final BasedOnPreviousSpellBowlerChooser chooser = new BasedOnPreviousSpellBowlerChooser();

    private static Player seamer(String name, int rating, int accuracy, int movement) {
        return Players.named(name).batting(0)
                .bowling(rating, BowlingArm.RIGHT, BowlingStyle.MEDIUM_FAST).accuracy(accuracy).movement(movement)
                .build();
    }

    private static Player spinner(String name, int rating, int movement) {
        return Players.named(name).batting(0)
                .bowling(rating, BowlingArm.RIGHT, BowlingStyle.FINGER_SPIN).movement(movement).build();
    }

    private static Team side(Player... bowlers) {
        ImmutableList.Builder<Player> players = ImmutableList.<Player>builder().add(bowlers);
        IntStream.range(bowlers.length, 11).forEach(i -> players.add(
                Players.named("Rest " + i).batting(0).bowling(0).build()));
        return new Team(players.build(), "Side", 1);
    }

    /** Overs bowled by two others, each ball scoring {@code runs}, so nobody under test is tired or just off. */
    private static ImmutableList<Over> overs(int count, int runs) {
        List<BallResult> balls = Collections.nCopies(6, new BallResult(runs, false, BATTER, null));
        return IntStream.range(0, count)
                .mapToObj(i -> new Over(Players.named("Other " + i % 2).batting(0).bowling(0).build(),
                        ImmutableList.copyOf(balls), BATTER, BATTER))
                .collect(ImmutableList.toImmutableList());
    }

    private Player choose(Team team, MatchStage stage, ImmutableList<Over> previousOvers) {
        return chooser.choose(team, previousOvers, Integer.MAX_VALUE, stage, List.of());
    }

    private static double preference(Player bowler, MatchStage stage, ImmutableList<Over> previousOvers) {
        return BowlerStrengths.preference(stage, previousOvers).applyAsDouble(bowler);
    }

    private static MatchStage under(Weather.Sky sky) {
        return MatchStage.NO_MATCH.withWeather(new Weather(sky, false));
    }

    @Test
    void biggestSwingerTakesTheNewBall() {
        assertEquals(SWINGER, choose(side(METRONOME, SWINGER), MatchStage.NO_MATCH, ImmutableList.of()));
    }

    @Test
    void betterRatedBowlerIsPreferredOnceTheBallIsOld() {
        assertEquals(METRONOME, choose(side(METRONOME, SWINGER), MatchStage.NO_MATCH, overs(OLDER_BALL, 1)));
    }

    @Test
    void biggestSwingerComesOnUnderCloudHoweverOldTheBall() {
        assertEquals(SWINGER, choose(side(METRONOME, SWINGER), under(Weather.Sky.OVERCAST), overs(OLDER_BALL, 1)));
    }

    @Test
    void mostAccurateBowlerComesOnToKeepARunOfDotsGoing() {
        Team team = side(PLAIN, TIGHT);
        assertEquals(PLAIN, choose(team, MatchStage.NO_MATCH, overs(1, 1)));
        assertEquals(TIGHT, choose(team, MatchStage.NO_MATCH, overs(2, 0)));
    }

    @Test
    void mostAccurateBowlerComesOnAgainstASettledPartnership() {
        // Ten overs without a wicket is a stand of 60 balls, enough to be settled in a Test
        assertEquals(TIGHT, choose(side(PLAIN, TIGHT), MatchStage.NO_MATCH, overs(10, 1)));
    }

    @Test
    void whatCountsAsPressureDependsOnTheFormat() {
        ImmutableList<Over> oneMaiden = overs(1, 0);
        assertEquals(0, preference(TIGHT, MatchStage.NO_MATCH, oneMaiden), "six dots are ordinary in a Test");
        assertEquals(24 * BowlerStrengths.PRESSURE_PREFERENCE,
                preference(TIGHT, MatchStage.NO_MATCH.withMatchType(MatchType.TWENTY_OVER), oneMaiden));
    }

    @Test
    void captainTurnsFromASpinnerToSeamUnderCloudOrWithDew() {
        Team team = side(PLAIN, spinner("Better spinner", 73, 73));
        assertEquals("Better spinner", choose(team, MatchStage.NO_MATCH, ImmutableList.of()).name());
        assertEquals(PLAIN, choose(team, under(Weather.Sky.OVERCAST), ImmutableList.of()));
        MatchStage dew = MatchStage.NO_MATCH.withWeather(new Weather(Weather.Sky.CLOUDY, true));
        assertEquals(PLAIN, choose(team, dew, ImmutableList.of()));
    }

    @Test
    void bigTurnerGainsOnAWornPitchAndLosesOnAFreshOne() {
        Player turner = spinner("Turner", 60, 80);
        double worn = preference(turner, new MatchStage(1, false), ImmutableList.of());
        assertTrue(worn > 0);
        assertEquals(-worn, preference(turner, new MatchStage(0, false), ImmutableList.of()));
    }

    @Test
    void bigSeamMoverGainsOnAFreshPitchAndLosesOnAWornOne() {
        // An old ball and a cloudy sky leave only the pitch to tell the two stages apart
        double fresh = preference(SWINGER, new MatchStage(0, false), overs(OLDER_BALL, 1));
        double midway = preference(SWINGER, MatchStage.NO_MATCH, overs(OLDER_BALL, 1));
        double worn = preference(SWINGER, new MatchStage(1, false), overs(OLDER_BALL, 1));
        assertTrue(fresh > midway);
        assertTrue(worn < midway);
    }

    @Test
    void swingerWaitsForTheNewBallWhileTheOldOneIsKept() {
        // A wicket in the 80th over keeps the old ball going, though a new one is due
        List<Over> overs = new ArrayList<>(overs(80, 1));
        Over last = overs.removeLast();
        overs.add(new Over(last.bowler(), ImmutableList.of(new BallResult(0, true, BATTER, WicketType.BOWLED)),
                BATTER, BATTER));
        double kept = preference(SWINGER, MatchStage.NO_MATCH, ImmutableList.copyOf(overs));
        double taken = preference(SWINGER, MatchStage.NO_MATCH, overs(80, 1));
        assertTrue(kept < taken);
    }

    @Test
    void strengthsDoNotEndASpellEarly() {
        // The metronome is an over into a spell from this end when the cloud comes over, which suits the swinger
        Over spell = new Over(METRONOME, ImmutableList.of(), BATTER, BATTER);
        Over otherEnd = overs(1, 1).getFirst();
        assertEquals(METRONOME, choose(side(METRONOME, SWINGER), under(Weather.Sky.OVERCAST),
                ImmutableList.of(spell, otherEnd)));
    }

    @Test
    void captainTurnsToASpinnerUnderClearSkies() {
        Team team = side(PLAIN, spinner("Spinner", 68, 68));
        assertEquals(PLAIN, choose(team, MatchStage.NO_MATCH, ImmutableList.of()));
        assertEquals("Spinner", choose(team, under(Weather.Sky.CLEAR), ImmutableList.of()).name());
    }

    @Test
    void bowlersWithNoSpecialStrengthsAreJudgedAsBeforeInNeutralWeather() {
        for (ImmutableList<Over> previous : List.of(ImmutableList.<Over>of(), overs(10, 0), overs(70, 1))) {
            for (Player bowler : List.of(PLAIN, spinner("Plain spinner", 70, 70))) {
                assertEquals(0, preference(bowler, new MatchStage(0, true), previous));
                assertEquals(0, preference(bowler, new MatchStage(1, false), previous));
            }
        }
    }

    @Test
    void theWindDecidesWhoSuitsTheEnd() {
        Player spinner = spinner("Spinner", 70, 50);
        // Two overs gone, so the next is from end A, towards bearing 180
        MatchStage behind = MatchStage.NO_MATCH.withWeather(Weather.NEUTRAL.withWind(new Wind(18, 180)));
        MatchStage against = MatchStage.NO_MATCH.withWeather(Weather.NEUTRAL.withWind(new Wind(18, 0)));
        ImmutableList<Over> gone = overs(OLDER_BALL + 1, 1);
        assertTrue(preference(PLAIN, behind, gone) - preference(spinner, behind, gone)
                > preference(PLAIN, against, gone) - preference(spinner, against, gone) + 5);
        assertEquals(preference(PLAIN, behind, gone), preference(PLAIN, against, overs(OLDER_BALL + 2, 1)), 1.0,
                "the other end is the other way round");
    }
}
