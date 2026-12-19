package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.engine.Groundkeeping;
import org.merrihurst.subtletungsten.league.finance.Catchments;
import org.merrihurst.subtletungsten.league.finance.Popularity;
import org.merrihurst.subtletungsten.league.finance.Stadium;
import org.merrihurst.subtletungsten.league.finance.StaffBudget;
import org.merrihurst.subtletungsten.league.finance.Support;
import org.merrihurst.subtletungsten.league.competition.Rivalries;
import org.merrihurst.subtletungsten.league.world.ClubIds;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.Ground;
import org.merrihurst.subtletungsten.model.league.Rivalry;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * The clubs of a career as they stand in one week: the pyramid's from the static data and the cup's amateurs from the
 * career, with each ground as the club's stadium has it now and each club's catchment as popularity shares it. Don't
 * keep one beyond the week it was made for.
 */
public final class Clubs {

    private final ClubRepository repository;
    private final Career career;
    private final Map<Integer, Integer> people = new HashMap<>();

    public Clubs(ClubRepository repository, Career career) {
        this.repository = repository;
        this.career = career;
        Map<Integer, List<Club>> cities = new HashMap<>();
        for (Club club : repository.clubs()) {
            OptionalInt county = repository.countyOf(club.id());
            if (county.isPresent()) {
                cities.computeIfAbsent(county.getAsInt(), _ -> new ArrayList<>()).add(club);
            }
        }
        cities.forEach((county, shared) -> people.putAll(
                Catchments.split(repository.club(county), shared, career.money().popularity())));
    }

    /**
     * @return the clubs as another week of the same career has them, from the same static data
     */
    public Clubs of(Career other) {
        return new Clubs(repository, other);
    }

    /**
     * @param clubId a club's id or a side's ({@link ClubIds#sideOf})
     */
    public boolean amateur(int clubId) {
        return ClubIds.clubOf(clubId) >= ClubIds.FIRST_AMATEUR;
    }

    /**
     * @param clubId a club's id or a side's. A women's side is its club named for them, with the side's id
     */
    public Club club(int clubId) {
        if (ClubIds.categoryOf(clubId) == Category.WOMEN) {
            Club club = club(ClubIds.clubOf(clubId));
            return new Club(clubId, club.name() + " Women", club.shortName(), club.kind(), club.region(),
                    club.population(), club.founded(), club.colour(), club.trim());
        }
        return amateur(clubId)
                ? career.world().amateur(clubId).orElseThrow(() -> new IllegalArgumentException("No club " + clubId))
                : repository.club(clubId);
    }

    /**
     * @return the club's ground now, which building changes, or the cup's headquarters for club 0
     */
    public Ground ground(int clubId) {
        if (ClubIds.categoryOf(clubId) == Category.WOMEN) {
            // A women's side plays at its club's ground
            return ground(ClubIds.clubOf(clubId));
        }
        if (clubId == ClubRepository.HEADQUARTERS) {
            return repository.headquarters();
        }
        if (amateur(clubId)) {
            return career.world().amateurGround(clubId).orElseThrow();
        }
        Stadium stadium = career.money().stadiums().get(clubId);
        return stadium == null ? repository.ground(clubId) : stadium.ground();
    }

    /**
     * @return whose ground a fixture is played at: the home club's, or {@link ClubRepository#HEADQUARTERS} for a
     * fixture at a neutral venue
     */
    public int groundOwner(Fixture fixture) {
        return career.sport().structure().host(fixture).orElse(ClubRepository.HEADQUARTERS);
    }

    /**
     * @return the ground a fixture is played at, as its match keeps it: the home club's, or the cup's headquarters,
     * which belongs to neither side, for a fixture at a neutral venue
     */
    public MatchGround venue(Fixture fixture) {
        Ground ground = ground(groundOwner(fixture));
        MatchGround venue = new MatchGround(ground.name(), ground.boundary(),
                career.sport().structure().host(fixture).stream().mapToLong(id -> id).findFirst());
        return ClubIds.categoryOf(fixture.entrants().getFirst()) == Category.WOMEN ? venue.forWomen() : venue;
    }

    /**
     * @return how well the ground a fixture is played at is kept, by what its club spends on groundstaff against its
     * division's standard. Headquarters and an amateur club's ground are kept as usual, as they have no budget
     */
    public Groundkeeping groundkeeping(Fixture fixture) {
        int owner = groundOwner(fixture);
        StaffBudget staff = career.money().staff().get(ClubIds.clubOf(owner));
        Division division = career.competition().divisions().get(owner);
        return staff == null || division == null ? Groundkeeping.STANDARD : staff.groundkeeping(division);
    }

    /**
     * @return how many can get in: a stand being built closes
     */
    public int capacity(int clubId) {
        Stadium stadium = career.money().stadiums().get(ClubIds.clubOf(clubId));
        return stadium == null ? ground(clubId).capacity() : stadium.openCapacity();
    }

    public Support support(int clubId) {
        int club = ClubIds.clubOf(clubId);
        Popularity popularity = career.money().popularity().getOrDefault(club, Popularity.ORDINARY);
        Division division = career.competition().divisions().get(clubId);
        return new Support(people.getOrDefault(club, club(club).population()), popularity, division);
    }

    /**
     * @return the fixture as the pages name it: its competition and its clubs
     */
    public String describe(Fixture fixture) {
        String competition = fixture.isCup()
                ? career.sport().structure().cupRoundLabel(fixture.cupRound())
                : fixture.division().label();
        return competition + ", " + career.sport().structure().billing(fixture, id -> club(id).name());
    }

    /**
     * @return how strong the two clubs' rivalry is now, from 0 (none) to {@value Rivalries#FIERCEST}: geography's, as
     * the career's seasons have changed it
     */
    public int rivalry(int clubId, int otherClubId) {
        return career.competition().rivalries().strength(clubId, otherClubId, repository.rivalries());
    }

    /**
     * @return every rivalry there is now
     */
    public List<Rivalry> rivalries() {
        return career.competition().rivalries().all(repository.rivalries());
    }

    /**
     * @return the club's rivals now, fiercest first
     */
    public List<Rivalry> rivalsOf(int clubId) {
        return career.competition().rivalries().of(clubId, repository.rivalries());
    }

    public ClubRepository repository() {
        return repository;
    }
}
