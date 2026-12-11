package org.merrihurst.subtletungsten.simulate;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.*;
import org.merrihurst.subtletungsten.engine.Delivering;
import org.merrihurst.subtletungsten.engine.Fielding;
import org.merrihurst.subtletungsten.engine.Strokeplay;
import org.merrihurst.subtletungsten.engine.Form;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.PitchInPlay;
import org.merrihurst.subtletungsten.engine.PitchPreparation;
import org.merrihurst.subtletungsten.engine.Umpiring;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.mind.Captain;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.merrihurst.subtletungsten.simulate.des.DesBallCalculator;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;
import java.util.random.RandomGenerator;

@Component
public class InningsSimulator {
    /**
     * Each innings is played on the pitch as it is half way through a match, which on a balanced pitch is
     * {@link PitchAttributes#MIDWAY}, so that detailed results can be set against neutral ones. Footmarks build up over
     * the innings, and bowlers learn its patches, but there is nothing left by earlier innings.
     */
    static final double PROGRESS = 0.5;

    private final TeamRepository teamRepository;

    public InningsSimulator(TeamRepository teamRepository) {
        this.teamRepository = teamRepository;
    }

    /**
     * Simulates the default England XI batting against the default South Africa XI.
     */
    public InningsSimulatorResultWrapper massAnalysis(int bound, MatchType matchType) throws ExecutionException, InterruptedException {
        return massAnalysis(bound, matchType, teamRepository.getTeamByName("sa2016"), teamRepository.getTeamByName("eng2016"));
    }

    public InningsSimulatorResultWrapper massAnalysis(int bound, MatchType matchType, Team bowlingTeam, Team battingTeam)
            throws ExecutionException, InterruptedException {
        return analyse(bound, matchType, bowlingTeam, battingTeam, null);
    }

    /**
     * Like {@link #massAnalysis(int, MatchType, Team, Team)}, but in detail: every ball is aimed, lands somewhere and is
     * judged by where it did. Each innings has a pitch of its own, drawn as a match's is.
     */
    public InningsSimulatorResultWrapper detailedAnalysis(int bound, MatchType matchType, Team bowlingTeam,
                                                          Team battingTeam)
            throws ExecutionException, InterruptedException {
        return analyse(bound, matchType, bowlingTeam, battingTeam, PitchPreparation::draw);
    }

    /**
     * {@link #detailedAnalysis(int, MatchType, Team, Team)} with every innings on the same pitch, to see what that pitch
     * does.
     */
    public InningsSimulatorResultWrapper detailedAnalysis(int bound, MatchType matchType, Team bowlingTeam,
                                                          Team battingTeam, PitchSurface surface)
            throws ExecutionException, InterruptedException {
        Objects.requireNonNull(surface, "surface");
        return analyse(bound, matchType, bowlingTeam, battingTeam, _ -> surface);
    }

    /**
     * The default teams in detail, as {@link #massAnalysis(int, MatchType)} plays them.
     */
    public InningsSimulatorResultWrapper detailedAnalysis(int bound, MatchType matchType)
            throws ExecutionException, InterruptedException {
        return detailedAnalysis(bound, matchType, teamRepository.getTeamByName("sa2016"),
                teamRepository.getTeamByName("eng2016"));
    }

