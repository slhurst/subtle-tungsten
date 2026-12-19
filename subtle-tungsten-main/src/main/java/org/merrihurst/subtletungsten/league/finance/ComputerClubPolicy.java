package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.Stand;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * How computer clubs run their business: by rule, and within the same limits as the user.
 */
public final class ComputerClubPolicy {
    static final double FULL = 0.9;
    static final double DEAREST = 2;
    static final double CHEAPEST = 0.7;

    /**
     * Crowds must have been full this often among a club's recent days before it builds for them.
     */
    static final double OFTEN_FULL = 0.5;
    /** The fewest seats a club adds for its crowds, or a fifth of its ground if that's more. */
    static final int LEAST_SEATS_ADDED = 500;

    /**
     * The share of the annual wage bill kept in the bank rather than spent on building.
     */
    static final double RESERVE = 0.25;

    /**
     * The seasons of wages a club keeps in the bank before it counts anything above them as a surplus to improve its
     * ground and its staff with.
     */
    static final double SURPLUS_RESERVE = 1;
    /**
     * Crowds must have been full this often for a club with a surplus to build more seats: its limited-overs days
     * selling out is reason enough, though its four-day crowds never fill the ground.
     */
    static final double OFTEN_FULL_WITH_SURPLUS = 0.25;
    /**
     * A club with a surplus adds hospitality boxes until it has one for this many seats.
     */
    static final int SEATS_PER_BOX = 400;
    /** The most boxes added at once. */
    static final int BOXES_AT_ONCE = 10;
    /**
     * The seasons of its division's standard staff spending a club's surplus must come to for it to double its
     * medical, youth and ground staff, the most any of them is worth.
     */
    static final double STAFF_SURPLUS_SEASONS = 5;
    /** What a staff line can be raised to against the standard, beyond which it buys nothing more. */
    static final double MOST_STAFF = 2;

    /**
     * The seasons of wages a club's owners leave in the bank before they take a dividend. It is a season more than the
     * {@link #SURPLUS_RESERVE}, so a club still has a season's wages to spare for its ground and its staff, which is
     * more than either can use.
     */
    static final double DIVIDEND_RESERVE = 2;
    /**
     * The share of the cash above the {@link #DIVIDEND_RESERVE} the owners take in a year. Taking part of it rather
     * than all lets a balance settle a little above the reserve, and a club that had one good year keeps some of it.
     */
    static final double DIVIDEND_SHARE = 0.5;

    private ComputerClubPolicy() {
    }

    /**
     * Charges for each format what a typical day of it is expected to take the most at: about the going price while
     * there are seats to spare, and more where the club's following is bigger than its ground.
     *
     * @param capacity the ground's open seats
     * @param formats  the sport's formats, each of which is priced
     */
    public static TicketPrices ticketPrices(Support support, int capacity, Collection<CompetitionFormat> formats) {
        TicketPrices usual = TicketPrices.usual(support.division(), formats);
        Concessions spend = Concessions.of(support);
        return usual.map((format, price) -> capacity <= 0 ? price
                : AttendanceModel.bestPrice(AttendanceModel.typicalDay(format, support, price, capacity),
                spend.perHead(format),
                Math.round(price * CHEAPEST), Math.round(price * DEAREST)));
    }

    /**
     * @return the best offer: the highest fee, marked down a little if the sponsor can walk away, and the longer deal
     * if two are level
     */
    public static Optional<SponsorOffer> bestOffer(List<SponsorOffer> offers) {
        return offers.stream().max(Comparator
                .<SponsorOffer>comparingDouble(o -> o.annualFee() * (o.releaseClause() ? 0.95 : 1))
                .thenComparingInt(SponsorOffer::seasons));
    }

    /**
     * @return what a club has in the bank beyond a season's wages, which it can spend on its ground and staff without
     * going short, or nothing
     */
    public static long surplus(ClubFinances finances, long annualWages) {
        return finances.embargoed() ? 0 : Math.max(0, finances.balance() - Math.round(annualWages * SURPLUS_RESERVE));
    }

