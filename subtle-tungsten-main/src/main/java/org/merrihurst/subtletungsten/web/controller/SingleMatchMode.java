package org.merrihurst.subtletungsten.web.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.server.ResponseStatusException;

/**
 * Whether single matches, picked from the international teams outside a career, are offered. The app is about careers,
 * so they're only offered under the {@value #PROFILE} profile, for trying the cricket out without a career. Without
 * it, the pages that start one aren't there, and the match pages are told so they can leave out the ways to them.
 * <p>
 * A match already started, in a career or before the profile was turned off, is still played on the same pages.
 */
@ControllerAdvice(assignableTypes = MainController.class)
public class SingleMatchMode {

    public static final String PROFILE = "singleMatch";

    private final boolean enabled;

    @Autowired
    public SingleMatchMode(Environment environment) {
        this(environment.matchesProfiles(PROFILE));
    }

    SingleMatchMode(boolean enabled) {
        this.enabled = enabled;
    }

    @ModelAttribute("singleMatch")
    public boolean enabled() {
        return enabled;
    }

    /**
     * @throws ResponseStatusException not found, if single matches aren't offered, as if the page didn't exist
     */
    void require() {
        if (!enabled) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Single matches are only offered with the " + PROFILE + " profile");
        }
    }
}
