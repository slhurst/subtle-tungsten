package org.merrihurst.subtletungsten.web.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * How a page answers what the career's rules refuse. Their exceptions' messages are written for the user, so the
 * refusal passes them on as its reason, which the error page shows ({@code RefusalErrorAttributes}).
 */
final class Refusals {

    private Refusals() {
    }

    /**
     * @return a 409 for a change the rules won't make as things stand, giving their reason
     */
    static ResponseStatusException conflict(RuntimeException refused) {
        return new ResponseStatusException(HttpStatus.CONFLICT, refused.getMessage());
    }

    /**
     * @return a 404 for something the rules can't find, giving their reason
     */
    static ResponseStatusException notFound(RuntimeException refused) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, refused.getMessage());
    }
}
