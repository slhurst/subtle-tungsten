package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.board.Appointment;
import org.merrihurst.subtletungsten.league.board.SeasonTargets;
import org.merrihurst.subtletungsten.league.competition.CompetitionStructure;
import org.merrihurst.subtletungsten.league.competition.Standing;
import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * How a club's board sees its manager at the moment, in the terms {@code Board.review} judges by, so the page can say
 * what is helping and what is hurting.
 *
 * @param confidence   the board's confidence out of 100
 * @param targets      what the board asked for this season
 * @param position     the club's place in its table
 * @param factors      what moves the confidence, in the order the board weighs it
 */
public record BoardReport(int confidence, SeasonTargets targets, int position, int clubsInDivision, int played,
                          long wageBill, List<Factor> factors) {

    /**
     * @param mood -1 if it is costing the manager the board's confidence, 1 if it's earning it, otherwise 0
     */
    public record Factor(String name, String detail, int mood) {
    }

    public BoardReport {
        factors = List.copyOf(factors);
    }

    /**
     * @return the report on the club's manager, or empty if the club has none or no targets
     */
    public static Optional<BoardReport> of(Career whole, int clubId) {
        // A women's side's board reads the women's tables
        Career career = ClubIds.categoryOf(clubId) == Category.WOMEN ? WomensSeason.view(whole) : whole;
        Optional<Appointment> held = career.management().appointment(clubId);
        Optional<SeasonTargets> asked = career.management().targetsFor(clubId);
        Division division = career.competition().divisions().get(clubId);
        if (held.isEmpty() || asked.isEmpty() || division == null) {
            return Optional.empty();
        }
        SeasonTargets targets = asked.get();
        Standing standing = Tables.of(career, division).standingOf(clubId);
        int clubs = career.competition().members(career.sport().pyramid()).get(division).size();
        long wages = MarketBook.open(career.market(), career.week()).wageBill(clubId);
        long balance = career.money().finances().get(ClubIds.clubOf(clubId)).balance();
        List<Double> fills = career.money().fills().getOrDefault(clubId, List.of());
        double crowd = fills.isEmpty() ? 1 : fills.stream().mapToDouble(Double::doubleValue).average().orElse(0.6) / 0.6;
        int cup = career.competition().cup().reached().getOrDefault(clubId, 0);

        List<Factor> factors = new ArrayList<>();
        int places = targets.targetFinish() - standing.position();
        factors.add(new Factor("League position", standing.played() == 0
                ? "No matches played yet. They want a finish of " + ordinal(targets.targetFinish()) + " or better."
                : "You're " + ordinal(standing.position()) + " of " + clubs + "; they want "
                + ordinal(targets.targetFinish()) + " or better. "
                + (places > 0 ? "That's " + places + " above it." : places < 0 ? "That's " + -places + " below it."
                : "Right on it."), standing.played() == 0 ? 0 : Integer.signum(places)));
        factors.add(new Factor("Wage bill", pounds(wages) + " a year against a budget of " + pounds(targets.wageBudget()),
                wages > targets.wageBudget() ? -1 : 0));
        factors.add(new Factor("Bank", balance < 0 ? "Overdrawn by " + pounds(-balance) : "In credit by " + pounds(balance),
                balance < 0 ? -1 : 0));
        factors.add(new Factor("Crowds", standing.played() == 0 ? "No gates yet"
                : crowd >= 1 ? "Better than the club usually draws" : "Smaller than the club usually draws",
                standing.played() == 0 ? 0 : crowd > 1.05 ? 1 : crowd < 0.95 ? -1 : 0));
        CompetitionStructure structure = career.sport().structure();
        if (structure.cupRounds() == 0) {
            return Optional.of(new BoardReport(held.get().confidence(), targets, standing.position(), clubs,
                    standing.played(), wages, factors));
        }
        String target = structure.cupRoundLabel(Math.clamp(targets.cupRound(), 1, structure.cupRounds())).toLowerCase();
        factors.add(new Factor("Cup", cup == 0 ? "They'd like to reach the " + target
                : "Reached the " + structure.cupRoundLabel(Math.clamp(cup, 1, structure.cupRounds())).toLowerCase()
                + "; they'd like the " + target, cup == 0 ? 0 : cup >= targets.cupRound() ? 1 : 0));
        return Optional.of(new BoardReport(held.get().confidence(), targets, standing.position(), clubs,
                standing.played(), wages, factors));
    }

    public static String ordinal(int n) {
        int mod = n % 100;
        if (mod >= 11 && mod <= 13) {
            return n + "th";
        }
        return n + switch (n % 10) {
            case 1 -> "st";
            case 2 -> "nd";
            case 3 -> "rd";
            default -> "th";
        };
    }

    private static String pounds(long amount) {
        return (amount < 0 ? "-" : "") + "£" + String.format(java.util.Locale.UK, "%,d", Math.abs(amount));
    }
}
