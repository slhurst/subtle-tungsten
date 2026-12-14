package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Career;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The market search the user last ran, which the browser keeps: saving the career after every search would push its
 * older saves out. It's kept with the career's id, so that a new career starts afresh.
 */
final class LastSearch {

    static final String COOKIE = "subtle-tungsten-market";
    private static final Duration LIFETIME = Duration.ofDays(365);
    // Only what a query string of ours holds, as it goes into a redirect
    private static final Pattern QUERY = Pattern.compile("[A-Za-z0-9=&_+%.*-]+");

    private LastSearch() {
    }

    static void remember(Career career, String query, HttpServletRequest request, HttpServletResponse response) {
        send(owner(career) + query, LIFETIME, request, response);
    }

    static void forget(HttpServletRequest request, HttpServletResponse response) {
        send("", Duration.ZERO, request, response);
    }

    /**
     * @return the query string of the last search of this career, if the browser has one
     */
    static Optional<String> recall(Career career, HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        String owner = owner(career);
        return Arrays.stream(cookies)
                .filter(c -> COOKIE.equals(c.getName()) && c.getValue().startsWith(owner))
                .map(c -> c.getValue().substring(owner.length()))
                .filter(query -> QUERY.matcher(query).matches())
                .findFirst();
    }

    private static String owner(Career career) {
        return (career.id() == null ? career.seed() : career.id()) + ":";
    }

    private static void send(String value, Duration lifetime, HttpServletRequest request,
                             HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(COOKIE, value)
                .path(request.getContextPath() + "/career/market")
                .maxAge(lifetime)
                .httpOnly(true)
                .sameSite("Lax")
                .secure(request.isSecure())
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
