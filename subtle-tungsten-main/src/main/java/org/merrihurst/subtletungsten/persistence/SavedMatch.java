package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.scorekeeping.InningsStatus;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A match as it's saved. These records, rather than the domain classes, define the saved format, so that refactoring
 * the domain doesn't silently change it. Renaming, adding or removing a component here, or renaming a constant of one
 * of the enums used, stops old matches loading: that needs a new {@link MatchMapper#FORMAT_VERSION}.
 * <p>
 * Version 1 kept the whole match as one of these. Version 2 splits it into a {@link MatchRow}, an {@link InningsRow}
 * for each innings and a {@link SavedOver} for each over, so a save needn't write the overs already saved. This record
 * is what they're put back together into, and what version 1 is read as, so the matches saved before can be moved
 * into the rows.
 * <p>
 * Teams are referred to by id, and players by name within their side. Anything that can be worked out from the overs,
 * such as the score, isn't saved.
 *
 * @param toss      the toss, or {@code null} until the coin has been tossed
 * @param inningses in the order played
 */
public record SavedMatch(long id, MatchType type, SavedToss toss, SavedTeam playerTeam, SavedTeam opposingTeam,
                         List<SavedInnings> inningses) {

    // The nested records and this one refuse a null that no match could have, so that decoding a damaged save fails
    // as it's read, rather than somewhere later
    public SavedMatch {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(playerTeam, "playerTeam");
        Objects.requireNonNull(opposingTeam, "opposingTeam");
        inningses = List.copyOf(inningses);
    }

    /**
     * A match's own row in version 2: everything but its inningses.
     *
     * @param toss the toss, or {@code null} until the coin has been tossed
     */
    public record MatchRow(long id, MatchType type, SavedToss toss, SavedTeam playerTeam, SavedTeam opposingTeam) {
        public MatchRow {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(playerTeam, "playerTeam");
            Objects.requireNonNull(opposingTeam, "opposingTeam");
        }
    }

    /**
     * An innings' row in version 2: everything but its overs. The part-over is here, not with the overs, as it
     * changes with every ball.
     *
     * @param partOver   {@code null} unless an over has been stopped part way through
     * @param runsToWin  {@code null} unless the innings is a chase
     * @param aggression by batter's name; any batter not listed is neutral
     */
    public record InningsRow(long battingTeamId, long bowlingTeamId, SavedPartOver partOver, InningsStatus status,
                             boolean declared, Integer runsToWin, int maxOvers,
                             Map<String, BattingAggression> aggression) {
        public InningsRow {
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(aggression, "aggression");
            if (aggression.containsValue(null)) {
                throw new IllegalArgumentException("A batter listed needs an aggression");
            }
        }
    }

    /**
     * @param battingFirstTeamId {@code null} if the user won and has yet to choose
     */
    public record SavedToss(Toss.Coin landed, long winnerTeamId, Long battingFirstTeamId) {
        public SavedToss {
            Objects.requireNonNull(landed, "landed");
        }
    }

    /**
     * An XI, saved in full so a match keeps its players even if the squads change.
     *
     * @param wicketkeeper the keeper's name, or {@code null} if the side has none
     * @param players      in batting order
     */
    public record SavedTeam(long id, String name, String wicketkeeper, List<SavedPlayer> players) {
        public SavedTeam {
            Objects.requireNonNull(name, "name");
            players = List.copyOf(players);
        }
    }

    public record SavedPlayer(String name, SavedBatting batting, SavedBowling bowling, boolean wicketkeeper, int form,
                              SavedFielding fielding) {
        public SavedPlayer {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(batting, "batting");
            Objects.requireNonNull(bowling, "bowling");
            Objects.requireNonNull(fielding, "fielding");
        }
    }

    public record SavedBatting(int overallRating, int seamAbility, int spinAbility, int aggressiveAbility,
                               int defensiveAbility, BattingHand hand) {
        public SavedBatting {
            Objects.requireNonNull(hand, "hand");
        }
    }

    public record SavedBowling(int overallRating, BowlingArm arm, BowlingStyle style, int speedInMph) {
        public SavedBowling {
            Objects.requireNonNull(arm, "arm");
            Objects.requireNonNull(style, "style");
        }
    }

    public record SavedFielding(int fielding, int keeping) {
    }

    /**
     * @param partOver   {@code null} unless an over has been stopped part way through
     * @param runsToWin  {@code null} unless the innings is a chase
     * @param aggression by batter's name; any batter not listed is neutral
     */
    public record SavedInnings(long battingTeamId, long bowlingTeamId, List<SavedOver> overs, SavedPartOver partOver,
                               InningsStatus status, boolean declared, Integer runsToWin, int maxOvers,
                               Map<String, BattingAggression> aggression) {
        public SavedInnings {
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(aggression, "aggression");
            overs = List.copyOf(overs);
            if (aggression.containsValue(null)) {
                throw new IllegalArgumentException("A batter listed needs an aggression");
            }
        }
    }

    public record SavedOver(String bowler, List<SavedBall> balls, String nextOverStriker, String nextOverNonStriker) {
        public SavedOver {
            Objects.requireNonNull(bowler, "bowler");
            balls = List.copyOf(balls);
        }
    }

    public record SavedPartOver(String bowler, List<SavedBall> balls, String striker, String nonStriker) {
        public SavedPartOver {
            Objects.requireNonNull(bowler, "bowler");
            balls = List.copyOf(balls);
        }
    }

    public record SavedBall(int runs, boolean wicket, String batter, WicketType wicketType, String fielder, Extra extra,
                            String nonStriker, boolean nonStrikerOut, SavedMissedChance missed) {
    }

    public record SavedMissedChance(WicketType type, String fielder) {
        public SavedMissedChance {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(fielder, "fielder");
        }
    }
}
