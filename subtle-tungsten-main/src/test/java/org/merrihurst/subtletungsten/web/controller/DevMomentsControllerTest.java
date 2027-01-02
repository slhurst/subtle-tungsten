package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Judgement;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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

    @Test
    void theDirectorScriptsAMadeUpBallOfEachOfItsKinds() {
        DevMomentsController controller = new DevMomentsController();
        assertEquals(35, DevMomentBalls.names().size());
        for (String kind : DevMomentBalls.names()) {
            for (String bowler : List.of("FAST", "medium", "spin", "wrist")) {
                for (String side : List.of("right", "left")) {
                    String category = side.equals("left") ? "women" : "MEN";
                    ResponseEntity<MomentScript> script = controller.directed(kind, side, side, bowler, category,
                            "Bowler");
                    assertEquals(HttpStatus.OK, script.getStatusCode(), kind);
                    assertNotNull(script.getBody());
                    assertEquals(side.equals("left"), script.getBody().cast().strikerLeftHanded());
                    assertEquals(side.equals("left"), script.getBody().cast().bowlerLeftArm());
                    assertEquals(bowler.equals("wrist") ? "SPIN" : bowler.toUpperCase(Locale.ROOT),
                            script.getBody().cast().bowlerPace().name());
                    assertEquals(category.toUpperCase(Locale.ROOT), script.getBody().cast().category().name());
                }
            }
        }
        assertEquals(HttpStatus.NOT_FOUND,
                controller.directed("googly", "right", "right", "FAST", "MEN", "Bowler").getStatusCode());
    }

    @Test
    void eachMadeUpCatchIsTakenByWhoItsNameSays() {
        for (Map.Entry<String, String> catcher : Map.of("caughtSlip", "SECOND_SLIP", "caughtBehind", "keeper",
                "caughtDeep", "DEEP_MIDWICKET").entrySet()) {
            MomentScript script = new DevMomentsController().directed(catcher.getKey(), "right", "right", "FAST",
                    "MEN", "Bowler").getBody();
            assertNotNull(script);
            assertEquals(catcher.getValue(), script.cues().stream()
                    .filter(cue -> cue.kind() == MomentScript.CueKind.CATCH).findFirst().orElseThrow().actor());
        }
    }

    @Test
    void eachMadeUpReviewIsTrackedAsItsNameSays() {
        for (String bowler : List.of("FAST", "MEDIUM", "SPIN", "WRIST")) {
            for (String hand : List.of("right", "left")) {
                assertEquals(List.of(Judgement.OUTSIDE_OFF, Judgement.IN_LINE, Judgement.HITTING),
                        judged("reviewOut", hand, bowler));
                assertEquals(List.of(Judgement.IN_LINE, Judgement.IN_LINE, Judgement.HITTING),
                        judged("reviewOverturned", hand, bowler));
                assertEquals(Judgement.OUTSIDE_LEG, judged("reviewLeg", hand, bowler).getFirst());
                assertEquals(Judgement.OUTSIDE_OFF, judged("reviewOff", hand, bowler).get(1));
                assertEquals(List.of(Judgement.IN_LINE, Judgement.IN_LINE, Judgement.MISSING),
                        judged("reviewMissing", hand, bowler));
                assertTrue(tracked("reviewCall", hand, bowler).umpiresCall());
                assertNull(tracked("reviewCatch", hand, bowler), "a catch isn't tracked");
            }
        }
    }

    private static List<Judgement> judged(String kind, String hand, String bowler) {
        MomentScript.Tracking tracking = tracked(kind, hand, bowler);
        assertNotNull(tracking, kind);
        return List.of(tracking.pitching(), tracking.impact(), tracking.wickets());
    }

    private static MomentScript.Tracking tracked(String kind, String hand, String bowler) {
        MomentScript script = new DevMomentsController().directed(kind, hand, "right", bowler, "MEN", "Bowler")
                .getBody();
        assertNotNull(script, kind);
        return script.tracking();
    }

    @Test
    void theDirectorScriptsASeasonsMomentOfEachKind() {
        DevMomentsController controller = new DevMomentsController();
        for (String kind : List.of("league", "CUP", "Promotion")) {
            MomentScript day = controller.season(kind, 1987).getBody();
            MomentScript evening = controller.season(kind, 1988).getBody();
            assertNotNull(day, kind);
            assertNotNull(evening, kind);
            assertEquals(11, day.tracks().size());
            assertEquals(!kind.equals("Promotion"),
                    day.cues().stream().anyMatch(cue -> cue.kind() == MomentScript.CueKind.TROPHY));
            assertEquals(MomentScript.Light.DAY, day.ground().light());
            assertEquals(MomentScript.Floodlights.OFF, day.ground().floodlights());
            assertEquals(MomentScript.Light.EVENING, evening.ground().light());
            assertEquals(MomentScript.Floodlights.ON, evening.ground().floodlights());
        }
        assertEquals(HttpStatus.NOT_FOUND, controller.season("relegation", 1987).getStatusCode());
    }

    @Test
    void aMadeUpRunOutIsADirectHitOnlyWhenItsAskedToBe() {
        DevMomentsController controller = new DevMomentsController();
        assertEquals("bowler", stumps(controller.directed("runOut", "right", "right", "FAST", "MEN", "Bowler")).actor());
        assertNull(stumps(controller.directed("runOutDirect", "right", "right", "FAST", "MEN", "Bowler")).actor());
        assertEquals("keeper", stumps(controller.directed("runOutSecond", "right", "right", "FAST", "MEN", "Bowler")).actor());
        assertEquals("bowler", stumps(controller.directed("runOutThird", "right", "right", "FAST", "MEN", "Bowler")).actor());
        MomentScript fifty = controller.directed("fifty", "right", "right", "FAST", "MEN", "Bowler").getBody();
        assertNotNull(fifty);
        assertEquals(MomentScript.CameraKind.CELEBRATION, fifty.shots().getLast().kind());
    }

    private static MomentScript.Cue stumps(ResponseEntity<MomentScript> script) {
        assertNotNull(script.getBody());
        return script.getBody().cues().stream().filter(cue -> cue.kind() == MomentScript.CueKind.STUMPS).findFirst()
                .orElseThrow();
    }

    @Test
    void aMadeUpWomensBallIsBowledAtAWomansSpeedInsideHerRope() {
        DevMomentsController controller = new DevMomentsController();
        MomentScript mens = controller.directed("runOut", "right", "right", "FAST", "MEN", "Bowler").getBody();
        MomentScript womens = controller.directed("runOut", "right", "right", "FAST", "WOMEN", "Bowler").getBody();
        assertNotNull(mens);
        assertNotNull(womens);

        assertEquals(MomentScript.MomentCast.WOMENS_BALL_RADIUS_M, womens.cast().ballRadiusM());
        assertEquals(MomentScript.MomentCast.MENS_BALL_RADIUS_M, mens.cast().ballRadiusM());
        assertEquals(mens.ground().boundaryM() - 8, womens.ground().boundaryM());
    }
}
