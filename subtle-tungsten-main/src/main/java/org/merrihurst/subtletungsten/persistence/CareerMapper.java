package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.CoachingStaff;
import org.merrihurst.subtletungsten.league.career.Groundspeople;
import org.merrihurst.subtletungsten.league.commerce.TicketService;
import org.merrihurst.subtletungsten.league.career.Records;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.league.finance.TicketPrices;
import org.merrihurst.subtletungsten.league.world.FinerAttributes;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.players.CaptaincyAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.persistence.CareerStore.CareerStoreException;
import org.merrihurst.subtletungsten.persistence.CareerStore.StoredResult;
import org.merrihurst.subtletungsten.persistence.CareerStore.StoredSnapshot;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Turns a career into a snapshot and back. A snapshot is the career's JSON, compressed, as a whole world is a few
 * megabytes of it and compresses to a fraction.
 * <p>
 * The format has a version, which {@link #FORMAT_VERSION} is. A change that old snapshots can't be read as adds a step
 * to {@link #decode} that brings the previous version's JSON up to date, and bumps the version; test fixtures of old
 * saves keep it honest. A snapshot of a later version than this app's is refused rather than guessed at.
 */
public final class CareerMapper {

    /**
     * Version 10 added the user's club captain ({@code Desk.clubCaptain}). An older save has none, which reads as
     * {@code null} and plays as the captain chosen fixture by fixture, so it needs no step; the version is bumped so
     * that an older app refuses the newer save rather than quietly dropping the appointment. Version 11 added the
     * fixtures each player has captained (see the note in {@link #decode}), which needs no step either.
     */
    public static final int FORMAT_VERSION = 11;

    private static final JsonMapper JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            // A record component missing from an older save reads as null, which for a primitive would be refused; reading it
            // as 0 or false lets the record's constructor fill it in (see the loan ids)
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .addModule(CompactRecords.module())
            .build();

    private CareerMapper() {
    }

    public static StoredSnapshot encode(Career career) {
        return new StoredSnapshot(career.season(), career.week(), career.week() == 0, FORMAT_VERSION,
                compress(JSON.writeValueAsString(career)));
    }

    /**
     * @throws CareerStoreException if the snapshot can't be read, e.g. because a newer version of the app made it
     */
    public static Career decode(StoredSnapshot snapshot) {
        if (snapshot.formatVersion() > FORMAT_VERSION || snapshot.formatVersion() < 1) {
            throw new CareerStoreException("The saved career is in format " + snapshot.formatVersion()
                    + ", which this version of the app can't read");
        }
        try {
            JsonNode json = JSON.readTree(decompress(snapshot.data()));
            if (snapshot.formatVersion() < 2) {
                pricesByFormat(json);
            }
            if (snapshot.formatVersion() < 4) {
                groundStaff(json);
            }
            if (snapshot.formatVersion() < 5) {
                groundShapes(json);
            }
            if (snapshot.formatVersion() < 8) {
                finerAttributes(json);
            }
            if (snapshot.formatVersion() < 9) {
                captaincy(json);
            }
            Career career = JSON.treeToValue(json, Career.class);
            // A career from before the record book has its best scores and figures from its players' figures, so
            // that nothing short of them is taken for a record
            career = json.has("recordBook") ? career : Records.found(career);
            // Version 11 added the fixtures each player has captained this season, to their condition and to each
            // performance, which need no step: a count missing from an older save reads as none, as it should, since
            // nobody's captaincy grew before it was kept. The version is bumped all the same so that an older app
            // refuses a newer save rather than reading it and dropping what its captains have learnt
            // Version 3 added head groundspeople, and version 6 coaches, whom an older career is given now as a new one
            // is when founded. Version 7 added the women's sides, which an older career is given at the end of its
            // season (by WomensSides, which needs the static data), and its players read as men
            career = snapshot.formatVersion() < 3 ? Groundspeople.found(career) : career;
            return snapshot.formatVersion() < 6 ? CoachingStaff.found(career) : career;
        } catch (RuntimeException e) {
            throw new CareerStoreException("The saved career can't be read", e);
        }
    }

    /**
     * Brings a version 1 career up to version 2, in which a ticket has a price for each format. A price the user chose
     * becomes their price for all three, as they set it. One a club's rule set was for limited-overs cricket, and had
     * been charged for four-day cricket too, so its four-day price becomes the usual share of it.
     */
    static void pricesByFormat(JsonNode career) {
        JsonNode money = career.get("money");
        if (money == null) {
            return;
        }
        JsonNode commerce = money.get("commerce");
        JsonNode chosen = commerce == null ? null : commerce.get("chosenPrices");
        Set<String> chosenBy = chosen instanceof ObjectNode clubs ? Set.copyOf(clubs.propertyNames()) : Set.of();
        JsonNode competition = career.get("competition");
        JsonNode divisions = competition == null ? null : competition.get("divisions");
        byFormat(money.get("ticketPrices"), chosenBy, divisions);
        byFormat(chosen, chosenBy, divisions);
    }

    /**
     * Brings a version 3 career up to version 4, in which a club's staff budget has a line for its groundstaff. Every
     * club spent its division's standard on everything else, and its ground was kept as the standard keeps one, so
     * that's what it spends on groundstaff.
     */
    static void groundStaff(JsonNode career) {
        JsonNode money = career.get("money");
        JsonNode staff = money == null ? null : money.get("staff");
        if (!(staff instanceof ObjectNode clubs)) {
            return;
        }
        JsonNode competition = career.get("competition");
        JsonNode divisions = competition == null ? null : competition.get("divisions");
        for (String club : List.copyOf(clubs.propertyNames())) {
            JsonNode division = divisions == null ? null : divisions.get(club);
            if (clubs.get(club) instanceof ObjectNode budget && !budget.has("groundStaff")) {
                // Read as nothing, it would neglect the ground, so a budget whose club has no division is refused
                if (division == null || !division.isString()) {
                    throw new IllegalArgumentException("Club " + club + " has a staff budget but no division");
                }
                budget.put("groundStaff", StaffBudget.standard(Division.valueOf(division.asString())).groundStaff());
            }
        }
    }

    /**
     * Brings a version 4 career up to version 5, in which a ground's rope has a shape rather than one distance. Every
     * ground was round, so each keeps its distance all the way round, as its matches have it, rather than taking the
     * static data's shape, which would change grounds the user has already played at.
     */
    static void groundShapes(JsonNode node) {
        if (node instanceof ObjectNode object) {
            JsonNode metres = object.get("boundaryMetres");
            if (metres != null && metres.isNumber() && object.has("pitchLeaning") && !object.has("boundary")) {
                ArrayNode radii = object.putObject("boundary").putArray("radiiM");
                for (int i = 0; i < Boundary.BEARINGS; i++) {
                    radii.add(metres.asDouble());
                }
                object.remove("boundaryMetres");
            }
        }
        node.values().forEach(CareerMapper::groundShapes);
    }

    /**
     * Brings a version 7 career up to version 8, in which players have composure, stamina, death bowling, close catching
     * and throwing. Each of the world's players is given them as a new career's would be, from their id and their saved
     * ratings (see {@link FinerAttributes}), so nothing is drawn. A player held anywhere without an id, which a career
     * shouldn't have, is given each at its headline, which plays as before.
     */
    static void finerAttributes(JsonNode node) {
        if (node instanceof ObjectNode object) {
            if (object.get("player") instanceof ObjectNode player && isPlayer(player) && object.get("id") != null
                    && object.get("id").isInt()) {
                unrated(player);
                Player derived = FinerAttributes.of(object.get("id").asInt(), JSON.treeToValue(player, Player.class));
                object.set("player", JSON.valueToTree(derived));
                return;
            }
            if (isPlayer(object)) {
                unrated(object);
                return;
            }
        }
        node.values().forEach(CareerMapper::finerAttributes);
    }

    /**
     * Brings a version 8 career up to version 9, in which players have captaincy. Each of the world's players is given
     * theirs as a new career's would be, from their id alone (see {@link FinerAttributes#captaincy}), so nothing is
     * drawn. A player held anywhere without an id is an average captain. Who captains a side isn't saved but chosen
     * for each fixture, so an older career's selections read as leaving it to the selectors.
     */
    static void captaincy(JsonNode node) {
        if (node instanceof ObjectNode object) {
            if (object.get("player") instanceof ObjectNode player && isPlayer(player) && object.get("id") != null
                    && object.get("id").isInt()) {
                player.set("captaincy", JSON.valueToTree(FinerAttributes.captaincy(object.get("id").asInt())));
                return;
            }
            if (isPlayer(object)) {
                if (!object.has("captaincy")) {
                    object.set("captaincy", JSON.valueToTree(CaptaincyAttributes.AVERAGE));
                }
                return;
            }
        }
        node.values().forEach(CareerMapper::captaincy);
    }

    private static boolean isPlayer(ObjectNode node) {
        return node.get("battingAttributes") instanceof ObjectNode && node.get("bowlingAttributes") instanceof ObjectNode
                && node.get("fielding") instanceof ObjectNode;
    }

    /**
     * Gives a player each finer attribute at its headline, where they don't have it.
     */
    private static void unrated(ObjectNode player) {
        ObjectNode batting = (ObjectNode) player.get("battingAttributes");
        if (!batting.has("composure")) {
            batting.set("composure", batting.get("overallRating"));
        }
        ObjectNode bowling = (ObjectNode) player.get("bowlingAttributes");
        if (!bowling.has("stamina")) {
            bowling.set("stamina", bowling.get("overallRating"));
            bowling.set("death", bowling.get("overallRating"));
        }
        ObjectNode fielding = (ObjectNode) player.get("fielding");
        if (!fielding.has("closeCatching")) {
            fielding.set("closeCatching", fielding.get("fielding"));
            fielding.set("throwing", fielding.get("speed"));
        }
        // Only so the player can be read: the step for version 9 gives them their own
        if (!player.has("captaincy")) {
            player.set("captaincy", JSON.valueToTree(CaptaincyAttributes.AVERAGE));
        }
    }

    /**
     * @param divisions each club's division, by which a chosen price that's now beyond its format's range is brought
     *                  back within it
     */
    private static void byFormat(JsonNode prices, Set<String> chosen, JsonNode divisions) {
        if (!(prices instanceof ObjectNode clubs)) {
            return;
        }
        List<String> priced = clubs.propertyNames().stream().filter(club -> clubs.get(club).isNumber()).toList();
        for (String club : priced) {
            long price = clubs.get(club).asLong();
            TicketPrices migrated = chosen.contains(club) ? TicketPrices.uniform(price)
                    : new TicketPrices(Math.round(price * TicketPrices.FOUR_DAY_SHARE), price, price);
            JsonNode division = divisions == null ? null : divisions.get(club);
            if (chosen.contains(club) && division != null && division.isString()) {
                migrated = TicketService.clamped(Division.valueOf(division.asString()), migrated);
            }
            clubs.set(club, JSON.createObjectNode().put("fourDay", migrated.fourDay())
                    .put("oneDay", migrated.oneDay()).put("t20", migrated.t20()));
        }
    }

    public static StoredResult encode(int season, int week, FixtureResult result) {
        return new StoredResult(result.fixtureId(), season, week, FORMAT_VERSION, JSON.writeValueAsString(result.forHistory()));
    }

    public static FixtureResult decode(StoredResult stored) {
        if (stored.formatVersion() > FORMAT_VERSION) {
            throw new CareerStoreException("A saved result is in format " + stored.formatVersion()
                    + ", which this version of the app can't read");
        }
        return JSON.readValue(stored.json(), FixtureResult.class);
    }

    private static String compress(String json) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
            gzip.write(json.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    private static String decompress(String data) {
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(data)))) {
            return new String(gzip.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException | IllegalArgumentException e) {
            throw new CareerStoreException("The saved career is damaged", e);
        }
    }
}
