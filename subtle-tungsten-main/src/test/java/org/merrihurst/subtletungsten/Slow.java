package org.merrihurst.subtletungsten;

import org.junit.jupiter.api.Tag;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a test that plays enough cricket to take more than a few seconds, such as a calibration against real figures,
 * so that {@code -Pfast} can leave it out of a quick build. CI and a plain {@code verify} still run it.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Tag("slow")
public @interface Slow {
}
