package org.merrihurst.subtletungsten.web.controller;

import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.ModelAndView;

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
}
