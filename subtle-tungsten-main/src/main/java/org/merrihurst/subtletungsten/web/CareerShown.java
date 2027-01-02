package org.merrihurst.subtletungsten.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.career.store.CareerStore.StoredCareer;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.service.CareerService;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;
import java.util.Set;

/**
 * Keeps a page of one career from acting on another. A browser has one career open at a time and its pages' addresses
 * don't say which, so a tab left open may be showing a career that another tab has since left.
 * <ul>
 * <li>Every form of a career's page sends the career's id ({@code partials/careerField}), which this passes on for the
 * repository to check once it holds the client's lock ({@link CareerRepository#SHOWN}).</li>
 * <li>A match being played for a career that isn't open is only shown once it is, as its pages take their links back,
 * ground and records from the career that's open. Until then its address leads to the list of careers, which says
 * whose match it is.</li>
 * </ul>
 */
@Component
public class CareerShown extends OncePerRequestFilter {

    /**
     * What a form, or a link that reads a career out, calls the career its page is of.
     */
    private static final String CAREER = "career";

    /**
     * The forms that are about the client's careers and not the one that's open.
     */
    private static final Set<String> ABOUT_NO_CAREER =
            Set.of("/career/new", "/career/upload", "/career/open", "/career/delete");

    private static final Set<String> MATCH_PAGES = Set.of("/match", "/afterInnings");

    private final ClientSession clientSession;
    private final CareerService careers;

    public CareerShown(ClientSession clientSession, CareerService careers) {
        this.clientSession = clientSession;
        this.careers = careers;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        boolean looking = HttpMethod.GET.matches(request.getMethod()) || HttpMethod.HEAD.matches(request.getMethod());
        if (looking && MATCH_PAGES.contains(path)) {
            Optional<StoredCareer> other = playedElsewhere(request);
            if (other.isPresent()) {
                response.sendRedirect(request.getContextPath() + "/career/menu?match="
                        + Long.parseLong(request.getParameter("matchId")));
                return;
            }
        }
        if (!path.startsWith("/career/") || ABOUT_NO_CAREER.contains(path)) {
            chain.doFilter(request, response);
            return;
        }
        String shown = request.getParameter(CAREER);
        if (shown == null && looking) {
            // Looking at a page is harmless, as it shows the career that's open and says which it is
            chain.doFilter(request, response);
            return;
        }
        showing(shown == null ? "" : shown, request, response, chain);
    }

    private static void showing(String career, HttpServletRequest request, HttpServletResponse response,
                                FilterChain chain) throws ServletException, IOException {
        try {
            ScopedValue.where(CareerRepository.SHOWN, career).call(() -> {
                chain.doFilter(request, response);
                return null;
            });
        } catch (ServletException | IOException | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new ServletException(e);
        }
    }

    private Optional<StoredCareer> playedElsewhere(HttpServletRequest request) {
        String matchId = request.getParameter("matchId");
        // Anything else is left for the page to refuse
        if (matchId == null || !matchId.matches("\\d{1,18}")) {
            return Optional.empty();
        }
        return clientSession.cookieClientId(request)
                .flatMap(client -> careers.playsElsewhere(client, Long.parseLong(matchId)));
    }
}
