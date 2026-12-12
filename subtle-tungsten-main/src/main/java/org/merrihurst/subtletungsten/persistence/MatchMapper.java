package org.merrihurst.subtletungsten.persistence;

import com.google.common.collect.ImmutableList;
import org.merrihurst.subtletungsten.engine.DeclarationRule;
import org.merrihurst.subtletungsten.model.Appeal;
import org.merrihurst.subtletungsten.model.BallResult;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchFitness;
import org.merrihurst.subtletungsten.model.MatchWeather;
import org.merrihurst.subtletungsten.model.MissedChance;
import org.merrihurst.subtletungsten.model.Stoppage;
import org.merrihurst.subtletungsten.model.Toss;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldChange;
import org.merrihurst.subtletungsten.model.field.FieldSetting;
import org.merrihurst.subtletungsten.model.field.Shot;
import org.merrihurst.subtletungsten.model.pitch.PitchArea;
import org.merrihurst.subtletungsten.model.pitch.PitchFeature;
import org.merrihurst.subtletungsten.model.pitch.PitchSpot;
import org.merrihurst.subtletungsten.model.pitch.PitchSurface;
import org.merrihurst.subtletungsten.model.pitch.Trajectory;
import org.merrihurst.subtletungsten.model.players.BattingAggression;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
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
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedFeature;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedField;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedFieldChange;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedFitness;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedFielding;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedInnings;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedMissedChance;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedOver;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedPartOver;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedPitch;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedPlayer;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedShot;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedSpot;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedStoppage;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedTeam;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedToss;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedTrajectory;
import org.merrihurst.subtletungsten.persistence.SavedMatch.SavedWeather;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Turns matches into the saved format and back.
 * <p>
 * An {@link Innings} is mutable and this doesn't lock it, so a caller saving a match that's being played must hold the
 * latest innings' lock while it's copied or encoded.
 */
public final class MatchMapper {

    /**
     * The version of the format that's written, to be stored alongside the JSON. Version 1, the whole match as one
     * {@link SavedMatch}, is only read to move it into rows (see {@link #upgrade}). Version 2 is read as it is, as only
     * its match row differs, by having no weather (see {@link SavedMatch}). Versions 1 to 3 don't hold bowlers'
     * accuracy or movement, which are read as their overall rating (see {@link #withBowlerRatings}), and versions 1 to
     * 4 don't hold batters' traits, which are read the same way (see {@link #withBatterTraits}). Versions 3 to 5 don't
     * hold stoppages, as the weather never stopped play then (see {@link #withNoStoppages}), and versions 1 to 6 don't
     * hold appeals (see {@link #withMissingBallFields}). Versions 1 to 7 don't
     * hold the pitch, as every match was played on the same one (see {@link #withNeutralPitch}), and versions 1 to 8
     * don't hold trajectories, as where balls landed wasn't modelled (see {@link #withMissingBallFields}).
     * Versions 1 to 9 don't hold fields, as none were set, and version 10 doesn't say whether a field was adjusted, as
     * fielders couldn't be moved (see {@link #withMissingFields}). Versions 1 to 11 don't hold fielders' speed, which
     * is read as average, as nobody's was rated then (see {@link #withFieldingSpeed}).
     * Versions 1 to 12 don't hold where balls went, as that wasn't modelled (see {@link #withMissingBallFields}).
     * Versions 1 to 13 don't hold what players brought into the match, as nothing was (see {@link #withNoFitness}),
     * or who was hurt in an innings, as nobody was (see {@link #withMissingFields}).
     */
    public static final int FORMAT_VERSION = 14;

    /**
     * The version before what players brought into a match was saved.
     */
    static final int WITHOUT_FITNESS = 13;

    /**
     * The version before where balls went was saved. Its match rows are the same as the current ones.
     */
    static final int WITHOUT_SHOTS = 12;

    /**
     * The version before fielders' speed was saved. Its match rows are otherwise the same as the current ones.
     */
    static final int WITHOUT_FIELDING_SPEED = 11;

    /**
     * The version before adjusted fields were saved. Its match rows are the same as the current ones.
     */
    static final int WITHOUT_ADJUSTED_FIELDS = 10;

