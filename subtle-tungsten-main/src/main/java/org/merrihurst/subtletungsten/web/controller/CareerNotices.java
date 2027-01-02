package org.merrihurst.subtletungsten.web.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.WomensSeason;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Says what a career page's form did, at the top of the page it returns to, so that every form ends with a word about
 * what happened. A refusal comes back with its reason by other means; this is for the forms that worked.
 * <p>
 * The form's redirect names one of a fixed set of messages ({@link Done}) rather than carrying words of its own, so an
 * address can't make a page say anything else. A message about a player or a club carries only their id, whose name
 * comes from the career, and one about a contract a small number of seasons.
 */
@ControllerAdvice(assignableTypes = {CareerTicketsController.class, CareerStaffController.class,
        CareerSponsorsController.class, CareerStadiumController.class, CareerFinancesController.class,
        CareerFixturesController.class, CareerHubController.class, CareerManagerController.class,
        MarketController.class, SquadController.class, SquadPickController.class, AcademyController.class,
        CareerListController.class})
public class CareerNotices {

    private static final String PLAYER = "{player}";
    private static final String CLUB = "{club}";
    private static final String SEASONS = "{seasons}";

    /** More seasons than any contract runs for. */
    private static final int MOST_SEASONS = 10;

    /**
     * What a form did.
     */
    enum Done {
        TICKETS("Ticket prices saved."),
        TICKETS_RESET("Ticket prices set back to the division's usual."),
        STAFF("Staff budgets saved."),
        COACH("Coach hired."),
        SPONSOR_SIGNED("Deal signed."),
        SPONSOR_DECLINED("Offers turned down. The commercial staff will look for others."),
        SPONSOR_ASKED("You asked the sponsor for more."),
        PITCHES("Pitch requests saved for the groundsperson."),
        GROUNDSPERSON("Groundsperson hired."),
        BUILDING("Building work agreed."),
        PITCH_ASKED("Pitch request saved for that match."),
        REPAID("Loan repayment made."),
        SIGNED("Signed {player} for {seasons}."),
        RENEWED("{player} has signed a new contract for {seasons}."),
        BORROWED("Borrowed {player}."),
        LENT("Lent {player} out."),
        RECALLED("Recalled {player} from their loan."),
        RELEASED("Released {player}."),
        SOLD("Sold {player}."),
        BID_DECLINED("You turned down the bid for {player}."),
        WALKED_AWAY("The bidders wouldn't pay that for {player}, and have walked away."),
        PROMOTED("{player} has joined your squad from the academy."),
        LET_GO("{player} has left your academy."),
        FILTER_SAVED("Search saved."),
        FILTER_DELETED("Saved search removed."),
        PICKED("Your side is saved."),
        FROM_SELECTORS("The team sheet starts from the selectors' side, now and for your next matches."),
        FROM_LAST_SIDE("The team sheet starts from your last side in each format, now and for your next matches."),
        APPOINTED("{player} is club captain, and will captain whenever they play."),
        UNAPPOINTED("There's no club captain now: the captain is chosen for each match."),
        APPLIED("You applied for the job at {club}."),
        ACCEPTED("You are now the manager of {club}."),
        RESIGNED("You resigned from {club}."),
        STARTED("Your career has begun."),
        UPLOADED("Your career has been uploaded."),
        DELETED("The career has been deleted.");

        private final String message;

        Done(String message) {
            this.message = message;
        }

        /**
         * @return where the form sends the browser: the page, saying that this was done
         */
        String redirect(String page) {
            return "redirect:" + page + (page.contains("?") ? "&" : "?") + "done=" + name();
        }

        /**
         * @return as {@link #redirect}, for a message about a player
         */
        String redirect(String page, int playerId) {
            return redirect(page) + "&donePlayer=" + playerId;
        }

        /**
         * @return as {@link #redirect}, for a message about a player's new contract
         */
        String redirect(String page, int playerId, int seasons) {
            return redirect(page, playerId) + "&doneSeasons=" + seasons;
        }

        /**
         * @return as {@link #redirect}, for a message about a club
         */
        String redirectForClub(String page, int clubId) {
            return redirect(page) + "&doneClub=" + clubId;
        }
    }

    private final ClientSession clientSession;
    private final CareerService careers;
    private final ClubRepository clubs;

    public CareerNotices(ClientSession clientSession, CareerService careers, ClubRepository clubs) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.clubs = clubs;
    }

    /**
     * @return what a redirect to this page said was done, to add to the query of a page that redirects again, so that
     * it isn't lost on the way; empty if nothing was
     */
    static String carried(HttpServletRequest request) {
        String done = request.getParameter("done");
        if (Arrays.stream(Done.values()).noneMatch(d -> d.name().equals(done))) {
            return "";
        }
        StringBuilder query = new StringBuilder("&done=").append(done);
        for (String name : new String[]{"donePlayer", "doneSeasons", "doneClub"}) {
            String value = request.getParameter(name);
            if (value != null && value.matches("\\d{1,9}")) {
                query.append('&').append(name).append('=').append(value);
            }
        }
        return query.toString();
    }

    /**
     * @return the message for what was done, as a list of one, or an empty list if nothing was or the address names
     * something unknown. A list, as Mustache counts an empty string as something to show
     */
    @ModelAttribute("done")
    public List<String> done(@RequestParam(name = "done", required = false) String done,
                             @RequestParam(name = "donePlayer", required = false) String player,
                             @RequestParam(name = "doneSeasons", required = false) String seasons,
                             @RequestParam(name = "doneClub", required = false) String club,
                             HttpServletRequest request, HttpServletResponse response) {
        return Arrays.stream(Done.values()).filter(d -> d.name().equals(done))
                .flatMap(d -> message(d, player, seasons, club, request, response).stream()).toList();
    }

    private Optional<String> message(Done done, String player, String seasons, String club,
                                     HttpServletRequest request, HttpServletResponse response) {
        String message = done.message;
        if (message.contains(SEASONS)) {
            Optional<Integer> count = number(seasons).filter(n -> n >= 1 && n <= MOST_SEASONS);
            if (count.isEmpty()) {
                return Optional.empty();
            }
            message = message.replace(SEASONS, count.get() == 1 ? "1 season" : count.get() + " seasons");
        }
        boolean aboutPlayer = message.contains(PLAYER);
        if (!aboutPlayer && !message.contains(CLUB)) {
            return Optional.of(message);
        }
        Optional<Integer> id = number(aboutPlayer ? player : club);
        UUID clientId = clientSession.clientId(request, response);
        Optional<Career> career = careers.career(clientId).map(WomensSeason::forUser);
        if (id.isEmpty() || career.isEmpty()) {
            return Optional.empty();
        }
        String template = message;
        if (aboutPlayer) {
            return Optional.ofNullable(career.get().market().names().get(id.get()))
                    .map(name -> template.replace(PLAYER, name));
        }
        try {
            return Optional.of(template.replace(CLUB, new Clubs(clubs, career.get()).club(id.get()).name()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static Optional<Integer> number(String text) {
        return text != null && text.matches("\\d{1,9}") ? Optional.of(Integer.parseInt(text)) : Optional.empty();
    }
}
