package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How the pages come by the 3D stage ({@code docs/3d-moments.md}): every page can find three.js, and none fetches it
 * or the stage until there's a moment to play.
 */
class MomentsStagePagesTest {

    private static String read(String path) throws IOException {
        return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void everyPagesHeadSaysWhereThreeJsIs() throws IOException {
        String head = read("templates/partials/head.mustache");
        assertTrue(head.contains("<script type=\"importmap\">"
                + "{ \"imports\": { \"three\": \"/webjars/three/build/three.module.js\" } }</script>"));
    }

    @Test
    void theStageFindsThreeJsThroughTheImportMap() throws IOException {
        assertTrue(read("static/moments3d.js").contains("import * as THREE from \"three\";"));
    }

    @Test
    void theStagesPartsFindThreeJsThroughTheImportMapToo() throws IOException {
        // One that named three.js by its path would load a second copy of it, whose objects the stage's wouldn't know
        Resource[] parts = new PathMatchingResourcePatternResolver().getResources("classpath:static/moments3d/*.js");
        assertTrue(parts.length > 0);
        for (Resource part : parts) {
            String code = part.getContentAsString(StandardCharsets.UTF_8);
            assertFalse(code.contains("/webjars/three"), part.getFilename() + " finds three.js by its path");
        }
    }

    /**
     * The script's shape is the contract with the stage, and nothing compiles the two together: a cue, a camera, a
     * signal or a blow renamed here, or added and never drawn, would only be ignored there. So the stage has to name
     * every one. A stroke it doesn't name is played as a forward one, so those aren't asked for.
     */
    @Test
    void theStageNamesEverythingAScriptMayAskOfIt() throws IOException {
        StringBuilder stage = new StringBuilder(read("static/moments3d.js"));
        for (Resource part : new PathMatchingResourcePatternResolver()
                .getResources("classpath:static/moments3d/*.js")) {
            stage.append(part.getContentAsString(StandardCharsets.UTF_8));
        }
        List<Enum<?>> asked = new ArrayList<>();
        asked.addAll(List.of(MomentScript.CueKind.values()));
        asked.addAll(List.of(MomentScript.CameraKind.values()));
        asked.addAll(List.of(MomentScript.Signal.values()));
        asked.addAll(List.of(MomentScript.Blow.values()));
        for (Enum<?> one : asked) {
            assertTrue(Pattern.compile("\\b" + one.name() + "\\b").matcher(stage).find(),
                    "the stage never names the " + one.getDeclaringClass().getSimpleName() + " " + one.name());
        }
    }

    @Test
    void noPageLoadsTheStageOrThreeJsWithThePage() throws IOException {
        Resource[] pages = new PathMatchingResourcePatternResolver()
                .getResources("classpath:templates/**/*.mustache");
        assertTrue(pages.length > 0);
        for (Resource page : pages) {
            String html = page.getContentAsString(StandardCharsets.UTF_8);
            assertFalse(html.contains("src=\"/moments3d.js\""), page.getFilename() + " loads the stage");
            assertFalse(html.contains("src=\"/webjars/three"), page.getFilename() + " loads three.js");
        }
    }

    @Test
    void theInningsPageFetchesTheStageOnlyWhenAMomentIsPlayed() throws IOException {
        assertTrue(read("templates/innings.mustache").contains("<script src=\"/moments.js\" defer></script>"));
        String moments = read("static/moments.js");
        assertTrue(moments.contains("import(\"/moments3d.js\")"));
        assertFalse(moments.contains("import * as"), "a plain script can't import with the page");
    }

    @Test
    void thePageTellsTheServerWhichMomentsItPlays() throws IOException {
        // MatchStateController reads the header by this name
        assertTrue(read("static/app.js").contains("moments: moments.header()"));
        assertTrue(read("static/moments.js").contains("\"OFF\""));
    }

    @Test
    void theDevelopmentPageIsNotAmongTheStaticFiles() {
        assertFalse(new ClassPathResource("static/moments3dDemo.html").exists());
        assertFalse(new ClassPathResource("static/dev/moments.js").exists());
    }
}
