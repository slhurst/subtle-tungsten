package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DevMomentsControllerTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(DevMomentsController.class);

    @Test
    void thePageIsAbsentByDefault() {
        runner.run(context -> assertFalse(context.containsBean("devMomentsController")));
    }

    @Test
    void thePageIsThereUnderTheDevProfile() {
        runner.withPropertyValues("spring.profiles.active=dev")
                .run(context -> assertTrue(context.containsBean("devMomentsController")));
    }

    @Test
    void thePageIsShownByItsTemplate() {
        assertEquals("devMoments", new DevMomentsController().page().getViewName());
    }

    @Test
    void theScriptIsServedAsJavaScriptFromOutsideTheStaticFiles() throws IOException {
        ResponseEntity<Resource> script = new DevMomentsController().script();
        assertEquals(MediaType.parseMediaType("text/javascript"), script.getHeaders().getContentType());
        assertEquals("no-cache", script.getHeaders().getCacheControl());
        Resource body = script.getBody();
        assertNotNull(body);
        // It loads the stage the way the match page will: only when there's a moment to play
        assertTrue(body.getContentAsString(StandardCharsets.UTF_8).contains("import(\"/moments3d.js\")"));
    }
}
