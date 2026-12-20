package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Brand;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Crowd;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Floodlights;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Kit;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Light;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentGround;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Sky;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.StandState;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.engine.moment.SeasonDirector;
import org.merrihurst.subtletungsten.engine.moment.SeasonScene;
import org.merrihurst.subtletungsten.engine.moment.Stands;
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

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The page that plays made-up key moments on the 3D stage, which is how its drawing is checked by eye
 * ({@code docs/3d-moments.md}). It is for whoever is working on the stage, so it and its script are only served under
 * the {@code dev} profile: the script is kept out of the static resources, which are served whatever the profile.
 */
@Controller
@Profile("dev")
public class DevMomentsController {

    /** The made-up club's shirt sponsor, who has some of the boards too. */
    private static final Brand SPONSOR = new Brand("Quillgate Brewery", "#1d1d1b", "#e5b13a");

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
     * @param bowler   the bowler's pace: {@code SPIN}, {@code WRIST}, {@code MEDIUM} or anything else for fast
     * @param category {@code WOMEN} for a women's ball, in any case, and anything else for a men's
     * @param name     the bowler's name, which their action follows from
     */
    @GetMapping("/dev/moments/script/{kind}")
    public ResponseEntity<MomentScript> directed(@PathVariable String kind,
                                                 @RequestParam(defaultValue = "right") String hand,
                                                 @RequestParam(defaultValue = "right") String arm,
                                                 @RequestParam(defaultValue = "FAST") String bowler,
                                                 @RequestParam(defaultValue = "MEN") String category,
                                                 @RequestParam(defaultValue = "Bowler") String name) {
        BowlingStyle style = switch (bowler.toUpperCase(Locale.ROOT)) {
            case "SPIN" -> BowlingStyle.FINGER_SPIN;
            case "WRIST" -> BowlingStyle.WRIST_SPIN;
            case "MEDIUM" -> BowlingStyle.MEDIUM;
            default -> BowlingStyle.FAST;
        };
        return DevMomentBalls.script(kind, "left".equals(hand) ? BattingHand.LEFT : BattingHand.RIGHT,
                        "left".equals(arm) ? BowlingArm.LEFT : BowlingArm.RIGHT, style,
                        "women".equalsIgnoreCase(category) ? Category.WOMEN : Category.MEN, name)
                .map(script -> ResponseEntity.ok().cacheControl(CacheControl.noCache()).body(script))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * The director's script of a season's moment, at a made-up ground with one stand much bigger than the rest, so
     * that it can be seen that the side celebrates in front of it.
     *
     * @param kind a {@link SeasonScene.Kind}'s name in any case, e.g. {@code league}
     * @param seed what its variety comes from. An even one is celebrated in the evening
     */
    @GetMapping("/dev/moments/season/{kind}")
    public ResponseEntity<MomentScript> season(@PathVariable String kind,
                                               @RequestParam(defaultValue = "1987") int seed) {
        Optional<SeasonScene.Kind> asked = List.of(SeasonScene.Kind.values()).stream()
                .filter(one -> one.name().equalsIgnoreCase(kind)).findFirst();
        int rope = 66;
        // As a career's are: some of them in the evening, under the lights
        boolean evening = seed % 2 == 0;
        MomentGround ground = new MomentGround(rope, Stands.around(rope, List.of(
                new Stands.Sized("Pavilion End", 2_400, StandState.OPEN, 1),
                new Stands.Sized("Grand Stand", 9_000, StandState.OPEN, 1),
                new Stands.Sized("Railway Stand", 3_200, StandState.OPEN, 1),
                new Stands.Sized("Family Stand", 1_800, StandState.OPEN, 1))),
                evening ? Floodlights.ON : Floodlights.OFF, new Crowd("#7b1e3a", "#e8c15a", 1), Sky.CLEAR,
                evening ? Light.EVENING : Light.DAY, List.of(SPONSOR, new Brand("Copperwick Freight", "#2e5e8c",
                "#f2c400")));
        return asked.map(one -> SeasonDirector.script(
                        new SeasonScene(one, seed, ground, new Kit("#7b1e3a", "#7b1e3a", "#e8c15a", SPONSOR))))
                .map(script -> ResponseEntity.ok().cacheControl(CacheControl.noCache()).body(script))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
