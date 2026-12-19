package org.merrihurst.subtletungsten.league.commerce;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Decision;
import org.merrihurst.subtletungsten.league.career.NewsItem;
import org.merrihurst.subtletungsten.league.career.Purpose;
import org.merrihurst.subtletungsten.league.career.Streams;
import org.merrihurst.subtletungsten.league.commerce.Commerce.Declined;
import org.merrihurst.subtletungsten.league.commerce.Commerce.OpenOffer;
import org.merrihurst.subtletungsten.league.finance.BankLoan;
import org.merrihurst.subtletungsten.league.finance.BuildingWork;
import org.merrihurst.subtletungsten.league.finance.ComputerClubPolicy;
import org.merrihurst.subtletungsten.league.finance.Ledger;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.finance.SponsorOffer;
import org.merrihurst.subtletungsten.league.finance.SponsorProfile;
import org.merrihurst.subtletungsten.league.finance.SponsorSlot;
import org.merrihurst.subtletungsten.league.finance.Sponsorship;
import org.merrihurst.subtletungsten.league.finance.SponsorshipMarket;
import org.merrihurst.subtletungsten.league.finance.Stadium;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/**
 * What the world does around the user's own money choices, a week at a time: sponsors' offers come in for the slots
 * the club has vacant, lapse when the user leaves them, and the user is told when building finishes or a loan is
 * nearly paid. The computer's clubs never come here. Everything is a function of the career, so nothing here keeps
 * state.
 */
public final class UserFinance {

    /**
     * A loan with this many weeks left or fewer is about to fall due.
     */
    public static final int LOAN_NOTICE_WEEKS = 4;

    private UserFinance() {
    }

    /**
     * @param career   the career after the change
     * @param arrivals what the user should stop for, most important first
     */
    public record Result(Career career, List<Decision> arrivals) {
    }

    /**
     * Resolves the offers the user left alone for the week by having the club's commercial staff take the best of each
     * slot, as a computer club would. Offers of a club the user has since left are dropped.
     */
    public static Career lapse(Career career) {
        Commerce commerce = career.money().commerce();
        if (commerce.offers().isEmpty()) {
            return career;
        }
        OptionalInt user = career.userBusiness();
        Career current = career.withMoney(career.money().withCommerce(commerce.withOffers(List.of())));
        if (user.isEmpty()) {
            return current;
        }
        Map<SponsorSlot, List<SponsorOffer>> bySlot = new LinkedHashMap<>();
        commerce.offersFor(user.getAsInt()).forEach(o ->
                bySlot.computeIfAbsent(o.slot(), _ -> new ArrayList<>()).add(o.offer()));
        for (List<SponsorOffer> offers : bySlot.values()) {
            SponsorOffer best = ComputerClubPolicy.bestOffer(offers).orElseThrow();
            current = sign(current, user.getAsInt(), best, "Your commercial staff agreed");
        }
        return current;
    }

    /**
     * Adds a deal for the club and removes any other offers for its slot.
     */
    public static Career sign(Career career, int clubId, SponsorOffer offer, String lead) {
        Map<Integer, List<Sponsorship>> all = new HashMap<>(career.money().sponsorships());
        List<Sponsorship> deals = new ArrayList<>(all.getOrDefault(clubId, List.of()));
        deals.add(Sponsorship.of(offer, career.season(), career.competition().divisions().get(clubId)));
        all.put(clubId, deals);
        Commerce commerce = career.money().commerce();
        List<OpenOffer> rest = commerce.offers().stream()
                .filter(o -> !(o.clubId() == clubId && o.slot().equals(offer.slot()))).toList();
        return career.withMoney(career.money().withSponsorships(all).withCommerce(commerce.withOffers(rest)))
                .withNews(List.of(new NewsItem(career.season(), career.week(), lead + " a "
                        + offer.seasons() + "-season deal with " + offer.sponsor() + ", "
                        + SponsorProfile.of(offer.sponsor()).kind() + ", for the "
                        + Labels.slot(offer.slot()).toLowerCase(Locale.ROOT) + ", worth "
                        + pounds(offer.annualFee()) + " a year")));
    }

    public static String pounds(long amount) {
        return "£" + String.format(Locale.UK, "%,d", amount);
    }

    /**
     * What the user's club is told after a week, from how the career changed.
     */
    public static Result afterTick(Career before, Career after) {
        Career career = after;
        List<Decision> arrivals = new ArrayList<>();
        OptionalInt user = after.userBusiness();
        if (before.season() != after.season()) {
            career = pruned(career);
        }
        if (user.isPresent()) {
            int club = user.getAsInt();
            career = finished(before, career, club, arrivals);
            career = loans(before, career, club, arrivals);
            Offered offered = offered(career, club);
            career = offered.career();
            if (offered.slots() > 0) {
                arrivals.add(new Decision.SponsorOffers(club, offered.slots()));
            }
        }
        return new Result(career, arrivals);
    }

    /**
     * Brings in offers for the vacant slots of a new career, with nothing to announce.
     */
    public static Career withOffers(Career career) {
        OptionalInt user = career.userBusiness();
        return user.isEmpty() ? career : offered(career, user.getAsInt()).career();
    }

