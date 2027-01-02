package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.store.CareerStore.StoredCareer;
import org.merrihurst.career.world.ClubIds;
import org.merrihurst.subtletungsten.persistence.CareerMapper;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.ModelAndView;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The browser's careers, to carry on with any of them, start another or delete one. One is open at a time, which the
 * rest of the career's pages are about, and carrying on with another opens it in its place.
 */
@Controller
public class CareerListController {

    private static final DateTimeFormatter PLAYED = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.UK);

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;

    public CareerListController(ClientSession clientSession, CareerService careers, ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
    }

    /**
     * A career in the list.
     *
     * @param title    the club, or the manager if they're without one
     * @param manager  who the title doesn't already name, or {@code null}
     * @param game     whose game it is, for a manager with a club
     * @param played   when it was last played, or {@code null} if that isn't known
     * @param open     whether it's the one the career's pages are about
     * @param readable whether this version of the app can carry it on
     * @param awaited  whether it's the one the match the user came for is in
     */
    record Row(UUID id, String title, String manager, String game, String when, String played, boolean open,
               boolean readable, boolean awaited) {
    }

    /**
     * @param match the match that sent the user here, as it's in a career that isn't open, or {@code null}
     * @param full  whether there's no room for another career
     * @param most  how many there's room for
     */
    record ListPage(List<Row> careers, Long match, boolean full, int most) {
    }

    /**
     * Lists the careers, or sends a browser without any to start one.
     *
     * @param match a match whose page was asked for, which opening its career leads back to
     */
    @GetMapping("/career/menu")
    public ModelAndView list(@RequestParam(name = "match", required = false) Long match, HttpServletRequest request,
                             HttpServletResponse response, Map<String, Object> model) {
        UUID clientId = clientSession.clientId(request, response);
        List<StoredCareer> all = careers.careers(clientId);
        if (all.isEmpty()) {
            model.clear();
            return new ModelAndView(CareerPages.START);
        }
        UUID awaited = match == null ? null
                : careers.playsElsewhere(clientId, match).map(StoredCareer::id).orElse(null);
        // The one that's open comes first, unless none can be carried on
        List<Row> rows = all.stream().map(c -> row(c, c.equals(all.getFirst()), c.id().equals(awaited))).toList();
        return PageModel.view("careerMenu", new ListPage(rows, awaited == null ? null : match,
                all.size() >= CareerRepository.MAX_CAREERS, CareerRepository.MAX_CAREERS), model);
    }

    private Row row(StoredCareer career, boolean first, boolean awaited) {
        boolean readable = CareerMapper.reads(career.formatVersion());
        String when = CareerPages.when(career.season(), career.week());
        String played = career.lastPlayed() == 0 ? null
                : PLAYED.format(Instant.ofEpochMilli(career.lastPlayed()).atZone(ZoneId.systemDefault()));
        if (career.manager() == null) {
            return new Row(career.id(), "A career from another version", null, null, when, played, false, false, false);
        }
        boolean managing = career.club() != null;
        return new Row(career.id(), managing ? name(career.club()) : career.manager() + ", without a club",
                managing ? career.manager() : null, managing ? game(career.club()) : null, when, played,
                first && readable, readable, awaited);
    }

    private static String game(int side) {
        return ClubIds.categoryOf(side) == Category.WOMEN ? "Women's game" : "Men's game";
    }

    private String name(int side) {
        String club = clubs.club(ClubIds.clubOf(side)).name();
        return ClubIds.categoryOf(side) == Category.WOMEN ? club + " Women" : club;
    }

    /**
     * Opens a career, leaving the one that was open as it is, and goes to its hub, or to the match the user was after.
     */
    @PostMapping("/career/open")
    public String open(@RequestParam("id") UUID careerId, @RequestParam(name = "match", required = false) Long match,
                       HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        boolean found;
        try {
            found = careers.open(clientId, careerId);
        } catch (CareerRepository.Unopenable e) {
            throw Refusals.conflict(e);
        } catch (CareerRepository.CurrentUnsaved e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage(), e);
        }
        if (!found) {
            throw gone();
        }
        return match == null ? "redirect:/career" : "redirect:/match?matchId=" + match;
    }

    /**
     * Deletes a career for good, if the user has ticked that they mean it.
     */
    @PostMapping("/career/delete")
    public String delete(@RequestParam("id") UUID careerId,
                         @RequestParam(name = "confirm", defaultValue = "no") String confirm,
                         HttpServletRequest request, HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        if (!"yes".equals(confirm)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Confirm that the career is to be deleted, as it can't be got back");
        }
        if (!careers.delete(clientId, careerId)) {
            throw gone();
        }
        return CareerNotices.Done.DELETED.redirect("/career/menu");
    }

    private static ResponseStatusException gone() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "You have no such career; it may have been deleted");
    }
}
