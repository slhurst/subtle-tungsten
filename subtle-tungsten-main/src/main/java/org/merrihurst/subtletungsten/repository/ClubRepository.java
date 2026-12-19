package org.merrihurst.subtletungsten.repository;

import com.google.common.base.Preconditions;
import org.jooq.DSLContext;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.world.ClubDirectory;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.ClubKind;
import org.merrihurst.subtletungsten.model.league.ClubSide;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.Region;
import org.merrihurst.subtletungsten.model.league.Rivalry;
import org.merrihurst.subtletungsten.model.league.Stand;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

import static org.merrihurst.subtletungsten.jooq.Tables.CLUB;
import static org.merrihurst.subtletungsten.jooq.Tables.CLUB_SIDE;
import static org.merrihurst.subtletungsten.jooq.Tables.GROUND;
import static org.merrihurst.subtletungsten.jooq.Tables.RIVALRY;
import static org.merrihurst.subtletungsten.jooq.Tables.STAND;

/**
 * The county and city clubs, their grounds as a career starts with them, and their rivalries, from the static data.
 * Amateur clubs aren't here: each career generates its own.
 */
@Component
public final class ClubRepository implements ClubDirectory {

    /** The club id of the cup's headquarters ground, which belongs to no club. */
    private static final double NORTHERN = 53.5;
    private static final double SOUTHERN = 51.3;

    private final List<Club> clubs;
    private final List<Club> towns;
    private final Map<Integer, Club> clubsById;
    private final Map<Integer, Integer> counties;
    private final Map<Integer, Division> startingDivisions;
    private final Map<Integer, Double> latitudes;
    private final Map<Integer, Ground> grounds;
    private final List<Rivalry> rivalries;
    private final List<ClubSide> sides;

    public ClubRepository(DSLContext create) {
        var records = create.selectFrom(CLUB).orderBy(CLUB.ID).fetch();
        List<Club> all = records.map(r -> new Club(Math.toIntExact(r.getId()), r.getName(), r.getShortName(),
                ClubKind.valueOf(r.getKind()), Region.valueOf(r.getRegion()), r.getPopulation(), r.getFounded(),
                r.getColour(), r.getTrimColour()));
        // A town club has only a women's side, so the men's world, which is all a career has yet, leaves it out
        clubs = all.stream().filter(club -> club.kind() != ClubKind.TOWN).toList();
        towns = all.stream().filter(club -> club.kind() == ClubKind.TOWN).toList();
        clubsById = all.stream().collect(Collectors.toUnmodifiableMap(Club::id, Function.identity()));
        counties = records.stream().filter(r -> r.getCountyId() != null).collect(Collectors.toUnmodifiableMap(
                r -> Math.toIntExact(r.getId()), r -> Math.toIntExact(r.getCountyId())));
        startingDivisions = records.stream().filter(r -> r.getStartingDivision() != null)
                .collect(Collectors.toUnmodifiableMap(
                r -> Math.toIntExact(r.getId()), r -> CountyPyramid.PYRAMID.named(r.getStartingDivision())));
        latitudes = records.stream().collect(Collectors.toUnmodifiableMap(
                r -> Math.toIntExact(r.getId()), r -> r.getLatitude().doubleValue()));

        var stands = create.selectFrom(STAND).orderBy(STAND.CLUB_ID, STAND.POSITION).fetch().stream()
                .collect(Collectors.groupingBy(r -> Math.toIntExact(r.getClubId()),
                        Collectors.mapping(r -> new Stand(r.getName(), r.getCapacity()), Collectors.toList())));
        Preconditions.checkState(clubs.stream().allMatch(club -> startingDivisions.containsKey(club.id()))
                        && towns.stream().noneMatch(town -> startingDivisions.containsKey(town.id())),
                "Every county and city club, and no town club, has a men's starting division");
        Preconditions.checkState(stands.keySet().containsAll(clubsById.keySet()),
                "Every club needs a ground with stands");
        grounds = create.selectFrom(GROUND).fetch().stream()
                .map(r -> new Ground(Math.toIntExact(r.getClubId()), r.getName(),
                        stands.get(Math.toIntExact(r.getClubId())), r.getFloodlights() != 0, r.getPavilion(),
                        r.getHospitalityBoxes(), new CricketGround(PitchType.valueOf(r.getPitchType()),
                        Boundary.shaped(r.getStraightMetres(), r.getSquareMetres(), r.getOffsetMetres()))))
                .collect(Collectors.toUnmodifiableMap(Ground::clubId, Function.identity()));

        rivalries = create.selectFrom(RIVALRY).orderBy(RIVALRY.CLUB_ID, RIVALRY.OTHER_CLUB_ID).fetch()
                .map(r -> new Rivalry(Math.toIntExact(r.getClubId()), Math.toIntExact(r.getOtherClubId()),
                        r.getStrength()));
        sides = create.selectFrom(CLUB_SIDE).orderBy(CLUB_SIDE.CLUB_ID, CLUB_SIDE.CATEGORY).fetch()
                .map(r -> new ClubSide(Math.toIntExact(r.getClubId()), Category.valueOf(r.getCategory()),
                        r.getFounded(), r.getStartingDivision() == null ? null
                        : CountyPyramid.PYRAMID.named(r.getStartingDivision())));
        Preconditions.checkState(sides.stream().filter(side -> side.category() == Category.MEN)
                        .map(ClubSide::clubId).toList().equals(clubs.stream().map(Club::id).toList()),
                "Every county and city club has a men's side, and no town club has");
    }

