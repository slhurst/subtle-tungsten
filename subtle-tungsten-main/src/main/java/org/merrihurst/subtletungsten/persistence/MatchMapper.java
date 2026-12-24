package org.merrihurst.subtletungsten.persistence;

import com.google.common.collect.ImmutableList;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.Difficulty;
import org.merrihurst.subtletungsten.engine.mind.RulebookCaptain;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Fumble;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.Reserves;
import org.merrihurst.subtletungsten.model.RetiredHurt;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.SuperOver;
import org.merrihurst.subtletungsten.model.TieBreak;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.Wind;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldChange;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.field.ShotKind;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.Rolled;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.pitch.Variation;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BattingPreference;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingDetail;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.scorekeeping.Innings;
import org.merrihurst.subtletungsten.model.scorekeeping.Over;
import org.merrihurst.subtletungsten.model.scorekeeping.PartOver;
import org.merrihurst.subtletungsten.persistence.MatchStore.Progress;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredInnings;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredMatch;
import org.merrihurst.subtletungsten.persistence.MatchStore.StoredOver;
import org.merrihurst.subtletungsten.persistence.SavedMatch.FeatureKind;
import org.merrihurst.subtletungsten.persistence.SavedMatch.InningsRow;
import org.merrihurst.subtletungsten.persistence.SavedMatch.MatchRow;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedAppeal;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedBall;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedBatting;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedBowling;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedBowlingDetail;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedCaptaincy;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedFeature;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedField;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedFieldChange;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedFielding;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedFitness;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedFumble;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedGround;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedInnings;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedMissedChance;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedOver;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedPartOver;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedPitch;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedPlayer;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedPreference;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedReserves;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedRetired;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedRolling;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedShot;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedSpot;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedStoppage;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedSuperOver;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedSuperOverSide;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedTeam;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedTieBreak;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedToss;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedTrajectory;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedVariation;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedWeather;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedWind;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Turns matches into the saved format and back.
 * <p>
 * An {@link Innings} is mutable and this doesn't lock it, so a caller saving a match that's being played must hold the
 * latest innings' lock while it's copied or encoded.
 */
public final class MatchMapper {

    /**
     * Whose declarations a restored innings of the computer's side is given, as MatchService's captain makes them. It
     * keeps nothing between decisions, so one serves every match.
     */
    private static final RulebookCaptain COMPUTER = new RulebookCaptain();

    /**
     * The version of the format that's written, to be stored alongside the JSON. It, {@link #WITHOUT_SHOT_KINDS},
     * {@link #WITHOUT_WIND}, {@link #WITHOUT_ROLLERS}, {@link #WITHOUT_DAY_NIGHT}, {@link #WITHOUT_RARE_LAWS},
     * {@link #WITHOUT_BAD_LIGHT}, {@link #WITHOUT_TIE_BREAK}, {@link #WITHOUT_VARIATIONS},
     * {@link #WITHOUT_BOWLING_DETAIL}, {@link #WITHOUT_PREFERENCES}, {@link #WITHOUT_NEW_BALLS},
     * {@link #WITHOUT_DIFFICULTY}, {@link #WITHOUT_HISTORY}, {@link #WITHOUT_CAPTAINS}, {@link #WITHOUT_CONFIDENCE},
     * {@link #WITHOUT_FUMBLES}, {@link #WITHOUT_RETIREMENTS}, {@link #WITHOUT_FINER}, {@link #WITHOUT_CATEGORY},
     * {@link #WITHOUT_NERVES} and {@link #WITHOUT_GROUND} are the only versions read: a match saved in any other is
     * refused.
     */
    public static final int FORMAT_VERSION = 35;

    /**
     * The version before batters played ramps, reverse sweeps and switch hits, whose shots are read as orthodox, as every
     * one then was. It and every older version have ball rows whose shot lacks its kind.
     */
    static final int WITHOUT_SHOT_KINDS = 34;

    /**
     * The version before the wind counted, whose matches are read as played in a calm, as every match then was. Its
     * innings and over rows are as {@link #WITHOUT_SHOT_KINDS}'s.
     */
    static final int WITHOUT_WIND = 33;

    /**
     * The version before a side batting in a multi-day match chose a roller, whose innings are read as ones it isn't
     * asked for one in, so an innings in progress plays on as it would have. Its over rows are as
     * {@link #WITHOUT_SHOT_KINDS}'s.
     */
    static final int WITHOUT_ROLLERS = 32;

    /**
     * The version before a multi-day match could be a day-night one, whose matches are read as played by day, as all
     * then were. Its innings and over rows are as {@link #WITHOUT_ROLLERS}'s.
     */
    static final int WITHOUT_DAY_NIGHT = 31;

    /**
     * The version before the umpires called short runs and penalty runs, whose balls are read as having neither, as
     * none then had. It and every older version have ball rows without the call.
     */
    static final int WITHOUT_RARE_LAWS = 30;

    /**
     * The version before the weather said how much bad light to expect, whose weather is read as expecting the usual, as
     * all of it then did. Its innings and over rows are as {@link #WITHOUT_RARE_LAWS}'s.
     */
    static final int WITHOUT_BAD_LIGHT = 29;

    /**
     * The version before super overs could be played, whose matches are read as ones whose ties stand, so one tied then
     * is settled as it would have been. Its innings and over rows are as {@link #WITHOUT_RARE_LAWS}'s.
     */
    static final int WITHOUT_TIE_BREAK = 28;

