package org.merrihurst.subtletungsten.simulate;

import com.google.common.collect.ImmutableList;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.merrihurst.subtletungsten.*;
import org.merrihurst.subtletungsten.eventbased.event.NewInningsEvent;
import org.merrihurst.subtletungsten.eventbased.event.NewMatchRequestEvent;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.repository.MatchRepository;
import org.merrihurst.subtletungsten.repository.PlayerRepository;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.sqlite.JDBC;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Configuration
@ComponentScan
@EnableAutoConfiguration
public class InningsSimulator {
    private static PlayerRepository playerRepository = new PlayerRepository();
    private static final TeamRepository teamRepository = new TeamRepository(playerRepository, createDSLContext());

    private static DSLContext createDSLContext() {
        String dbUrl = System.getProperty("DB_URL");
        Connection conn = null;
        try {
            DriverManager.registerDriver(new JDBC());
            conn = DriverManager.getConnection(dbUrl);
        } catch (SQLException throwables) {
            throwables.printStackTrace();
            return null;
        }

        return DSL.using(conn, SQLDialect.SQLITE);
    }

    private static MatchRepository matchRepository = new MatchRepository(null);
    private static UUID clientId = UUID.randomUUID();

    public static void main(String[] args) {
        teamRepository.loadTeamsAndPlayers();
        matchRepository.createMatch(new NewMatchRequestEvent(clientId, teamRepository.getTeamByName("sa2016"), teamRepository.getTeamByName("eng2016")));
//        massAnalysis(100, teamRepository.getTeamByName("sa2016"), teamRepository.getTeamByName("eng2016"));
        massAnalysis(10_000, teamRepository.getTeamByName("eng2016"), teamRepository.getTeamByName("sa2016"));
    }

    private static void massAnalysis(int bound, Team bowlingTeam, Team battingTeam) {
        long start = System.currentTimeMillis();
        int[] runs = new int[bound];
        int[] overs = new int[bound];

        int seedForMax = 0;
        int maxRuns = 0;
        int seedForMin = 0;
        int minRuns = Integer.MAX_VALUE;

        for (int i = 0; i < bound; i++) {
            int seed = i + 1;
            Innings innings = calculateParticularSeed(bowlingTeam, battingTeam, seed);
            runs[i] = innings.runs;
            overs[i] = innings.overs.size();

            if (innings.runs > maxRuns) {
                maxRuns = innings.runs;
                seedForMax = seed;
            }

            if (innings.runs < minRuns) {
                minRuns = innings.runs;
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
        analyseInnings(calculateParticularSeed(bowlingTeam, battingTeam, seedForMax), battingTeam, bowlingTeam);

        System.out.println("\n===============     MIN    ==============");
        analyseInnings(calculateParticularSeed(bowlingTeam, battingTeam, seedForMin), battingTeam, bowlingTeam);
    }

    private static Innings calculateParticularSeed(Team bowlingTeam, Team battingTeam, int seed) {
        BallCalculator ballCalculator = new BallCalculator(seed);
        OverCalculator overCalculator = new OverCalculator(ballCalculator);
        InningsCalculator inningsCalculator = new InningsCalculator(overCalculator, new BasedOnPreviousSpellBowlerChooser(), (overs) -> {
            int total = overs.stream().mapToInt(o -> o.getBallResults().stream().mapToInt(BallResult::getRuns).sum()).sum();
            return (total >= 550 && overs.size() <=150) || total >=650;
        }, matchRepository, null);
        inningsCalculator.calculateNewInnings(new NewInningsEvent(clientId, 1L, bowlingTeam, battingTeam));
        ImmutableList<Innings> inningses = matchRepository.getMatch(clientId, 1L).getInningses();
        return inningses.get(inningses.size() - 1);
    }

    private static void analyseInnings(Innings innings, Team battingTeam, Team bowlingTeam) {
        ImmutableList<Over> overs = innings.overs;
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
                    bowler = over.getBowler().name;
                    break;
                }
            }


            return new BatterResult(position, batter.name, bowler, runs, ballsFaced);
        }

        @Override
        public String toString() {
            return String.format("%-4s%-18s%-12sb. %-12s%4d%4d", position + ".", name, howOut, nameOfBowlerWhoGotMeOut, runs, ballsFaced);
        }
    }
}
