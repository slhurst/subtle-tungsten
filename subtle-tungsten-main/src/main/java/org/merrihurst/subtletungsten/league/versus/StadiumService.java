package org.merrihurst.subtletungsten.league.versus;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.NewsItem;
import org.merrihurst.subtletungsten.league.commerce.Edits;
import org.merrihurst.subtletungsten.league.commerce.Labels;
import org.merrihurst.subtletungsten.league.commerce.UserFinance;
import org.merrihurst.subtletungsten.league.finance.BuildingPlan;
import org.merrihurst.subtletungsten.league.finance.BuildingProject;
import org.merrihurst.subtletungsten.league.finance.BuildingWork;
import org.merrihurst.subtletungsten.league.finance.ClubFinances;
import org.merrihurst.subtletungsten.league.finance.ComputerClubPolicy;
import org.merrihurst.subtletungsten.league.finance.FinanceEngine;
import org.merrihurst.subtletungsten.league.finance.GroundRequirement;
import org.merrihurst.subtletungsten.league.finance.Stadium;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.Stand;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The user's ground: what they can build, what it costs and how long it takes, how they can pay, and what the division
 * above asks of a ground.
 */
@Component
public class StadiumService {

    static final int[] EXTENSIONS = {500, 1_000, 2_500};
    static final int[] NEW_STANDS = {1_000, 2_500};
    static final int[] BOXES = {2, 5};
    private static final List<String> STAND_NAMES = List.of("Main Stand", "Pavilion End", "North Stand", "South Stand",
            "East Stand", "West Stand", "Members' Stand", "Family Stand");

    private final CareerRepository careers;

    public StadiumService(CareerRepository careers) {
        this.careers = careers;
    }

    /**
     * How the user pays.
     */
    public enum Funding {
        /** From the bank balance only. */
        CASH,
        /** From the balance as far as it goes and a bank loan for the rest. */
        SHORTFALL,
        /** By a bank loan for all of it, keeping the cash. */
        LOAN
    }

    /**
     * Something the user could build now.
     *
     * @param key the form's name for it
     */
    public record Option(String key, String label, BuildingProject project, long cost, int weeks) {
    }

    /**
     * One of the requirements of the division above, and whether the ground meets it.
     */
    public record Need(String what, String have, String need, boolean met) {
    }

    /**
     * @param target  the division whose grading is shown, which is the next one up (or the club's own at the top)
     * @param options what could be built
     * @param works   what's being built, and how long it has to go
     */
    public record Report(Ground ground, int openCapacity, Division target, List<Need> needs, List<BuildingWork> works,
                         List<Option> options, long balance, long borrowingLimit, boolean embargoed) {
    }

    /**
     * @return the division whose ground grading matters to a club in this one: the next one up
     */
    static Division target(Division division) {
        return switch (division) {
            case ONE, TWO -> Division.ONE;
            case THREE -> Division.TWO;
            case FOUR -> Division.THREE;
            case NATIONAL_NORTH, NATIONAL_SOUTH -> Division.FOUR;
            case WOMEN_PREMIER, WOMEN_CHAMPIONSHIP -> Division.WOMEN_PREMIER;
            case WOMEN_NORTH, WOMEN_SOUTH -> Division.WOMEN_CHAMPIONSHIP;
        };
    }

    public static Report report(Career career) {
        int club = Edits.club(career);
        Stadium stadium = career.money().stadiums().get(club);
        ClubFinances finances = career.money().finances().get(ClubIds.clubOf(club));
        Division division = career.competition().divisions().get(club);
        Division target = target(division);
        GroundRequirement requirement = GroundGrading.STANDARD.requirementOf(target);
        Ground ground = stadium.ground();
        List<Need> needs = List.of(
                new Need("Seats", String.format(Locale.UK, "%,d", ground.capacity()),
                        String.format(Locale.UK, "%,d", requirement.capacity()),
                        ground.capacity() >= requirement.capacity()),
                new Need("Floodlights", ground.floodlights() ? "Yes" : "No", requirement.floodlights() ? "Yes" : "No",
                        ground.floodlights() || !requirement.floodlights()),
                new Need("Pavilion standard", String.valueOf(ground.pavilion()),
                        String.valueOf(requirement.pavilion()), ground.pavilion() >= requirement.pavilion()));
        return new Report(ground, stadium.openCapacity(), target, needs, stadium.works(), options(stadium),
                finances.balance(), FinanceEngine.borrowingLimit(finances, division), finances.embargoed());
    }