    /**
     * The version before bowlers had variations, whose balls are read as stock balls, as every one then was. It and
     * every older version have ball rows whose trajectory lacks the variation.
     */
    static final int WITHOUT_VARIATIONS = 27;

    /**
     * The version before a bowler had finer detail (swing, seam, bounce, flight, variation and composure), whose
     * players are read with none, as everyone then had, so a match in progress plays on as it would have. Its innings
     * and over rows are as {@link #WITHOUT_VARIATIONS}'s.
     */
    static final int WITHOUT_BOWLING_DETAIL = 26;

    /**
     * The version before players had a preference for where they bat, whose players are read as having none, as
     * nobody then did. Its innings and over rows are as {@link #WITHOUT_VARIATIONS}'s.
     */
    static final int WITHOUT_PREFERENCES = 25;

    /**
     * The version before the user's side took its own new balls, whose innings are read as ones whose new balls the
     * engine's rule takes, as it then did for both sides. Its over rows are as the current version's.
     */
    static final int WITHOUT_NEW_BALLS = 24;

    /**
     * The version before a match had a difficulty, whose matches are read as {@link Difficulty#NORMAL}, as the
     * computer then always played. Its innings and over rows are as {@link #WITHOUT_NEW_BALLS}'s.
     */
    static final int WITHOUT_DIFFICULTY = 23;

    /**
     * The version before the history between the players was saved, whose matches are read as ones with none. Its
     * innings and over rows are the same as the current version's.
     */
    static final int WITHOUT_HISTORY = 22;

    /**
     * The version before a side had a captain and players had captaincy, whose sides are read as having nobody named as
     * captain, and whose players as average captains, as nobody then captained. Its innings and over rows are the same
     * as the current version's.
     */
    static final int WITHOUT_CAPTAINS = 21;

    /**
     * The version before the players' confidence from the matches before was saved, whose matches are read as ones
     * nobody brings any to, as nobody then did. Its innings and over rows are the same as the current version's.
     */
    static final int WITHOUT_CONFIDENCE = 20;

    /**
     * The version before fielders misfielded and threw overthrows, whose balls are read as having no fumble, as none
     * then had. It and every older version have ball rows without the fumble.
     */
    static final int WITHOUT_FUMBLES = 19;

    /**
     * The version before batters could retire hurt and be replaced, whose balls are read as hurting nobody and whose
     * matches as having nobody in reserve and no chance of a knock, as every match then had. It and every older
     * version have ball rows without the retirement, which are read as if they had none.
     */
    static final int WITHOUT_RETIREMENTS = 18;

    /**
     * The version before players had composure, stamina, death bowling, close catching and throwing, whose players read
     * with each equal to its headline rating, as everyone's then was, so a match in progress plays on as it would have.
     * Its innings and over rows are as {@link #WITHOUT_RETIREMENTS}'s.
     */
    static final int WITHOUT_FINER = 17;

    /**
     * The version before a match said whose game it was, whose matches are read as {@link Category#MEN}'s, as every
     * match then was. Its innings and over rows are as {@link #WITHOUT_RETIREMENTS}'s.
     */
    static final int WITHOUT_CATEGORY = 16;

    /**
     * The version before the players' nerves were saved, whose matches are read as ones nobody was nervous about,
     * as nobody then was, and as men's. Its innings and over rows are as {@link #WITHOUT_RETIREMENTS}'s.
     */
    static final int WITHOUT_NERVES = 15;

    /**
     * The version before the ground was saved, whose matches are read as played at {@link MatchGround#NEUTRAL}, where
     * every match then was, without nerves and as men's. Its innings and over rows are as
     * {@link #WITHOUT_RETIREMENTS}'s.
     */
    static final int WITHOUT_GROUND = 14;

    /**
     * Not the web layer's mapper, so that configuring that can't change the saved format. It's strict, so that JSON
     * that doesn't fit the records is refused rather than loaded with parts of the match missing.
     */
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,
                    DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .addModule(new SimpleModule()
                    .addSerializer(MatchType.class, new MatchTypeSerializer())
                    .addDeserializer(MatchType.class, new MatchTypeDeserializer()))
            .build();

    /**
     * A format is saved as its name alone, as it was when it was an enum, so what it says about the format can change
     * without stopping old matches loading.
     */
    private static final class MatchTypeSerializer extends ValueSerializer<MatchType> {
        @Override
        public void serialize(MatchType type, JsonGenerator json, SerializationContext context) {
            json.writeString(type.name());
        }
    }

    private static final class MatchTypeDeserializer extends ValueDeserializer<MatchType> {
        @Override
        public MatchType deserialize(JsonParser json, DeserializationContext context) {
            String name = json.getString();
            try {
                return MatchType.valueOf(name);
            } catch (IllegalArgumentException e) {
                return (MatchType) context.handleWeirdStringValue(MatchType.class, name, "no such format");
            }
        }
    }

    private MatchMapper() {
    }