    /**
     * Drops what a new season makes stale: other seasons' crowds and refusals, and offers of clubs not the user's.
     */
    private static Career pruned(Career career) {
        Commerce commerce = career.money().commerce();
        Set<Long> fixtures = career.competition().fixtures().stream().map(Fixture::id).collect(Collectors.toSet());
        Map<Long, Commerce.Crowd> crowds = new HashMap<>();
        commerce.crowds().forEach((id, crowd) -> {
            if (fixtures.contains(id)) {
                crowds.put(id, crowd);
            }
        });
        int season = career.season();
        List<Declined> declined = commerce.declined().stream().filter(d -> d.season() >= season).toList();
        return career.withMoney(career.money().withCommerce(
                commerce.withCrowds(crowds).withDeclined(declined)));
    }

    private static Career finished(Career before, Career after, int club, List<Decision> arrivals) {
        Stadium then = before.money().stadiums().get(club);
        Stadium now = after.money().stadiums().get(club);
        if (then == null || now == null) {
            return after;
        }
        Career career = after;
        // A season's rollover takes in the winter's weeks, and the season's last week too unless a tick before played
        // it, so work with that long left can finish in it
        int weeksPassed = before.season() != after.season() ? 1 + Ledger.WEEKS - before.week() : 1;
        for (BuildingWork work : then.works()) {
            boolean stillGoing = now.works().stream().anyMatch(w -> w.project().equals(work.project()));
            if (!stillGoing && work.weeksLeft() <= weeksPassed) {
                String what = Labels.project(work.project());
                arrivals.add(new Decision.BuildingFinished(club, what));
                career = career.withNews(List.of(new NewsItem(after.season(), weeksPassed > 1 ? 0 : before.week(),
                        "The building of " + what + " is finished")));
            }
        }
        return career;
    }

    private static Career loans(Career before, Career after, int club, List<Decision> arrivals) {
        var then = before.money().finances().get(ClubIds.clubOf(club));
        var now = after.money().finances().get(ClubIds.clubOf(club));
        if (then == null || now == null) {
            return after;
        }
        Career career = after;
        for (BankLoan loan : then.loans()) {
            BankLoan next = now.loans().stream().filter(l -> l.id() == loan.id()).findFirst().orElse(null);
            boolean paid = next == null;
            boolean noticed = loan.weeksLeft() <= LOAN_NOTICE_WEEKS;
            if (paid || !noticed && next.weeksLeft() <= LOAN_NOTICE_WEEKS) {
                int weeks = paid ? 0 : next.weeksLeft();
                long owed = paid ? 0 : next.outstanding();
                arrivals.add(new Decision.LoanDue(club, owed, weeks));
                // A loan that runs out over the winter is told of in the pre-season
                int week = before.season() != after.season() ? 0 : before.week();
                career = career.withNews(List.of(new NewsItem(after.season(), week, paid
                        ? "The bank loan of " + pounds(loan.principal()) + " is paid off"
                        : "The bank loan of " + pounds(loan.principal()) + " has " + weeks + " weeks to run")));
            }
        }
        return career;
    }

    private record Offered(Career career, int slots) {
    }

    /**
     * Makes offers for each of the club's vacant slots that has none and wasn't turned down this season.
     */
    private static Offered offered(Career career, int clubId) {
        Commerce commerce = career.money().commerce();
        Stadium stadium = career.money().stadiums().get(clubId);
        Division division = career.competition().divisions().get(clubId);
        if (stadium == null || division == null) {
            return new Offered(career, 0);
        }
        int season = career.season();
        List<Sponsorship> deals = career.money().sponsorships().getOrDefault(clubId, List.of());
        Set<String> taken = new HashSet<>();
        career.money().sponsorships().values().forEach(list -> list.stream().filter(d -> d.activeIn(season))
                .forEach(d -> taken.add(d.sponsor())));
        commerce.offers().forEach(o -> taken.add(o.offer().sponsor()));
        Popularity popularity = career.money().popularity().getOrDefault(clubId, Popularity.ORDINARY);
        List<OpenOffer> offers = new ArrayList<>(commerce.offers());
        int slots = 0;
        for (SponsorSlot slot : SponsorshipMarket.vacant(stadium.ground(), deals, season)) {
            boolean waiting = commerce.offers().stream().anyMatch(o -> o.clubId() == clubId && o.slot().equals(slot));
            boolean refused = commerce.declined().stream()
                    .anyMatch(d -> d.clubId() == clubId && d.season() == season && d.slot().equals(slot));
            if (waiting || refused) {
                continue;
            }
            RandomGenerator random = Streams.of(career.seed(), Purpose.SPONSORS, season, career.week(),
                    1 + slotKey(slot));
            List<SponsorOffer> made = SponsorshipMarket.offers(slot, division, popularity, 0, taken, random);
            made.forEach(o -> {
                offers.add(new OpenOffer(clubId, season, career.week(), o, false));
                taken.add(o.sponsor());
            });
            slots++;
        }
        if (slots == 0) {
            return new Offered(career, 0);
        }
        offers.sort(Comparator.comparingInt(OpenOffer::week).thenComparingInt(o -> o.slot().type().ordinal()));
        return new Offered(career.withMoney(career.money().withCommerce(commerce.withOffers(offers))), slots);
    }

    /**
     * @return a number that tells a slot from the others, the same in every run
     */
    static int slotKey(SponsorSlot slot) {
        return slot.type().ordinal() * 1_000
                + (slot.stand() == null ? 0 : Math.floorMod(slot.stand().hashCode(), 999) + 1);
    }
}
