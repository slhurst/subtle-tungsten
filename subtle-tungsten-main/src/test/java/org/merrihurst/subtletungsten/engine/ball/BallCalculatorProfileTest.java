package org.merrihurst.subtletungsten.engine.ball;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.NoUniqueBeanDefinitionException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

    @Test
    void wicketOnlyUnderItsProfile() {
        runner.withPropertyValues("spring.profiles.active=wicketOnly")
                .run(context -> assertThat(context).getBean(BallCalculator.class)
                        .isInstanceOf(WicketOnlyBallCalculator.class));
    }

    @Test
    void wicketLikelyUnderItsProfile() {
        runner.withPropertyValues("spring.profiles.active=wicketLikely")
                .run(context -> assertThat(context).getBean(BallCalculator.class)
                        .isInstanceOf(WicketLikelyBallCalculator.class));
    }

    @Test
    void choosingTwoCalculatorsMakesTheBeanAmbiguous() {
        runner.withPropertyValues("spring.profiles.active=wicketOnly,probabilityBased")
                .run(context -> assertThatThrownBy(() -> context.getBean(BallCalculator.class))
                        .isInstanceOf(NoUniqueBeanDefinitionException.class));
    }
}