    /**
     * Encodes what a save must write, in version {@link #FORMAT_VERSION} of the format: the match's row, and the rows
     * of the inningses and overs that aren't stored yet. The latest innings stored is written again, without the overs
     * already stored, as its part-over or status may have changed. Inningses before it are complete, so they can't
     * have.
     *
     * @param formToken {@code null} if no form started the match
     * @param from      how much of the match is stored already. {@link Progress#NOTHING} gives the whole match
     */
    public static StoredMatch encode(String clientId, String formToken, Match match, Progress from) {
        List<StoredInnings> inningses = new ArrayList<>();
        for (int i = from.innings(); i < match.inningses().size(); i++) {
            Innings innings = match.inningses().get(i);
            List<Over> overs = innings.getOvers();
            int first = i == from.innings() ? from.overs() : 0;
            List<StoredOver> newOvers = new ArrayList<>();
            for (int o = first; o < overs.size(); o++) {
                newOvers.add(new StoredOver(o, JSON.writeValueAsString(saved(overs.get(o)))));
            }
            inningses.add(new StoredInnings(i, JSON.writeValueAsString(row(innings)), newOvers));
        }
        return new StoredMatch(clientId, match.id(), formToken, FORMAT_VERSION, JSON.writeValueAsString(row(match)),
                inningses);
    }

    /**
     * @param stored all of the match's rows
     * @return the match, with each innings ready to be played on
     * @throws IllegalArgumentException if the version isn't known, an innings or over is missing, or the rows don't
     *                                  describe a possible match
     * @throws tools.jackson.core.JacksonException if the JSON can't be read as that version of the format
     */
    public static Match decode(StoredMatch stored) {
        MatchRow match = switch (stored.formatVersion()) {
            // The kind of shot is in the innings and over rows, so the match row is the same without it
            case FORMAT_VERSION, WITHOUT_SHOT_KINDS -> JSON.readValue(stored.json(), MatchRow.class);
            case WITHOUT_WIND, WITHOUT_ROLLERS, WITHOUT_DAY_NIGHT, WITHOUT_RARE_LAWS, WITHOUT_BAD_LIGHT,
                 WITHOUT_TIE_BREAK, WITHOUT_VARIATIONS, WITHOUT_BOWLING_DETAIL, WITHOUT_PREFERENCES,
                 WITHOUT_NEW_BALLS, WITHOUT_DIFFICULTY, WITHOUT_HISTORY, WITHOUT_CAPTAINS,
                 WITHOUT_CONFIDENCE, WITHOUT_FUMBLES, WITHOUT_RETIREMENTS, WITHOUT_FINER, WITHOUT_CATEGORY,
                 WITHOUT_NERVES, WITHOUT_GROUND ->
                    upgraded(stored.json(), stored.formatVersion());
            default -> throw new IllegalArgumentException("Unknown match format version " + stored.formatVersion());
        };
        List<SavedInnings> inningses = new ArrayList<>();
        for (StoredInnings storedInnings : stored.inningses()) {
            checkIndex("Innings", storedInnings.index(), inningses.size());
            if (storedInnings.json() == null) {
                throw new IllegalArgumentException("Innings " + storedInnings.index() + " has overs but no row");
            }
            // Innings and over rows saved in WITHOUT_SHOT_KINDS or earlier lack the kind of shot, and by their version
            // maybe more, such as the rare call or the rollers, so they're filled in with what that version lacked.
            // Other versions changed only the match row
            boolean old = stored.formatVersion() <= WITHOUT_SHOT_KINDS;
            InningsRow innings = old ? JSON.treeToValue(upgradedInnings(storedInnings.json(), stored.formatVersion()),
                    InningsRow.class) : JSON.readValue(storedInnings.json(), InningsRow.class);
            List<SavedOver> overs = new ArrayList<>();
            for (StoredOver over : storedInnings.overs()) {
                checkIndex("Over", over.index(), overs.size());
                overs.add(old ? JSON.treeToValue(filled(JSON.readTree(over.json()), null,
                        stored.formatVersion()), SavedOver.class)
                        : JSON.readValue(over.json(), SavedOver.class));
            }
            inningses.add(new SavedInnings(innings.battingTeamId(), innings.bowlingTeamId(), overs, innings.partOver(),
                    innings.status(), innings.declared(), innings.runsToWin(), innings.maxOvers(),
                    innings.aggression(), innings.fieldChanges(), innings.keptFields(), innings.unfit(),
                    innings.newBalls(), innings.rollings()));
        }
        return fromSaved(new SavedMatch(match.id(), match.type(), match.toss(), match.playerTeam(),
                match.opposingTeam(), inningses), weather(match.weather()), surface(match.pitch()),
                fitness(match.fitness()), ground(match.ground()), match.category(), match.reserves(),
                match.difficulty(), tieBreak(match.tieBreak()), match.dayNight());
    }

    /**
     * Gives each ball of a row saved in an older version what it lacks: a retirement, if it was saved before batters
     * retired hurt, a fumble, if before fielders fumbled, a variation, if before bowlers had them, a rare call, if
     * before the umpires made any, and a shot's kind, if before any was unorthodox, each of which is none.
     *
     * @param within the field holding the balls' over, or {@code null} if the row is the over
     * @return the row, as the current version would have written it
     */
    private static JsonNode filled(JsonNode row, String within, int formatVersion) {
        JsonNode over = within == null ? row : row.get(within);
        if (over != null && over.get("balls") instanceof ArrayNode balls) {
            balls.forEach(ball -> {
                if (ball instanceof ObjectNode saved) {
                    if (formatVersion <= WITHOUT_RARE_LAWS) {
                        saved.putNull("rareCall");
                    }
                    if (formatVersion <= WITHOUT_FUMBLES) {
                        for (String lacking : List.of("retired", "fumble")) {
                            if (!saved.has(lacking)) {
                                saved.putNull(lacking);
                            }
                        }
                    }
                    if (formatVersion <= WITHOUT_VARIATIONS
                            && saved.get("trajectory") instanceof ObjectNode trajectory) {
                        trajectory.putNull("variation");
                    }
                    if (formatVersion <= WITHOUT_SHOT_KINDS && saved.get("shot") instanceof ObjectNode shot) {
                        shot.putNull("kind");
                    }
                }
            });
        }
        return row;
    }

