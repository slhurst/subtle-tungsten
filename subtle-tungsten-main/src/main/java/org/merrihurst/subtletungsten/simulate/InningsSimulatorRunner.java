package org.merrihurst.subtletungsten.simulate;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;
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
        context.getBean(InningsSimulator.class).massAnalysis(100000);
    }
}
