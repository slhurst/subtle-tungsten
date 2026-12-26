package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.merrihurst.subtletungsten.engine.ball.BallCalculator;
import org.merrihurst.subtletungsten.engine.ball.NativeBallCalculator;
import org.merrihurst.subtletungsten.engine.chance.NativeWinSimulator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The app plays matches end to end, as {@link MatchFlowIntegrationTest} drives them, with every ball decided by the
 * Rust port's calculator and the win chances worked out by its engine. The port's library has to have been built ({@code cargo build --release} in
 * {@code subtle-tungsten-native}), and the whole class is skipped where it hasn't.
 */
@EnabledIf("built")
class NativeMatchFlowIntegrationTest extends MatchFlowIntegrationTest {

    private static final Path LIBRARY = Path.of("..", "subtle-tungsten-native", "target", "release",
            System.mapLibraryName("subtle_tungsten_native"));

    static boolean built() {
        return Files.isRegularFile(LIBRARY);
    }

    @DynamicPropertySource
    static void nativeLibrary(DynamicPropertyRegistry registry) {
        registry.add("subtletungsten.native-library", LIBRARY::toString);
    }

    @Autowired
    BallCalculator ballCalculator;

    @Autowired
    Optional<NativeWinSimulator> winSimulator;

    @Test
    void theAppIsGivenTheNativeCalculator() {
        assertInstanceOf(NativeBallCalculator.class, ballCalculator);
    }

    @Test
    void theAppIsGivenTheNativeWinChances() {
        assertTrue(winSimulator.isPresent());
    }
}