    /**
     * @param pitches draws each innings' pitch if it's to be played in detail, or {@code null} not to model where balls
     *                land
     */
    private InningsSimulatorResultWrapper analyse(int bound, MatchType matchType, Team bowlingTeam, Team battingTeam,
                                                  Function<RandomGenerator, PitchSurface> pitches)
            throws ExecutionException, InterruptedException {
        long start = System.currentTimeMillis();
        int[] runs = new int[bound];
        int[] overs = new int[bound];

        List<Innings> completed = new ArrayList<>(bound);
        List<PitchSurface> surfaces = new ArrayList<>(bound);

        int seedForMax = 0;
        int maxRuns = 0;
        int seedForMin = 0;
        int minRuns = Integer.MAX_VALUE;

        List<Future<SimulationResult>> futures = new ArrayList<>(bound);
        try (ExecutorService executorService = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors())) {
            for (int i = 0; i < bound; i++) {
                futures.add(executorService.submit(new InningsCalculatorTask(i + 1, bowlingTeam, battingTeam, matchType, pitches)));
            }
        }
        for (Future<SimulationResult> future : futures) {
            SimulationResult simulationResult = future.get();
            int seed = simulationResult.seed;
            int i = seed - 1;
            Innings innings = simulationResult.innings;
            completed.add(innings);
            surfaces.add(simulationResult.surface);
            runs[i] = innings.getRuns();
            overs[i] = innings.getOvers().size();

            if (innings.getRuns() > maxRuns) {
                maxRuns = innings.getRuns();
                seedForMax = seed;
            }

            if (innings.getRuns() < minRuns) {
                minRuns = innings.getRuns();
                seedForMin = seed;
            }
        }
        long end = System.currentTimeMillis();
        System.out.printf("Took %dms to run %s innings%n", end - start, bound);

        System.out.println("\n===============     MAX    ==============");
        analyseInnings(calculateParticularSeed(bowlingTeam, battingTeam, seedForMax, matchType, pitches,
                getBallCalculator(seedForMax, matchType)).innings, battingTeam);

