package org.merrihurst.subtletungsten.simulate;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.*;
import org.merrihurst.subtletungsten.eventbased.event.NewInningsEvent;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.repository.PlayerRepository;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

@Component
public class InningsSimulator {
    private final TeamRepository teamRepository;
    private final MatchRepository matchRepository;

    @Autowired
    public InningsSimulator(TeamRepository teamRepository, MatchRepository matchRepository) {
        this.teamRepository = teamRepository;
        this.matchRepository = matchRepository;
    }

    //TODO: consider threading
    public void massAnalysis(int bound) {
        UUID clientId = UUID.randomUUID();
        Team bowlingTeam = teamRepository.getTeamByName("sa2016");
        Team battingTeam = teamRepository.getTeamByName("eng2016");
        matchRepository.createMatch(clientId, bowlingTeam, battingTeam);
        long start = System.currentTimeMillis();
        int[] runs = new int[bound];
        int[] overs = new int[bound];

        int seedForMax = 0;
        int maxRuns = 0;
        int seedForMin = 0;
        int minRuns = Integer.MAX_VALUE;

        for (int i = 0; i < bound; i++) {
            int seed = i + 1;
            Innings innings = calculateParticularSeed(bowlingTeam, battingTeam, seed, clientId);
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
        System.out.println(String.format("Took %dms to run %s innings", end - start, bound));


        System.out.println("Average runs: " + Arrays.stream(runs).average().getAsDouble());
        System.out.println("Average overs: " + Arrays.stream(overs).average().getAsDouble());
        System.out.println("Max runs: " + Arrays.stream(runs).max().getAsInt());
        System.out.println("Max overs: " + Arrays.stream(overs).max().getAsInt());
        System.out.println("Min runs: " + Arrays.stream(runs).min().getAsInt());
        System.out.println("Min overs: " + Arrays.stream(overs).min().getAsInt());

        System.out.println("Seed for max: " + seedForMax);
        System.out.println("Seed for min: " + seedForMin);

        System.out.println("\n===============     MAX    ==============");
        analyseInnings(calculateParticularSeed(bowlingTeam, battingTeam, seedForMax, clientId), battingTeam, bowlingTeam);

        System.out.println("\n===============     MIN    ==============");
        analyseInnings(calculateParticularSeed(bowlingTeam, battingTeam, seedForMin, clientId), battingTeam, bowlingTeam);
    }

    private Innings calculateParticularSeed(Team bowlingTeam, Team battingTeam, int seed, UUID clientId) {
        BallCalculator ballCalculator = new ProbabilityBasedBallCalculator(seed);
        OverCalculator overCalculator = new OverCalculator(ballCalculator);
        InningsCalculator inningsCalculator = new InningsCalculator(overCalculator, new BasedOnPreviousSpellBowlerChooser(), (overs) -> {
            int total = overs.stream().mapToInt(o -> o.getBallResults().stream().mapToInt(BallResult::getRuns).sum()).sum();
            return (total >= 550 && overs.size() <=150) || total >=650;
        }, matchRepository, null);
        inningsCalculator.calculateNewInnings(new NewInningsEvent(clientId, 1L, bowlingTeam, battingTeam));
        ImmutableList<Innings> inningses = matchRepository.getMatch(clientId, 1L).getInningses();
        return inningses.get(inningses.size() - 1);
    }

    private void analyseInnings(Innings innings, Team battingTeam, Team bowlingTeam) {
        ImmutableList<Over> overs = ImmutableList.copyOf(innings.getOvers());
//        ImmutableList<Player> batters = overs.stream().flatMap(over -> over.getPlayerWhoFaced().stream()).distinct().collect(collectingAndThen(toList(), ImmutableList::copyOf));
        ImmutableList<Player> batters = ImmutableList.copyOf(battingTeam.getPlayers());
//        batters.forEach(System.out::println);
//        ImmutableList<Player> bowlers = overs.stream().map(Over::getBowler).distinct().collect(collectingAndThen(toList(), ImmutableList::copyOf));
        ImmutableList<Player> bowlers = ImmutableList.copyOf(bowlingTeam.getPlayers());
//        bowlers.forEach(System.out::println);

        List<BatterResult> batterResults = batters.stream().map(player -> BatterResult.fromOvers(player, overs, batters.indexOf(player) + 1)).collect(Collectors.toList());
        batterResults.forEach(System.out::println);
        System.out.println("");
        int total = batterResults.parallelStream().mapToInt(b -> b.runs).sum();
        System.out.println(String.format("%-28s%s%s%-13s%d", "Total:", "Overs (", overs.size(), ")", total));


    }

    private static class BatterResult {
        private static final String howOut = "";
        private final int runs;
        private final int ballsFaced;
        private final String nameOfBowlerWhoGotMeOut;
        private final String name;
        private final int position;

        private BatterResult(int position, String name, String nameOfBowlerWhoGotMeOut, int runs, int ballsFaced) {
            this.runs = runs;
            this.ballsFaced = ballsFaced;
            this.nameOfBowlerWhoGotMeOut = nameOfBowlerWhoGotMeOut;
            this.name = name;
            this.position = position;
        }
        //TODO: fours, sixes, how out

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
            for (Over over : overs) {
                if (over.getBallResults().stream()
                        .filter(BallResult::isWicket)
                        .anyMatch(ballResult -> ballResult.getBatter().equals(batter))
                        ) {
                    bowler = over.getBowler().getName();
                    break;
                }
            }


            return new BatterResult(position, batter.getName(), bowler, runs, ballsFaced);
        }

        @Override
        public String toString() {
            return String.format("%-4s%-18s%-12sb. %-12s%4d%4d", position + ".", name, howOut, nameOfBowlerWhoGotMeOut, runs, ballsFaced);
        }
    }
}