    static List<Option> options(Stadium stadium) {
        List<Option> options = new ArrayList<>();
        int pavilion = stadium.ground().pavilion();
        for (Stand stand : stadium.ground().stands()) {
            for (int seats : EXTENSIONS) {
                add(options, stadium, BuildingProject.extendStand(stand.name(), seats), pavilion);
            }
        }
        List<String> used = stadium.ground().stands().stream().map(Stand::name).toList();
        STAND_NAMES.stream().filter(n -> !used.contains(n)).findFirst().ifPresent(name -> {
            for (int seats : NEW_STANDS) {
                add(options, stadium, BuildingProject.newStand(name, seats), pavilion);
            }
        });
        add(options, stadium, BuildingProject.floodlights(), pavilion);
        for (int boxes : BOXES) {
            add(options, stadium, BuildingProject.hospitality(boxes), pavilion);
        }
        add(options, stadium, BuildingProject.pavilion(), pavilion);
        return options;
    }

    private static void add(List<Option> options, Stadium stadium, BuildingProject project, int pavilion) {
        if (stadium.canStart(project)) {
            options.add(new Option(key(project), capital(Labels.project(project)), project, project.cost(pavilion),
                    project.weeks(pavilion)));
        }
    }

    private static String capital(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    static String key(BuildingProject project) {
        return project.kind() + "|" + (project.stand() == null ? "" : project.stand()) + "|" + project.amount();
    }

    /**
     * Starts the work, paying as the user says.
     *
     * @throws IllegalArgumentException if it isn't on offer, or the club can't pay or borrow enough
     */
    public void build(UUID clientId, String key, Funding funding) {
        Edits.edit(careers, clientId, career -> build(career, key, funding));
    }

    static Career build(Career career, String key, Funding funding) {
        int club = Edits.club(career);
        Stadium stadium = career.money().stadiums().get(club);
        ClubFinances finances = career.money().finances().get(ClubIds.clubOf(club));
        Division division = career.competition().divisions().get(club);
        Option option = options(stadium).stream().filter(o -> o.key().equals(key)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("That can't be built now"));
        if (finances.embargoed()) {
            throw new IllegalArgumentException("A club in administration can't start building");
        }
        long cost = option.cost();
        long cash = Math.max(0, finances.balance());
        long borrow = switch (funding) {
            case CASH -> 0;
            case SHORTFALL -> Math.max(0, cost - cash);
            case LOAN -> cost;
        };
        if (borrow > FinanceEngine.borrowingLimit(finances, division)) {
            throw new IllegalArgumentException("The bank won't lend " + UserFinance.pounds(borrow));
        }
        if (finances.balance() + borrow < cost) {
            throw new IllegalArgumentException("The club can't afford " + UserFinance.pounds(cost));
        }
        ComputerClubPolicy.Built built = ComputerClubPolicy.build(new BuildingPlan(option.project(), cost, borrow),
                stadium, finances, division, career.season(), career.week());
        Map<Integer, Stadium> stadiums = new HashMap<>(career.money().stadiums());
        stadiums.put(club, built.stadium());
        Map<Integer, ClubFinances> all = new HashMap<>(career.money().finances());
        all.put(club, built.finances());
        return career.withMoney(career.money().withStadiums(stadiums).withFinances(all))
                .withNews(List.of(new NewsItem(career.season(), career.week(), "Work has started on "
                        + Labels.project(option.project()) + ", which will take " + option.weeks() + " weeks and cost "
                        + UserFinance.pounds(cost))));
    }
}
