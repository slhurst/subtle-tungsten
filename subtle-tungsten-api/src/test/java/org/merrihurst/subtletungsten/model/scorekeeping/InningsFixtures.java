package org.merrihurst.subtletungsten.model.scorekeeping;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds an innings with a given score for tests, by bowling real overs at it, so its runs, wickets and status come
 * about the way they do in play. For example, {@code innings(a, b, TEST).runs(300).wickets(10).build()} is a
 * completed innings of 300 all out.
 * <p>
 * Shared with other modules' tests through this module's test-jar.
 */
public final class InningsFixtures {
    private static final int BALLS_PER_OVER = 6;

    private InningsFixtures() {
    }

    /**
     * @return a builder for an innings by {@code batting} against {@code bowling}: by default no runs, no wickets and
     * complete
     */
    public static Builder innings(Team batting, Team bowling, MatchType type) {
        return new Builder(batting, bowling, type);
    }

    public static final class Builder {
        private enum End {COMPLETE, IN_PROGRESS, DECLARED}

        private final Team batting;
        private final Team bowling;
        private final MatchType type;
        private int runs;
        private int wickets;
        private Integer overs;
        private End end = End.COMPLETE;

        private Builder(Team batting, Team bowling, MatchType type) {
            this.batting = batting;
            this.bowling = bowling;
            this.type = type;
        }

        public Builder runs(int runs) {
            this.runs = runs;
            return this;
        }

        /**
         * All out (one fewer than the side's players) ends the innings on the last ball.
         */
        public Builder wickets(int wickets) {
            this.wickets = wickets;
            return this;
        }

        /**
         * @param overs how many overs to bowl, padded out with dot balls; by default, as few as the runs and wickets
         *              fit into
         */
        public Builder overs(int overs) {
            this.overs = overs;
            return this;
        }

        /**
         * Leaves the innings going after its last over, rather than ending it there.
         */
        public Builder inProgress() {
            this.end = End.IN_PROGRESS;
            return this;
        }

        /**
         * Has the batting side declare after its last over.
         */
        public Builder declared() {
            this.end = End.DECLARED;
            return this;
        }

        /**
         * Dot balls come first, then the runs (in 6s, then whatever is left over), then the wickets, each one bowling
         * the striker. So the last ball is a wicket if there are any, and an all-out innings ends on it.
         *
         * @throws IllegalArgumentException if the runs and wickets don't fit into the overs, or the innings wouldn't
         *                                  end up as asked, e.g. complete with nobody out and no overs bowled
         */
        public Innings build() {
            int allOut = batting.players().size() - 1;
            if (wickets < 0 || wickets > allOut || runs < 0) {
                throw new IllegalArgumentException(runs + "/" + wickets + " isn't a score");
            }
            if (wickets == allOut && end != End.COMPLETE) {
                throw new IllegalArgumentException("An innings that's all out is complete");
            }
            List<BallResult> balls = balls();
            int oversToBowl = overs != null ? overs : (balls.size() + BALLS_PER_OVER - 1) / BALLS_PER_OVER;
            if (oversToBowl > type.getMaxOvers()) {
                throw new IllegalArgumentException("A " + type + " innings has at most " + type.getMaxOvers() + " overs, not "
                        + oversToBowl);
            }
            if (balls.size() > oversToBowl * BALLS_PER_OVER) {
                throw new IllegalArgumentException(runs + "/" + wickets + " doesn't fit into " + oversToBowl + " overs");
            }
            List<BallResult> padded = new ArrayList<>();
            while (padded.size() + balls.size() < oversToBowl * BALLS_PER_OVER) {
                padded.add(new BallResult(0, false, null, null));
            }
            padded.addAll(balls);

            // An innings that isn't all out ends once its last over is bowled, as if the batting side ran out of time
            boolean endsAfterLastOver = end == End.COMPLETE && wickets < allOut;
            Innings innings = new Innings(bowling, batting, bowled -> endsAfterLastOver && bowled.size() == oversToBowl, type);
            bowl(innings, padded);
            if (end == End.DECLARED) {
                innings.declare();
            }

            if (innings.getOvers().size() != oversToBowl) {
                throw new IllegalArgumentException("A " + type + " innings of " + runs + "/" + wickets + " ended after "
                        + innings.getOvers().size() + " of its " + oversToBowl + " overs");
            }
            boolean complete = innings.getStatus() == InningsStatus.COMPLETE;
            if (complete != (end != End.IN_PROGRESS)) {
                throw new IllegalArgumentException("A " + type + " innings of " + runs + "/" + wickets + " in "
                        + oversToBowl + " overs can't be left " + end);
            }
            return innings;
        }

        /**
         * @return the balls that score the runs and take the wickets, with nobody facing them yet
         */
        private List<BallResult> balls() {
            List<BallResult> balls = new ArrayList<>();
            for (int i = 0; i < runs / 6; i++) {
                balls.add(new BallResult(6, false, null, null));
            }
            if (runs % 6 != 0) {
                balls.add(new BallResult(runs % 6, false, null, null));
            }
            for (int i = 0; i < wickets; i++) {
                balls.add(new BallResult(0, true, null, WicketType.BOWLED));
            }
            return balls;
        }

        /**
         * Bowls the balls in overs, from alternate ends by the last two in the bowling side, with the batters in order
         * and changing ends as they would in play.
         */
        private void bowl(Innings innings, List<BallResult> balls) {
            List<Player> order = batting.players();
            Player striker = order.get(0);
            Player nonStriker = order.get(1);
            int nextIn = 2;
            for (int start = 0; start < balls.size(); start += BALLS_PER_OVER) {
                Player bowler = bowling.players().get(bowling.players().size() - 1 - (start / BALLS_PER_OVER) % 2);
                ImmutableList.Builder<BallResult> over = ImmutableList.builder();
                for (BallResult ball : balls.subList(start, start + BALLS_PER_OVER)) {
                    over.add(new BallResult(ball.runs(), ball.wicket(), striker, ball.wicketType()));
                    if (ball.wicket()) {
                        striker = nextIn < order.size() ? order.get(nextIn++) : null;
                    } else if (ball.runs() % 2 == 1) {
                        Player crossed = striker;
                        striker = nonStriker;
                        nonStriker = crossed;
                    }
                }
                // The batters change ends between overs; once all out, nobody is on strike
                innings.addOver(striker == null ? new Over(bowler, over.build(), null, nonStriker)
                        : new Over(bowler, over.build(), nonStriker, striker));
                Player crossed = striker;
                striker = nonStriker;
                nonStriker = crossed;
            }
        }
    }
}
