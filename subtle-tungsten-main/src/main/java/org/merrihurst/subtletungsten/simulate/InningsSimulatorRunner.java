package org.merrihurst.subtletungsten.simulate;

import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.repository.PlayerRepository;
import org.merrihurst.subtletungsten.repository.TeamRepository;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import java.util.Arrays;
import java.util.concurrent.ExecutionException;

/**
 * Runs the batch innings simulator: the men's game, or with {@code --women} the women's.
 * <p>
 * It names the components it needs rather than scanning for them, so that it doesn't bring in the app's matches:
 * those would open, or create, the matches database, which the app may be using.
 */
@Configuration
@Import({InningsSimulator.class, TeamRepository.class, PlayerRepository.class})
@EnableAutoConfiguration
public class InningsSimulatorRunner {
    /** The static squads the women's report bowls and bats with, which {@code WomensCalibrationTest} plays too. */
    static final String BOWLING_SQUAD = "sa2016";
    static final String BATTING_SQUAD = "eng2016";

    public static void main(String[] args) throws ExecutionException, InterruptedException {
        ConfigurableApplicationContext context = SpringApplication.run(InningsSimulatorRunner.class, args);
        InningsSimulator bean = context.getBean(InningsSimulator.class);
        if (Arrays.asList(args).contains("--women")) {
            women(bean, context.getBean(TeamRepository.class));
            System.exit(0);
        }
        for (MatchType matchType : MatchType.values()) {
            output(bean.massAnalysis(1000, matchType));
            System.out.println("Now in detail, with every ball landed:");
            output(bean.detailedAnalysis(1000, matchType));
            System.out.println("Now whole matches, by each innings' place in its match:");
            System.out.println(bean.matchAnalysis(1000, matchType).format());
        }
        System.exit(0);
    }

    /**
     * The women's report, with {@link WomensSides} made from the default men's XIs, as the men's is played.
     */
    private static void women(InningsSimulator bean, TeamRepository teams)
            throws ExecutionException, InterruptedException {
        Team bowling = WomensSides.of(teams.getTeamByName(BOWLING_SQUAD));
        Team batting = WomensSides.of(teams.getTeamByName(BATTING_SQUAD));
        for (MatchType matchType : MatchType.values()) {
            output(bean.massAnalysis(1000, matchType, bowling, batting, Category.WOMEN));
            System.out.println("Now in detail, with every ball landed:");
            output(bean.detailedAnalysis(1000, matchType, bowling, batting, Category.WOMEN));
            System.out.println("Now whole matches, by each innings' place in its match:");
            System.out.println(bean.matchAnalysis(1000, matchType, bowling, batting, Category.WOMEN).format());
        }
    }

    private static void output(InningsSimulator.InningsSimulatorResultWrapper resultWrapper) {

        int[] runs = resultWrapper.runs();
        int[] overs = resultWrapper.overs();
        System.out.println("Average runs: " + Arrays.stream(runs).average().getAsDouble());
        System.out.println("Average overs: " + Arrays.stream(overs).average().getAsDouble());
        System.out.println("Max runs: " + Arrays.stream(runs).max().getAsInt());
        System.out.println("Max overs: " + Arrays.stream(overs).max().getAsInt());
        System.out.println("Min runs: " + Arrays.stream(runs).min().getAsInt());
        System.out.println("Min overs: " + Arrays.stream(overs).min().getAsInt());

        System.out.println("Seed for max: " + resultWrapper.seedForMax());
        System.out.println("Seed for min: " + resultWrapper.seedForMin());
        System.out.println();
        System.out.println(resultWrapper.report().format());
    }
}