    /**
     * @param version the older version the row was saved in, which says what it lacks. One saved before the user's side
     *                took its own new balls is one whose new balls the engine's rule takes, and one before either side
     *                chose a roller is one where nobody is asked for one
     * @return an innings row as the current version would have written it
     */
    private static JsonNode upgradedInnings(String json, int version) {
        JsonNode row = filled(JSON.readTree(json), "partOver", version);
        if (row instanceof ObjectNode saved) {
            if (version <= WITHOUT_NEW_BALLS && !saved.has("newBalls")) {
                saved.putNull("newBalls");
            }
            if (!saved.has("rollings")) {
                saved.putNull("rollings");
            }
        }
        return row;
    }

    /**
     * @return whether a match saved in this version of the format can be read
     */
    public static boolean reads(int formatVersion) {
        return formatVersion >= WITHOUT_GROUND && formatVersion <= FORMAT_VERSION;
    }

    /**
     * @param version the older version the row was saved in, which says what it lacks
     * @return the row as the current version would have written it
     */
    private static MatchRow upgraded(String json, int version) {
        if (!(JSON.readTree(json) instanceof ObjectNode row)) {
            throw new IllegalArgumentException("A match row is a JSON object");
        }
        if (version <= WITHOUT_WIND && row.get("weather") instanceof ObjectNode weather) {
            weather.putArray("winds");
        }
        if (version <= WITHOUT_DAY_NIGHT) {
            row.put("dayNight", false);
        }
        if (version <= WITHOUT_BAD_LIGHT && row.get("weather") instanceof ObjectNode weather) {
            weather.put("badLight", 1.0);
        }
        if (version <= WITHOUT_TIE_BREAK) {
            row.putObject("tieBreak").put("rule", TieBreak.Rule.STANDS.name()).putNull("superOver");
        }
        if (version <= WITHOUT_DIFFICULTY) {
            row.put("difficulty", Difficulty.NORMAL.name());
        }
        if (version <= WITHOUT_GROUND) {
            row.set("ground", JSON.valueToTree(saved(MatchGround.NEUTRAL)));
        }
        if (version <= WITHOUT_NERVES && row.get("fitness") instanceof ObjectNode fitness) {
            fitness.putObject("nerves");
        }
        if (version <= WITHOUT_CATEGORY) {
            row.put("category", Category.MEN.name());
        }
        if (version <= WITHOUT_RETIREMENTS) {
            row.putArray("reserves");
            if (row.get("fitness") instanceof ObjectNode fitness) {
                fitness.put("knockRisk", 0.0);
            }
        }
        if (version <= WITHOUT_CONFIDENCE && row.get("fitness") instanceof ObjectNode fitness) {
            fitness.putObject("confidence");
        }
        if (version <= WITHOUT_HISTORY && row.get("fitness") instanceof ObjectNode fitness) {
            fitness.putObject("history").putObject("byBatter");
        }
        for (String team : List.of("playerTeam", "opposingTeam")) {
            if (row.get(team) instanceof ObjectNode side && side.get("players") instanceof ArrayNode players) {
                players.forEach(MatchMapper::unrated);
                if (!side.has("captain")) {
                    side.putNull("captain");
                }
            }
        }
        if (row.get("reserves") instanceof ArrayNode reserves) {
            reserves.forEach(side -> {
                if (side.get("players") instanceof ArrayNode players) {
                    players.forEach(MatchMapper::unrated);
                }
            });
        }
        return JSON.treeToValue(row, MatchRow.class);
    }

    /**
     * Gives a player saved before there were finer attributes each at its headline, which plays as they did then.
     */
    private static void unrated(JsonNode player) {
        if (player.get("batting") instanceof ObjectNode batting && !batting.has("composure")) {
            batting.set("composure", batting.get("overallRating"));
        }
        if (player.get("bowling") instanceof ObjectNode bowling && !bowling.has("stamina")) {
            bowling.set("stamina", bowling.get("overallRating"));
            bowling.set("death", bowling.get("overallRating"));
        }
        if (player.get("bowling") instanceof ObjectNode bowling && !bowling.has("detail")) {
            bowling.set("detail", JSON.valueToTree(saved(BowlingDetail.NEUTRAL)));
        }
        if (player.get("fielding") instanceof ObjectNode fielding && !fielding.has("closeCatching")) {
            fielding.set("closeCatching", fielding.get("fielding"));
            fielding.set("throwing", fielding.get("speed"));
        }
        if (player instanceof ObjectNode saved && !saved.has("captaincy")) {
            saved.set("captaincy", JSON.valueToTree(new SavedCaptaincy(CaptaincyAttributes.AVERAGE_RATING,
                    CaptaincyAttributes.AVERAGE_RATING)));
        }
        if (player instanceof ObjectNode saved && !saved.has("preference")) {
            saved.set("preference", JSON.valueToTree(SavedPreference.of(BattingPreference.NONE)));
        }
    }

    private static void checkIndex(String what, int index, int expected) {
        if (index != expected) {
            throw new IllegalArgumentException(what + " " + expected + " is missing; the next stored is " + index);
        }
    }