    /**
     * What a computer club's owners take out at the end of a money year. A rich club earns more than its board can
     * spend: it may only pay so far above the going rate, there are only so many good players, and wage bills catch up
     * only as contracts come up. Without this its balance would grow for ever, though nothing it does would change.
     * A club in debt to the bank or in administration pays nothing, and so does one with no wage bill to keep a reserve
     * against, as half of everything it had would be too much to take.
     *
     * @param annualWages the wage bill of the club's sides
     * @return the dividend, or nothing
     */
    public static Optional<Cash> dividend(ClubFinances finances, long annualWages) {
        if (finances.embargoed() || finances.debt() > 0 || annualWages <= 0) {
            return Optional.empty();
        }
        long spare = finances.balance() - Math.round(annualWages * DIVIDEND_RESERVE);
        long paid = Math.round(spare * DIVIDEND_SHARE);
        return paid > 0 ? Optional.of(new Cash(LedgerCategory.DIVIDEND, paid, "Dividend to the owners"))
                : Optional.empty();
    }

    /**
     * Decides what to build, if anything: first whatever the ground lacks for grading, then more seats if crowds keep
     * filling it, one thing at a time and only what cash and credit cover. A club with a {@link #surplus} then improves
     * its ground with it, paying in cash, and may have several such works going at once: more seats when its crowds
     * often fill the ground, floodlights, a better pavilion, and hospitality boxes. Ask again after starting one.
     *
     * @param annualWages the club's wage bill
     * @param fills       the share of seats filled on each recent home day
     */
    public static Optional<BuildingPlan> building(Stadium stadium, ClubFinances finances, Division division,
                                                  long annualWages, List<Double> fills,
                                                  GroundRequirement requirement) {
        if (finances.embargoed()) {
            return Optional.empty();
        }
        if (stadium.works().isEmpty()) {
            Optional<BuildingPlan> needed = needed(stadium, finances, division, annualWages, fills, requirement);
            if (needed.isPresent()) {
                return needed;
            }
        }
        long surplus = surplus(finances, annualWages);
        int pavilion = stadium.ground().pavilion();
        return improvements(stadium, fills).stream()
                .filter(p -> stadium.canStart(p) && p.cost(pavilion) <= surplus)
                .findFirst().map(p -> new BuildingPlan(p, p.cost(pavilion), 0));
    }

    /**
     * What a club with money to spare would improve, most wanted first: seats for crowds that often fill the ground,
     * since they earn the most, then floodlights for evening crowds, then the pavilion, which brings its players on,
     * then boxes.
     */
    private static List<BuildingProject> improvements(Stadium stadium, List<Double> fills) {
        List<BuildingProject> wanted = new ArrayList<>();
        Ground ground = stadium.ground();
        long full = fills.stream().filter(f -> f >= FULL).count();
        if (!fills.isEmpty() && full >= fills.size() * OFTEN_FULL_WITH_SURPLUS) {
            wanted.add(moreSeats(stadium, Math.max(LEAST_SEATS_ADDED, ground.capacity() / 5)));
        }
        if (!ground.floodlights()) {
            wanted.add(BuildingProject.floodlights());
        }
        if (ground.pavilion() < BuildingProject.BEST_PAVILION) {
            wanted.add(BuildingProject.pavilion());
        }
        int boxes = ground.capacity() / SEATS_PER_BOX - ground.hospitalityBoxes();
        if (boxes > 0) {
            wanted.add(BuildingProject.hospitality(Math.min(BOXES_AT_ONCE, boxes)));
        }
        return wanted;
    }

    /**
     * @return what a computer club spends on its staff for a season: its division's standard, with its medical, youth
     * and ground staff raised towards twice the standard as its surplus grows, as they're worth no more beyond that.
     * Coaching is what its coaches cost, which is theirs to decide.
     */
    public static StaffBudget staff(Division division, ClubFinances finances, long annualWages) {
        StaffBudget standard = StaffBudget.standard(division);
        // Every division's standard is above nothing (StaffBudgetTest checks), so this is a number
        double lift = Math.min(1, surplus(finances, annualWages) / (STAFF_SURPLUS_SEASONS * standard.total()));
        double scale = 1 + (MOST_STAFF - 1) * lift;
        return new StaffBudget(standard.coaching(), Math.round(standard.medical() * scale),
                Math.round(standard.youth() * scale), Math.round(standard.groundStaff() * scale));
    }

