package org.merrihurst.subtletungsten.model.players;

import java.util.List;
import java.util.function.BiFunction;
import java.util.stream.IntStream;

/**
 * Builds players for tests, so that a test says only what matters to it and a new rating is defaulted here rather
 * than in every test that makes a player.
 * <p>
 * A player starts as a right-handed batter rated 50 and a right-arm medium-fast bowler rated 50, with average
 * fielding, no form, and not keeping wicket. Each method replaces one of those. A single trait, such as
 * {@link Builder#accuracy}, overrides that trait of the batting or bowling, whichever order they're chosen in.
 */
public final class Players {

    /** The rating a player bats and bowls at unless a test says otherwise. */
    public static final int DEFAULT_RATING = 50;

    private Players() {
    }

    /**
     * @return a builder for a player of that name, starting from the defaults
     */
    public static Builder named(String name) {
        return new Builder(name);
    }

    /**
     * @return a player of that name with every default
     */
    public static Player player(String name) {
        return named(name).build();
    }

    /**
     * @param prefix what each name starts with, followed directly by the player's number, from 1
     * @param count  how many players
     * @param like   given each player's number and builder, as {@link #named} starts it, changes the builder before
     *               it's built
     * @return the players, in order
     */
    public static List<Player> numbered(String prefix, int count, BiFunction<Integer, Builder, Builder> like) {
        return IntStream.rangeClosed(1, count).mapToObj(i -> like.apply(i, named(prefix + i)).build()).toList();
    }

    public static final class Builder {
        private final String name;
        private BattingAttributes batting = new BattingAttributes(DEFAULT_RATING);
        private BowlingAttributes bowling = new BowlingAttributes(DEFAULT_RATING);
        private boolean wicketkeeper;
        private int form;
        private FieldingAttributes fielding = FieldingAttributes.AVERAGE;
        private CaptaincyAttributes captaincy = CaptaincyAttributes.AVERAGE;
        private BattingPreference preference = BattingPreference.NONE;
        // Single traits, applied over the batting and bowling when built, so they hold whichever is chosen first
        private Integer accuracy;
        private Integer movement;
        private Integer running;
        private Integer power;
        private Integer shortBall;
        private Integer composure;
        private Integer stamina;
        private Integer death;

        private Builder(String name) {
            this.name = name;
        }

        /**
         * A right-handed batter whose abilities and traits all equal the rating.
         */
        public Builder batting(int rating) {
            return batting(new BattingAttributes(rating));
        }

        /**
         * A batter whose abilities and traits all equal the rating.
         */
        public Builder batting(int rating, BattingHand hand) {
            return batting(new BattingAttributes(rating, hand));
        }

        public Builder batting(BattingAttributes attributes) {
            this.batting = attributes;
            return this;
        }

        /**
         * A right-arm medium-fast bowler whose accuracy and movement equal the rating.
         */
        public Builder bowling(int rating) {
            return bowling(new BowlingAttributes(rating));
        }

        /**
         * A bowler at their style's typical speed, whose accuracy and movement equal the rating.
         */
        public Builder bowling(int rating, BowlingArm arm, BowlingStyle style) {
            return bowling(new BowlingAttributes(rating, arm, style));
        }

        /**
         * A bowler whose accuracy and movement equal the rating.
         */
        public Builder bowling(int rating, BowlingArm arm, BowlingStyle style, int speedInMph) {
            return bowling(new BowlingAttributes(rating, arm, style, speedInMph));
        }

        public Builder bowling(BowlingAttributes attributes) {
            this.bowling = attributes;
            return this;
        }

        /**
         * How consistently they hit their line and length, in place of whatever their bowling says.
         */
        public Builder accuracy(int rating) {
            this.accuracy = rating;
            return this;
        }

        /**
         * How much they move the ball, in place of whatever their bowling says.
         */
        public Builder movement(int rating) {
            this.movement = rating;
            return this;
        }

        /**
         * Their running between the wickets, in place of whatever their batting says.
         */
        public Builder running(int rating) {
            this.running = rating;
            return this;
        }

        /**
         * How far they favour boundaries over rotating the strike, in place of whatever their batting says.
         */
        public Builder power(int rating) {
            this.power = rating;
            return this;
        }

        /**
         * Their ability against the short ball, in place of whatever their batting says.
         */
        public Builder shortBall(int rating) {
            this.shortBall = rating;
            return this;
        }

        /**
         * Their composure, in place of whatever their batting says.
         */
        public Builder composure(int rating) {
            this.composure = rating;
            return this;
        }

        /**
         * Their stamina, in place of whatever their bowling says.
         */
        public Builder stamina(int rating) {
            this.stamina = rating;
            return this;
        }

        /**
         * Their bowling at the death, in place of whatever their bowling says.
         */
        public Builder death(int rating) {
            this.death = rating;
            return this;
        }

        public Builder keeper() {
            return keeper(true);
        }

        public Builder keeper(boolean keeps) {
            this.wicketkeeper = keeps;
            return this;
        }

        public Builder form(int points) {
            this.form = points;
            return this;
        }

        public Builder fielding(FieldingAttributes attributes) {
            this.fielding = attributes;
            return this;
        }

        /**
         * How they'd captain, if their side names them.
         */
        public Builder captaincy(int management, int tactics) {
            this.captaincy = new CaptaincyAttributes(management, tactics);
            return this;
        }

        /**
         * Preferring to bat in a role, as a career's batter may.
         */
        public Builder prefers(BattingRole role, int strength) {
            this.preference = new BattingPreference(role, strength);
            return this;
        }

        /**
         * Fielding at average speed.
         */
        public Builder fielding(int catching, int keeping) {
            return fielding(new FieldingAttributes(catching, keeping));
        }

        public Player build() {
            BattingAttributes bat = batting;
            BattingAttributes batted = new BattingAttributes(bat.overallRating(), bat.seamAbility(), bat.spinAbility(),
                    bat.aggressiveAbility(), bat.defensiveAbility(), bat.hand(), or(running, bat.runningAbility()),
                    or(power, bat.powerAbility()), or(shortBall, bat.shortBallAbility()),
                    or(composure, bat.composure()));
            BowlingAttributes bowl = bowling;
            BowlingAttributes bowled = new BowlingAttributes(bowl.overallRating(), bowl.arm(), bowl.style(),
                    bowl.speedInMph(), or(accuracy, bowl.accuracy()), or(movement, bowl.movement()),
                    or(stamina, bowl.stamina()), or(death, bowl.death()));
            return new Player(name, batted, bowled, wicketkeeper, form, fielding, captaincy, preference);
        }

        private static int or(Integer chosen, int otherwise) {
            return chosen == null ? otherwise : chosen;
        }
    }
}