    /**
     * @return a copy of the match as it is now, which later play doesn't change
     */
    public static SavedMatch toSaved(Match match) {
        return new SavedMatch(match.id(), match.type(), saved(match.toss()), saved(match.playerTeam()),
                saved(match.opposingTeam()), match.inningses().stream().map(MatchMapper::saved).toList());
    }

    /**
     * @param weather the match's weather, which {@link SavedMatch} doesn't hold
     * @param surface its pitch, likewise
     * @param fitness what its players brought into it, likewise
     * @param ground   where it's played, likewise
     * @param category whose game it is, likewise
     * @param savedReserves who each side had in reserve, likewise
     * @return the match, with each innings ready to be played on
     * @throws IllegalArgumentException if it refers to a team or player that isn't there, names a player twice in a
     *                                  side, has a side bowl to itself, or holds values the domain doesn't allow. It
     *                                  isn't checked that the inningses could have been played in that order
     */
    private static Match fromSaved(SavedMatch saved, MatchWeather weather, PitchSurface surface, MatchFitness fitness,
                                   MatchGround ground, Category category, List<SavedReserves> savedReserves,
                                   Difficulty difficulty, TieBreak tieBreak, boolean dayNight) {
        Map<Long, List<SavedPlayer>> reserved = new HashMap<>();
        savedReserves.forEach(r -> reserved.put(r.teamId(), r.players()));
        Side player = Side.of(saved.playerTeam(), reserved.getOrDefault(saved.playerTeam().id(), List.of()));
        Side opposition = Side.of(saved.opposingTeam(), reserved.getOrDefault(saved.opposingTeam().id(), List.of()));
        Function<Long, Side> sides = id -> {
            if (id == player.team().id()) {
                return player;
            }
            if (id == opposition.team().id()) {
                return opposition;
            }
            throw new IllegalArgumentException("Team " + id + " isn't playing in match " + saved.id());
        };
        SavedToss savedToss = saved.toss();
        Toss toss = savedToss == null ? null : new Toss(savedToss.landed(), sides.apply(savedToss.winnerTeamId()).team(),
                savedToss.battingFirstTeamId() == null ? null : sides.apply(savedToss.battingFirstTeamId()).team());
        Match match = new Match(saved.id(), ImmutableList.of(), player.team(), opposition.team(), saved.type(), toss,
                weather, surface, fitness, ground, category,
                new Reserves(Map.of(player.team().id(), player.reserves(), opposition.team().id(),
                        opposition.reserves())))
                // Before the inningses, whose declarations are the computer's captain's at this difficulty
                .withDifficulty(difficulty)
                // Likewise, as a super over says who may bat and bowl in them
                .withTieBreak(tieBreak)
                // Likewise, as each innings is told when its evenings are
                .withDayNight(dayNight);
        for (SavedInnings innings : saved.inningses()) {
            // The match so far is as it was when this innings started, which is what the declaration rule is made from
            match = match.withInnings(innings(match, innings, sides.apply(innings.battingTeamId()),
                    sides.apply(innings.bowlingTeamId())));
        }
        return match;
    }

    private static MatchRow row(Match match) {
        return new MatchRow(match.id(), match.type(), saved(match.toss()), saved(match.playerTeam()),
                saved(match.opposingTeam()), saved(match.weather()),
                saved(match.surface()), saved(match.fitness()), saved(match.ground()), match.category(),
                Stream.of(match.playerTeam(), match.opposingTeam())
                        .filter(team -> !match.reserves().of(team).isEmpty())
                        .map(team -> new SavedReserves(team.id(),
                                match.reserves().of(team).stream().map(MatchMapper::saved).toList()))
                        .toList(),
                match.difficulty(), saved(match.tieBreak()), match.dayNight());
    }

    private static SavedTieBreak saved(TieBreak tieBreak) {
        SuperOver superOver = tieBreak.superOver();
        return new SavedTieBreak(tieBreak.rule(), superOver == null ? null : new SavedSuperOver(superOver.matchId(),
                superOver.number(), superOver.battingFirstId(), superOver.sides().stream()
                .map(side -> new SavedSuperOverSide(side.teamId(), side.batters(), sorted(side.cannotBat()),
                        sorted(side.hurt()), sorted(side.haveBowled()))).toList()));
    }

    private static List<String> sorted(Set<String> names) {
        return names.stream().sorted().toList();
    }

    private static TieBreak tieBreak(SavedTieBreak saved) {
        SavedSuperOver superOver = saved.superOver();
        return new TieBreak(saved.rule(), superOver == null ? null : new SuperOver(superOver.matchId(),
                superOver.number(), superOver.battingFirstId(), superOver.sides().stream()
                .map(side -> new SuperOver.Side(side.teamId(), side.batters(), Set.copyOf(side.cannotBat()),
                        Set.copyOf(side.hurt()), Set.copyOf(side.haveBowled()))).toList()));
    }

    private static SavedGround saved(MatchGround ground) {
        return new SavedGround(ground.name(), ground.boundary().radiiM(),
                ground.homeTeamId().isPresent() ? ground.homeTeamId().getAsLong() : null);
    }

    private static MatchGround ground(SavedGround saved) {
        return new MatchGround(saved.name(), new Boundary(saved.boundaryM()),
                saved.homeTeamId() == null ? OptionalLong.empty() : OptionalLong.of(saved.homeTeamId()));
    }

    private static SavedFitness saved(MatchFitness fitness) {
        return new SavedFitness(fitness.carried(), fitness.overRisk(), fitness.nerves(), fitness.knockRisk(),
                fitness.confidence(), fitness.history());
    }

