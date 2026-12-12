package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A match played from a career has to lead back to it, or the user is left on a page whose only ways on are a new
 * friendly or the main menu.
 */
class EndMatchPageLinksTest {

    @Test
    void theEndOfAMatchLinksBackToTheCareer() throws IOException {
        String page = new ClassPathResource("templates/endMatch.mustache").getContentAsString(StandardCharsets.UTF_8);
        assertTrue(page.contains("{{#careerMatch}}"));
        assertTrue(page.contains("href=\"/career\""));
    }
}
