package org.merrihurst.subtletungsten.simulate;

import org.merrihurst.subtletungsten.model.MatchType;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

import java.util.Arrays;
import java.util.concurrent.ExecutionException;

@Configuration
@ComponentScan(basePackages = "org.merrihurst")
@EnableAutoConfiguration
public class InningsSimulatorRunner {
    public static void main(String[] args) throws ExecutionException, InterruptedException {
        ConfigurableApplicationContext context = SpringApplication.run(InningsSimulatorRunner.class, args);
        InningsSimulator bean = context.getBean(InningsSimulator.class);
        output(bean.massAnalysis(1000, MatchType.TEST));
        output(bean.massAnalysis(1000, MatchType.FIFTY_OVER));
        output(bean.massAnalysis(1000, MatchType.TWENTY_OVER));
        System.exit(0);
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