    private static MatchFitness fitness(SavedFitness saved) {
        return new MatchFitness(saved.carried(), saved.overRisk(), saved.nerves(), saved.knockRisk(),
                saved.confidence(), saved.history());
    }

    private static SavedWeather saved(MatchWeather weather) {
        return new SavedWeather(weather.skies(), weather.dew(), weather.stoppages().stream()
                .map(s -> new SavedStoppage(s.cause(), s.from(), s.overs()))
                .toList(), weather.badLight(),
                weather.winds().stream().map(w -> new SavedWind(w.mph(), w.towards())).toList());
    }

    private static MatchWeather weather(SavedWeather saved) {
        return new MatchWeather(saved.skies(), saved.dew(), saved.stoppages().stream()
                .map(s -> new Stoppage(s.cause(), s.from(), s.overs()))
                .toList(), saved.badLight(),
                saved.winds().stream().map(w -> new Wind(w.mph(), w.towards())).toList());
    }

    private static SavedPitch saved(PitchSurface surface) {
        return new SavedPitch(surface.type(), surface.features().stream().map(MatchMapper::saved).toList());
    }

    private static SavedFeature saved(PitchFeature feature) {
        FeatureKind kind = switch (feature) {
            case PitchFeature.Crack _ -> FeatureKind.CRACK;
            case PitchFeature.LowPatch _ -> FeatureKind.LOW_PATCH;
            case PitchFeature.HighSpot _ -> FeatureKind.HIGH_SPOT;
        };
        PitchArea area = feature.area();
        return new SavedFeature(kind, feature.end(), area.centre().fromStumpsM(), area.centre().lineCm(),
                area.lengthM(), area.widthCm());
    }

    private static PitchSurface surface(SavedPitch saved) {
        return new PitchSurface(saved.type(), saved.features().stream().map(MatchMapper::feature).toList());
    }

    private static PitchFeature feature(SavedFeature saved) {
        PitchArea area = new PitchArea(new PitchSpot(saved.fromStumpsM(), saved.lineCm()), saved.lengthM(),
                saved.widthCm());
        return switch (saved.kind()) {
            case CRACK -> new PitchFeature.Crack(saved.end(), area);
            case LOW_PATCH -> new PitchFeature.LowPatch(saved.end(), area);
            case HIGH_SPOT -> new PitchFeature.HighSpot(saved.end(), area);
        };
    }

    private static SavedToss saved(Toss toss) {
        return toss == null ? null : new SavedToss(toss.landed(), toss.winner().id(),
                toss.battingFirst() == null ? null : toss.battingFirst().id());
    }

    private static InningsRow row(Innings innings) {
        SavedInnings saved = saved(innings, false);
        return new InningsRow(saved.battingTeamId(), saved.bowlingTeamId(), saved.partOver(), saved.status(),
                saved.declared(), saved.runsToWin(), saved.maxOvers(), saved.aggression(), saved.fieldChanges(),
                saved.keptFields(), saved.unfit(), saved.newBalls(), saved.rollings());
    }

    private static SavedTeam saved(Team team) {
        return new SavedTeam(team.id(), team.name(), name(team.wicketkeeper()),
                team.players().stream().map(MatchMapper::saved).toList(), name(team.captain()));
    }

    private static SavedPlayer saved(Player player) {
        BattingAttributes batting = player.battingAttributes();
        BowlingAttributes bowling = player.bowlingAttributes();
        return new SavedPlayer(player.name(),
                new SavedBatting(batting.overallRating(), batting.seamAbility(), batting.spinAbility(),
                        batting.aggressiveAbility(), batting.defensiveAbility(), batting.hand(),
                        batting.runningAbility(), batting.powerAbility(), batting.shortBallAbility(),
                        batting.composure()),
                new SavedBowling(bowling.overallRating(), bowling.arm(), bowling.style(), bowling.speedInMph(),
                        bowling.accuracy(), bowling.movement(), bowling.stamina(), bowling.death(),
                        saved(bowling.detail())),
                player.wicketkeeper(), player.form(),
                new SavedFielding(player.fielding().fielding(), player.fielding().keeping(),
                        player.fielding().speed(), player.fielding().closeCatching(), player.fielding().throwing()),
                new SavedCaptaincy(player.captaincy().management(), player.captaincy().tactics()),
                SavedPreference.of(player.preference()));
    }

    private static SavedInnings saved(Innings innings) {
        return saved(innings, true);
    }

    /**
     * @param withOvers {@code false} to leave the overs out, when they're saved in rows of their own
     */
    private static SavedInnings saved(Innings innings, boolean withOvers) {
        Map<String, BattingAggression> aggression = new LinkedHashMap<>();
        for (Player batter : innings.getBattingTeam().players()) {
            if (innings.getAggression(batter) != BattingAggression.NEUTRAL) {
                aggression.put(batter.name(), innings.getAggression(batter));
            }
        }
        Map<Player, FieldSetting> allKept = innings.getKeptFields();
        Map<String, SavedField> keptFields = new LinkedHashMap<>();
        for (Player bowler : innings.getBowlingTeam().players()) {
            FieldSetting kept = allKept.get(bowler);
            if (kept != null) {
                keptFields.put(bowler.name(), saved(kept));
            }
        }
        PartOver partOver = innings.getPartOver();
        return new SavedInnings(innings.getBattingTeam().id(), innings.getBowlingTeam().id(),
                withOvers ? innings.getOvers().stream().map(MatchMapper::saved).toList() : List.of(),
                partOver == null ? null : new SavedPartOver(name(partOver.bowler()), saved(partOver.balls()),
                        name(partOver.striker()), name(partOver.nonStriker())),
                innings.getStatus(), innings.isDeclared(), innings.getRunsToWin(), innings.getMaxOvers(), aggression,
                innings.getFieldChanges().stream()
                        .map(change -> new SavedFieldChange(change.ball(), saved(change.setting())))
                        .toList(),
                keptFields, innings.getUnfit().stream().map(Player::name).sorted().toList(),
                innings.getNewBallCalls() == null ? null : innings.getNewBallCalls().takenAfter(),
                !innings.isRollable() ? null : innings.getRollings().stream()
                        .map(r -> new SavedRolling(r.over(), r.elapsed(), r.roller())).toList());
    }

