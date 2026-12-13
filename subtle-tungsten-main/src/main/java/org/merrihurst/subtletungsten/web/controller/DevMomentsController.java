package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import java.util.Locale;

/**
 * The page that plays made-up key moments on the 3D stage, which is how its drawing is checked by eye
 * ({@code docs/3d-moments.md}). It is for whoever is working on the stage, so it and its script are only served under
 * the {@code dev} profile: the script is kept out of the static resources, which are served whatever the profile.
 */
@Controller
@Profile("dev")
public class DevMomentsController {

    @GetMapping("/dev/moments")
    public ModelAndView page() {
        return new ModelAndView("devMoments");
    }

    @GetMapping("/dev/moments.js")
    public ResponseEntity<Resource> script() {
        // It's being worked on whenever it's being looked at, so the browser asks for it afresh each time
        return ResponseEntity.ok().cacheControl(CacheControl.noCache())
                .contentType(MediaType.parseMediaType("text/javascript"))
                .body(new ClassPathResource("dev/moments.js"));
    }

    /**
     * The director's own script of a made-up ball, for the kinds the page doesn't write out by hand.
     *
     * @param kind   one of {@link DevMomentBalls}' kinds, e.g. {@code runOut}
     * @param hand   {@code left} for a left-handed striker
     * @param arm    {@code left} for a left-arm bowler
     * @param bowler the bowler's pace: {@code SPIN}, {@code MEDIUM} or anything else for fast
     */
    @GetMapping("/dev/moments/script/{kind}")
    public ResponseEntity<MomentScript> directed(@PathVariable String kind,
                                                 @RequestParam(defaultValue = "right") String hand,
                                                 @RequestParam(defaultValue = "right") String arm,
                                                 @RequestParam(defaultValue = "FAST") String bowler) {
        BowlingStyle style = switch (bowler.toUpperCase(Locale.ROOT)) {
            case "SPIN" -> BowlingStyle.FINGER_SPIN;
            case "MEDIUM" -> BowlingStyle.MEDIUM;
            default -> BowlingStyle.FAST;
        };
        return DevMomentBalls.script(kind, "left".equals(hand) ? BattingHand.LEFT : BattingHand.RIGHT,
                        "left".equals(arm) ? BowlingArm.LEFT : BowlingArm.RIGHT, style)
                .map(script -> ResponseEntity.ok().cacheControl(CacheControl.noCache()).body(script))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
