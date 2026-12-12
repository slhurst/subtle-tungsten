package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A wide table on a phone has to scroll within its card, not push the page sideways.
 */
class CareerTablesScrollTest {

    @Test
    void everyTableInTheCareerPagesScrollsOnItsOwn() throws IOException {
        var pages = new PathMatchingResourcePatternResolver().getResources("classpath:templates/career*.mustache");
        for (var page : pages) {
            String html = page.getContentAsString(StandardCharsets.UTF_8);
            assertEquals(html.split("<table", -1).length, html.split("table-responsive", -1).length,
                    page.getFilename() + " has a table outside a table-responsive wrapper");
        }
    }
}