    private static SavedField saved(FieldSetting setting) {
        return new SavedField(setting.field().positions(), setting.preset(), setting.adjusted());
    }

    private static FieldSetting setting(SavedField saved) {
        return new FieldSetting(new Field(saved.positions()), saved.preset(), saved.adjusted());
    }

    private static SavedOver saved(Over over) {
        return new SavedOver(name(over.bowler()), saved(over.ballResults()), name(over.nextOverStriker()),
                name(over.nextOverNonStriker()));
    }

    private static List<SavedBall> saved(ImmutableList<BallResult> balls) {
        return balls.stream().map(MatchMapper::saved).toList();
    }

    private static SavedBall saved(BallResult ball) {
        MissedChance missed = ball.missed();
        return new SavedBall(ball.runs(), ball.wicket(), name(ball.batter()), ball.wicketType(), name(ball.fielder()),
                ball.extra(), name(ball.nonStriker()), ball.nonStrikerOut(),
                missed == null ? null : new SavedMissedChance(missed.type(), name(missed.fielder())),
                saved(ball.appeal()), saved(ball.trajectory()), saved(ball.shot()),
                ball.retired() == null ? null
                        : new SavedRetired(ball.retired().injury(), name(ball.retired().replacement())),
                ball.fumble() == null ? null
                        : new SavedFumble(ball.fumble().kind(), name(ball.fumble().fielder()), ball.fumble().runs()),
                ball.rareCall());
    }

    private static SavedShot saved(Shot shot) {
        return shot == null ? null : new SavedShot(shot.angle(), shot.reach(), shot.aerial(), shot.fielder(),
                shot.kind() == ShotKind.ORTHODOX ? null : shot.kind());
    }

    private static Shot shot(SavedShot saved) {
        return saved == null ? null : new Shot(saved.angle(), saved.reach(), saved.aerial(), saved.fielder(),
                saved.kind() == null ? ShotKind.ORTHODOX : saved.kind());
    }

    private static SavedTrajectory saved(Trajectory trajectory) {
        return trajectory == null ? null : new SavedTrajectory(trajectory.angle(), saved(trajectory.target()),
                saved(trajectory.landed()), trajectory.swingCm(), trajectory.deviationCm(), trajectory.bounce(),
                saved(trajectory.variation()));
    }

    private static SavedVariation saved(Variation variation) {
        return variation.kind() == Variation.Kind.STOCK ? null
                : new SavedVariation(variation.kind(), variation.picked());
    }

    private static Variation variation(SavedVariation saved) {
        return saved == null ? Variation.STOCK : new Variation(saved.kind(), saved.picked());
    }

    private static SavedSpot saved(PitchSpot spot) {
        return new SavedSpot(spot.fromStumpsM(), spot.lineCm());
    }

    private static Trajectory trajectory(SavedTrajectory saved) {
        return saved == null ? null : new Trajectory(saved.angle(), spot(saved.target()), spot(saved.landed()),
                saved.swingCm(), saved.deviationCm(), saved.bounce(), variation(saved.variation()));
    }

    private static PitchSpot spot(SavedSpot saved) {
        return new PitchSpot(saved.fromStumpsM(), saved.lineCm());
    }

    private static SavedAppeal saved(Appeal appeal) {
        return appeal == null ? null : new SavedAppeal(appeal.type(), name(appeal.fielder()), appeal.givenOut(),
                appeal.out(), appeal.doubt(), appeal.status());
    }

    private static String name(Player player) {
        return player == null ? null : player.name();
    }

    /**
     * A restored XI and its reserves, with its players by name. Each side has its own, as the other may have a
     * namesake.
     */
    private record Side(Team team, List<Player> reserves, Map<String, Player> byName) {

        static Side of(SavedTeam saved, List<SavedPlayer> savedReserves) {
            List<Player> players = saved.players().stream().map(MatchMapper::player).toList();
            List<Player> reserves = savedReserves.stream().map(MatchMapper::player).toList();
            // Players are identified by name, so two of the same name in a side couldn't be told apart
            Map<String, Player> byName = Stream.concat(players.stream(), reserves.stream())
                    .collect(Collectors.toMap(Player::name, Function.identity(),
                    (first, _) -> {
                        throw new IllegalArgumentException(first.name() + " is in the " + saved.name() + " XI twice");
                    }));
            Player keeper = find(byName, saved.name(), saved.wicketkeeper());
            Player captain = find(byName, saved.name(), saved.captain());
            return new Side(new Team(players, saved.name(), saved.id(), keeper, captain), reserves, byName);
        }

        /**
         * @return the player, or {@code null} if there's no name
         */
        Player player(String name) {
            return find(byName, team.name(), name);
        }

