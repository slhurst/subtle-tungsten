package org.merrihurst.subtletungsten.model;

/**
 * A match format, as data: how long the innings are, what the powerplay is and so on. The named formats are constants,
 * and {@link #limitedOvers} makes one of any number of overs. Rules that need a table of their own go by the
 * {@link Tempo} instead of the format.
 *
 * @param name           how the format is saved, so it mustn't change
 * @param label          what people call it
 * @param tempo          which tables and rules of thumb it's played by
 * @param maxOvers       the most overs in an innings, or {@link Integer#MAX_VALUE} if only time limits it
 * @param ballsPerOver   the legal balls in an over
 * @param powerplayOvers the powerplay's length in a full innings, or 0 if there's none
 * @param maxInningsesPerTeam how many times each side may bat
 * @param followOnLead   the lead that allows a follow-on, or 0 if there's none
 * @param fewestOvers    the fewest overs the side batting second must be able to face for a limited-overs match to
 *                       have a result
 * @param days           how many days the match is scheduled for, or 0 if it isn't split into days
 * @param oversPerDay    how many overs are bowled in a day, or 0 if the match isn't split into days
 */
public record MatchType(String name, String label, Tempo tempo, int maxOvers, int ballsPerOver, int powerplayOvers,
                        int fewestOvers, int maxInningsesPerTeam, int days, int oversPerDay, int followOnLead) {

    /**
     * How a format is played, which is what decides the odds, the rules of thumb and the constants fitted to the engine.
     * A new format takes the tempo nearest its length, so it needs no tables of its own.
     */
    public enum Tempo {
        /**
         * Multi-day cricket.
         */
        LONG,
        /**
         * An innings long enough to build, as in a 50-over match.
         */
        ONE_DAY,
        /**
         * An innings to be attacked throughout, as in a T20.
         */
        TWENTY20
    }

    /**
     * How many overs the ball of a multi-day match must bowl before the fielding side may take a new one.
     */
    public static final int OVERS_PER_TEST_BALL = 80;

    /**
     * The most overs of a limited-overs innings in a format set by the user, and the fewest.
     */
    public static final int FEWEST_SET_OVERS = 5;
    public static final int MOST_SET_OVERS = 50;

    /**
     * The longest format of the user's setting that's played at a T20's tempo.
     */
    private static final int LONGEST_TWENTY20 = 25;

    private static final String SET_OVERS_PREFIX = "OVERS_";

    public static final MatchType TEST = multiDay("TEST", "Test", 5, 90, 200);
    /**
     * The county game's first-class match. It's played as a Test is, but over four days of 96 overs, the county game's
     * daily minimum, as a four-day side needs the extra overs to force a result.
     */
    public static final MatchType FOUR_DAY = multiDay("FOUR_DAY", "Four-day", 4, 96, 150);
    public static final MatchType FIFTY_OVER = limited("FIFTY_OVER", "50 overs", Tempo.ONE_DAY, 50, 6, 10, 20);
    public static final MatchType TWENTY_OVER = limited("TWENTY_OVER", "T20", Tempo.TWENTY20, 20, 6, 6, 5);
    public static final MatchType T10 = limited("T10", "T10", Tempo.TWENTY20, 10, 6, 3, 5);
    /**
     * A hundred balls an innings, bowled as twenty overs of five: a bowler may bowl twenty balls, and the powerplay is
     * the first twenty-five. Unlike the real competition, ends change after every five and no bowler bowls ten in a row.
     */
    public static final MatchType HUNDRED = limited("HUNDRED", "The Hundred", Tempo.TWENTY20, 20, 5, 5, 5);

    /**
     * The over a side that settles a tied match (see {@link SuperOver}). It isn't one of the {@link #values()}, as
     * nobody chooses to play one.
     */
    public static final MatchType SUPER_OVER = limited("SUPER_OVER", "Super over", Tempo.TWENTY20, 1, 6, 0, 1);

    public MatchType {
        if (maxOvers < 1 || ballsPerOver < 1) {
            throw new IllegalArgumentException("A format needs overs of at least one ball, not " + maxOvers
                    + " overs of " + ballsPerOver);
        }
    }

    /**
     * @return a one-innings format of this many six-ball overs, with a powerplay in proportion to a T20's or a 50-over
     * match's. Twenty and fifty overs give {@link #TWENTY_OVER} and {@link #FIFTY_OVER} themselves.
     * @throws IllegalArgumentException if the overs are fewer than {@link #FEWEST_SET_OVERS} or more than
     *                                  {@link #MOST_SET_OVERS}
     */
    public static MatchType limitedOvers(int overs) {
        if (overs < FEWEST_SET_OVERS || overs > MOST_SET_OVERS) {
            throw new IllegalArgumentException("Overs must be from " + FEWEST_SET_OVERS + " to " + MOST_SET_OVERS
                    + ", not " + overs);
        }
        if (overs == TWENTY_OVER.maxOvers) {
            return TWENTY_OVER;
        }
        if (overs == FIFTY_OVER.maxOvers) {
            return FIFTY_OVER;
        }
        boolean short20 = overs <= LONGEST_TWENTY20;
        MatchType like = short20 ? TWENTY_OVER : FIFTY_OVER;
        return limited(SET_OVERS_PREFIX + overs, overs + " overs", like.tempo, overs, 6,
                overs * like.powerplayOvers / like.maxOvers, Math.min(like.fewestOvers, overs));
    }

    /**
     * @return the format with this {@link #name()}, which is how it's saved and posted by forms
     * @throws IllegalArgumentException if there's no such format
     */
    public static MatchType valueOf(String name) {
        for (MatchType type : values()) {
            if (type.name.equals(name)) {
                return type;
            }
        }
        if (SUPER_OVER.name.equals(name)) {
            return SUPER_OVER;
        }
        if (name.startsWith(SET_OVERS_PREFIX)) {
            MatchType type = limitedOvers(Integer.parseInt(name.substring(SET_OVERS_PREFIX.length())));
            if (type.name.equals(name)) {
                return type;
            }
        }
        throw new IllegalArgumentException("No match type " + name);
    }

    /**
     * @return the formats with names of their own, leaving out those of a set number of overs
     */
    public static MatchType[] values() {
        return new MatchType[]{TEST, FOUR_DAY, FIFTY_OVER, TWENTY_OVER, T10, HUNDRED};
    }

    private static MatchType multiDay(String name, String label, int days, int oversPerDay, int followOnLead) {
        return new MatchType(name, label, Tempo.LONG, Integer.MAX_VALUE, 6, 0, 0, 2, days, oversPerDay,
                followOnLead);
    }

    private static MatchType limited(String name, String label, Tempo tempo, int overs, int ballsPerOver,
                                     int powerplayOvers, int fewestOvers) {
        return new MatchType(name, label, tempo, overs, ballsPerOver, powerplayOvers, fewestOvers, 1, 0, 0, 0);
    }

    /**
     * The first-innings lead that lets the side batting first make the other follow on. The laws scale it with the
     * length of the match: 200 runs for five days or more, 150 for three or four, 100 for two and 75 for one.
     *
     * @return the lead in runs, or 0 if the format has no follow-on because each side bats only once
     */
    public int getFollowOnLead() {
        return followOnLead;
    }

    /**
     * @return the format as people call it, for display, e.g. {@code T20}
     */
    public String getLabel() {
        return label;
    }

    /**
     * @return {@link #name()}, for pages
     */
    public String getName() {
        return name;
    }

    public int getMaxOvers() {
        return maxOvers;
    }

    /**
     * @return how many legal balls a limited-overs innings has, or {@link Integer#MAX_VALUE} in a multi-day match
     */
    public int maxBalls() {
        return isMultiDay() ? Integer.MAX_VALUE : maxOvers * ballsPerOver;
    }

    /**
     * The laws of limited-overs cricket let each bowler bowl a fifth of the innings' overs, with one more when they
     * don't divide by five, so a side can always get through the innings with five bowlers. A multi-day match has no limit, even
     * when time running out has capped the innings' overs.
     *
     * @param inningsOvers the most overs the innings can last, which may be fewer than the format's when time is short
     * @return the most overs one bowler may bowl in the innings, or {@link Integer#MAX_VALUE} if there's no limit
     */
    public int maxOversPerBowler(int inningsOvers) {
        return isMultiDay() ? Integer.MAX_VALUE : Math.ceilDiv(inningsOvers, 5);
    }

    /**
     * How many overs old the ball is at the start of an over, if every new ball is taken as soon as it's due. Every
     * innings starts with a new ball, and:
     * <ul>
     *     <li>in a multi-day match the fielding side may take another once the old one has bowled {@link #OVERS_PER_TEST_BALL}
     *     overs. The fielding captain may keep the old one a while longer, which the engine's {@code NewBallRule}
     *     decides;</li>
     *     <li>a 50-over innings uses a new ball from each end, so each has bowled half the innings' overs;</li>
     *     <li>a T20 innings uses one ball throughout.</li>
     * </ul>
     *
     * @param oversBowled how many overs of the innings have been bowled
     */
    public int ballAge(int oversBowled) {
        return switch (tempo) {
            case LONG -> oversBowled % OVERS_PER_TEST_BALL;
            case ONE_DAY -> oversBowled / 2;
            case TWENTY20 -> oversBowled;
        };
    }

    /**
     * The short-pitched balls a bowler may bowl in an over before the umpire calls the next one a no-ball: two in
     * first-class and 50-over cricket, and one in a T20, as the ICC's playing conditions have it.
     */
    public int getBouncersPerOver() {
        return tempo == Tempo.TWENTY20 ? 1 : 2;
    }

    public int getMaxInningsesPerTeam() {
        return maxInningsesPerTeam;
    }

    /**
     * @return how many days the match is scheduled for, or 0 if it isn't split into days
     */
    public int getDays() {
        return days;
    }

    /**
     * @return how many days a pitch's wear is spread over, as {@code PitchSurface.at} wants it: a match not split into
     * days is played in one
     */
    public int pitchDays() {
        return isMultiDay() ? days : 1;
    }

    /**
     * @return how many overs are bowled in a day, or 0 if the match isn't split into days
     */
    public int getOversPerDay() {
        return oversPerDay;
    }

    /**
     * @return how many unsuccessful reviews each side may ask for in an innings: more in a Test, whose inningses are
     * far longer, and only one in a super over
     */
    public int reviewsPerInnings() {
        return isMultiDay() ? 3 : isSuperOver() ? 1 : 2;
    }

    /**
     * @return whether it's {@link #SUPER_OVER}
     */
    public boolean isSuperOver() {
        return equals(SUPER_OVER);
    }

    public boolean isMultiDay() {
        return days > 0;
    }

    /**
     * @return the {@link #name()}, as an enum's would be
     */
    @Override
    public String toString() {
        return name;
    }
}
