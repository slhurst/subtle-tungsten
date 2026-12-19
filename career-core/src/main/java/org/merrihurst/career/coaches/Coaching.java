package org.merrihurst.career.coaches;

import org.merrihurst.career.model.CoachRole;
import org.merrihurst.career.model.Division;

import java.util.HashMap;
import java.util.Map;

/**
 * What a club's coaches do for its players, from each one's skill against what's usual at the club's level. With
 * {@link #STANDARD}, which coaches of the usual skill give, players develop and play exactly as they did before there
 * were coaches.
 *
 * @param head   the head coach's skill against the usual, in points, which lifts the side's form
 * @param points each role's coach's skill against the usual, the head coach's among them; a role not listed is the
 *               usual, so none is listed at 0
 */
public record Coaching(int head, Map<CoachRole, Integer> points) {

    /** Coaches of the usual skill, or none, which counts the same. */
    public static final Coaching STANDARD = new Coaching(0, Map.of());

    /** How much faster a player grows towards their potential for each point of a coach's skill above the usual. */
    static final double GROWTH_PER_POINT = 0.006;

    /** The most coaching speeds growth up or slows it down, as a share. */
    static final double MOST_GROWTH = 0.3;

    /** How much form, in rating points, the head coach adds for each point of their skill above the usual. */
    static final double FORM_PER_POINT = 0.03;

    /** The most form the head coach adds or takes away. */
    static final double MOST_FORM = 1.5;

    public Coaching {
        Map<CoachRole, Integer> kept = new HashMap<>();
        points.forEach((role, p) -> {
            if (p != 0) {
                kept.put(role, p);
            }
        });
        points = Map.copyOf(kept);
    }

    /**
     * @return what the coaches do at a club at this level
     */
    public static Coaching of(Coaches coaches, int clubId, CoachRoles roles, Division division) {
        Map<CoachRole, Integer> skills = new HashMap<>();
        for (CoachRole role : roles.all()) {
            coaches.employedBy(clubId, role).ifPresent(c -> skills.put(role, c.skill()));
        }
        return of(skills, roles, division);
    }

    /**
     * @param skills the skill of the club's coach in each role; a role not listed counts as the usual
     * @return what the coaches do at a club at this level
     */
    public static Coaching of(Map<CoachRole, Integer> skills, CoachRoles roles, Division division) {
        int usual = CoachMarket.typicalSkill(division);
        Map<CoachRole, Integer> points = new HashMap<>();
        skills.forEach((role, skill) -> points.put(role, skill - usual));
        return new Coaching(points.getOrDefault(roles.head(), 0), points);
    }

    /**
     * @return how much faster than usual the role's coach brings a player on towards their potential: exactly 1 for
     * a coach of the usual skill
     */
    public double growth(CoachRole role) {
        return 1 + Math.clamp(points.getOrDefault(role, 0) * GROWTH_PER_POINT, -MOST_GROWTH, MOST_GROWTH);
    }

    /**
     * @return the rating points of form the head coach adds to each player's form for a match: exactly 0 for a head
     * coach of the usual skill
     */
    public double formLift() {
        return Math.clamp(head * FORM_PER_POINT, -MOST_FORM, MOST_FORM);
    }
}
