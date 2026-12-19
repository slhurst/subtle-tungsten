package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.career.commerce.SponsorDesk;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.merrihurst.career.Career;
import org.merrihurst.subtletungsten.service.CareerService;
import org.merrihurst.career.commerce.Labels;
import org.merrihurst.subtletungsten.service.SponsorService;
import org.merrihurst.career.finance.SponsorOffer;
import org.merrihurst.career.finance.SponsorProfile;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.sport.Glossary;
import org.merrihurst.subtletungsten.web.ClientSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The club's sponsors: the deals it has, and the offers that have come in for what it has left, which the user
 * accepts, turns down or haggles over.
 */
@Controller
public class CareerSponsorsController {

    private final ClientSession clientSession;
    private final CareerService careers;
    private final SponsorService sponsors;

    public CareerSponsorsController(ClientSession clientSession, CareerService careers, SponsorService sponsors) {
        this.clientSession = clientSession;
        this.careers = careers;
        this.sponsors = sponsors;
    }

    /**
     * A sponsor as a page names it: its name, who it is in a line, and its badge.
     */
    public record SponsorView(String name, String about, SponsorProfile.Badge badge) {
        public static SponsorView of(String name, Glossary.SponsorLines lines) {
            SponsorProfile profile = SponsorProfile.of(name);
            return new SponsorView(name, profile.description(lines), profile.badge());
        }
    }

    /**
     * A deal in force or to come.
     *
     * @param perk what the sponsor does for the club's concessions, or {@code null}
     */
    public record DealView(String slot, SponsorView sponsor, String fee, String seasons, String bonuses,
                           String clauses, String perk) {
    }

    /**
     * An offer awaiting an answer.
     *
     * @param perk what the sponsor would do for the club's concessions, or {@code null}
     */
    public record OfferView(String key, SponsorView sponsor, String fee, int seasons, String bonuses, String clauses,
                            boolean canNegotiate, String perk) {
    }

    /**
     * The offers for one slot.
     */
    public record SlotView(String slot, List<OfferView> offers) {
    }

    /**
     * The sponsors page: the deals running, the offers by slot, and the slots with neither.
     */
    record SponsorsPage(CareerMoney.Menu menu, List<DealView> deals, boolean anyDeals, List<SlotView> slots,
                boolean anyOffers, List<String> vacant, boolean anyVacant) {
    }

    @GetMapping("/career/sponsors")
    public ModelAndView sponsors(HttpServletRequest request, HttpServletResponse response) {
        CareerPages.Visit visit = CareerPages.visit(clientSession, careers, request, response);
        if (visit.career().isEmpty()) {
            return new ModelAndView(CareerPages.START);
        }
        Career career = visit.career().get();
        if (career.userBusiness().isEmpty()) {
            return new ModelAndView("redirect:/career");
        }
        SponsorDesk.Report report = SponsorDesk.report(career);
        Glossary.SponsorLines lines = career.sport().glossary().sponsorLines();
        List<DealView> deals = report.deals().stream().map(d -> new DealView(Labels.slot(d.slot()), SponsorView.of(d.sponsor(), lines),
                CareerMoney.pounds(d.annualFee()),
                d.firstSeason() == d.lastSeason() ? "Season " + d.firstSeason()
                        : "Seasons " + d.firstSeason() + " to " + d.lastSeason(),
                bonuses(d.terms()), clauses(d.terms(), d.signedIn()), Labels.perk(d.slot(), d.sponsor()))).toList();
        Map<String, SlotView> bySlot = new LinkedHashMap<>();
        report.offers().forEach(open -> {
            SponsorOffer offer = open.offer();
            bySlot.computeIfAbsent(Labels.slot(offer.slot()), slot -> new SlotView(slot, new ArrayList<>()))
                    .offers().add(new OfferView(Labels.key(offer.slot(), offer.sponsor()),
                            SponsorView.of(offer.sponsor(), lines), CareerMoney.pounds(offer.annualFee()), offer.seasons(),
                            bonuses(offer), clauses(offer, null),
                            !open.negotiated(), Labels.perk(offer.slot(), offer.sponsor())));
        });
        List<String> vacant = report.vacant().stream().map(Labels::slot).toList();
        return PageModel.view("careerSponsors", new SponsorsPage(CareerMoney.menu(CareerMoney.Tab.SPONSORS, career), deals,
                !deals.isEmpty(), List.copyOf(bySlot.values()), !bySlot.isEmpty(), vacant, !vacant.isEmpty()));
    }

    private static String bonuses(SponsorOffer offer) {
        List<String> parts = new ArrayList<>();
        if (offer.promotionBonus() > 0) {
            parts.add(CareerMoney.pounds(offer.promotionBonus()) + " for promotion");
        }
        if (offer.trophyBonus() > 0) {
            parts.add(CareerMoney.pounds(offer.trophyBonus()) + " for a trophy");
        }
        return parts.isEmpty() ? "None" : String.join(", ", parts);
    }

    /**
     * @param signedIn the division the deal was signed in, or {@code null} for the club's own, as an offer would be
     */
    private static String clauses(SponsorOffer offer, Division signedIn) {
        String than = signedIn == null ? "the division you sign in" : signedIn.inSentence();
        return offer.relegationCut() + "% off for each division you're below " + than
                + (offer.releaseClause() ? "; may walk away if you're relegated below it" : "");
    }

    @PostMapping("/career/sponsors/accept")
    public ModelAndView accept(@RequestParam("offer") String offer, HttpServletRequest request,
                               HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        CareerMoney.change(() -> sponsors.accept(clientId, offer));
        return new ModelAndView(CareerNotices.Done.SPONSOR_SIGNED.redirect("/career/sponsors"));
    }

    @PostMapping("/career/sponsors/decline")
    public ModelAndView decline(@RequestParam("offer") String offer, HttpServletRequest request,
                                HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        CareerMoney.change(() -> sponsors.decline(clientId, offer));
        return new ModelAndView(CareerNotices.Done.SPONSOR_DECLINED.redirect("/career/sponsors"));
    }

    @PostMapping("/career/sponsors/negotiate")
    public ModelAndView negotiate(@RequestParam("offer") String offer, HttpServletRequest request,
                                  HttpServletResponse response) {
        UUID clientId = clientSession.clientId(request, response);
        CareerMoney.change(() -> sponsors.negotiate(clientId, offer));
        return new ModelAndView(CareerNotices.Done.SPONSOR_ASKED.redirect("/career/sponsors"));
    }
}