    /**
     * The version before fields were saved. Its match rows are the same as the current ones.
     */
    static final int WITHOUT_FIELDS = 9;

    /**
     * The version before balls' trajectories were saved. Its match rows are the same as the current ones.
     */
    static final int WITHOUT_TRAJECTORIES = 8;

    /**
     * The version before the pitch was saved.
     */
    static final int WITHOUT_PITCH = 7;

    /**
     * The version before appeals and reviews were saved. Its match rows are the same as the current ones.
     */
    static final int WITHOUT_REVIEWS = 6;

    /**
     * The version before the weather's stoppages were saved.
     */
    static final int WITHOUT_STOPPAGES = 5;

    /**
     * The version before batters' running, power and play against the short ball were saved.
     */
    static final int WITHOUT_BATTER_TRAITS = 4;

    /**
     * The version before bowlers' accuracy and movement were saved.
     */
    static final int WITHOUT_BOWLER_RATINGS = 3;

    /**
     * The version before weather was saved, whose match rows are read with {@link MatchWeather#NEUTRAL} weather.
     */
    static final int WITHOUT_WEATHER = 2;

    /**
     * Not the web layer's mapper, so that configuring that can't change the saved format. It's strict, so that JSON
     * that doesn't fit the records is refused rather than loaded with parts of the match missing.
     */
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,
                    DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .build();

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
            case FORMAT_VERSION -> JSON.readValue(stored.json(), MatchRow.class);
            case WITHOUT_FITNESS, WITHOUT_SHOTS -> beforeFitness(JSON.readTree(stored.json()));
            case WITHOUT_FIELDING_SPEED, WITHOUT_ADJUSTED_FIELDS, WITHOUT_FIELDS, WITHOUT_TRAJECTORIES ->
                    beforeFieldingSpeed(JSON.readTree(stored.json()));
            case WITHOUT_PITCH, WITHOUT_REVIEWS -> beforePitch(JSON.readTree(stored.json()));
            case WITHOUT_STOPPAGES -> beforePitch(withNoStoppages(JSON.readTree(stored.json())));
            case WITHOUT_BATTER_TRAITS -> beforePitch(withNoStoppages(withBatterTraits(JSON.readTree(stored.json()))));
            case WITHOUT_BOWLER_RATINGS -> beforePitch(
                    withNoStoppages(withMissingRatings(JSON.readTree(stored.json()))));
            case WITHOUT_WEATHER -> rowWithoutWeather(stored.json());
            default -> throw new IllegalArgumentException("Unknown match format version " + stored.formatVersion());
        };
        List<SavedInnings> inningses = new ArrayList<>();
        for (StoredInnings storedInnings : stored.inningses()) {
            checkIndex("Innings", storedInnings.index(), inningses.size());
            if (storedInnings.json() == null) {
                throw new IllegalArgumentException("Innings " + storedInnings.index() + " has overs but no row");
            }
            InningsRow innings = JSON.treeToValue(
                    withMissingFields(withMissingBallFields(JSON.readTree(storedInnings.json()))), InningsRow.class);
            List<SavedOver> overs = new ArrayList<>();
            for (StoredOver over : storedInnings.overs()) {
                checkIndex("Over", over.index(), overs.size());
                overs.add(JSON.treeToValue(withMissingBallFields(JSON.readTree(over.json())), SavedOver.class));
            }
            inningses.add(new SavedInnings(innings.battingTeamId(), innings.bowlingTeamId(), overs, innings.partOver(),
                    innings.status(), innings.declared(), innings.runsToWin(), innings.maxOvers(),
                    innings.aggression(), innings.fieldChanges(), innings.keptFields(), innings.unfit()));
        }
        return fromSaved(new SavedMatch(match.id(), match.type(), match.toss(), match.playerTeam(),
                match.opposingTeam(), inningses), weather(match.weather()), surface(match.pitch()),
                fitness(match.fitness()));
    }

    /**
     * Reads a version 2 match row, which is a version 3 one without the weather, as having been played in neutral
     * weather. Only a row of an object is given the weather, so other JSON is refused as a version 3 row would be.
     */
    private static MatchRow rowWithoutWeather(String json) {
        JsonNode row = withMissingRatings(JSON.readTree(json));
        if (row instanceof ObjectNode object) {
            object.set("weather", JSON.valueToTree(saved(MatchWeather.NEUTRAL)));
        }
        return beforePitch(row);
    }

    private static MatchRow beforePitch(JsonNode row) {
        return beforeFieldingSpeed(withNeutralPitch(row));
    }

    private static MatchRow beforeFieldingSpeed(JsonNode row) {
        return beforeFitness(withFieldingSpeed(row));
    }

    private static MatchRow beforeFitness(JsonNode row) {
        return JSON.treeToValue(withNoFitness(row), MatchRow.class);
    }

    /**
     * Says of a match row saved before version {@link #FORMAT_VERSION} that its players brought nothing into it, as
     * none did then. Like {@link #withBowlerRatings}, it only touches objects.
     *
     * @return the same tree, changed in place
     */
    private static JsonNode withNoFitness(JsonNode row) {
        if (row instanceof ObjectNode object) {
            object.set("fitness", JSON.valueToTree(SavedFitness.NONE));
        }
        return row;
    }

    /**
     * Gives each player in a match saved before version {@link #FORMAT_VERSION} the average speed in the field, as
     * nobody's speed was rated then and placing fielders by an average speed places them as they were. Like
     * {@link #withBowlerRatings}, it only touches objects.
     *
     * @param match as for {@link #withBowlerRatings}
     * @return the same tree, changed in place
     */
    static JsonNode withFieldingSpeed(JsonNode match) {
        for (String side : List.of("playerTeam", "opposingTeam")) {
            for (JsonNode player : match.path(side).path("players")) {
                if (player.path("fielding") instanceof ObjectNode fielding && !fielding.has("speed")) {
                    fielding.put("speed", FieldingAttributes.AVERAGE_RATING);
                }
            }
        }
        return match;
    }

    /**
     * Gives a match row saved before version {@link #WITHOUT_TRAJECTORIES} the pitch it was played on. Like
     * {@link #withBowlerRatings}, it only touches objects.
     *
     * @return the same tree, changed in place
     */
    private static JsonNode withNeutralPitch(JsonNode row) {
        if (row instanceof ObjectNode object) {
            object.set("pitch", JSON.valueToTree(saved(PitchSurface.NEUTRAL)));
        }
        return row;
    }

    /**
     * Gives the weather of a match row saved before version {@link #WITHOUT_REVIEWS} an empty list of stoppages. Like
     * {@link #withBowlerRatings}, it only touches objects.
     *
     * @return the same tree, changed in place
     */
    private static JsonNode withNoStoppages(JsonNode row) {
        if (row.path("weather") instanceof ObjectNode weather && !weather.has("stoppages")) {
            weather.putArray("stoppages");
        }
        return row;
    }

    /**
     * Gives each bowler in a match saved before version {@link #WITHOUT_BATTER_TRAITS} the accuracy and movement they
     * played with, which was their overall rating, as that's what the bowling played as before the two counted. Only
     * objects are touched, so JSON of the wrong shape is still refused as it would have been.
     *
     * @param match a match row, or a version 1 match, either of which holds the two sides as {@code playerTeam} and
     *              {@code opposingTeam}
     * @return the same tree, changed in place
     */
    static JsonNode withBowlerRatings(JsonNode match) {
        for (String side : List.of("playerTeam", "opposingTeam")) {
            for (JsonNode player : match.path(side).path("players")) {
                // Without an overall rating there's nothing to copy, and the record refuses the bowler as it should
                if (player.path("bowling") instanceof ObjectNode bowling && bowling.has("overallRating")) {
                    JsonNode overall = bowling.get("overallRating");
                    if (!bowling.has("accuracy")) {
                        bowling.set("accuracy", overall);
                    }
                    if (!bowling.has("movement")) {
                        bowling.set("movement", overall);
                    }
                }
            }
        }
        return match;
    }

    /**
     * Gives each batter in a match saved before version {@link #WITHOUT_STOPPAGES} the running, power and play against
     * the short ball they played with, which was their overall rating. Like {@link #withBowlerRatings}, it only
     * touches objects.
     *
     * @param match as for {@link #withBowlerRatings}
     * @return the same tree, changed in place
     */
    static JsonNode withBatterTraits(JsonNode match) {
        for (String side : List.of("playerTeam", "opposingTeam")) {
            for (JsonNode player : match.path(side).path("players")) {
                if (player.path("batting") instanceof ObjectNode batting && batting.has("overallRating")) {
                    JsonNode overall = batting.get("overallRating");
                    for (String trait : List.of("runningAbility", "powerAbility", "shortBallAbility")) {
                        if (!batting.has(trait)) {
                            batting.set(trait, overall);
                        }
                    }
                }
            }
        }
        return match;
    }

    /**
     * @return a match saved before either bowlers' ratings or batters' traits were, with both filled in
     */
    static JsonNode withMissingRatings(JsonNode match) {
        return withBatterTraits(withBowlerRatings(match));
    }

    /**
     * Says of each ball saved before version {@link #WITHOUT_PITCH} that there was no appeal, and of each saved before
     * version {@link #WITHOUT_FIELDS} that it had no trajectory, and of each saved before version
     * {@link #FORMAT_VERSION} that it had no shot. Unlike the ratings,
     * whether it's needed can't be told from the match's version: a save only writes the rows that may have changed,
     * so an old match's overs stay as they were after its own row has moved on. So it's done to every row read. Like
     * {@link #withBowlerRatings}, it only touches objects.
     *
     * @param tree an over's row, an innings' row or a version 1 match
     * @return the same tree, changed in place
     */
    static JsonNode withMissingBallFields(JsonNode tree) {
        addMissingBallFields(tree);
        addMissingBallFields(tree.path("partOver"));
        for (JsonNode innings : tree.path("inningses")) {
            addMissingBallFields(innings.path("partOver"));
            for (JsonNode over : innings.path("overs")) {
                addMissingBallFields(over);
            }
        }
        return tree;
    }

    private static void addMissingBallFields(JsonNode over) {
        for (JsonNode ball : over.path("balls")) {
            if (ball instanceof ObjectNode object) {
                for (String field : List.of("appeal", "trajectory", "shot")) {
                    if (!object.has(field)) {
                        object.putNull(field);
                    }
                }
            }
        }
    }

    /**
     * Says of an innings saved before version {@link #WITHOUT_ADJUSTED_FIELDS} that no field was set or kept in it,
     * and of one saved before version {@link #WITHOUT_FIELDING_SPEED} that no fielder had been moved in its fields. As
     * with {@link #withMissingBallFields}, the match's version can't tell whether it's needed, as an old innings' row
     * stays as it was after the match's row has moved on. Like {@link #withBowlerRatings}, it only touches objects.
     *
     * @return the same tree, changed in place
     */
    static JsonNode withMissingFields(JsonNode innings) {
        if (innings instanceof ObjectNode object) {
            if (!object.has("fieldChanges")) {
                object.putArray("fieldChanges");
            }
            if (!object.has("keptFields")) {
                object.putObject("keptFields");
            }
            if (!object.has("unfit")) {
                object.putArray("unfit");
            }
            for (JsonNode change : object.path("fieldChanges")) {
                addMissingAdjusted(change.path("field"));
            }
            for (JsonNode kept : object.path("keptFields")) {
                addMissingAdjusted(kept);
            }
        }
        return innings;
    }

    private static void addMissingAdjusted(JsonNode field) {
        if (field instanceof ObjectNode object && !object.has("adjusted")) {
            object.put("adjusted", false);
        }
    }

    private static void checkIndex(String what, int index, int expected) {
        if (index != expected) {
            throw new IllegalArgumentException(what + " " + expected + " is missing; the next stored is " + index);
        }
    }

    /**
     * Moves a match saved in version 1 into the rows of the current version. It's decoded on the way, so a match that
     * couldn't be loaded isn't moved.
     *
     * @param stored a version 1 row, with the whole match in its JSON and no inningses
     * @return the match's rows in the current version
     * @throws IllegalArgumentException if it isn't version 1, or doesn't describe a possible match
     * @throws tools.jackson.core.JacksonException if the JSON can't be read as version 1
     */
    static StoredMatch upgrade(StoredMatch stored) {
        if (stored.formatVersion() != 1) {
            throw new IllegalArgumentException("Can't upgrade match format version " + stored.formatVersion());
        }
        Match match = decodeVersion1(stored.json());
        if (match.id() != stored.matchId()) {
            throw new IllegalArgumentException("The row for match " + stored.matchId() + " holds match " + match.id());
        }
        return encode(stored.clientId(), stored.formToken(), match, Progress.NOTHING);
    }

    /**
     * @return the match saved as JSON in version 1 of the format, with each innings ready to be played on
     */
    static Match decodeVersion1(String json) {
        JsonNode match = withFieldingSpeed(withMissingBallFields(withMissingRatings(JSON.readTree(json))));
        match.path("inningses").forEach(MatchMapper::withMissingFields);
        return fromSaved(JSON.treeToValue(match, SavedMatch.class));
    }

    /**
     * @return a copy of the match as it is now, which later play doesn't change
     */
    public static SavedMatch toSaved(Match match) {
        return new SavedMatch(match.id(), match.type(), saved(match.toss()), saved(match.playerTeam()),
                saved(match.opposingTeam()), match.inningses().stream().map(MatchMapper::saved).toList());
    }

    /**
     * @return the match, with each innings ready to be played on
     * @throws IllegalArgumentException if it refers to a team or player that isn't there, names a player twice in a
     *                                  side, has a side bowl to itself, or holds values the domain doesn't allow. It isn't checked that the
     *                                  inningses could have been played in that order
     */
    public static Match fromSaved(SavedMatch saved) {
        return fromSaved(saved, MatchWeather.NEUTRAL, PitchSurface.NEUTRAL, MatchFitness.NONE);
    }

    /**
     * @param weather the match's weather, which {@link SavedMatch} doesn't hold
     * @param surface its pitch, likewise
     * @param fitness what its players brought into it, likewise
     * @see #fromSaved(SavedMatch)
     */
    static Match fromSaved(SavedMatch saved, MatchWeather weather, PitchSurface surface, MatchFitness fitness) {
        Side player = Side.of(saved.playerTeam());
        Side opposition = Side.of(saved.opposingTeam());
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
                weather, surface, fitness);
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
                saved(match.surface()), saved(match.fitness()));
    }

    private static SavedFitness saved(MatchFitness fitness) {
        return new SavedFitness(fitness.carried(), fitness.overRisk());
    }

    private static MatchFitness fitness(SavedFitness saved) {
        return new MatchFitness(saved.carried(), saved.overRisk());
    }

    private static SavedWeather saved(MatchWeather weather) {
        return new SavedWeather(weather.skies(), weather.dew(), weather.stoppages().stream()
                .map(s -> new SavedStoppage(s.cause(), s.from(), s.overs()))
                .toList());
    }

    private static MatchWeather weather(SavedWeather saved) {
        return new MatchWeather(saved.skies(), saved.dew(), saved.stoppages().stream()
                .map(s -> new Stoppage(s.cause(), s.from(), s.overs()))
                .toList());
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
                saved.keptFields(), saved.unfit());
    }

    private static SavedTeam saved(Team team) {
        return new SavedTeam(team.id(), team.name(), name(team.wicketkeeper()),
                team.players().stream().map(MatchMapper::saved).toList());
    }

    private static SavedPlayer saved(Player player) {
        BattingAttributes batting = player.battingAttributes();
        BowlingAttributes bowling = player.bowlingAttributes();
        return new SavedPlayer(player.name(),
                new SavedBatting(batting.overallRating(), batting.seamAbility(), batting.spinAbility(),
                        batting.aggressiveAbility(), batting.defensiveAbility(), batting.hand(),
                        batting.runningAbility(), batting.powerAbility(), batting.shortBallAbility()),
                new SavedBowling(bowling.overallRating(), bowling.arm(), bowling.style(), bowling.speedInMph(),
                        bowling.accuracy(), bowling.movement()),
                player.wicketkeeper(), player.form(),
                new SavedFielding(player.fielding().fielding(), player.fielding().keeping(),
                        player.fielding().speed()));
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
                keptFields, innings.getUnfit().stream().map(Player::name).sorted().toList());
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
                saved(ball.appeal()), saved(ball.trajectory()), saved(ball.shot()));
    }

    private static SavedShot saved(Shot shot) {
        return shot == null ? null : new SavedShot(shot.angle(), shot.reach(), shot.aerial(), shot.fielder());
    }

    private static Shot shot(SavedShot saved) {
        return saved == null ? null : new Shot(saved.angle(), saved.reach(), saved.aerial(), saved.fielder());
    }

    private static SavedTrajectory saved(Trajectory trajectory) {
        return trajectory == null ? null : new SavedTrajectory(trajectory.angle(), saved(trajectory.target()),
                saved(trajectory.landed()), trajectory.swingCm(), trajectory.deviationCm(), trajectory.bounce());
    }

    private static SavedSpot saved(PitchSpot spot) {
        return new SavedSpot(spot.fromStumpsM(), spot.lineCm());
    }

    private static Trajectory trajectory(SavedTrajectory saved) {
        return saved == null ? null : new Trajectory(saved.angle(), spot(saved.target()), spot(saved.landed()),
                saved.swingCm(), saved.deviationCm(), saved.bounce());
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
     * A restored XI, with its players by name. Each side has its own, as the other may have a namesake.
     */
    private record Side(Team team, Map<String, Player> byName) {

        static Side of(SavedTeam saved) {
            List<Player> players = saved.players().stream().map(MatchMapper::player).toList();
            // Players are identified by name, so two of the same name in a side couldn't be told apart
            Map<String, Player> byName = players.stream().collect(Collectors.toMap(Player::name, Function.identity(),
                    (first, _) -> {
                        throw new IllegalArgumentException(first.name() + " is in the " + saved.name() + " XI twice");
                    }));
            Player keeper = find(byName, saved.name(), saved.wicketkeeper());
            return new Side(new Team(players, saved.name(), saved.id(), keeper), byName);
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
                        batting.runningAbility(), batting.powerAbility(), batting.shortBallAbility()),
                new BowlingAttributes(bowling.overallRating(), bowling.arm(), bowling.style(), bowling.speedInMph(),
                        bowling.accuracy(), bowling.movement()),
                saved.wicketkeeper(), saved.form(),
                new FieldingAttributes(saved.fielding().fielding(), saved.fielding().keeping(),
                        saved.fielding().speed()));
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
        // The rule isn't saved, and the mapper has no captain, so a restored innings declares by the rulebook. A captain
        // whose declarations differ from RulebookCaptain's would need the rule (or the captain) restored here
        return Innings.restore(bowling.team(), batting.team(), DeclarationRule.forCaptainOf(before, batting.team()),
                before.type(), new Innings.State(overs, partOver, saved.status(), saved.declared(), saved.runsToWin(),
                        saved.maxOvers(), aggression,
                        saved.fieldChanges().stream()
                                .map(change -> new FieldChange(change.ball(), setting(change.field())))
                                .toList(),
                        saved.keptFields().entrySet().stream()
                                .collect(Collectors.toMap(e -> bowling.player(e.getKey()),
                                        e -> setting(e.getValue()))),
                        saved.unfit().stream().map(bowling::player).collect(Collectors.toSet())));
    }

    private static ImmutableList<BallResult> balls(List<SavedBall> saved, Side batting, Side bowling) {
        return saved.stream().map(ball -> {
            SavedMissedChance missed = ball.missed();
            return new BallResult(ball.runs(), ball.wicket(), batting.player(ball.batter()), ball.wicketType(),
                    bowling.player(ball.fielder()), ball.extra(), batting.player(ball.nonStriker()),
                    ball.nonStrikerOut(),
                    missed == null ? null : new MissedChance(missed.type(), bowling.player(missed.fielder())),
                    appeal(ball.appeal(), bowling), trajectory(ball.trajectory()), shot(ball.shot()));
        }).collect(ImmutableList.toImmutableList());
    }

    private static Appeal appeal(SavedAppeal saved, Side bowling) {
        return saved == null ? null : new Appeal(saved.type(), bowling.player(saved.fielder()), saved.givenOut(),
                saved.out(), saved.doubt(), saved.status());
    }
}
