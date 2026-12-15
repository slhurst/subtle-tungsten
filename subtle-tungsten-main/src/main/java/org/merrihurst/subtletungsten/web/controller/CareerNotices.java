package org.merrihurst.subtletungsten.web.controller;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Arrays;
import java.util.List;

/**
 * Says what a money page's form did, at the top of the page it returns to, so that every form ends with a word about
 * what happened. A refusal already comes back as an error page with its reason; this is for the forms that worked.
 * <p>
 * The form's redirect names one of a fixed set of messages ({@link Done}) rather than carrying words of its own, so an
 * address can't make a page say anything else.
 */
@ControllerAdvice(assignableTypes = {CareerTicketsController.class, CareerStaffController.class,
        CareerSponsorsController.class, CareerStadiumController.class})
public class CareerNotices {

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
        BUILDING("Building work agreed.");

        private final String message;

        Done(String message) {
            this.message = message;
        }

        /**
         * @return where the form sends the browser: the page, saying that this was done
         */
        String redirect(String page) {
            return "redirect:" + page + "?done=" + name();
        }
    }

    /**
     * @return the message for what was done, as a list of one, or an empty list if nothing was or the address names
     * something unknown. A list, as Mustache counts an empty string as something to show
     */
    @ModelAttribute("done")
    public List<String> done(@RequestParam(name = "done", required = false) String done) {
        return Arrays.stream(Done.values()).filter(d -> d.name().equals(done)).map(d -> d.message).toList();
    }
}
