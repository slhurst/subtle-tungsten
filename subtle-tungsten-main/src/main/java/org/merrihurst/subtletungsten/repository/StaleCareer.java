package org.merrihurst.subtletungsten.repository;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Thrown when a page is used that was showing a career other than the client's current one, e.g. in a tab left open
 * while another tab opened a different career. Any request about the career can meet it, so it says for itself how the
 * error page answers, rather than every controller having to.
 */
public final class StaleCareer extends ResponseStatusException {
    public StaleCareer() {
        super(HttpStatus.CONFLICT, "That page was of another of your careers than the one you have open now, so"
                + " nothing was done. Open that career again to carry on with it");
    }
}
