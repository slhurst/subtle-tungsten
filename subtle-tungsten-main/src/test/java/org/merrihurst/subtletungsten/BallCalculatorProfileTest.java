package org.merrihurst.subtletungsten;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class BallCalculatorProfileTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(AttributeBasedBallCalculator.class, ProbabilityBasedBallCalculator.class,
                    WicketOnlyBallCalculator.class, WicketLikelyBallCalculator.class);

    @Test
    void attributeBasedByDefault() {
        runner.run(context -> assertThat(context).getBean(BallCalculator.class)
                .isInstanceOf(AttributeBasedBallCalculator.class));
    }

    @Test
    void probabilityBasedUnderItsProfile() {
        runner.withPropertyValues("spring.profiles.active=probabilityBased")
                .run(context -> assertThat(context).getBean(BallCalculator.class)
                        .isInstanceOf(ProbabilityBasedBallCalculator.class));
    }
}
