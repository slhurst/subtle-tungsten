package org.merrihurst.subtletungsten.persistence;

import org.merrihurst.career.Career;
import org.merrihurst.career.OwnFixture;
import org.merrihurst.career.finance.LedgerCategory;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.sport.Sport;
import org.merrihurst.career.store.CareerStore.CareerStoreException;
import org.merrihurst.career.store.CareerStore.StoredCareer;
import org.merrihurst.career.store.CareerStore.StoredResult;
import org.merrihurst.career.store.CareerStore.StoredSnapshot;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Turns a career into a snapshot and back. A snapshot is the career's JSON, compressed, as a whole world is a few
 * megabytes of it and compresses to a fraction.
 * <p>
 * The format has a version, which {@link #FORMAT_VERSION} is, and a snapshot or result of any other version is refused
 * rather than guessed at. Older saves aren't brought up to date: a change that they can't be read as bumps the version,
 * and the careers saved before it are refused, with a message the user can read (see {@link #reads}).
 */
public final class CareerMapper {

    /**
     * Version 12 dropped the steps that brought older saves up to date, as the career is reshaped into a framework that
     * other sports can use (see {@code docs/sports-framework.md}). Every save before it is refused, so that none is
     * read without the steps it was written to need.
     * <p>
     * Version 13 moved the groundspeople into the career's extensions ({@link ExtensionStates}). A save of 12 would
     * read as a career with none, so it's refused like the rest.
     * <p>
     * Version 14 saves a player's attributes as their sport's athlete ({@link AthleteCodec}), under the name
     * {@code athlete} rather than {@code player}. Version 15 moved the record book, the matchups and the feats
     * into the extensions too.
     * <p>
     * Version 16 kept a result's classification in place of its outcome.
     * <p>
     * Version 17 put cricket's scores and innings in a result's detail, and 18 a player's runs and wickets in their
     * performance's figures.
     * <p>
     * Version 19 saved a fixture's entrants in place of its home and away clubs.
     * Version 20 saved a market search's lowest figures and order by the sport's rating keys.
     * Version 21 saved a drawn cup round by its number, as the core's draw holds it.
     * Version 22 saved what the sport's structure carries over from a season (`carried`), not its four-day fixtures.
     * Version 23 saved the user's picked sides by club, in place of a home and an away XI.
     * Version 24 saved a side's specialist (`specialistId`, `specialist`), not its keeper, as any sport's line-up has.
     * Version 25 names the career's sport ({@code sport}), and a career of a sport this app doesn't play is refused
     * ({@link #OTHER_SPORT}).
     * Version 26 saved a club's ticket prices by format ({@code byFormat}), not in a field for each of cricket's.
     * Version 27 saved how a ground plays as its sport's ({@code playing}: cricket's pitch leaning and rope), not
     * in fields of the ground's own.
     * Version 28 saved a ground's own building as its {@code facilities}, which its sport names, not its pavilion.
     */
    public static final int FORMAT_VERSION = 28;

    /**
     * What the user is told of a career saved by an older version of the app.
     */
    public static final String OUTDATED = "That career was saved by an older version of the game, which this one can't"
            + " carry on";

    /**
     * What the user is told of a career of a sport this app doesn't play.
     */
    public static final String OTHER_SPORT = "That career is of a sport this game doesn't play";

    /**
     * The sport this app plays, which a career read back is given: the save names its sport, and one of another is
     * refused, since the save holds what only that sport's own code can read back.
     */
    private static final Sport SPORT = CricketSport.SPORT;

    private static final JsonMapper JSON = JsonMapper.builder()
            // A career's sport is written as its name, outside the career's own fields (see encode)
            .addMixIn(Career.class, UnsavedSport.class)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            // A component left out of the JSON reads as 0 or false rather than being refused, so that a record's
            // constructor can fill it in (see the loan ids)
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .addModule(CompactRecords.module())
            .addModule(CompactBests.module())
            .addModule(Divisions.module(SPORT.pyramid()))
            .addModule(Formats.module(SPORT.formats()))
            .addModule(CoachRoleKeys.module(SPORT.coachRoles()))
            .addModule(SlotTypeKeys.module(SPORT.sponsorSlots()))
            .addModule(AthleteCodec.cricket())
            .addModule(ExtensionStates.module(SPORT.extensions()))
            // Cricket brings no ledger lines of its own yet, so the career's are all there are
            .addModule(LedgerLines.module(List.of(LedgerCategory.values())))
            // What the career's core keeps of the sport without naming it is cricket's in this app
            .addModule(CricketPayloads.module())
            .build();

    private CareerMapper() {
    }

    @JsonIgnoreProperties("sport")
    private abstract static class UnsavedSport {
    }

    /**
     * @return whether a snapshot or result of this format can be read
     */
    public static boolean reads(int formatVersion) {
        return formatVersion == FORMAT_VERSION;
    }

    /**
     * @return whether a snapshot or result of this format was saved by an older version of the app, which is refused
     * with {@link #OUTDATED}
     */
    public static boolean isOlder(int formatVersion) {
        return formatVersion < FORMAT_VERSION;
    }

    public static StoredSnapshot encode(Career career) {
        // Through a tree, so that the sport's name sits beside the career's fields though the career doesn't write it;
        // a save is written once a week, so the second pass costs little
        ObjectNode tree = JSON.valueToTree(career);
        tree.put("sport", career.sport().name());
        return new StoredSnapshot(career.season(), career.week(), career.week() == 0, FORMAT_VERSION,
                compress(JSON.writeValueAsString(tree)));
    }

    /**
     * @return the career as its client's list has it
     */
    public static StoredCareer describe(Career career, UUID id, String key, long lastPlayed) {
        OptionalInt club = career.userClub();
        return new StoredCareer(id, key, career.userName(), club.isPresent() ? club.getAsInt() : null, lastPlayed,
                career.season(), career.week(), FORMAT_VERSION, career.own().stream()
                .filter(own -> !own.isSimulated() && !own.awaitsReserveDay()).map(OwnFixture::matchId).toList());
    }

    /**
     * @throws CareerStoreException if the snapshot can't be read, e.g. because another version of the app made it
     */
    public static Career decode(StoredSnapshot snapshot) {
        refuseUnread(snapshot.formatVersion());
        try {
            JsonNode tree = JSON.readTree(decompress(snapshot.data()));
            // An older save, which named no sport, was refused by its version above; one of this version must name it
            JsonNode sport = tree.get("sport");
            if (sport == null || !SPORT.name().equals(sport.asString())) {
                throw new CareerStoreException(OTHER_SPORT);
            }
            return JSON.treeToValue(tree, Career.class).withSport(SPORT);
        } catch (CareerStoreException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new CareerStoreException("The saved career can't be read", e);
        }
    }

    private static void refuseUnread(int formatVersion) {
        if (isOlder(formatVersion)) {
            throw new CareerStoreException(OUTDATED);
        }
        if (!reads(formatVersion)) {
            throw new CareerStoreException("That career was saved in format " + formatVersion
                    + ", by a newer version of the game than this one, which can't read it");
        }
    }

    public static StoredResult encode(int season, int week, FixtureResult result) {
        return new StoredResult(result.fixtureId(), season, week, FORMAT_VERSION, JSON.writeValueAsString(result.forHistory()));
    }

    public static FixtureResult decode(StoredResult stored) {
        refuseUnread(stored.formatVersion());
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

    // Package-private so that a test can read what a snapshot holds
    static String decompress(String data) {
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(data)))) {
            return new String(gzip.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException | IllegalArgumentException e) {
            throw new CareerStoreException("The saved career is damaged", e);
        }
    }
}
