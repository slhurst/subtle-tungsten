package org.merrihurst.subtletungsten.simulate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.persistence.MatchStore;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;

class InningsSimulatorRunnerTest {

    @Test
    void simulatesWithoutTouchingTheMatchesDatabase(@TempDir Path directory)
            throws ExecutionException, InterruptedException {
        Path database = directory.resolve("not-created/matches.db");

        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(InningsSimulatorRunner.class)
                .web(WebApplicationType.NONE)
                .run("--subtletungsten.matches-db=" + database)) {
            assertEquals(1, context.getBean(InningsSimulator.class).massAnalysis(1, MatchType.TWENTY_OVER).runs().length);
            assertEquals(0, context.getBeanNamesForType(MatchStore.class).length);
        }
        assertFalse(Files.exists(database.getParent()));
    }
}
