package org.merrihurst.subtletungsten.simulate;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.*;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.*;

@SuppressWarnings("OptionalGetWithoutIsPresent")
@Component
public class InningsSimulator {
    private final TeamRepository teamRepository;
    private final MatchRepository matchRepository;

    @Autowired
    public InningsSimulator(TeamRepository teamRepository, MatchRepository matchRepository) {
        this.teamRepository = teamRepository;
        this.matchRepository = matchRepository;
    }

    public void massAnalysis(int bound, MatchType matchType) throws ExecutionException, InterruptedException {
        UUID clientId = UUID.randomUUID();
        Team bowlingTeam = teamRepository.getTeamByName("sa2016");
        Team battingTeam = teamRepository.getTeamByName("eng2016");
        matchRepository.createMatch(clientId, bowlingTeam, battingTeam, MatchType.TEST);
        long start = System.currentTimeMillis();
        int[] runs = new int[bound];
        int[] overs = new int[bound];

        int seedForMax = 0;
        int maxRuns = 0;
        int seedForMin = 0;
        int minRuns = Integer.MAX_VALUE;

        ExecutorService executorService = Executors.newFixedThreadPool(12);
        List<Future<SimulationResult>> futures = new ArrayList<>(bound);

        for (int i = 0; i < bound; i++) {
            int seed = i + 1;
            Future<SimulationResult> future = executorService.submit(new InningsCalculatorTask(seed, matchRepository, clientId, bowlingTeam, battingTeam, matchType));
            futures.add(future);
        }
        for (Future<SimulationResult> future : futures) {
            SimulationResult simulationResult = future.get();
            int seed = simulationResult.seed;
            int i = seed - 1;
            Innings innings = simulationResult.innings;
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


        System.out.println("Average runs: " + Arrays.stream(runs).average().getAsDouble());
        System.out.println("Average overs: " + Arrays.stream(overs).average().getAsDouble());
        System.out.println("Max runs: " + Arrays.stream(runs).max().getAsInt());
        System.out.println("Max overs: " + Arrays.stream(overs).max().getAsInt());
        System.out.println("Min runs: " + Arrays.stream(runs).min().getAsInt());
        System.out.println("Min overs: " + Arrays.stream(overs).min().getAsInt());

        System.out.println("Seed for max: " + seedForMax);
        System.out.println("Seed for min: " + seedForMin);

        System.out.println("\n===============     MAX    ==============");
        analyseInnings(calculateParticularSeed(bowlingTeam, battingTeam, seedForMax, matchType), battingTeam);

        System.out.println("\n===============     MIN    ==============");
        analyseInnings(calculateParticularSeed(bowlingTeam, battingTeam, seedForMin, matchType), battingTeam);
        executorService.shutdown();
    }

    private static Innings calculateParticularSeed(Team bowlingTeam, Team battingTeam, int seed, MatchType matchType) {
        boolean classic = true;
        if (classic) {
            return calculateParticularSeedClassic(bowlingTeam, battingTeam, seed, matchType);
        } else {
            return calculateParticularSeedDES(bowlingTeam, battingTeam, seed, matchType);
        }
    }

    private static Innings calculateParticularSeedClassic(Team bowlingTeam, Team battingTeam, int seed, MatchType matchType) {
        BallCalculator ballCalculator = new ProbabilityBasedBallCalculator(seed);
        OverCalculator overCalculator = new OverCalculator(ballCalculator);
        InningsCalculator inningsCalculator = new InningsCalculator(overCalculator);
        BowlerChooser bowlerChooser = new BasedOnPreviousSpellBowlerChooser();
        Innings innings = new Innings(bowlingTeam, battingTeam, (overs) -> {
            int total = overs.stream().mapToInt(o -> o.getBallResults().stream().mapToInt(BallResult::getRuns).sum()).sum();
            return (total >= 550 && overs.size() >=190) || total >=650;
        }, matchType);
        do {
            Player bowler = bowlerChooser.apply(bowlingTeam, innings.getOvers());
            innings = inningsCalculator.calculateNextOver(innings, bowler).getInnings();
        } while (innings.getStatus() != InningsStatus.COMPLETE);
        return innings;
    }

    private static Innings calculateParticularSeedDES(Team bowlingTeam, Team battingTeam, int seed, MatchType matchType) {
        return null;
    }

    private void analyseInnings(Innings innings, Team battingTeam) {
        ImmutableList<Over> overs = innings.getOvers();
        ImmutableList<Player> batters = ImmutableList.copyOf(battingTeam.players());

        List<BatterResult> batterResults = batters.stream().map(player -> BatterResult.fromOvers(player, overs, batters.indexOf(player) + 1)).toList();
        batterResults.forEach(System.out::println);
        System.out.println();
        int total = batterResults.parallelStream().mapToInt(b -> b.runs).sum();
        System.out.printf("%-28s%s%s%-13s%d%n", "Total:", "Overs (", overs.size(), ")", total);


    }

    private record BatterResult(int position, String name, WicketType howOut, String nameOfBowlerWhoGotMeOut, int runs, int ballsFaced) {
        //TODO: number of fours/sixes, how out

            static BatterResult fromOvers(Player batter, ImmutableList<Over> overs, int position) {
                int runs = overs.parallelStream()
                        .flatMap(over -> over.getBallResults().stream())
                        .filter(ballResult -> ballResult.getBatter().equals(batter))
                        .mapToInt(BallResult::getRuns)
                        .sum();
                int ballsFaced = (int) overs.parallelStream()
                        .flatMap(over -> over.getBallResults().parallelStream())
                        .filter(ballResult -> ballResult.getBatter().equals(batter))
                        .count();

                String bowler = "";
                WicketType howOut = null;
                for (Over over : overs) {
                    if (over.getBallResults().stream()
                            .filter(BallResult::isWicket)
                            .anyMatch(ballResult -> ballResult.getBatter().equals(batter))
                    ) {
                        bowler = over.getBowler().getName();
                        howOut = over.getBallResults().stream()
                                .filter(BallResult::isWicket)
                                .filter(ballResult -> ballResult.getBatter().equals(batter))
                                .findFirst()
                                .get()
                                .getWicketType();
                        break;
                    }
                }


                return new BatterResult(position, batter.getName(), howOut, bowler, runs, ballsFaced);
            }

            @Override
            public String toString() {
                if (howOut != null && howOut.bowlerCredit) {
                    return String.format("%-4s%-18s%-12sb. %-12s%4d%4d", position + ".", name, howOut, nameOfBowlerWhoGotMeOut, runs, ballsFaced);
                } else {
                    return String.format("%-4s%-18s%-14s %-12s%4d%4d", position + ".", name, howOut != null ? howOut : "not out", "", runs, ballsFaced);
                }
            }
        }

    private record InningsCalculatorTask(int seed, MatchRepository matchRepository, UUID clientId, Team bowlingTeam,
                                         Team battingTeam, MatchType matchType) implements Callable<SimulationResult> {

        @Override
            public SimulationResult call() {
                return new SimulationResult(seed, calculateParticularSeed(bowlingTeam, battingTeam, seed, matchType));
            }
        }

    private record SimulationResult(int seed, Innings innings) {
    }
}
