package org.merrihurst.subtletungsten.league.commerce;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CoachingStaff;
import org.merrihurst.subtletungsten.league.coaches.CoachMarket;
import org.merrihurst.subtletungsten.league.coaches.Coaches;
import org.merrihurst.subtletungsten.league.coaches.Coaching;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.league.Coach;
import org.merrihurst.subtletungsten.model.league.CoachContract;
import org.merrihurst.subtletungsten.model.league.CoachRole;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.repository.CareerRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The user's coaches, and the free ones they could hire instead.
 */
@Component
public class CoachService {

    private final CareerRepository careers;

    public CoachService(CareerRepository careers) {
        this.careers = careers;
    }

    /**
     * A free coach, the least they'd work for at the user's club, and what they'd do there.
     */
    public record Candidate(Coach coach, long demand, String effect) {
    }

    /**
     * One role at the user's club.
     *
     * @param current   the club's coach in the role, if it has one
     * @param effect    what they do, against the usual coach at the club's level
     * @param severance what letting them go would cost this week
     * @param pool      the free coaches of the role, the most skilled first
     */
    public record Post(CoachRole role, Optional<Coach> current, Optional<CoachContract> contract, String effect,
                       long severance, int usualSkill, List<Candidate> pool) {
    }

    public record Report(List<Post> posts, boolean embargoed) {
    }

    public static Report report(Career career) {
        int club = Edits.club(career);
        Coaches coaches = career.coaches();
        Division division = career.competition().divisions().get(club);
        List<Post> posts = new ArrayList<>();
        for (CoachRole role : CoachRole.values()) {
            Optional<Coach> current = coaches.employedBy(club, role);
            posts.add(new Post(role, current, coaches.contract(club, role),
                    effect(role, current.map(Coach::skill).orElse(CoachMarket.typicalSkill(division)), division),
                    current.map(c -> CoachingStaff.severance(career, club, c)).orElse(0L),
                    CoachMarket.typicalSkill(division),
                    coaches.pool(role).stream().map(c -> new Candidate(c, CoachMarket.demand(c, division),
                            effect(role, c.skill(), division))).toList()));
        }
        return new Report(List.copyOf(posts), career.money().finances().get(ClubIds.clubOf(club)).embargoed());
    }

    /**
     * @return what a coach of this skill in the role would do at a club at this level, against the usual coach
     */
    static String effect(CoachRole role, int skill, Division division) {
        Map<CoachRole, Integer> skills = new EnumMap<>(CoachRole.class);
        skills.put(role, skill);
        Coaching coaching = Coaching.of(skills, division);
        long growth = Math.round((coaching.growth(role) - 1) * 100);
        String what = switch (role) {
            case HEAD -> "Fielding and keeping";
            case BATTING -> "Batting";
            case BOWLING -> "Bowling";
        };
        String grows = growth == 0 ? what + " come on as usual"
                : what + " come on " + Math.abs(growth) + "% " + (growth > 0 ? "faster" : "slower") + " than usual";
        if (role != CoachRole.HEAD) {
            return grows.replace(" come on", " comes on") + ".";
        }
        double lift = coaching.formLift();
        String form = Math.abs(lift) < 0.05 ? "form is as usual"
                : String.format(Locale.UK, "form is %+.1f a match", lift);
        return grows + ", and " + form + ".";
    }

    /**
     * Hires a free coach in place of the user's in that role, who's paid their severance.
     *
     * @throws IllegalArgumentException if they won't come, the club can't pay, or the staff would cost more than the
     *                                  board allows
     */
    public void hire(UUID clientId, int coachId, long wage, int seasons) {
        Edits.edit(careers, clientId, career -> hire(career, coachId, wage, seasons));
    }

    /**
     * The coaches are staff, so a hire that takes the staff's cost past what the board allows is refused, as setting
     * the lines would be, unless it costs less than before.
     */
    static Career hire(Career career, int coachId, long wage, int seasons) {
        int club = Edits.club(career);
        Career hired = CoachingStaff.hire(career, club, coachId, wage, seasons);
        long before = career.money().staff().get(club).total();
        long after = hired.money().staff().get(club).total();
        long ceiling = StaffService.ceiling(career, club);
        if (after > ceiling && after > before) {
            throw new IllegalArgumentException("The board allows no more than " + String.format(Locale.UK, "£%,d",
                    ceiling) + " a year on staff");
        }
        return hired;
    }
}
