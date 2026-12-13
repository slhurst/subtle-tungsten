package org.merrihurst.subtletungsten.league.finance;

import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Stand;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * How computer clubs run their business: by rule, and within the same limits as the user.
 */
public final class ComputerClubPolicy {
    static final double FULL = 0.9;
    static final double EMPTY = 0.4;
    static final double DEAREST = 1.5;
    static final double CHEAPEST = 0.7;

    /**
     * Crowds must have been full this often among a club's recent days before it builds for them.
     */
    static final double OFTEN_FULL = 0.5;

    /**
     * The share of the annual wage bill kept in the bank rather than spent on building.
     */
    static final double RESERVE = 0.25;

    private ComputerClubPolicy() {
    }

    /**
     * Moves the price of every format's ticket a tenth up when crowds are full and down when seats are empty, each kept
     * within its own format's range.
     *
     * @param prices the prices charged until now
     * @param fills  the share of seats filled on each recent home day
     */
    public static TicketPrices ticketPrices(Division division, TicketPrices prices, List<Double> fills) {
        TicketPrices usual = TicketPrices.usual(division);
        double fill = fills.stream().mapToDouble(Double::doubleValue).average().orElse((FULL + EMPTY) / 2);
        double change = fill >= FULL ? 1.1 : fill <= EMPTY ? 0.9 : 1;
        return prices.map((format, price) -> Math.round(Math.clamp(price * change,
                usual.price(format) * CHEAPEST, usual.price(format) * DEAREST)));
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
     * Decides what to build, if anything: first whatever the ground lacks for grading, then more seats if crowds keep
     * filling it. One thing at a time, and only what cash and credit cover.
     *
     * @param annualWages the club's wage bill
     * @param fills       the share of seats filled on each recent home day
     */
    public static Optional<BuildingPlan> building(Stadium stadium, ClubFinances finances, Division division,
                                                  long annualWages, List<Double> fills,
                                                  GroundRequirement requirement) {
        if (!stadium.works().isEmpty() || finances.embargoed()) {
            return Optional.empty();
        }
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
            wanted.add(moreSeats(stadium, Math.max(500, capacity / 5)));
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
