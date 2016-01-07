package org.merrihurst.gameengine.simulate;

import com.google.common.collect.ImmutableList;
import org.merrihurst.gameengine.BallCalculator;
import org.merrihurst.gameengine.BasedOnPreviousSpellBowlerChooser;
import org.merrihurst.gameengine.InningsCalculator;
import org.merrihurst.gameengine.OverCalculator;
import org.merrihurst.gameengine.model.BallResult;
import org.merrihurst.gameengine.model.players.BattingAttributes;
import org.merrihurst.gameengine.model.players.BowlingAttributes;
import org.merrihurst.gameengine.model.players.Player;
import org.merrihurst.gameengine.model.players.Team;
import org.merrihurst.gameengine.model.scorekeeping.Innings;
import org.merrihurst.gameengine.model.scorekeeping.Over;

import java.util.*;
import java.util.stream.Collectors;

public class InningsSimulator {

    public static void main(String[] args) {

        massAnalysis(1_000, sa2016(), eng2016());
        massAnalysis(1_000, eng2016(), sa2016());
    }

    private static Team eng2016() {
        ImmutableList.Builder<Player> builder = ImmutableList.builder();
        builder.add(new Player("AN Cook", new BattingAttributes(95), new BowlingAttributes(10)));
        builder.add(new Player("AD Hales", new BattingAttributes(70), new BowlingAttributes(10)));
        builder.add(new Player("NRD Compton", new BattingAttributes(80), new BowlingAttributes(5)));
        builder.add(new Player("JE Root", new BattingAttributes(95), new BowlingAttributes(40)));
        builder.add(new Player("JWA Taylor", new BattingAttributes(85), new BowlingAttributes(5)));
        builder.add(new Player("BA Stokes", new BattingAttributes(85), new BowlingAttributes(70)));
        builder.add(new Player("JM Bairstow", new BattingAttributes(85), new BowlingAttributes(2)));
        builder.add(new Player("MM Ali", new BattingAttributes(75), new BowlingAttributes(60)));
        builder.add(new Player("CR Woakes", new BattingAttributes(60), new BowlingAttributes(70)));
        builder.add(new Player("SCJ Broad", new BattingAttributes(45), new BowlingAttributes(90)));
        builder.add(new Player("ST Finn", new BattingAttributes(10), new BowlingAttributes(85)));

        return new Team(builder.build());
    }

    private static Team sa2016() {
        ImmutableList.Builder<Player> builder = ImmutableList.builder();
        builder.add(new Player("S van Zyl", new BattingAttributes(70), new BowlingAttributes(50)));
        builder.add(new Player("D Elgar", new BattingAttributes(85), new BowlingAttributes(45)));
        builder.add(new Player("HM Amla", new BattingAttributes(95), new BowlingAttributes(10)));
        builder.add(new Player("AB de Villiers", new BattingAttributes(98), new BowlingAttributes(35)));
        builder.add(new Player("F du Plessis", new BattingAttributes(80), new BowlingAttributes(35)));
        builder.add(new Player("T Bavuma", new BattingAttributes(70), new BowlingAttributes(10)));
        builder.add(new Player("JP Duminy", new BattingAttributes(70), new BowlingAttributes(40)));
        builder.add(new Player("KJ Abbott", new BattingAttributes(40), new BowlingAttributes(10)));
        builder.add(new Player("DW Steyn", new BattingAttributes(35), new BowlingAttributes(95)));
        builder.add(new Player("DL Piedt", new BattingAttributes(10), new BowlingAttributes(75)));
        builder.add(new Player("M Morkel", new BattingAttributes(10), new BowlingAttributes(85)));

        return new Team(builder.build());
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
        InningsCalculator inningsCalculator = new InningsCalculator(overCalculator);
        return inningsCalculator.calculateNewInnings(bowlingTeam, battingTeam, new BasedOnPreviousSpellBowlerChooser(), (overs) -> {
            int total = overs.stream().mapToInt(o -> o.getBallResults().stream().mapToInt(BallResult::getRuns).sum()).sum();
            return (total >= 550 && overs.size() <=150) || total >=650;
        });
//        return inningsCalculator.calculateNewInnings(bowlingTeam, battingTeam, new BasedOnPreviousSpellBowlerChooser(), (overs) ->
//                overs.size() >= 50
//        );
    }

    private static Team generateTeam(String nameBase) {
        ImmutableList.Builder<Player> playersBuilder = ImmutableList.builder();

        for (int i = 1; i <= 11; i++) {
            int battingRating = Math.max(100 - (i * 10), 10);
            int bowlingRating = Math.min((i * 10), 90);
            playersBuilder.add(new Player(nameBase + i, new BattingAttributes(battingRating), new BowlingAttributes(bowlingRating)));
        }
        return new Team(playersBuilder.build());
    }

    private static void analyseInnings(Innings innings, Team battingTeam, Team bowlingTeam) {
        ImmutableList<Over> overs = innings.overs;
//        ImmutableList<Player> batters = overs.stream().flatMap(over -> over.getPlayerWhoFaced().stream()).distinct().collect(collectingAndThen(toList(), ImmutableList::copyOf));
        ImmutableList<Player> batters = battingTeam.getPlayers();
//        batters.forEach(System.out::println);
//        ImmutableList<Player> bowlers = overs.stream().map(Over::getBowler).distinct().collect(collectingAndThen(toList(), ImmutableList::copyOf));
        ImmutableList<Player> bowlers = bowlingTeam.getPlayers();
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
