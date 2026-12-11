package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.career.Decision;

/**
 * Where Continue sends the browser, once the world has stopped: most stops are the hub's to show, but losing the job,
 * an offer of another and a season's end have pages of their own.
 */
final class CareerArrivals {

    private CareerArrivals() {
    }

    static String destination(Decision decision) {
        return switch (decision) {
            case Decision.Sacked sacked -> "redirect:/career/sacked?clubId=" + sacked.clubId();
            case Decision.JobOffered _ -> "redirect:/career/jobs";
            case Decision.NewSeason season -> "redirect:/career/review?season=" + (season.season() - 1);
            default -> "redirect:/career";
        };
    }
}
