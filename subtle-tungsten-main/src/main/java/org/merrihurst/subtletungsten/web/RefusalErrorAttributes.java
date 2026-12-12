package org.merrihurst.subtletungsten.web;

import org.springframework.boot.web.error.ErrorAttributeOptions;
import org.springframework.boot.webmvc.error.DefaultErrorAttributes;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/**
 * Adds the reason to the error page when the app refused a request on purpose, e.g. {@code No team 99}. Those reasons
 * are written for the user. Any other exception's message could give away internals, so it stays hidden, as Spring
 * Boot hides every message by default.
 */
@Component
public class RefusalErrorAttributes extends DefaultErrorAttributes {

    @Override
    public Map<String, Object> getErrorAttributes(WebRequest request, ErrorAttributeOptions options) {
        Map<String, Object> attributes = super.getErrorAttributes(request, options);
        if (getError(request) instanceof ResponseStatusException refusal && refusal.getReason() != null) {
            attributes.put("reason", refusal.getReason());
        }
        // A refused career action leaves the user on a page of its own, so it leads back to the career
        if (attributes.get("path") instanceof String path && (path.equals("/career") || path.startsWith("/career/"))) {
            attributes.put("career", true);
        }
        return attributes;
    }
}