    private static Optional<BuildingPlan> needed(Stadium stadium, ClubFinances finances, Division division,
                                                 long annualWages, List<Double> fills,
                                                 GroundRequirement requirement) {
        long cash = Math.max(0, finances.balance() - Math.round(annualWages * RESERVE));
        long credit = FinanceEngine.borrowingLimit(finances, division);
        for (BuildingProject wantedProject : wanted(stadium, fills, requirement)) {
            BuildingProject project = affordable(wantedProject, stadium.ground().pavilion(), cash + credit);
            if (project == null) {
                continue;
            }
            long cost = project.cost(stadium.ground().pavilion());
            if (stadium.canStart(project)) {
                return Optional.of(new BuildingPlan(project, cost, Math.max(0, cost - cash)));
            }
        }
        return Optional.empty();
    }

    /**
     * Seats are built in phases when the whole job is more than the club can pay for, so a poor club works towards its
     * grading a stand at a time instead of waiting for money it will never have.
     *
     * @return the project, or as many seats of it as the money covers, or null if it isn't even one phase
     */
    private static BuildingProject affordable(BuildingProject project, int pavilion, long money) {
        if (project.cost(pavilion) <= money) {
            return project;
        }
        if (project.kind() != BuildingProject.Kind.EXTEND_STAND && project.kind() != BuildingProject.Kind.NEW_STAND) {
            return null;
        }
        int seats = project.amount() / BuildingProject.PHASE_SEATS * BuildingProject.PHASE_SEATS;
        while (seats >= BuildingProject.PHASE_SEATS) {
            BuildingProject phase = project.withAmount(seats);
            if (phase.cost(pavilion) <= money) {
                return phase;
            }
            seats -= BuildingProject.PHASE_SEATS;
        }
        return null;
    }

    private static List<BuildingProject> wanted(Stadium stadium, List<Double> fills, GroundRequirement requirement) {
        List<BuildingProject> wanted = new ArrayList<>();
        int capacity = stadium.ground().capacity();
        if (capacity < requirement.capacity()) {
            wanted.add(moreSeats(stadium, requirement.capacity() - capacity));
        }
        if (requirement.floodlights() && !stadium.ground().floodlights()) {
            wanted.add(BuildingProject.floodlights());
        }
        if (stadium.ground().pavilion() < requirement.pavilion()) {
            wanted.add(BuildingProject.pavilion());
        }
        long full = fills.stream().filter(f -> f >= FULL).count();
        if (!fills.isEmpty() && full >= fills.size() * OFTEN_FULL) {
            wanted.add(moreSeats(stadium, Math.max(LEAST_SEATS_ADDED, capacity / 5)));
        }
        return wanted;
    }

    /**
     * Extends the smallest stand, so the others stay open, or puts up the first one on a bare ground.
     */
    private static BuildingProject moreSeats(Stadium stadium, int seats) {
        return stadium.ground().stands().stream()
                .min(Comparator.comparingInt(Stand::capacity))
                .map(s -> BuildingProject.extendStand(s.name(), seats))
                .orElseGet(() -> BuildingProject.newStand("Main Stand", seats));
    }

    /**
     * Carries out a plan: borrows what's needed, pays and starts the work.
     */
    public static Built build(BuildingPlan plan, Stadium stadium, ClubFinances finances, Division division,
                              int season, int week) {
        ClubFinances funded = plan.borrow() > 0
                ? FinanceEngine.borrow(finances, division, plan.borrow(), BuildingPlan.LOAN_YEARS, season, week)
                : finances;
        Cash payment = new Cash(LedgerCategory.BUILDING, plan.cost(), plan.project().kind().name());
        return new Built(stadium.start(plan.project()),
                funded.withLedger(funded.ledger().post(season, week, List.of(payment))));
    }

    /**
     * A stadium with work started, and the finances that paid for it.
     */
    public record Built(Stadium stadium, ClubFinances finances) {
    }
}
