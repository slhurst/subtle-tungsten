package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingDetail;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Players;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;

import java.util.List;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Variations are tuned to be worth about as much to the batters as to the bowlers, so an attack that bowls them should
 * score and take wickets about as the same one does with nothing but its stock ball. The default squads' figures
 * ({@code CalibrationReport}) can't show it for every kind of bowler, as they have no wrist spinner.
 */
@Slow
class VariationBalanceTest {

    /** A side's batting, from the openers to the last man. */
    private static final int[] BATTING = {80, 78, 82, 80, 76, 74, 70, 55, 40, 28, 18};

    /** How far apart the two may be. Chance alone moves each by a little over 1%. */
    private static final double RUNS = 0.04;
    private static final double WICKETS = 0.05;

    private record Played(int balls, int runs, int wickets, TreeMap<String, int[]> kinds) {
        double runsPerBall() {
            return (double) runs / balls;
        }

        double wicketsPerBall() {
            return (double) wickets / balls;
        }

        /**
         * @param figure 1 for the runs, 2 for the wickets
         */
        double whenVaried(int figure) {
            int[] stock = kinds.get("STOCK");
            return (double) ((figure == 1 ? runs : wickets) - stock[figure]) / (balls - stock[0]);
        }

        double shareVaried() {
            return 1 - (double) kinds.get("STOCK")[0] / balls;
        }
    }

    @ParameterizedTest
    @CsvSource({
            "TEST, WRIST_SPIN, 500", "TEST, FINGER_SPIN, 500", "TEST, FAST_MEDIUM, 500",
            "FIFTY_OVER, WRIST_SPIN, 1500", "FIFTY_OVER, FINGER_SPIN, 1500", "FIFTY_OVER, FAST_MEDIUM, 1500",
            "TWENTY_OVER, WRIST_SPIN, 3000", "TWENTY_OVER, FINGER_SPIN, 3000", "TWENTY_OVER, FAST_MEDIUM, 3000"})
    void variationsHelpNeitherSideOnAverage(String format, BowlingStyle style, int innings) {
        MatchType type = MatchType.valueOf(format);
        Team bowling = attack(style, 0);

        Played plain = play(type, bowling, innings, false);
        Played varied = play(type, bowling, innings, true);

        String figures = "%s %s: runs %+.1f%%, wickets %+.1f%%, varied %.1f%%".formatted(format, style,
                100 * (varied.runsPerBall() / plain.runsPerBall() - 1),
                100 * (varied.wicketsPerBall() / plain.wicketsPerBall() - 1), 100 * varied.shareVaried());
        // For docs/bowling-variations.md
        System.out.println(figures);
        assertTrue(varied.shareVaried() > 0.01, figures);
        assertEquals(1, varied.runsPerBall() / plain.runsPerBall(), RUNS, figures);
        assertEquals(1, varied.wicketsPerBall() / plain.wicketsPerBall(), WICKETS, figures);
    }

    /**
     * The same spinners but for how well they hide it, so it's who bowls it that decides whom it helps.
     */
    @ParameterizedTest
    @CsvSource({"WRIST_SPIN", "FINGER_SPIN"})
    void aSpinnerWhoHidesItGainsAndOneWhoDoesntLoses(BowlingStyle style) {
        Played hidden = play(MatchType.TWENTY_OVER, attack(style, 20), 3000, true);
        Played telegraphed = play(MatchType.TWENTY_OVER, attack(style, -20), 3000, true);

        // Of the balls they varied, as the rest are the same ball from either. The gap was 7% when only the powerplay's
        // field added catches: these sides bowl spin through the death overs too, where the field now adds far more,
        // to either kind of spinner alike
        assertTrue(hidden.whenVaried(2) > telegraphed.whenVaried(2) * 1.02,
                "wickets: " + hidden.whenVaried(2) + " against " + telegraphed.whenVaried(2));
        assertTrue(hidden.whenVaried(1) < telegraphed.whenVaried(1),
                "runs: " + hidden.whenVaried(1) + " against " + telegraphed.whenVaried(1));
    }

    private static Team attack(BowlingStyle style, int variation) {
        List<Player> players = IntStream.rangeClosed(1, 11)
                .mapToObj(i -> Players.named("Bowler" + i).bowling(75, i % 3 == 0 ? BowlingArm.LEFT : BowlingArm.RIGHT,
                        style).accuracy(74).movement(76).build())
                .map(p -> new Player(p.name(), p.battingAttributes(),
                        p.bowlingAttributes().withDetail(new BowlingDetail(0, 0, 0, 0, variation, 0)), false, 0,
                        p.fielding()))
                .toList();
        return new Team(players, "Bowling", 1);
    }

    private static Played play(MatchType type, Team bowling, int count, boolean varied) {
        Team batting = new Team(IntStream.range(0, 11).mapToObj(i -> Players.named("Batter" + i)
                .batting(BATTING[i], i % 3 == 0 ? BattingHand.LEFT : BattingHand.RIGHT).build()).toList(), "Batting", 2);
        PitchInPlay pitch = new PitchInPlay(PitchSurface.NEUTRAL, Footmarks.NONE, 0.5, 1, List.of());
        RulebookCaptain captain = new RulebookCaptain();
        List<int[]> played = IntStream.range(0, count).parallel().mapToObj(seed -> {
            SplittableRandom random = new SplittableRandom(seed);
            InningsCalculator calculator = new InningsCalculator(new OverCalculator(
                    new AttributeBasedBallCalculator(seed), Fielding.seeded(random.split()), Umpiring.perfect(),
                    Delivering.seeded(random.split()), Strokeplay.seeded(random.split()), Knocks.unseeded(),
                    Fumbling.never(), varied ? Variations.seeded(random.split()) : Variations.never())).on(pitch);
            Innings innings = new Innings(bowling, batting, captain.declare(type), type);
            int[] counts = new int[Variation.Kind.values().length * 2 * 3];
            while (innings.getStatus() != InningsStatus.COMPLETE) {
                // Turn and turn about, in spells of two, so that every bowler's variations are held back alike
                Player bowler = bowling.players().get((innings.getOvers().size() / 4 % 5) * 2
                        + innings.getOvers().size() % 2);
                captain.instructBatters(innings);
                calculator.calculateNextOver(innings, bowler, TestCaptains.COMPUTER, PitchAttributes.MIDWAY,
                        Workload.NONE, Weather.NEUTRAL);
            }
            for (Over over : innings.getOvers()) {
                for (BallResult ball : over.ballResults()) {
                    Variation variation = ball.trajectory().variation();
                    int at = (variation.kind().ordinal() * 2 + (variation.picked() ? 1 : 0)) * 3;
                    counts[at]++;
                    counts[at + 1] += ball.runs();
                    counts[at + 2] += ball.wicket() ? 1 : 0;
                }
            }
            return counts;
        }).toList();
        TreeMap<String, int[]> kinds = new TreeMap<>();
        int[] all = new int[3];
        for (Variation.Kind kind : Variation.Kind.values()) {
            for (int picked = 0; picked < 2; picked++) {
                int at = (kind.ordinal() * 2 + picked) * 3;
                int[] sums = new int[3];
                for (int i = 0; i < 3; i++) {
                    int index = at + i;
                    sums[i] = played.stream().mapToInt(counts -> counts[index]).sum();
                    all[i] += sums[i];
                }
                if (sums[0] > 0) {
                    kinds.put(kind + (picked == 1 ? " picked" : ""), sums);
                }
            }
        }
        return new Played(all[0], all[1], all[2], kinds);
    }
}
