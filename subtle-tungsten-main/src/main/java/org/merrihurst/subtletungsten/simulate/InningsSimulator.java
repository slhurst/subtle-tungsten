package org.merrihurst.subtletungsten.simulate;

import com.google.common.collect.ImmutableList;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.*;
import org.merrihurst.subtletungsten.engine.DeclarationRule;
import org.merrihurst.subtletungsten.engine.Delivering;
import org.merrihurst.subtletungsten.engine.Fielding;
import org.merrihurst.subtletungsten.engine.Form;
import org.merrihurst.subtletungsten.engine.Fumbling;
import org.merrihurst.subtletungsten.engine.Improvising;
import org.merrihurst.subtletungsten.engine.InningsCalculator;
import org.merrihurst.subtletungsten.engine.Knocks;
import org.merrihurst.subtletungsten.engine.MatchStage;
import org.merrihurst.subtletungsten.engine.OverCalculator;
import org.merrihurst.subtletungsten.engine.PitchInPlay;
import org.merrihurst.subtletungsten.engine.PitchPreparation;
import org.merrihurst.subtletungsten.engine.Strokeplay;
import org.merrihurst.subtletungsten.engine.Umpiring;
import org.merrihurst.subtletungsten.engine.Variations;
import org.merrihurst.subtletungsten.engine.WindForecast;
import org.merrihurst.subtletungsten.engine.Workload;
import org.merrihurst.subtletungsten.engine.ball.AttributeBasedBallCalculator;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.GroundEffect;
import org.merrihurst.subtletungsten.engine.mind.Captain;
import org.merrihurst.subtletungsten.engine.mind.MatchMinds;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.PitchAttributes;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.Footmarks;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.PitchWear;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.Scorecard;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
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

    /**
     * The shortest and longest boundaries the detailed mode plays at, in whole metres, each as likely as the others:
     * the range of the grounds in the static data, so that every size a match can be played at is calibrated.
     */
    static final int SHORTEST_BOUNDARY_M = 60;
    static final int LONGEST_BOUNDARY_M = 76;

    private final TeamRepository teamRepository;
    /** Plays the neutral innings instead of this engine, or {@code null} for this engine to play them. */
    private final NativeEngine nativeEngine;

    /** Whether each innings or match has a wind of its own, rather than a calm. */
    private final boolean windy;

    public InningsSimulator(TeamRepository teamRepository) {
        this(teamRepository, "");
    }

    /**
     * @param nativeEngine the path of the Rust port's {@code innings-sim} program, to have it play
     *                     {@link #massAnalysis}'s innings, which it plays ball for ball as this engine does and far
     *                     faster; blank for this engine to play them. Innings in detail or in a wind, whole matches and
     *                     sides the port doesn't know how to play (see {@link NativeEngine#plays}) are always this
     *                     engine's
     */
    @Autowired
    public InningsSimulator(TeamRepository teamRepository,
                            @Value("${subtletungsten.native-engine:}") String nativeEngine) {
        this(teamRepository, nativeEngine.isBlank() ? null : new NativeEngine(Path.of(nativeEngine)), false);
    }

    private InningsSimulator(TeamRepository teamRepository, NativeEngine nativeEngine, boolean windy) {
        this.teamRepository = teamRepository;
        this.nativeEngine = nativeEngine;
        this.windy = windy;
    }

    /**
     * @return a simulator that draws a wind for each innings or match, as one played in the app has. The wind comes from
     * the seed alone (see {@link WindForecast}), so the form, pitch and ground are those a seed has in a calm
     */
    public InningsSimulator inTheWind() {
        return new InningsSimulator(teamRepository, nativeEngine, true);
    }

    private static MatchWeather weather(boolean windy, MatchType matchType, int seed) {
        return windy ? MatchWeather.NEUTRAL.withWinds(WindForecast.forMatch(matchType, seed)) : MatchWeather.NEUTRAL;
    }

    /**
     * Simulates the default England XI batting against the default South Africa XI.
     */
    public InningsSimulatorResultWrapper massAnalysis(int bound, MatchType matchType) throws ExecutionException, InterruptedException {
        return massAnalysis(bound, matchType, teamRepository.getTeamByName("sa2016"), teamRepository.getTeamByName("eng2016"));
    }

    public InningsSimulatorResultWrapper massAnalysis(int bound, MatchType matchType, Team bowlingTeam, Team battingTeam)
            throws ExecutionException, InterruptedException {
        return massAnalysis(bound, matchType, bowlingTeam, battingTeam, Category.MEN);
    }

    /**
     * Like {@link #massAnalysis(int, MatchType, Team, Team)}, in the category's game: a women's innings is played to
     * the women's odds at the women's reference ground.
     */
    public InningsSimulatorResultWrapper massAnalysis(int bound, MatchType matchType, Team bowlingTeam, Team battingTeam,
                                                      Category category)
            throws ExecutionException, InterruptedException {
        return analyse(bound, matchType, bowlingTeam, battingTeam, null, null, category);
    }

    /**
     * Like {@link #massAnalysis(int, MatchType, Team, Team)}, but in detail: every ball is aimed, lands somewhere and is
     * judged by where it did. Each innings has a pitch of its own, drawn as a match's is, and a ground of its own, with
     * a boundary of its own shape, between {@link #SHORTEST_BOUNDARY_M} and {@link #LONGEST_BOUNDARY_M} metres away.
     */
    public InningsSimulatorResultWrapper detailedAnalysis(int bound, MatchType matchType, Team bowlingTeam,
                                                          Team battingTeam)
            throws ExecutionException, InterruptedException {
        return detailedAnalysis(bound, matchType, bowlingTeam, battingTeam, Category.MEN);
    }

    /**
     * Like {@link #detailedAnalysis(int, MatchType, Team, Team)}, in the category's game. A women's ground is drawn as
     * a men's is, then has its rope brought in (see {@link Boundary#forWomen}), so it draws nothing more.
     */
    public InningsSimulatorResultWrapper detailedAnalysis(int bound, MatchType matchType, Team bowlingTeam,
                                                          Team battingTeam, Category category)
            throws ExecutionException, InterruptedException {
        return analyse(bound, matchType, bowlingTeam, battingTeam, PitchPreparation::draw, InningsSimulator::ground,
                category);
    }

    /**
     * {@link #detailedAnalysis(int, MatchType, Team, Team)} with every innings on the same pitch at the reference
     * ground, to see what that pitch does.
     */
    public InningsSimulatorResultWrapper detailedAnalysis(int bound, MatchType matchType, Team bowlingTeam,
                                                          Team battingTeam, PitchSurface surface)
            throws ExecutionException, InterruptedException {
        Objects.requireNonNull(surface, "surface");
        return analyse(bound, matchType, bowlingTeam, battingTeam, _ -> surface, _ -> Boundary.REFERENCE,
                Category.MEN);
    }

    /**
     * The default teams in detail, as {@link #massAnalysis(int, MatchType)} plays them.
     */
    public InningsSimulatorResultWrapper detailedAnalysis(int bound, MatchType matchType)
            throws ExecutionException, InterruptedException {
        return detailedAnalysis(bound, matchType, teamRepository.getTeamByName("sa2016"),
                teamRepository.getTeamByName("eng2016"));
    }

    /** How much longer straight than square, or square than straight, a simulated ground can be. */
    static final int MOST_STRETCH_M = 4;

    /** How much nearer one square boundary can be than the other on a simulated ground. */
    static final int MOST_OFFSET_M = 6;

    /**
     * @return a boundary of a size each whole number of metres from {@link #SHORTEST_BOUNDARY_M} to
     * {@link #LONGEST_BOUNDARY_M} as likely as the others, between its straight and square distances, and shaped by
     * up to {@link #MOST_STRETCH_M} and {@link #MOST_OFFSET_M}
     */
    static Boundary ground(RandomGenerator random) {
        int metres = random.nextInt(SHORTEST_BOUNDARY_M, LONGEST_BOUNDARY_M + 1);
        // Shaped as the clubs' grounds are: longer straight or square by up to a few metres, and the pitch often off
        // the middle
        int longer = random.nextInt(-MOST_STRETCH_M, MOST_STRETCH_M + 1);
        int offset = random.nextInt(MOST_OFFSET_M + 1);
        return Boundary.shaped(metres + longer, metres - longer, offset);
    }

    /**
     * @param pitches draws each innings' pitch if it's to be played in detail, or {@code null} not to model where balls
     *                land
     * @param grounds draws each innings' boundary in detail, or {@code null} to play at the reference ground
     * @param category whose game the innings are
     */
    private InningsSimulatorResultWrapper analyse(int bound, MatchType matchType, Team bowlingTeam, Team battingTeam,
                                                  Function<RandomGenerator, PitchSurface> pitches,
                                                  Function<RandomGenerator, Boundary> grounds, Category category)
            throws ExecutionException, InterruptedException {
        long start = System.currentTimeMillis();
        int[] runs = new int[bound];
        int[] overs = new int[bound];

        List<Innings> completed = new ArrayList<>(bound);
        List<PitchSurface> surfaces = new ArrayList<>(bound);
        List<Boundary> boundaries = new ArrayList<>(bound);

        int seedForMax = 0;
        int maxRuns = 0;
        int seedForMin = 0;
        int minRuns = Integer.MAX_VALUE;

        List<SimulationResult> results = new ArrayList<>(bound);
        if (pitches == null && !windy && nativeEngine != null && NativeEngine.plays(bowlingTeam)
                && NativeEngine.plays(battingTeam)) {
            // The neutral mode's pitch and ground are the same for every seed
            Boundary boundary = category == Category.WOMEN ? Boundary.REFERENCE.forWomen() : Boundary.REFERENCE;
            int seed = 1;
            for (Innings innings : nativeEngine.innings(bound, matchType, bowlingTeam, battingTeam, category)) {
                results.add(new SimulationResult(seed++, innings, PitchSurface.NEUTRAL, boundary));
            }
        } else {
            List<Future<SimulationResult>> futures = new ArrayList<>(bound);
            try (ExecutorService executorService = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors())) {
                for (int i = 0; i < bound; i++) {
                    futures.add(executorService.submit(new InningsCalculatorTask(i + 1, bowlingTeam, battingTeam, matchType,
                            pitches, grounds, category, windy)));
                }
            }
            for (Future<SimulationResult> future : futures) {
                results.add(future.get());
            }
        }
        for (SimulationResult simulationResult : results) {
            int seed = simulationResult.seed;
            int i = seed - 1;
            Innings innings = simulationResult.innings;
            completed.add(innings);
            surfaces.add(simulationResult.surface);
            boundaries.add(simulationResult.boundary);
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
        analyseInnings(calculateParticularSeed(bowlingTeam, battingTeam, seedForMax, matchType, pitches, grounds,
                category, windy, new AttributeBasedBallCalculator(seedForMax)).innings, battingTeam);

        System.out.println("\n===============     MIN    ==============");
        analyseInnings(calculateParticularSeed(bowlingTeam, battingTeam, seedForMin, matchType, pitches, grounds,
                category, windy, new AttributeBasedBallCalculator(seedForMin)).innings, battingTeam);
        return new InningsSimulatorResultWrapper(overs, runs, seedForMax, seedForMin,
                CalibrationReport.of(completed, surfaces, boundaries, category));
    }

    /**
     * One innings of {@link #massAnalysis}, by its seed: what the Rust port of the engine
     * ({@code subtle-tungsten-native}) has to play ball for ball, so its goldens and its benchmark are made with it.
     */
    static Innings neutralInnings(Team bowlingTeam, Team battingTeam, int seed, MatchType matchType,
                                  Category category) {
        return calculateParticularSeed(bowlingTeam, battingTeam, seed, matchType, null, null, category, false,
                new AttributeBasedBallCalculator(seed)).innings;
    }

    /**
     * One innings in detail by its seed, as {@link #detailedAnalysis} plays one, decided by the calculator it's given:
     * for setting another calculator against {@link AttributeBasedBallCalculator} over every kind of ball.
     */
    static Innings detailedInnings(Team bowlingTeam, Team battingTeam, int seed, MatchType matchType,
                                   Category category, BallCalculator ballCalculator) {
        return calculateParticularSeed(bowlingTeam, battingTeam, seed, matchType, PitchPreparation::draw,
                InningsSimulator::ground, category, false, ballCalculator).innings;
    }

    /**
     * Simulates one innings, as if it were a match of its own, so each player's form is drawn for it. The form comes
     * from a generator of its own, seeded from the same seed but with a different algorithm from the ball
     * calculator's, so the innings is still the same every time for a seed and the balls draw the same numbers as
     * they would without form. Fielding and umpiring draw from generators split off the form's once the form is drawn,
     * for the same reason. The computer's captain asks for both sides' reviews.
     * <p>
     * In detail, the generator that lands the balls, the one that draws the pitch, the one that places the shots and
     * the one that draws the ground are split off after those, in that order, so they move nothing else. The captain also sets fields in detail, which draws nothing; otherwise the sides have the
     * standard field throughout. Free hits are given and balls changed only in detail, as neither draws from these
     * generators but both change what the neutral mode's pinned results would be.
     */
    private static SimulationResult calculateParticularSeed(Team bowlingXi, Team battingXi, int seed,
                                                            MatchType matchType,
                                                            Function<RandomGenerator, PitchSurface> pitches,
                                                            Function<RandomGenerator, Boundary> grounds,
                                                            Category category, boolean windy, BallCalculator ballCalculator) {
        Play play = prepare(bowlingXi, battingXi, seed, ballCalculator, pitches, grounds);
        // Brought in after the draw, so a women's innings draws what a men's would
        Boundary boundary = category == Category.WOMEN ? play.boundary().forWomen() : play.boundary();
        Team bowlingTeam = play.bowlingTeam();
        Team battingTeam = play.battingTeam();
        OverCalculator overCalculator = play.overCalculator();
        PitchSurface surface = play.surface();
        // Both sides are captained by the same rules, which in the neutral mode take the new ball as calibrated
        Captain captain = pitches == null ? RulebookCaptain.followingTheInnings().asCalibrated()
                : RulebookCaptain.followingTheInnings();
        InningsCalculator inningsCalculator = new InningsCalculator(overCalculator)
                .at(new GroundEffect(boundary))
                .playing(category);
        if (pitches == null) {
            // The neutral mode's results are pinned, so it plays without the laws that came after they were
            inningsCalculator = inningsCalculator.asCalibrated();
        }
        InningsCalculator.Captains captains = InningsCalculator.Captains.both(captain);
        Innings innings = new Innings(bowlingTeam, battingTeam, captain.declare(matchType), matchType);
        // Each innings is played as if it opened the match, from the start of the first day, so that a long one has
        // the breaks a real one would
        Weather weather = Weather.NEUTRAL.withWind(weather(windy, matchType, seed).windOn(1));
        MatchStage stage = MatchStage.NO_MATCH.withWorkload(Workload.freshAtStartOf(matchType)).withWeather(weather)
                .withMatchType(matchType).withPitch(surface).withBoundary(boundary).withCategory(category);
        PitchAttributes whole = surface.type().at(PROGRESS, 1);
        do {
            InningsCalculator calculator = inningsCalculator;
            if (pitches != null) {
                // As the app does, rebuild what the balls so far have done to the pitch and given away about it
                Footmarks footmarks = PitchWear.footmarks(List.of(innings));
                List<PitchFeature> learnt = PitchWear.learntPatches(surface, List.of(innings));
                stage = stage.withFootmarks(footmarks).withPatches(learnt);
                calculator = inningsCalculator.on(new PitchInPlay(surface, footmarks, PROGRESS, 1, learnt))
                        .settingFields(stage);
            }
            Player bowler = captain.chooseBowler(innings, stage);
            captain.instructBatters(innings);
            calculator.calculateNextOver(innings, bowler, captains, whole, stage.workload(), weather);
        } while (innings.getStatus() != InningsStatus.COMPLETE);
        return new SimulationResult(seed, innings, surface, boundary);
    }

    /**
     * Plays whole matches in detail, as the app does, so that each innings is played on the pitch as the earlier ones
     * left it: worn by the time that has gone and scuffed by every follow-through so far. The innings are then compared
     * by their place in the match, which is what calibrates late-match rough. Played this way, a match draws far more
     * from its generators than one innings does, so it's no use for comparing with {@link #massAnalysis}.
     *
     * The sides take turns to bat first, so that each place in a match has as many innings by one side as the other,
     * and a difference between places isn't just a difference between the sides' bowlers.
     */
    public MatchCalibration matchAnalysis(int bound, MatchType matchType, Team oneSide, Team otherSide)
            throws ExecutionException, InterruptedException {
        return matchAnalysis(bound, matchType, oneSide, otherSide, Category.MEN);
    }

    /**
     * Like {@link #matchAnalysis(int, MatchType, Team, Team)}, in the category's game, at the category's reference
     * ground.
     */
    public MatchCalibration matchAnalysis(int bound, MatchType matchType, Team oneSide, Team otherSide,
                                          Category category)
            throws ExecutionException, InterruptedException {
        List<Future<List<Innings>>> futures = new ArrayList<>(bound);
        try (ExecutorService executorService = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors())) {
            for (int i = 0; i < bound; i++) {
                int seed = i + 1;
                Team battingFirst = seed % 2 != 0 ? otherSide : oneSide;
                Team bowlingFirst = seed % 2 != 0 ? oneSide : otherSide;
                futures.add(executorService.submit(() -> playMatch(bowlingFirst, battingFirst, seed, matchType,
                        category, weather(windy, matchType, seed))));
            }
        }
        List<List<Innings>> matches = new ArrayList<>(bound);
        for (Future<List<Innings>> future : futures) {
            matches.add(future.get());
        }
        return MatchCalibration.of(matchType, matches);
    }

    /**
     * The default teams, as {@link #massAnalysis(int, MatchType)} plays them.
     */
    public MatchCalibration matchAnalysis(int bound, MatchType matchType)
            throws ExecutionException, InterruptedException {
        return matchAnalysis(bound, matchType, teamRepository.getTeamByName("sa2016"),
                teamRepository.getTeamByName("eng2016"));
    }

    /**
     * Plays one match, with the generators split as {@link #calculateParticularSeed} splits them in detail. The sides
     * take turns to bat, as the follow-on is never enforced, and the computer's captain makes every decision for both.
     *
     * @return the match's innings, in the order they were played
     */
    static List<Innings> playMatch(Team bowlingXi, Team battingXi, int seed, MatchType matchType) {
        return playMatch(bowlingXi, battingXi, seed, matchType, Category.MEN);
    }

    static List<Innings> playMatch(Team bowlingXi, Team battingXi, int seed, MatchType matchType, Category category) {
        return playMatch(bowlingXi, battingXi, seed, matchType, category, MatchWeather.NEUTRAL);
    }

    static List<Innings> playMatch(Team bowlingXi, Team battingXi, int seed, MatchType matchType, Category category,
                                   MatchWeather weather) {
        // Each innings' bowling side is whichever side isn't batting, so the two must be told apart
        if (bowlingXi.equals(battingXi)) {
            throw new IllegalArgumentException("A side can't play itself: " + battingXi.name());
        }
        Play play = prepare(bowlingXi, battingXi, seed, new AttributeBasedBallCalculator(seed), PitchPreparation::draw,
                null);
        Team bowlingFirst = play.bowlingTeam();
        Team battingFirst = play.battingTeam();
        OverCalculator overCalculator = play.overCalculator();
        PitchSurface surface = play.surface();
        Captain captain = RulebookCaptain.followingTheInnings();
        InningsCalculator inningsCalculator = new InningsCalculator(overCalculator);
        InningsCalculator.Captains captains = InningsCalculator.Captains.both(captain);
        Match match = new Match(seed, ImmutableList.of(), battingFirst, bowlingFirst, matchType, null,
                weather, surface);
        if (category == Category.WOMEN) {
            match = match.withCategory(category).withGround(MatchGround.NEUTRAL.forWomen());
        }
        // Follows the pitch's wear over by over, rather than working it out from the whole match before each one
        PitchWear.Tracker wear = new PitchWear.Tracker(surface);
        // And each innings, so that the minds needn't read every ball of it before each over
        MatchMinds.Following minds = new MatchMinds.Following();
        while (!match.isComplete()) {
            Innings latest = match.getLatestInnings();
            Team batting = latest == null ? battingFirst : latest.getBowlingTeam();
            Team bowling = batting.equals(battingFirst) ? bowlingFirst : battingFirst;
            // The rule itself, not the captain's: a captain never declares for the match's player team, which is
            // the user's in the app
            Innings innings = new Innings(bowling, batting, DeclarationRule.forNextInnings(match, batting), matchType)
                    .offerRollers();
            if (match.isFinalInningsNext()) {
                innings.setRunsToWin(match.runsFor(bowling) - match.runsFor(batting) + 1);
            }
            innings.setMaxOvers(match.maxOversForNextInnings());
            match = match.withInnings(innings);
            // It only depends on the inningses before this one, so it's the same for every over of it
            Workload workload = Workload.of(match);
            while (innings.getStatus() != InningsStatus.COMPLETE) {
                captain.rollIfDue(match);
                MatchStage stage = MatchStage.of(match, workload, wear);
                Player bowler = captain.chooseBowler(innings, stage);
                captain.instructBatters(innings, match.leadOf(batting));
                int before = ballsIn(innings);
                inningsCalculator.on(PitchInPlay.of(match, stage))
                        .settingFields(stage)
                        .at(GroundEffect.of(match.ground()))
                        .following(minds)
                        .playing(match.category())
                        .calculateNextOver(innings, bowler, captains, match.pitch(), stage.workload(),
                                match.weatherNow());
                // Otherwise the match would never end, and the whole analysis would wait on it for ever
                if (ballsIn(innings) == before && innings.getStatus() != InningsStatus.COMPLETE) {
                    throw new IllegalStateException("Innings " + match.inningses().size() + " of match " + seed
                            + " has stopped going on");
                }
            }
        }
        return match.inningses();
    }

    private static int ballsIn(Innings innings) {
        int balls = innings.getOvers().stream().mapToInt(over -> over.ballResults().size()).sum();
        return innings.getPartOver() == null ? balls : balls + innings.getPartOver().balls().size();
    }

    /**
     * The sides with their form, and an over calculator whose generators are split off the form's, as both
     * {@link #calculateParticularSeed} and {@link #playMatch} need them. Fielding and umpiring are split first, in that
     * order, so that fielding draws what it did before there were umpiring errors. In detail, the generator that lands
     * the balls, the one that draws the pitch, the one that places the shots and the one that draws the ground follow,
     * in that order, so they move nothing else. Fumbles, bowlers' variations and batters' unorthodox shots come from the
     * seed alone (see {@link Fumbling#forMatch}), and nobody is hurt in the simulator, so its knocks, which are never
     * drawn from, needn't be seeded.
     *
     * @param pitches draws the pitch if it's to be played in detail, or {@code null} not to model where balls land
     * @param grounds draws the boundary in detail, or {@code null} to play at the reference ground
     */
    private static Play prepare(Team bowlingXi, Team battingXi, int seed, BallCalculator ballCalculator,
                                Function<RandomGenerator, PitchSurface> pitches,
                                Function<RandomGenerator, Boundary> grounds) {
        SplittableRandom formRandom = new SplittableRandom(seed);
        Team bowlingTeam = Form.drawFor(bowlingXi, formRandom);
        Team battingTeam = Form.drawFor(battingXi, formRandom);
        Fielding fielding = Fielding.seeded(formRandom.split());
        Umpiring umpiring = Umpiring.seeded(formRandom.split());
        if (pitches == null) {
            return new Play(bowlingTeam, battingTeam, new OverCalculator(ballCalculator, fielding, umpiring),
                    PitchSurface.NEUTRAL, Boundary.REFERENCE);
        }
        Delivering delivering = Delivering.seeded(formRandom.split());
        PitchSurface surface = pitches.apply(formRandom.split());
        Strokeplay strokeplay = Strokeplay.seeded(formRandom.split());
        Boundary boundary = grounds == null ? Boundary.REFERENCE : grounds.apply(formRandom.split());
        return new Play(bowlingTeam, battingTeam, new OverCalculator(ballCalculator, fielding, umpiring, delivering,
                strokeplay, Knocks.unseeded(), Fumbling.forMatch(seed), Variations.forMatch(seed),
                Improvising.forMatch(seed)), surface, boundary);
    }

    private record Play(Team bowlingTeam, Team battingTeam, OverCalculator overCalculator, PitchSurface surface,
                        Boundary boundary) {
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

    private record BatterResult(int position, String name, String howOut, int runs, int ballsFaced, int fours,
                                int sixes) {

        static BatterResult fromOvers(Player batter, ImmutableList<Over> overs, int position) {
            int runs = 0;
            int ballsFaced = 0;
            int fours = 0;
            int sixes = 0;
            String howOut = "not out";
            for (Over over : overs) {
                for (BallResult ballResult : over.ballResults()) {
                    if (ballResult.batter().equals(batter)) {
                        runs += ballResult.batterRuns();
                        if (ballResult.faced()) {
                            ballsFaced++;
                        }
                        // Counted as Scorecard counts them, by the runs off the bat
                        if (ballResult.batterRuns() == 4) {
                            fours++;
                        } else if (ballResult.batterRuns() == 6) {
                            sixes++;
                        }
                    }
                    if (batter.equals(ballResult.dismissed())) {
                        howOut = Scorecard.dismissal(ballResult, over.bowler());
                    }
                }
            }
            return new BatterResult(position, batter.name(), howOut, runs, ballsFaced, fours, sixes);
        }

        @Override
        public String toString() {
            return String.format("%-4s%-18s%-30s%4d%4d%4d%4d", position + ".", name, howOut, runs, ballsFaced, fours,
                    sixes);
        }
    }

    private record InningsCalculatorTask(int seed, Team bowlingTeam, Team battingTeam,
                                         MatchType matchType, Function<RandomGenerator, PitchSurface> pitches,
                                         Function<RandomGenerator, Boundary> grounds, Category category,
                                         boolean windy)
            implements Callable<SimulationResult> {

        @Override
        public SimulationResult call() {
            return calculateParticularSeed(bowlingTeam, battingTeam, seed, matchType, pitches, grounds, category,
                    windy, new AttributeBasedBallCalculator(seed));
        }
    }

    private record SimulationResult(int seed, Innings innings, PitchSurface surface, Boundary boundary) {
    }

    public record InningsSimulatorResultWrapper(int[] overs, int[] runs, int seedForMax, int seedForMin,
                                                CalibrationReport report) {}
}