    /**
     * @return the town clubs, which have only a women's side, in id order
     */
    public List<Club> towns() {
        return towns;
    }

    /**
     * @return the category's sides, in club id order: every county and city club's men's side, or the women's sides
     * of the clubs that have one
     */
    public List<ClubSide> sides(Category category) {
        return sides.stream().filter(side -> side.category() == category).toList();
    }

    /**
     * @return the county and city clubs, in id order
     */
    public List<Club> clubs() {
        return clubs;
    }

    /**
     * @throws IllegalArgumentException if there's no county, city or town club with the id
     */
    public Club club(int id) {
        Club club = clubsById.get(id);
        Preconditions.checkArgument(club != null, "There's no club %s", id);
        return club;
    }

    /**
     * @return the county club that a city club shares its catchment with, or empty for any other club
     */
    public OptionalInt countyOf(int clubId) {
        Integer county = counties.get(clubId);
        return county == null ? OptionalInt.empty() : OptionalInt.of(county);
    }

    /**
     * @return where each county and city club plays in a career that has no history to say otherwise
     */
    public Map<Integer, Division> startingDivisions() {
        return startingDivisions;
    }

    /**
     * @return how far north a club is, in degrees of latitude, for {@code PromotionRelegation}. A club that isn't a
     * county or city one (an amateur club, which a career generates) has no place, so it's given a typical latitude
     * for its region, which is well clear of the border, so that such a club is the last to be moved across it.
     * Latitude only approximates distance from the border, which slopes: some northern clubs lie south of southern ones
     */
    public ToDoubleFunction<Club> northing() {
        return club -> {
            Double latitude = latitudes.get(club.id());
            return latitude != null ? latitude : club.region() == Region.NORTH ? NORTHERN : SOUTHERN;
        };
    }

    /**
     * @return the club's ground as a career starts with it
     * @throws IllegalArgumentException if there's no county or city club with the id
     */
    public Ground ground(int clubId) {
        return grounds.get(club(clubId).id());
    }

    /**
     * @return the neutral ground that no club owns, where the cup final is played; its club id is 0
     */
    public Ground headquarters() {
        return grounds.get(HEADQUARTERS);
    }

    public List<Rivalry> rivalries() {
        return rivalries;
    }

    /**
     * @return the rivalry between the two clubs, in either order, if they have one
     */
    public Optional<Rivalry> rivalry(int clubId, int otherClubId) {
        return rivalries.stream().filter(r -> r.between(clubId, otherClubId)).findFirst();
    }
}
