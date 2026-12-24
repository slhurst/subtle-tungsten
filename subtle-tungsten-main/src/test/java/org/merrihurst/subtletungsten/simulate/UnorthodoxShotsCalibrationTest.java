package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.Slow;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How often the unorthodox shots are played over whole simulated matches, and what comes of them, against what the same
 * batters make of the same kind of bowling in the same phase with orthodox ones. That the shots leave the formats'
 * totals and wickets where they were is for {@link CalibrationReportTest} to say.
 */
@Slow
@SpringBootTest
class UnorthodoxShotsCalibrationTest {

    @Autowired
    TeamRepository teams;

    /** Balls faced, and what came of them. */
    private static final class Tally {
        private double balls;
        private double runs;
        private double wickets;
        private double boundaries;

        void add(BallResult ball) {
            balls++;
            runs += ball.batterRuns();
            wickets += ball.wicket() && ball.wicketType() != WicketType.RUN_OUT ? 1 : 0;
            boundaries += ball.batterRuns() >= 4 ? 1 : 0;
        }

        /** Adds what another came to a ball, as if it had been that many balls. */
        void addAsMany(Tally other, double balls) {
            this.balls += balls;
            runs += other.runs / other.balls * balls;
            wickets += other.wickets / other.balls * balls;
            boundaries += other.boundaries / other.balls * balls;
        }

        @Override
        public String toString() {
            return String.format(Locale.ROOT, "%6.0f balls, %5.1f runs per 100, a wicket every %5.1f, %4.1f%% to the rope",
                    balls, 100 * runs / balls, balls / wickets, 100 * boundaries / balls);
        }
    }

    private record Faced(String batter, boolean spin, InningsPhase phase) {
    }

    /** Over many matches of a format, each unorthodox shot and the orthodox ones it's to be judged against. */
    private static final class Comparison {
        private final Map<ShotKind, Tally> played = new EnumMap<>(ShotKind.class);
        private final Map<ShotKind, Tally> instead = new EnumMap<>(ShotKind.class);
        private final Tally pace = new Tally();
        private final Tally spin = new Tally();

        static Comparison of(List<List<Innings>> matches) {
            Comparison comparison = new Comparison();
            Map<Faced, Tally> orthodox = new HashMap<>();
            Map<ShotKind, Map<Faced, Tally>> unorthodox = new EnumMap<>(ShotKind.class);
            for (Innings innings : matches.stream().flatMap(List::stream).toList()) {
                for (int i = 0; i < innings.getOvers().size(); i++) {
                    Over over = innings.getOvers().get(i);
                    boolean spin = over.bowler().bowlingAttributes().style().isSpin();
                    InningsPhase phase = InningsPhase.of(innings.getMatchType(), innings.getMaxOvers(), i);
                    for (BallResult ball : over.ballResults()) {
                        if (!ball.isLegal()) {
                            continue;
                        }
                        (spin ? comparison.spin : comparison.pace).add(ball);
                        Faced faced = new Faced(ball.batter().name(), spin, phase);
                        ShotKind kind = ball.shot().kind();
                        (kind == ShotKind.ORTHODOX ? orthodox
                                : unorthodox.computeIfAbsent(kind, _ -> new HashMap<>()))
                                .computeIfAbsent(faced, _ -> new Tally()).add(ball);
                        if (kind != ShotKind.ORTHODOX) {
                            comparison.played.computeIfAbsent(kind, _ -> new Tally()).add(ball);
                        }
                    }
                }
            }
            unorthodox.forEach((kind, by) -> by.forEach((faced, tally) ->
                    comparison.instead.computeIfAbsent(kind, _ -> new Tally())
                            .addAsMany(orthodox.get(faced), tally.balls)));
            return comparison;
        }

        /** The percentage of the balls it could be played at that it was. */
        double share(ShotKind kind) {
            return 100 * played.get(kind).balls / (kind == ShotKind.RAMP ? pace : spin).balls;
        }

        @Override
        public String toString() {
            StringBuilder text = new StringBuilder();
            played.forEach((kind, tally) -> text.append(String.format(Locale.ROOT, "%-13s %4.1f%% of balls%n  %s%n  %s%n",
                    kind, share(kind), tally, instead.get(kind))));
            return text.toString();
        }
    }

    private Comparison play(MatchType type, int matches) {
        Team one = teams.getTeamByName(InningsSimulatorRunner.BOWLING_SQUAD);
        Team other = teams.getTeamByName(InningsSimulatorRunner.BATTING_SQUAD);
        Comparison comparison = Comparison.of(IntStream.rangeClosed(1, matches).parallel()
                .mapToObj(seed -> InningsSimulator.playMatch(seed % 2 == 0 ? one : other, seed % 2 == 0 ? other : one,
                        seed, type)).toList());
        System.out.println(type + "\n" + comparison);
        return comparison;
    }

    @Test
    void theyArePlayedNowAndThenAndAreWorthAboutWhatOrthodoxShotsAre() {
        for (MatchType type : List.of(MatchType.TWENTY_OVER, MatchType.FIFTY_OVER)) {
            Comparison comparison = play(type, type == MatchType.TWENTY_OVER ? 1_500 : 600);
            for (ShotKind kind : List.of(ShotKind.RAMP, ShotKind.REVERSE_SWEEP)) {
                String what = type + " " + kind + "\n" + comparison;
                assertTrue(comparison.share(kind) >= 0.5 && comparison.share(kind) <= 8, what);
                Tally played = comparison.played.get(kind);
                Tally instead = comparison.instead.get(kind);
                assertTrue(played.runs >= instead.runs * 0.85 && played.runs <= instead.runs * 1.35, what);
                // As few as fifty of them get a batter out in the one-day matches, so this can only be judged loosely
                assertTrue(played.wickets >= instead.wickets * 0.65 && played.wickets <= instead.wickets * 1.6, what);
                assertTrue(played.boundaries > instead.boundaries, what);
            }
            assertTrue(comparison.share(ShotKind.SWITCH_HIT) < comparison.share(ShotKind.REVERSE_SWEEP) / 3,
                    comparison.toString());
        }
    }

    @Test
    void aTestSeesFewOfThem() {
        Comparison comparison = play(MatchType.TEST, 40);
        assertTrue(comparison.share(ShotKind.REVERSE_SWEEP) < 1.5, comparison.toString());
    }
}
