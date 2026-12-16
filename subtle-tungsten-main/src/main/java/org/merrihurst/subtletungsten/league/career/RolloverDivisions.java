package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.competition.ClubMove;
import org.merrihurst.subtletungsten.league.competition.Rivalries;
import org.merrihurst.subtletungsten.league.competition.SeasonMovement;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.ComputerClubPolicy;
import org.merrihurst.subtletungsten.league.finance.FinanceEngine;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What a season's end does to where the clubs stand: promotion and relegation, with all that follows a club's division,
 * and the rivalries the season made.
 */
final class RolloverDivisions {

    /** How strong a rivalry has to become, or fall below, for the user to be told of it. */
    static final int NOTEWORTHY_RIVALRY = 3;

    private final ClubRepository repository;

    RolloverDivisions(ClubRepository repository) {
        this.repository = repository;
    }

    /**
     * Tells the user of a rival their club has made over the season, or one that has faded. Only a rivalry crossing
     * {@value #NOTEWORTHY_RIVALRY} is news, as smaller ones come and go with a single cup tie.
     */
    void rivalryNews(Career start, Career career, Rivalries after, List<NewsItem> news) {
        OptionalInt user = career.userClub();
        if (user.isEmpty()) {
            return;
        }
        int mine = user.getAsInt();
        Rivalries before = start.competition().rivalries();
        for (Club club : repository.clubs()) {
            int was = before.strength(mine, club.id(), repository.rivalries());
            int now = after.strength(mine, club.id(), repository.rivalries());
            if (was < NOTEWORTHY_RIVALRY && now >= NOTEWORTHY_RIVALRY) {
                news.add(new NewsItem(start.season(), 24, "A rivalry is growing between "
                        + repository.club(mine).name() + " and " + club.name()));
            } else if (was >= NOTEWORTHY_RIVALRY && now < NOTEWORTHY_RIVALRY) {
                news.add(new NewsItem(start.season(), 24, "The rivalry between " + repository.club(mine).name()
                        + " and " + club.name() + " is fading"));
            }
        }
    }

    static Set<Integer> moved(SeasonMovement movement, ClubMove.Reason reason) {
        return movement.moves().stream().filter(m -> m.reason() == reason).map(ClubMove::clubId)
                .collect(Collectors.toSet());
    }

    /**
     * Only the user's own club's refusal is news: a dozen clubs a year stay down for their grounds, and the rest would
     * crowd the page.
     */
    static void refusals(SeasonMovement movement, Clubs clubs, int season, OptionalInt user,
                                 List<NewsItem> news) {
        for (int club : movement.refusedGrading()) {
            if (user.isEmpty() || user.getAsInt() != club) {
                continue;
            }
            news.add(new NewsItem(season, 24, clubs.club(club).name()
                    + " stay down: their ground isn't up to the division above"));
        }
    }

    /**
     * Applies promotion and relegation to everything that follows a club's division: its following, its staff and its
     * parachute.
     */
    static Career change(Career career, Clubs clubs, SeasonMovement movement,
                                   Map<Integer, Division> divisions, List<NewsItem> news) {
        int season = career.season();
        Money money = career.money();
        Map<Integer, Popularity> popularity = new HashMap<>(money.popularity());
        Map<Integer, StaffBudget> staff = new HashMap<>(money.staff());
        Map<Integer, ClubFinances> finances = new HashMap<>(money.finances());
        for (ClubMove move : movement.moves()) {
            int club = move.clubId();
            Popularity liked = popularity.getOrDefault(club, Popularity.ORDINARY);
            switch (move.reason()) {
                case PROMOTED -> popularity.put(club, liked.promoted());
                case RELEGATED -> {
                    popularity.put(club, liked.relegated());
                    if (move.from() == Division.ONE) {
                        finances.put(club, FinanceEngine.relegatedFromTop(finances.get(club), season));
                    }
                }
                case REGION_TRANSFER -> {
                }
            }
            StaffBudget spending = staff.get(club);
            staff.put(club, spending == null ? StaffBudget.standard(move.to()) : spending.movedTo(move.from(), move.to()));
            if (move.reason() != ClubMove.Reason.REGION_TRANSFER) {
                news.add(new NewsItem(season, 24, clubs.club(club).name()
                        + (move.reason() == ClubMove.Reason.PROMOTED ? " are promoted to " : " are relegated to ")
                        + move.to().label()));
            }
        }
        // The computer keeps the standard, raised by what it has to spare, so a club the user has left goes back to it
        Set<Integer> userClubs = CoachingStaff.businesses(career);
        Map<Integer, Long> wageBills = career.market().contracts().stream()
                .collect(Collectors.groupingBy(Contract::clubId, Collectors.summingLong(Contract::annualWage)));
        for (var entry : divisions.entrySet()) {
            int club = entry.getKey();
            if (!userClubs.contains(club) && staff.containsKey(club)) {
                ClubFinances held = finances.get(club);
                staff.put(club, held == null ? StaffBudget.standard(entry.getValue())
                        : ComputerClubPolicy.staff(entry.getValue(), held, wageBills.getOrDefault(club, 0L)));
            }
        }
        return career.withMoney(money.withPopularity(popularity).withStaff(staff).withFinances(finances));
    }
}
