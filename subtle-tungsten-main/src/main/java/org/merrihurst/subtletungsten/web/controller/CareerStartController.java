package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.security.SecureRandom;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;

/**
 * The page that starts a career: a name, a club (or none, to start as an unknown with a National League club) and a
 * seed. Starting one replaces any career the browser has, but only once the user has confirmed that.
 */
@Controller
public class CareerStartController {

    static final int LONGEST_NAME = 40;
    private static final SecureRandom SEEDS = new SecureRandom();

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;

    public CareerStartController(ClientSession clientSession, CareerService careers, ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
    }

    /**
     * A club to pick, in the division it starts in.
     */
    public record ClubOption(int id, String name, String division) {
    }

    @GetMapping("/career/new")
    public ModelAndView form(HttpServletRequest request, HttpServletResponse response, Map<String, Object> model) {
        UUID clientId = clientSession.clientId(request, response);
        List<ClubOption> options = clubs.clubs().stream()
                .sorted(Comparator.comparing(Club::name))
                .map(c -> new ClubOption(c.id(), c.name(), clubs.startingDivisions().get(c.id()).label()))
                .toList();
        model.put("clubs", options);
        model.put("seed", SEEDS.nextInt(1_000_000));
        model.put("hasCareer", careers.career(clientId).isPresent());
        return CareerPages.page("careerNew", model);
    }

    /**
     * Founds the career, which takes a few seconds, then sends the browser to its hub.
     */
    @PostMapping("/career/new")
    public ModelAndView start(@RequestParam("name") String name,
                              @RequestParam(name = "club", defaultValue = "unknown") String club,
                              @RequestParam(name = "seed", defaultValue = "1") long seed,
                              @RequestParam(name = "replace", defaultValue = "no") String replace,
                              HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        String manager = name.strip();
        if (manager.isEmpty() || manager.length() > LONGEST_NAME) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Give a name of 1 to " + LONGEST_NAME + " characters");
        }
        OptionalInt chosen = chosen(club);
        if (careers.career(clientId).isPresent() && !"yes".equals(replace)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You already have a career; confirm that starting another replaces it");
        }
        try {
            careers.start(clientId, manager, chosen, seed);
        } catch (CareerService.Busy e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage(), e);
        }
        return new ModelAndView("redirect:/career");
    }

    private OptionalInt chosen(String club) {
        if ("unknown".equals(club)) {
            return OptionalInt.empty();
        }
        try {
            int id = Integer.parseInt(club);
            clubs.club(id);
            return OptionalInt.of(id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No club " + club);
        }
    }
}