        private static Player find(Map<String, Player> byName, String teamName, String name) {
            if (name == null) {
                return null;
            }
            Player player = byName.get(name);
            if (player == null) {
                throw new IllegalArgumentException(name + " isn't in the " + teamName + " XI");
            }
            return player;
        }
    }

    private static Player player(SavedPlayer saved) {
        SavedBatting batting = saved.batting();
        SavedBowling bowling = saved.bowling();
        return new Player(saved.name(),
                new BattingAttributes(batting.overallRating(), batting.seamAbility(), batting.spinAbility(),
                        batting.aggressiveAbility(), batting.defensiveAbility(), batting.hand(),
                        batting.runningAbility(), batting.powerAbility(), batting.shortBallAbility(),
                        batting.composure()),
                new BowlingAttributes(bowling.overallRating(), bowling.arm(), bowling.style(), bowling.speedInMph(),
                        bowling.accuracy(), bowling.movement(), bowling.stamina(), bowling.death(),
                        detail(bowling.detail())),
                saved.wicketkeeper(), saved.form(),
                new FieldingAttributes(saved.fielding().fielding(), saved.fielding().keeping(),
                        saved.fielding().speed(), saved.fielding().closeCatching(), saved.fielding().throwing()),
                new CaptaincyAttributes(saved.captaincy().management(), saved.captaincy().tactics()),
                saved.preference().toPreference());
    }

    private static SavedBowlingDetail saved(BowlingDetail detail) {
        return new SavedBowlingDetail(detail.swing(), detail.seam(), detail.bounce(), detail.flight(),
                detail.variation(), detail.composure());
    }

    private static BowlingDetail detail(SavedBowlingDetail saved) {
        return new BowlingDetail(saved.swing(), saved.seam(), saved.bounce(), saved.flight(), saved.variation(),
                saved.composure());
    }

    private static Innings innings(Match before, SavedInnings saved, Side batting, Side bowling) {
        if (batting.equals(bowling)) {
            throw new IllegalArgumentException("A team can't bowl to itself");
        }
        List<Over> overs = saved.overs().stream()
                .map(over -> new Over(bowling.player(over.bowler()), balls(over.balls(), batting, bowling),
                        batting.player(over.nextOverStriker()), batting.player(over.nextOverNonStriker())))
                .toList();
        SavedPartOver savedPartOver = saved.partOver();
        PartOver partOver = savedPartOver == null ? null : new PartOver(bowling.player(savedPartOver.bowler()),
                balls(savedPartOver.balls(), batting, bowling), batting.player(savedPartOver.striker()),
                batting.player(savedPartOver.nonStriker()));
        Map<Player, BattingAggression> aggression = saved.aggression().entrySet().stream()
                .collect(Collectors.toMap(e -> batting.player(e.getKey()), Map.Entry::getValue));
        // The rule isn't saved, so a restored innings declares as the computer's captain would have had it, at the
        // match's difficulty, which is a function of the overs alone, or never for the user's side, who declares
        // when they choose. The sides are as they stood when it started, with anyone concussed before then replaced
        Team declaring = before.battingSide(batting.team());
        return before.keepingToItsRules(Innings.restore(before.asItStands(bowling.team()), declaring,
                declaring.equals(before.playerTeam()) ? _ -> false
                        : COMPUTER.at(before.difficulty()).declare(before, declaring),
                before.type(), new Innings.State(overs, partOver, saved.status(), saved.declared(), saved.runsToWin(),
                        saved.maxOvers(), aggression,
                        saved.fieldChanges().stream()
                                .map(change -> new FieldChange(change.ball(), setting(change.field())))
                                .toList(),
                        saved.keptFields().entrySet().stream()
                                .collect(Collectors.toMap(e -> bowling.player(e.getKey()),
                                        e -> setting(e.getValue()))),
                        saved.unfit().stream().map(bowling::player).collect(Collectors.toSet()),
                        saved.newBalls(),
                        saved.rollings() == null ? null : saved.rollings().stream()
                                .map(r -> new Rolled(r.over(), r.elapsed(), r.roller())).toList()))
                // Those who could field for anyone hurt, as when it started, which isn't saved as it follows
                .withSubstitutes(before.reservesLeft(bowling.team()))).comingAfter(before);
    }

    private static ImmutableList<BallResult> balls(List<SavedBall> saved, Side batting, Side bowling) {
        return saved.stream().map(ball -> {
            SavedMissedChance missed = ball.missed();
            return new BallResult(ball.runs(), ball.wicket(), batting.player(ball.batter()), ball.wicketType(),
                    bowling.player(ball.fielder()), ball.extra(), batting.player(ball.nonStriker()),
                    ball.nonStrikerOut(),
                    missed == null ? null : new MissedChance(missed.type(), bowling.player(missed.fielder())),
                    appeal(ball.appeal(), bowling), trajectory(ball.trajectory()), shot(ball.shot()),
                    ball.retired() == null ? null : new RetiredHurt(ball.retired().injury(),
                            batting.player(ball.retired().replacement())),
                    ball.fumble() == null ? null : new Fumble(ball.fumble().kind(),
                            bowling.player(ball.fumble().fielder()), ball.fumble().runs()),
                    ball.rareCall());
        }).collect(ImmutableList.toImmutableList());
    }

    private static Appeal appeal(SavedAppeal saved, Side bowling) {
        return saved == null ? null : new Appeal(saved.type(), bowling.player(saved.fielder()), saved.givenOut(),
                saved.out(), saved.doubt(), saved.status());
    }
}
