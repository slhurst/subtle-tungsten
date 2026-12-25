package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.Extra;
import org.merrihurst.subtletungsten.model.Fumble;
import org.merrihurst.subtletungsten.model.RareCall;
import org.merrihurst.subtletungsten.model.HeadToHead;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.TieBreak;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.Weather;
import org.merrihurst.subtletungsten.model.WicketType;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.pitch.Angle;
import org.merrihurst.subtletungsten.model.pitch.Bounce;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.pitch.End;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.pitch.Roller;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingHand;
import org.merrihurst.subtletungsten.model.players.BattingPreference;
import org.merrihurst.subtletungsten.model.players.BattingRole;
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
 * A match is saved as a {@link MatchRow}, an {@link InningsRow} for each innings and a {@link SavedOver} for each
 * over, so a save needn't write the overs already saved. This record is what they're put back together into.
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
     * A match's own row: everything but its inningses.
     *
     * @param toss the toss, or {@code null} until the coin has been tossed
     */
    public record MatchRow(long id, MatchType type, SavedToss toss, SavedTeam playerTeam, SavedTeam opposingTeam,
                           SavedWeather weather, SavedPitch pitch, SavedFitness fitness, SavedGround ground,
                           Category category, List<SavedReserves> reserves, Difficulty difficulty,
                           SavedTieBreak tieBreak, boolean dayNight) {
        public MatchRow {
            Objects.requireNonNull(tieBreak, "tieBreak");
            Objects.requireNonNull(difficulty, "difficulty");
            reserves = List.copyOf(Objects.requireNonNull(reserves, "reserves"));
            Objects.requireNonNull(category, "category");
            Objects.requireNonNull(ground, "ground");
            Objects.requireNonNull(fitness, "fitness");
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(playerTeam, "playerTeam");
            Objects.requireNonNull(opposingTeam, "opposingTeam");
            Objects.requireNonNull(weather, "weather");
            Objects.requireNonNull(pitch, "pitch");
        }
    }

    /**
     * A side's reserves, saved in full as its XI is, as one may come on for a concussed batter.
     */
    public record SavedReserves(long teamId, List<SavedPlayer> players) {
        public SavedReserves {
            players = List.copyOf(Objects.requireNonNull(players, "players"));
        }
    }

    /**
     * @param skies a sky for each day, first day first; a match played in a day has one
     * @param badLight how much bad light to expect, against the usual
     * @param winds the wind on each day, or none for a match in a calm throughout
     */
    public record SavedWeather(List<Weather.Sky> skies, boolean dew, List<SavedStoppage> stoppages, double badLight,
                               List<SavedWind> winds) {
        public SavedWeather {
            skies = List.copyOf(Objects.requireNonNull(skies, "skies"));
            stoppages = List.copyOf(Objects.requireNonNull(stoppages, "stoppages"));
            winds = List.copyOf(Objects.requireNonNull(winds, "winds"));
        }
    }

    /** As {@code Wind}. */
    public record SavedWind(double mph, int towards) {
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

    /**
     * What the match has to do with super overs, as {@code TieBreak}.
     *
     * @param superOver what makes the match a super over, or {@code null} if it isn't one
     */
    public record SavedTieBreak(TieBreak.Rule rule, SavedSuperOver superOver) {
        public SavedTieBreak {
            Objects.requireNonNull(rule, "rule");
        }
    }

    /**
     * As {@code SuperOver}.
     *
     * @param matchId the id of the match it settles
     */
    public record SavedSuperOver(long matchId, int number, long battingFirstId, List<SavedSuperOverSide> sides) {
        public SavedSuperOver {
            sides = List.copyOf(Objects.requireNonNull(sides, "sides"));
        }
    }

    /**
     * As {@code SuperOver.Side}, with its players by name.
     */
    public record SavedSuperOverSide(long teamId, List<String> batters, List<String> cannotBat, List<String> hurt,
                                     List<String> haveBowled) {
        public SavedSuperOverSide {
            batters = List.copyOf(Objects.requireNonNull(batters, "batters"));
            cannotBat = List.copyOf(Objects.requireNonNull(cannotBat, "cannotBat"));
            hurt = List.copyOf(Objects.requireNonNull(hurt, "hurt"));
            haveBowled = List.copyOf(Objects.requireNonNull(haveBowled, "haveBowled"));
        }
    }

    /**
     * Where the match is played, as {@code MatchGround}.
     *
     * @param boundaryM  the rope's distance on each of its bearings, in metres, as {@code Boundary} has them
     * @param homeTeamId {@code null} at a ground that is neither side's
     */
    public record SavedGround(String name, List<Double> boundaryM, Long homeTeamId) {
        public SavedGround {
            Objects.requireNonNull(name, "name");
            boundaryM = List.copyOf(Objects.requireNonNull(boundaryM, "boundaryM"));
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
     * A choice of roller, as {@code Rolled}.
     */
    public record SavedRolling(int over, int elapsed, Roller roller) {
        public SavedRolling {
            Objects.requireNonNull(roller, "roller");
        }
    }

    /**
     * An innings' row: everything but its overs. The part-over is here, not with the
     * overs, as it changes with every ball.
     *
     * @param partOver   {@code null} unless an over has been stopped part way through
     * @param runsToWin  {@code null} unless the innings is a chase
     * @param aggression by batter's name; any batter not listed is neutral
     * @param fieldChanges the fields set, in the order of the balls they were set before
     * @param keptFields by bowler's name
     * @param unfit      the names of the bowlers who can't bowl in it, being hurt
     * @param newBalls   the overs after which the side bowling took a new ball, if it made its own calls, as the
     *                   user's side does; {@code null} if the engine's rule made them, as it did for every side in an
     *                   innings saved before the user's made its own
     * @param rollings   the batting side's choices of roller, in order; {@code null} if it wasn't asked for any, as in
     *                   an innings saved before it was
     */
    public record InningsRow(long battingTeamId, long bowlingTeamId, SavedPartOver partOver, InningsStatus status,
                             boolean declared, Integer runsToWin, int maxOvers,
                             Map<String, BattingAggression> aggression,
                             List<SavedFieldChange> fieldChanges, Map<String, SavedField> keptFields,
                             List<String> unfit, List<Integer> newBalls, List<SavedRolling> rollings) {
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
     * What the players brought into the match, as {@code MatchFitness}: by player name, their carried tiredness,
     * their chance per over of being hurt bowling, their nerves and their confidence, and the match's chance of a
     * knock.
     */
    public record SavedFitness(Map<String, Double> carried, Map<String, Double> overRisk, Map<String, Double> nerves,
                               double knockRisk, Map<String, Double> confidence, HeadToHead history) {
        public static final SavedFitness NONE = new SavedFitness(Map.of(), Map.of(), Map.of(), 0, Map.of(),
                HeadToHead.NONE);

        public SavedFitness {
            carried = Map.copyOf(Objects.requireNonNull(carried, "carried"));
            overRisk = Map.copyOf(Objects.requireNonNull(overRisk, "overRisk"));
            nerves = Map.copyOf(Objects.requireNonNull(nerves, "nerves"));
            confidence = Map.copyOf(Objects.requireNonNull(confidence, "confidence"));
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
    /**
     * @param captain the captain's name, or {@code null} if nobody was named
     */
    public record SavedTeam(long id, String name, String wicketkeeper, List<SavedPlayer> players, String captain) {
        public SavedTeam {
            Objects.requireNonNull(name, "name");
            players = List.copyOf(players);
        }
    }

    public record SavedPlayer(String name, SavedBatting batting, SavedBowling bowling, boolean wicketkeeper, int form,
                              SavedFielding fielding, SavedCaptaincy captaincy, SavedPreference preference) {
        public SavedPlayer {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(batting, "batting");
            Objects.requireNonNull(bowling, "bowling");
            Objects.requireNonNull(fielding, "fielding");
            Objects.requireNonNull(captaincy, "captaincy");
            Objects.requireNonNull(preference, "preference");
        }
    }

    public record SavedCaptaincy(int management, int tactics) {
    }

    /**
     * Where a player likes to bat, as {@code BattingPreference}.
     *
     * @param role     the role they prefer, or {@code null} if they have no preference
     * @param strength how much it matters, 0 if they have no preference
     */
    public record SavedPreference(BattingRole role, int strength) {
        static SavedPreference of(BattingPreference preference) {
            return new SavedPreference(preference.role(), preference.strength());
        }

        BattingPreference toPreference() {
            return new BattingPreference(role, strength);
        }
    }

    public record SavedBatting(int overallRating, int seamAbility, int spinAbility, int aggressiveAbility,
                               int defensiveAbility, BattingHand hand, int runningAbility, int powerAbility,
                               int shortBallAbility, int composure) {
        public SavedBatting {
            Objects.requireNonNull(hand, "hand");
        }
    }

    public record SavedBowling(int overallRating, BowlingArm arm, BowlingStyle style, int speedInMph, int accuracy,
                               int movement, int stamina, int death, SavedBowlingDetail detail) {
        public SavedBowling {
            Objects.requireNonNull(arm, "arm");
            Objects.requireNonNull(style, "style");
            Objects.requireNonNull(detail, "detail");
        }
    }

    /**
     * A bowler's finer detail, each a gap from the rating it's measured against (see {@code BowlingDetail}).
     */
    public record SavedBowlingDetail(int swing, int seam, int bounce, int flight, int variation, int composure) {
    }

    public record SavedFielding(int fielding, int keeping, int speed, int closeCatching, int throwing) {
    }

    /**
     * @param partOver   {@code null} unless an over has been stopped part way through
     * @param runsToWin  {@code null} unless the innings is a chase
     * @param aggression by batter's name; any batter not listed is neutral
     * @param fieldChanges the fields set, in the order of the balls they were set before
     * @param keptFields by bowler's name
     * @param newBalls   as for {@link InningsRow}
     * @param rollings   as for {@link InningsRow}
     */
    public record SavedInnings(long battingTeamId, long bowlingTeamId, List<SavedOver> overs, SavedPartOver partOver,
                               InningsStatus status, boolean declared, Integer runsToWin, int maxOvers,
                               Map<String, BattingAggression> aggression,
                             List<SavedFieldChange> fieldChanges, Map<String, SavedField> keptFields,
                               List<String> unfit, List<Integer> newBalls, List<SavedRolling> rollings) {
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

    /**
     * @param retired {@code null} unless the ball hurt the batter, who retired
     * @param fumble  {@code null} unless a fielder's error gave away some of its runs
     * @param rareCall {@code null} unless the umpires called a short run or gave penalty runs
     */
    public record SavedBall(int runs, boolean wicket, String batter, WicketType wicketType, String fielder, Extra extra,
                            String nonStriker, boolean nonStrikerOut, SavedMissedChance missed, SavedAppeal appeal,
                            SavedTrajectory trajectory, SavedShot shot, SavedRetired retired, SavedFumble fumble,
                            RareCall rareCall) {
    }

    public record SavedFumble(Fumble.Kind kind, String fielder, int runs) {
        public SavedFumble {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(fielder, "fielder");
        }
    }

    /**
     * @param replacement the name of the reserve who replaced a concussed batter, or {@code null} if none has
     */
    public record SavedRetired(RetiredHurt.Injury injury, String replacement) {
        public SavedRetired {
            Objects.requireNonNull(injury, "injury");
        }
    }

    /**
     * @param fielder the field position it went to, or {@code null} if none
     * @param kind    the unorthodox shot it was, or {@code null} for any other
     */
    public record SavedShot(int angle, int reach, boolean aerial, Position fielder, ShotKind kind) {
    }

    /**
     * @param variation {@code null} for a stock ball
     */
    public record SavedTrajectory(Angle angle, SavedSpot target, SavedSpot landed, double swingCm, double deviationCm,
                                  Bounce bounce, SavedVariation variation) {
        public SavedTrajectory {
            Objects.requireNonNull(angle, "angle");
            Objects.requireNonNull(target, "target");
            Objects.requireNonNull(landed, "landed");
            Objects.requireNonNull(bounce, "bounce");
        }
    }

    public record SavedVariation(Variation.Kind kind, boolean picked) {
        public SavedVariation {
            Objects.requireNonNull(kind, "kind");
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
