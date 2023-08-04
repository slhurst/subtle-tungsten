package org.merrihurst.subtletungsten.simulate;

import org.merrihurst.subtletungsten.model.MatchType;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutionException;

@Configuration
@ComponentScan(basePackages = "org.merrihurst")
@EnableAutoConfiguration
public class InningsSimulatorRunner {
    public static void main(String[] args) throws ExecutionException, InterruptedException {
        ConfigurableApplicationContext context = SpringApplication.run(InningsSimulatorRunner.class, args);
        InningsSimulator bean = context.getBean(InningsSimulator.class);
        bean.massAnalysis(100000, MatchType.TEST);
        bean.massAnalysis(100000, MatchType.FIFTY_OVER);
        bean.massAnalysis(100000, MatchType.TWENTY_OVER);
        System.exit(0);
    }
}