        System.out.println("\n===============     MIN    ==============");
        analyseInnings(calculateParticularSeed(bowlingTeam, battingTeam, seedForMin, matchType, pitches,
                getBallCalculator(seedForMin, matchType)).innings, battingTeam);
        return new InningsSimulatorResultWrapper(overs, runs, seedForMax, seedForMin, CalibrationReport.of(completed, surfaces));
    }

    /**
     * Simulates one innings, as if it were a match of its own, so each player's form is drawn for it. The form comes
     * from a generator of its own, seeded from the same seed but with a different algorithm from the ball
     * calculator's, so the innings is still the same every time for a seed and the balls draw the same numbers as
     * they would without form. Fielding and umpiring draw from generators split off the form's once the form is drawn,
     * for the same reason. The computer's captain asks for both sides' reviews.
     * <p>
     * In detail, the generator that lands the balls, the one that draws the pitch and the one that places the shots
     * are split off after those, in that order, so they move nothing else. The captain also sets fields in detail, which draws nothing; otherwise the sides have the
     * standard field throughout.
     */
    private static SimulationResult calculateParticularSeed(Team bowlingXi, Team battingXi, int seed,
                                                            MatchType matchType,
                                                            Function<RandomGenerator, PitchSurface> pitches,
                                                            BallCalculator ballCalculator) {
        SplittableRandom formRandom = new SplittableRandom(seed);
        Team bowlingTeam = Form.drawFor(bowlingXi, formRandom);
        Team battingTeam = Form.drawFor(battingXi, formRandom);
        // Split in this order, so that fielding draws what it did before there were umpiring errors
        Fielding fielding = Fielding.seeded(formRandom.split());
        Umpiring umpiring = Umpiring.seeded(formRandom.split());
        OverCalculator overCalculator;
        PitchSurface surface = PitchSurface.NEUTRAL;
        if (pitches == null) {
            overCalculator = new OverCalculator(ballCalculator, fielding, umpiring);
        } else {
            Delivering delivering = Delivering.seeded(formRandom.split());
            surface = pitches.apply(formRandom.split());
            // Split last, so the others draw what they did before shots were placed
            overCalculator = new OverCalculator(ballCalculator, fielding, umpiring, delivering,
                    Strokeplay.seeded(formRandom.split()));
        }
        // Both sides are captained by the same rules
        Captain captain = new RulebookCaptain();
        InningsCalculator inningsCalculator = new InningsCalculator(overCalculator);
        InningsCalculator.Captains captains = InningsCalculator.Captains.both(captain);
        Innings innings = new Innings(bowlingTeam, battingTeam, captain.declare(matchType), matchType);
        // Each innings is played as if it opened the match, from the start of the first day, so that a long one has
        // the breaks a real one would
        MatchStage stage = MatchStage.NO_MATCH.withWorkload(Workload.freshAtStartOf(matchType))
                .withMatchType(matchType).withPitch(surface);
        PitchAttributes whole = surface.type().at(PROGRESS, 1);
        do {
            InningsCalculator calculator = inningsCalculator;
            if (pitches != null) {
                // As the app does, rebuild what the balls so far have done to the pitch and given away about it
                Footmarks footmarks = Match.footmarksFrom(List.of(innings));
                List<PitchFeature> learnt = Match.patchesLearntFrom(surface, List.of(innings));
                stage = stage.withFootmarks(footmarks).withPatches(learnt);
                calculator = inningsCalculator.on(new PitchInPlay(surface, footmarks, PROGRESS, 1, learnt))
                        .settingFields(stage);
            }
            Player bowler = captain.chooseBowler(innings, stage);
            captain.instructBatters(innings);
            calculator.calculateNextOver(innings, bowler, captains, whole, stage.workload(), Weather.NEUTRAL);
        } while (innings.getStatus() != InningsStatus.COMPLETE);
        return new SimulationResult(seed, innings, surface);
    }

    private void analyseInnings(Innings innings, Team battingTeam) {
        ImmutableList<Over> overs = innings.getOvers();
        ImmutableList<Player> batters = ImmutableList.copyOf(battingTeam.players());

        List<BatterResult> batterResults = batters.stream().map(player -> BatterResult.fromOvers(player, overs, batters.indexOf(player) + 1)).toList();
        batterResults.forEach(System.out::println);
        System.out.println();
        System.out.printf("%-28s%d%n", "Extras:", Scorecard.of(innings).extras().total());
        System.out.printf("%-28s%s%s%-13s%d%n", "Total:", "Overs (", overs.size(), ")", innings.getRuns());


    }

    private record BatterResult(int position, String name, String howOut, int runs, int ballsFaced) {
        //TODO: number of fours/sixes

        static BatterResult fromOvers(Player batter, ImmutableList<Over> overs, int position) {
            int runs = 0;
            int ballsFaced = 0;
            String howOut = "not out";
            for (Over over : overs) {
                for (BallResult ballResult : over.ballResults()) {
                    if (ballResult.batter().equals(batter)) {
                        runs += ballResult.batterRuns();
                        if (ballResult.faced()) {
                            ballsFaced++;
                        }
                    }
                    if (batter.equals(ballResult.dismissed())) {
                        howOut = Scorecard.dismissal(ballResult, over.bowler());
                    }
                }
            }
            return new BatterResult(position, batter.name(), howOut, runs, ballsFaced);
        }

        @Override
        public String toString() {
            return String.format("%-4s%-18s%-30s%4d%4d", position + ".", name, howOut, runs, ballsFaced);
        }
    }

    private record InningsCalculatorTask(int seed, Team bowlingTeam, Team battingTeam,
                                         MatchType matchType, Function<RandomGenerator, PitchSurface> pitches)
            implements Callable<SimulationResult> {

        @Override
        public SimulationResult call() {
            return calculateParticularSeed(bowlingTeam, battingTeam, seed, matchType, pitches,
                    getBallCalculator(seed, matchType));
        }
    }

    private static BallCalculator getBallCalculator(int seed, MatchType matchType) {
        return new DesBallCalculator(seed);
    }

    private record SimulationResult(int seed, Innings innings, PitchSurface surface) {
    }

    public record InningsSimulatorResultWrapper(int[] overs, int[] runs, int seedForMax, int seedForMin,
                                                CalibrationReport report) {}
}
