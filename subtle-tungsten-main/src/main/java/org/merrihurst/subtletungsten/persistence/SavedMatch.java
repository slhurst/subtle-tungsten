package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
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
 * into the rows. Version 3 adds the weather to the {@link MatchRow}; nothing else changed, so a version 2 match is read
 * with {@link org.merrihurst.subtletungsten.model.MatchWeather#NEUTRAL neutral} weather, the weather it was played in,
 * and its row is written in version 3 the next time it's saved. Version 1 has no weather, so this record has none.
 * Version 4 adds bowlers' accuracy and movement, and version 5 batters' traits. A match saved before either is read
 * with the missing ratings equal to the player's overall bowling or batting rating (see {@link MatchMapper}). Version 6
 * adds the stoppages to the weather; a match saved before has none. Version 7 adds the appeal a ball may have had, with
 * any review of it. A ball saved before had none.
 * Version 8 adds the pitch to the {@link MatchRow}; a match saved before is read with a balanced pitch with no features,
 * the one it was played on. Version 9 adds the trajectory a ball may have had. A ball saved before had none.
 * Version 10 adds each innings' field changes and the fields kept for bowlers. An innings saved before had none.
 * Version 11 adds whether a field was adjusted by moving fielders. None saved before had been.
 * Version 12 adds fielders' speed. A player saved before is read as average, as nobody's speed was rated then.
 * Version 13 adds where a ball went once played. A ball saved before has none, and the page makes one up for it.
 * Version 14 adds the {@link SavedFitness} to the {@link MatchRow}, and to each innings the bowlers hurt. A match saved
 * before brought no tiredness in and had injuries off, and nobody had been hurt in an innings saved before.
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
     * A match's own row in version 3: everything but its inningses. Version 2's had no weather.
     *
     * @param toss the toss, or {@code null} until the coin has been tossed
     */
    public record MatchRow(long id, MatchType type, SavedToss toss, SavedTeam playerTeam, SavedTeam opposingTeam,
                           SavedWeather weather, SavedPitch pitch, SavedFitness fitness) {
        public MatchRow {
            Objects.requireNonNull(fitness, "fitness");
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(playerTeam, "playerTeam");
            Objects.requireNonNull(opposingTeam, "opposingTeam");
            Objects.requireNonNull(weather, "weather");
            Objects.requireNonNull(pitch, "pitch");
        }
    }

    /**
     * @param skies a sky for each day, first day first; a match played in a day has one
     */
    public record SavedWeather(List<Weather.Sky> skies, boolean dew, List<SavedStoppage> stoppages) {
        public SavedWeather {
            skies = List.copyOf(Objects.requireNonNull(skies, "skies"));
            stoppages = List.copyOf(Objects.requireNonNull(stoppages, "stoppages"));
        }
    }

    public record SavedStoppage(Stoppage.Cause cause, int from, int overs) {
        public SavedStoppage {
            Objects.requireNonNull(cause, "cause");
        }
    }

    public record SavedPitch(PitchType type, List<SavedFeature> features) {
        public SavedPitch {
            Objects.requireNonNull(type, "type");
            features = List.copyOf(Objects.requireNonNull(features, "features"));
        }
    }

    public enum FeatureKind {
        CRACK, LOW_PATCH, HIGH_SPOT
    }

    public record SavedFeature(FeatureKind kind, End end, double fromStumpsM, double lineCm, double lengthM,
                               double widthCm) {
        public SavedFeature {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(end, "end");
        }
    }

    /**
     * An innings' row, the same in versions 2 and 3: everything but its overs. The part-over is here, not with the
     * overs, as it changes with every ball.
     *
     * @param partOver   {@code null} unless an over has been stopped part way through
     * @param runsToWin  {@code null} unless the innings is a chase
     * @param aggression by batter's name; any batter not listed is neutral
     * @param fieldChanges the fields set, in the order of the balls they were set before
     * @param keptFields by bowler's name
     * @param unfit      the names of the bowlers who can't bowl in it, being hurt
     */
    public record InningsRow(long battingTeamId, long bowlingTeamId, SavedPartOver partOver, InningsStatus status,
                             boolean declared, Integer runsToWin, int maxOvers,
                             Map<String, BattingAggression> aggression,
                             List<SavedFieldChange> fieldChanges, Map<String, SavedField> keptFields,
                             List<String> unfit) {
        public InningsRow {
            unfit = List.copyOf(Objects.requireNonNull(unfit, "unfit"));
            Objects.requireNonNull(status, "status");
            fieldChanges = List.copyOf(Objects.requireNonNull(fieldChanges, "fieldChanges"));
            keptFields = Map.copyOf(Objects.requireNonNull(keptFields, "keptFields"));
            Objects.requireNonNull(aggression, "aggression");
            if (aggression.containsValue(null)) {
                throw new IllegalArgumentException("A batter listed needs an aggression");
            }
        }
    }

    /**
     * What the players brought into the match, as {@code MatchFitness}: by player name, their carried tiredness and
     * their chance per over of being hurt bowling.
     */
    public record SavedFitness(Map<String, Double> carried, Map<String, Double> overRisk) {
        public static final SavedFitness NONE = new SavedFitness(Map.of(), Map.of());

        public SavedFitness {
            carried = Map.copyOf(Objects.requireNonNull(carried, "carried"));
            overRisk = Map.copyOf(Objects.requireNonNull(overRisk, "overRisk"));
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
                               int defensiveAbility, BattingHand hand, int runningAbility, int powerAbility,
                               int shortBallAbility) {
        public SavedBatting {
            Objects.requireNonNull(hand, "hand");
        }
    }

    public record SavedBowling(int overallRating, BowlingArm arm, BowlingStyle style, int speedInMph, int accuracy,
                               int movement) {
        public SavedBowling {
            Objects.requireNonNull(arm, "arm");
            Objects.requireNonNull(style, "style");
        }
    }

    public record SavedFielding(int fielding, int keeping, int speed) {
    }

    /**
     * @param partOver   {@code null} unless an over has been stopped part way through
     * @param runsToWin  {@code null} unless the innings is a chase
     * @param aggression by batter's name; any batter not listed is neutral
     * @param fieldChanges the fields set, in the order of the balls they were set before
     * @param keptFields by bowler's name
     */
    public record SavedInnings(long battingTeamId, long bowlingTeamId, List<SavedOver> overs, SavedPartOver partOver,
                               InningsStatus status, boolean declared, Integer runsToWin, int maxOvers,
                               Map<String, BattingAggression> aggression,
                             List<SavedFieldChange> fieldChanges, Map<String, SavedField> keptFields,
                               List<String> unfit) {
        public SavedInnings {
            unfit = List.copyOf(Objects.requireNonNull(unfit, "unfit"));
            Objects.requireNonNull(status, "status");
            fieldChanges = List.copyOf(Objects.requireNonNull(fieldChanges, "fieldChanges"));
            keptFields = Map.copyOf(Objects.requireNonNull(keptFields, "keptFields"));
            Objects.requireNonNull(aggression, "aggression");
            overs = List.copyOf(overs);
            if (aggression.containsValue(null)) {
                throw new IllegalArgumentException("A batter listed needs an aggression");
            }
        }
    }

    /**
     * @param preset   {@code null} if the field came from no preset
     * @param adjusted whether fielders have been moved from where the preset puts them
     */
    public record SavedField(List<Position> positions, FieldPreset preset, boolean adjusted) {
        public SavedField {
            positions = List.copyOf(Objects.requireNonNull(positions, "positions"));
        }
    }

    public record SavedFieldChange(int ball, SavedField field) {
        public SavedFieldChange {
            Objects.requireNonNull(field, "field");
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
                            String nonStriker, boolean nonStrikerOut, SavedMissedChance missed, SavedAppeal appeal,
                            SavedTrajectory trajectory, SavedShot shot) {
    }

    /**
     * @param fielder the field position it went to, or {@code null} if none
     */
    public record SavedShot(int angle, int reach, boolean aerial, Position fielder) {
    }

    public record SavedTrajectory(Angle angle, SavedSpot target, SavedSpot landed, double swingCm, double deviationCm,
                                  Bounce bounce) {
        public SavedTrajectory {
            Objects.requireNonNull(angle, "angle");
            Objects.requireNonNull(target, "target");
            Objects.requireNonNull(landed, "landed");
            Objects.requireNonNull(bounce, "bounce");
        }
    }

    public record SavedSpot(double fromStumpsM, double lineCm) {
    }

    /**
     * @param fielder the keeper's name for a catch behind, or {@code null} for an LBW
     */
    public record SavedAppeal(WicketType type, String fielder, boolean givenOut, boolean out, int doubt,
                              Appeal.Status status) {
        public SavedAppeal {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(status, "status");
        }
    }

    public record SavedMissedChance(WicketType type, String fielder) {
        public SavedMissedChance {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(fielder, "fielder");
        }
    }
}
