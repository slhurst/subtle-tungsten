package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.model.Difficulty;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.subtletungsten.league.career.Beginning;
import org.merrihurst.subtletungsten.league.career.Beginnings;
import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CareerService;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.WomensSeason;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;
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
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

/**
 * The page that starts a career: a name, a club (or none, to start as an unknown with a National League club) and a
 * seed. Starting one replaces any career the browser has, but only once the user has confirmed that. The main menu
 * leads to the choice between carrying on with that career and starting another, rather than straight into it.
 */
@Controller
public class CareerStartController {

    static final int LONGEST_NAME = 40;
    private static final SecureRandom SEEDS = new SecureRandom();

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;
    private final Beginnings beginnings;

    public CareerStartController(ClientSession clientSession, CareerService careers, ClubRepository clubs,
                                 Beginnings beginnings) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
        this.beginnings = beginnings;
    }

    /**
     * A club to pick, in the division it starts in.
     *
     * @param about what kind of club it is and where it plays, which the form shows when it's chosen
     */
    public record ClubOption(int id, String name, String division, String about) {
    }

    /**
     * The form, for a seed whose history decides which division each club starts in.
     *
     * @param hasCareer whether starting one would replace a career the client already has
     * @param outdated  whether the client's career was saved by an older version of the app, which can't carry it on
     */
    record StartPage(List<ClubOption> clubs, List<ClubOption> womensSides, long seed, boolean hasCareer,
                     boolean outdated) {
    }

    /**
     * The choice between the client's career and a new one.
     *
     * @param club the user's club, or {@code null} if they're without one
     */
    record ChoicePage(String manager, String club, String when) {
    }

    /**
     * Offers carrying on with the career or starting another, so that the main menu's way into careers doesn't
     * leave a user who wants a new one only the career's own pages. Without a career there's nothing to choose
     * between, so it's the start page.
     */
    @GetMapping("/career/menu")
    public ModelAndView choice(HttpServletRequest request, HttpServletResponse response) {
        Optional<Career> found = careers.career(clientSession.clientId(request, response));
        if (found.isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = found.get();
        String club = career.userClub().isPresent()
                ? new Clubs(clubs, career).club(career.userClub().getAsInt()).name() : null;
        return PageModel.view("careerMenu", new ChoicePage(career.userName(), club, CareerPages.when(career)));
    }

    @GetMapping("/career/new")
    public ModelAndView form(@RequestParam(name = "seed", required = false) Long requested,
                             HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        long seed = requested == null ? SEEDS.nextInt(1_000_000) : requested;
        // The division a club starts the career in is where the seed's history leaves it, not where the static data
        // has it before that history is played
        Beginning beginning = beginnings.begin(clubs.clubs(), seed);
        Map<Integer, Division> starting = beginning.divisions();
        List<ClubOption> options = clubs.clubs().stream()
                .sorted(Comparator.comparing(Club::name))
                .map(c -> new ClubOption(c.id(), c.name(), starting.get(c.id()).label(), about(c)))
                .toList();
        // Likewise the women's sides, where the Women's League's history leaves them
        Map<Integer, Division> women = WomensSeason.startingSides(clubs, seed, beginning.firstSeason());
        List<ClubOption> womensSides = women.entrySet().stream()
                .map(e -> {
                    Club club = clubs.club(ClubIds.clubOf(e.getKey()));
                    return new ClubOption(e.getKey(), club.name() + " Women", e.getValue().label(), about(club));
                })
                .sorted(Comparator.comparing(ClubOption::name))
                .toList();
        return PageModel.view("careerNew", new StartPage(options, womensSides, seed,
                careers.career(clientId).isPresent(), careers.outdated(clientId)));
    }

    /**
     * @return what a first-time player might want to know of a club before choosing it, in a line
     */
    String about(Club club) {
        Ground ground = clubs.ground(club.id());
        String kind = switch (club.kind()) {
            case COUNTY -> "A first-class county";
            case CITY -> "A city club";
            case TOWN -> "A town club, with only a women's side";
            case AMATEUR -> "An amateur club";
        };
        String said = kind + " in the " + club.region().name().toLowerCase(Locale.UK) + ", founded in "
                + club.founded() + ", drawing on " + thousands(club.population()) + " people.";
        // Every club in the static data has a ground, but the sentence doesn't depend on it
        return ground == null ? said
                : said + " It plays at " + ground.name() + ", which holds " + thousands(ground.capacity()) + ".";
    }

    private static String thousands(long n) {
        return String.format(Locale.UK, "%,d", n);
    }

    /**
     * Founds the career, which takes a few seconds, then sends the browser to its hub.
     */
    @PostMapping("/career/new")
    public ModelAndView start(@RequestParam("name") String name,
                              @RequestParam(name = "club", defaultValue = "unknown") String club,
                              @RequestParam(name = "seed", defaultValue = "1") long seed,
                              @RequestParam(name = "replace", defaultValue = "no") String replace,
                              @RequestParam(name = "difficulty", defaultValue = "NORMAL") Difficulty difficulty,
                              HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        String manager = name.strip();
        if (manager.isEmpty() || manager.length() > LONGEST_NAME) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Give a name of 1 to " + LONGEST_NAME + " characters");
        }
        OptionalInt chosen = chosen(club);
        try {
            careers.start(clientId, manager, chosen, seed, "yes".equals(replace), difficulty);
        } catch (CareerService.CareerExists e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage(), e);
        } catch (CareerService.Busy e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage(), e);
        }
        return new ModelAndView(CareerNotices.Done.STARTED.redirect("/career"));
    }

    private OptionalInt chosen(String club) {
        if ("unknown".equals(club)) {
            return OptionalInt.empty();
        }
        try {
            int id = Integer.parseInt(club);
            if (ClubIds.categoryOf(id) == Category.WOMEN) {
                // Only a side in the women's pyramid can be managed
                clubs.sides(Category.WOMEN).stream().filter(s -> s.startingDivision() != null
                        && ClubIds.sideOf(s.clubId(), Category.WOMEN) == id).findFirst().orElseThrow(
                                () -> new IllegalArgumentException("No side " + id));
            } else {
                clubs.club(id);
            }
            return OptionalInt.of(id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No club " + club);
        }
    }
}
