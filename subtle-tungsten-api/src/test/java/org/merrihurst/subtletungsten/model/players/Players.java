package org.merrihurst.subtletungsten.model.players;

import java.util.List;
import java.util.function.BiFunction;
import java.util.stream.IntStream;

/**
 * Builds players for tests, so that a test says only what matters to it and a new rating is defaulted here rather
 * than in every test that makes a player.
 * <p>
 * A player starts as a right-handed batter rated 50 and a right-arm medium-fast bowler rated 50, with average
 * fielding, no form, and not keeping wicket. Each method replaces one of those. The methods for a single trait, such
 * as {@link Builder#accuracy}, change only that trait of the batting or bowling chosen so far, so they come after it.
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
         * How consistently they hit their line and length, keeping the rest of their bowling.
         */
        public Builder accuracy(int rating) {
            BowlingAttributes b = bowling;
            return bowling(new BowlingAttributes(b.overallRating(), b.arm(), b.style(), b.speedInMph(), rating,
                    b.movement()));
        }

        /**
         * How much they move the ball, keeping the rest of their bowling.
         */
        public Builder movement(int rating) {
            BowlingAttributes b = bowling;
            return bowling(new BowlingAttributes(b.overallRating(), b.arm(), b.style(), b.speedInMph(), b.accuracy(),
                    rating));
        }

        /**
         * Their running between the wickets, keeping the rest of their batting.
         */
        public Builder running(int rating) {
            BattingAttributes b = batting;
            return batting(new BattingAttributes(b.overallRating(), b.seamAbility(), b.spinAbility(),
                    b.aggressiveAbility(), b.defensiveAbility(), b.hand(), rating, b.powerAbility(),
                    b.shortBallAbility()));
        }

        /**
         * How far they favour boundaries over rotating the strike, keeping the rest of their batting.
         */
        public Builder power(int rating) {
            BattingAttributes b = batting;
            return batting(new BattingAttributes(b.overallRating(), b.seamAbility(), b.spinAbility(),
                    b.aggressiveAbility(), b.defensiveAbility(), b.hand(), b.runningAbility(), rating,
                    b.shortBallAbility()));
        }

        /**
         * Their ability against the short ball, keeping the rest of their batting.
         */
        public Builder shortBall(int rating) {
            BattingAttributes b = batting;
            return batting(new BattingAttributes(b.overallRating(), b.seamAbility(), b.spinAbility(),
                    b.aggressiveAbility(), b.defensiveAbility(), b.hand(), b.runningAbility(), b.powerAbility(),
                    rating));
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
         * Fielding at average speed.
         */
        public Builder fielding(int catching, int keeping) {
            return fielding(new FieldingAttributes(catching, keeping));
        }

        public Player build() {
            return new Player(name, batting, bowling, wicketkeeper, form, fielding);
        }
    }
}
