package org.merrihurst.subtletungsten.league.coaches;

import org.merrihurst.subtletungsten.model.league.CoachRole;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.Map;

/**
 * What a club's coaches do for its players, from each one's skill against what's usual at the club's level. With
 * {@link #STANDARD}, which coaches of the usual skill give, players develop and play exactly as they did before there
 * were coaches.
 *
 * @param head    the head coach's skill against the usual, in points
 * @param batting the batting coach's
 * @param bowling the bowling coach's
 */
public record Coaching(int head, int batting, int bowling) {

    /** Coaches of the usual skill, or none, which counts the same. */
    public static final Coaching STANDARD = new Coaching(0, 0, 0);

    /** How much faster a player grows towards their potential for each point of a coach's skill above the usual. */
    static final double GROWTH_PER_POINT = 0.006;

    /** The most coaching speeds growth up or slows it down, as a share. */
    static final double MOST_GROWTH = 0.3;

    /** How much form, in rating points, the head coach adds for each point of their skill above the usual. */
    static final double FORM_PER_POINT = 0.03;

    /** The most form the head coach adds or takes away. */
    static final double MOST_FORM = 1.5;

    /**
     * @return what the coaches do at a club at this level
     */
    public static Coaching of(Coaches coaches, int clubId, Division division) {
        return new Coaching(against(coaches, clubId, CoachRole.HEAD, division),
                against(coaches, clubId, CoachRole.BATTING, division),
                against(coaches, clubId, CoachRole.BOWLING, division));
    }

    private static int against(Coaches coaches, int clubId, CoachRole role, Division division) {
        return coaches.employedBy(clubId, role).map(c -> c.skill() - CoachMarket.typicalSkill(division)).orElse(0);
    }

    /**
     * @param skills the skill of the club's coach in each role; a role not listed counts as the usual
     * @return what the coaches do at a club at this level
     */
    public static Coaching of(Map<CoachRole, Integer> skills, Division division) {
        int usual = CoachMarket.typicalSkill(division);
        return new Coaching(skills.getOrDefault(CoachRole.HEAD, usual) - usual,
                skills.getOrDefault(CoachRole.BATTING, usual) - usual,
                skills.getOrDefault(CoachRole.BOWLING, usual) - usual);
    }

    /**
     * @return how much faster than usual the role's coach brings a player on towards their potential: exactly 1 for
     * a coach of the usual skill
     */
    public double growth(CoachRole role) {
        int points = switch (role) {
            case HEAD -> head;
            case BATTING -> batting;
            case BOWLING -> bowling;
        };
        return 1 + Math.clamp(points * GROWTH_PER_POINT, -MOST_GROWTH, MOST_GROWTH);
    }

    /**
     * @return the rating points of form the head coach adds to each player's form for a match: exactly 0 for a head
     * coach of the usual skill
     */
    public double formLift() {
        return Math.clamp(head * FORM_PER_POINT, -MOST_FORM, MOST_FORM);
    }
}
