package org.merrihurst.subtletungsten.model.players;

import java.util.Objects;

/**
 * Where in the order a batter likes to bat, and how much it matters to them: in their role they play a little above
 * themselves, and out of it below, the more so the further out and the stronger the preference (see
 * {@link #ratingPoints}). Only a career's players have one; anyone else has {@link #NONE}, which bats exactly as every
 * batter did before preferences counted. {@code docs/batting-roles.md} has the design.
 *
 * @param role     the role they prefer, or {@code null} for {@link #NONE}
 * @param strength how much it matters, from 1, hardly at all, to 100, a great deal; 0 for {@link #NONE}
 */
public record BattingPreference(BattingRole role, int strength) {

    /**
     * The rating points a batter of the strongest preference plays above themselves in their role. It's modest, as
     * the role is what they're used to rather than a skill of its own.
     */
    public static final double IN_ROLE_POINTS = 1;

    /**
     * The rating points a batter of the strongest preference plays below themselves for each role they're away from
     * theirs, so that an opener of the strongest preference sent in at nine is down 4.5 points: about what a day's
     * form can be, and more than a captain's management is worth. Out of role costs more than in role gains, as being
     * asked to do a job they're not used to unsettles a batter more than doing their usual one settles them.
     */
    public static final double OUT_OF_ROLE_POINTS = 1.5;

    /**
     * The strongest preference.
     */
    public static final int MOST = 100;

    /**
     * No preference: they bat alike wherever they go in, as everyone outside a career does.
     */
    public static final BattingPreference NONE = new BattingPreference(null, 0);

    public BattingPreference {
        if (strength < 0 || strength > MOST) {
            throw new IllegalArgumentException("A preference's strength is from 0 to " + MOST + ": " + strength);
        }
        if ((role == null) != (strength == 0)) {
            throw new IllegalArgumentException("Only a preference for a role has a strength: " + role + ", "
                    + strength);
        }
    }

    /**
     * @return whether they have no preference, so bat alike wherever they go in
     */
    public boolean none() {
        return role == null;
    }

    /**
     * @param position where they bat in the order, from 1 for the first opener
     * @return the rating points they play above themselves there, or below if negative. 0 for no preference
     */
    public double ratingPoints(int position) {
        if (none()) {
            return 0;
        }
        int steps = role.stepsFrom(BattingRole.at(position));
        double share = strength / (double) MOST;
        return steps == 0 ? IN_ROLE_POINTS * share : -OUT_OF_ROLE_POINTS * steps * share;
    }

    /**
     * @return how strong the preference is, in a word: "mild", "firm" or "strong"
     */
    public String strengthInWords() {
        return strength < 34 ? "mild" : strength < 67 ? "firm" : "strong";
    }

    /**
     * @return the preference in words, such as "Strong preference for opening", or "No preference" for none
     */
    public String inWords() {
        if (none()) {
            return "No preference";
        }
        String words = strengthInWords();
        return Character.toUpperCase(words.charAt(0)) + words.substring(1) + " preference for "
                + Objects.requireNonNull(role).batting();
    }
}
