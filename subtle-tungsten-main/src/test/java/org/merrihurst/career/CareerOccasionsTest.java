package org.merrihurst.career;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;
import org.merrihurst.career.finance.AttendanceModel;
import org.merrihurst.career.finance.BuildingProject;
import org.merrihurst.career.finance.BuildingWork;
import org.merrihurst.career.finance.SlotType;
import org.merrihurst.subtletungsten.league.cricket.CricketSponsors;
import org.merrihurst.career.finance.SponsorOffer;
import org.merrihurst.career.finance.SponsorProfile;
import org.merrihurst.career.finance.SponsorSlot;
import org.merrihurst.career.finance.Sponsorship;
import org.merrihurst.career.finance.Stadium;
import org.merrihurst.career.model.Club;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.Ground;
import org.merrihurst.career.model.Stand;
import org.merrihurst.career.store.CareerStore;
import org.merrihurst.career.versus.Sides;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Brand;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Floodlights;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentGround;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentSetting;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentStand;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.StandState;
import org.merrihurst.subtletungsten.engine.moment.Occasion;
import org.merrihurst.subtletungsten.engine.moment.RecordReach;
import org.merrihurst.subtletungsten.league.cricket.records.Bests;
import org.merrihurst.career.model.Category;
import org.merrihurst.subtletungsten.engine.moment.RecordBars;
import org.merrihurst.subtletungsten.model.SuperOver;
import org.merrihurst.subtletungsten.model.TieBreak;
import org.merrihurst.subtletungsten.engine.moment.Stakes;
import org.merrihurst.subtletungsten.league.cricket.CareerOccasions;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.FixtureStakes;
import org.merrihurst.subtletungsten.league.cricket.MatchDayTakings;
import org.merrihurst.subtletungsten.league.cricket.OwnMatches;
import org.merrihurst.subtletungsten.league.cricket.Venues;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Teams;
import org.merrihurst.subtletungsten.repository.CareerRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CareerOccasionsTest {

    private static final long MATCH_ID = 7;

    /** A store that keeps nothing, and can be made unreadable. */
    private static final class Forgetful implements CareerStore {
        boolean unreadable;

        @Override
        public List<StoredCareer> careers(String clientId) {
            if (unreadable) {
                throw new CareerStoreException("can't read");
            }
            return List.of();
        }

        @Override
        public void opened(String clientId, UUID careerId, long lastPlayed) {
            // Nothing is kept
        }

        @Override
        public Optional<StoredSnapshot> latest(String key) {
            return Optional.empty();
        }

        @Override
        public List<Long> fixtures(String key) {
            return List.of();
        }

        @Override
        public void save(String clientId, StoredCareer career, StoredSnapshot snapshot, List<StoredResult> toAdd) {
            // Nothing is kept
        }

        @Override
        public List<StoredResult> results(String clientId, int season) {
            return List.of();
        }

        @Override
        public List<StoredResult> allResults(String clientId) {
            return List.of();
        }

        @Override
        public Optional<StoredResult> result(String clientId, long fixtureId) {
            return Optional.empty();
        }

        @Override
        public void delete(String clientId, StoredCareer career) {
            // There's nothing to delete
        }
    }

    private final Forgetful store = new Forgetful();
    private final CareerRepository careers = new CareerRepository(store);
    private final CareerOccasions occasions = new CareerOccasions(careers, Worlds.CLUBS);
    private final UUID client = UUID.randomUUID();

    /** The founded career in its first week, when the user has a fixture to play. */
    private final Career weekOne = Worlds.ENGINE.advance(Worlds.founded().withId(UUID.randomUUID()), UserEvents.NONE).career();

    /** The career with the fixture being played in match {@value #MATCH_ID}, and the match. */
    private record Played(Career career, Fixture fixture, Match match) {
    }

    private Played play(Career career, Fixture fixture) {
        OwnMatches.OwnMatch prepared = Worlds.own(Worlds.ENGINE).prepare(career, fixture.id());
        Match match = new Match(MATCH_ID, ImmutableList.of(), prepared.playerTeam(), prepared.opposition(),
                prepared.type(), null, prepared.weather()).withGround(prepared.ground());
        return new Played(Worlds.ENGINE.linked(career, prepared.link(), MATCH_ID), fixture, match);
    }

    private Played playFirst(Career career) {
        return play(career, Worlds.ENGINE.own(career).getFirst());
    }

    /** How many the placed stand seats, from its length and rows. */
    private static double seats(MomentGround ground, MomentStand stand) {
        return Math.toRadians(stand.toDeg() - stand.fromDeg()) * (ground.boundaryM() + 6) * 2 * stand.rows();
    }

    @Test
    void aSuperOverIsPlayedWhereItsMatchWasForTheSameStakesButNoRecords() {
        Played played = playFirst(weekOne);
        careers.start(client, played.career());
        Match match = played.match();
        SuperOver.Side mine = new SuperOver.Side(match.playerTeam().id(), List.of(), Set.of(), Set.of(), Set.of());
        SuperOver.Side theirs = new SuperOver.Side(match.opposingTeam().id(), List.of(), Set.of(), Set.of(), Set.of());
        Match superOver = match.withId(MATCH_ID + 1).withTieBreak(new TieBreak(TieBreak.Rule.STANDS,
                new SuperOver(MATCH_ID, 1, match.playerTeam().id(), List.of(mine, theirs))));

        Occasion whole = occasions.of(client, match);
        Occasion occasion = occasions.of(client, superOver);

        assertEquals(whole.ground(), occasion.ground());
        assertEquals(whole.player(), occasion.player());
        assertEquals(whole.stakes(), occasion.stakes());
        assertTrue(whole.reaches().size() > 1);
        assertEquals(RecordBars.NONE, occasion.records());
        assertEquals(List.of(), occasion.reaches());
    }

    @Test
    void aFixturesMatchIsPlayedAtTheHomeClubsGround() {
        Played played = playFirst(weekOne);
        Fixture fixture = played.fixture();
        Clubs clubs = new Clubs(Worlds.CLUBS, played.career());
        Ground home = clubs.ground(Sides.home(fixture));

        Occasion occasion = occasions.of(played.career(), played.match()).orElseThrow();
        MomentGround ground = occasion.ground();

        assertEquals(CricketGround.of(home).boundaryMetres(), ground.boundaryM());
        assertEquals(CricketGround.of(home).boundaryMetres(), occasion.boundaryM());
        assertEquals(home.stands().stream().map(Stand::name).toList(),
                ground.stands().stream().map(MomentStand::name).toList());
        for (int i = 0; i < home.stands().size(); i++) {
            MomentStand stand = ground.stands().get(i);
            assertEquals(extending(played.career(), Sides.home(fixture), stand.name()) ? StandState.CLOSED
                    : StandState.OPEN, stand.state());
            assertEquals(home.stands().get(i).capacity(), seats(ground, stand), home.stands().get(i).capacity() * 0.03,
                    stand.name() + " is the size of its capacity");
        }
        assertEquals(home.floodlights() ? Floodlights.OFF : Floodlights.NONE, ground.floodlights(),
                "a four-day or 50-over match is played by day");
        assertNull(ground.sky(), "the sky is the match's as it goes on");
        assertNull(ground.light());
        assertEquals(Stakes.NONE, occasion.stakes(), "nothing rides on the first match of a season");
    }

    @Test
    void theMatchKeepsTheHomeClubsGround() {
        Played played = playFirst(weekOne);
        Ground home = new Clubs(Worlds.CLUBS, played.career()).ground(Sides.home(played.fixture()));

        MatchGround ground = played.match().ground();

        assertEquals(home.name(), ground.name());
        assertEquals(CricketGround.of(home).boundary(), ground.boundary());
        assertEquals(OptionalLong.of(Sides.home(played.fixture())), ground.homeTeamId());
    }

    @Test
    void aMatchTheCareerNoLongerKnowsKeepsItsOwnRope() {
        Played played = playFirst(weekOne);
        Match atSixtyOne = played.match().withGround(new MatchGround("Tamar Field", Boundary.round(61),
                played.match().ground().homeTeamId()));
        careers.start(client, weekOne);

        Occasion occasion = occasions.of(client, atSixtyOne);

        assertEquals(61, occasion.boundaryM());
        assertNull(occasion.ground().stands(), "what's built is only known while the fixture is being played");
        assertEquals(Stakes.NONE, occasion.stakes());
    }

    @Test
    void aFixtureLookedBackOnAfterItsWeekIsStillAtItsGroundInItsColoursWithNothingRidingOnIt() {
        Played played = playFirst(weekOne);
        Occasion live = occasions.of(played.career(), played.match()).orElseThrow();
        Career later = afterItsWeek(played.fixture());
        assertEquals(Optional.empty(), occasions.of(later, played.match()), "the career no longer knows the match");

        Occasion after = occasions.played(later, played.match()).orElseThrow();

        assertEquals(live.boundaryM(), after.boundaryM());
        assertEquals(live.ground().stands().size(), after.ground().stands().size());
        assertEquals(live.ground().crowd(), after.ground().crowd());
        assertEquals(live.player(), after.player());
        assertEquals(live.opposition(), after.opposition());
        assertEquals(Stakes.NONE, after.stakes());
        careers.start(client, later);
        assertEquals(after, occasions.of(client, played.match()));
    }

    @Test
    void aFixtureLookedBackOnIsFoundWhenTheUsersSideGoesByAnotherName() {
        Played played = playFirst(weekOne);
        Career later = afterItsWeek(played.fixture());
        Team renamed = new Team(played.match().playerTeam().players(), "Somebody else",
                played.match().playerTeam().id(), played.match().playerTeam().wicketkeeper());
        Match match = new Match(MATCH_ID, ImmutableList.of(), renamed, played.match().opposingTeam(),
                played.match().type(), null, played.match().weather()).withGround(played.match().ground());

        assertEquals(occasions.played(later, played.match()).orElseThrow(), occasions.played(later, match).orElseThrow());
    }

    @Test
    void aFixtureIsNotLookedBackOnUntilItHasItsResult() {
        Played played = playFirst(weekOne);
        assertEquals(Optional.empty(), occasions.played(played.career(), played.match()));
    }

    @Test
    void aMatchThatIsNotThePlayedFixtureIsNotDressedAsIt() {
        Played played = playFirst(weekOne);
        Career later = afterItsWeek(played.fixture());

        Match elsewhere = played.match().withGround(new MatchGround("Tamar Field", Boundary.round(61),
                played.match().ground().homeTeamId()));
        assertEquals(Optional.empty(), occasions.played(later, elsewhere), "a ground that has changed since");
        Match others = new Match(MATCH_ID, ImmutableList.of(),
                Teams.numbered("Strangers", Sides.home(played.fixture()), "Stranger"),
                Teams.numbered("Visitors", 2, "Visitor"), played.match().type()).withGround(played.match().ground());
        assertEquals(Optional.empty(), occasions.played(later, others), "a match between other sides");
    }

    /** The career once the fixture's week has been played, with the user's own fixtures played for them. */
    private Career afterItsWeek(Fixture fixture) {
        Career later = weekOne;
        for (int i = 0; i < 10 && !finished(later, fixture); i++) {
            for (Fixture own : Worlds.ENGINE.own(later)) {
                later = Worlds.ENGINE.simulateOwn(later, own.id());
            }
            later = Worlds.ENGINE.advance(later, UserEvents.NONE).career();
        }
        assertTrue(finished(later, fixture));
        return later;
    }

    private static boolean finished(Career career, Fixture fixture) {
        return career.competition().results().stream().anyMatch(result -> result.fixtureId() == fixture.id());
    }

    @Test
    void aMatchOfItsOwnAtAClubsGroundIsDressedWithItsStands() {
        Played played = playFirst(weekOne);
        Ground tamar = Worlds.CLUBS.ground(6);
        Match atTamar = played.match().withGround(new MatchGround(tamar.name(), CricketGround.of(tamar).boundary(),
                OptionalLong.empty()));

        Occasion occasion = occasions.of(UUID.randomUUID(), atTamar);

        assertEquals(CricketGround.of(tamar).boundaryMetres(), occasion.boundaryM());
        assertEquals(tamar.stands().size(), occasion.ground().stands().size());
        assertEquals(0.5, occasion.ground().crowd().homeShare());
    }

    @Test
    void theCrowdIsTheFixturesInTheClubsColours() {
        Played played = playFirst(weekOne);
        Fixture fixture = played.fixture();
        Clubs clubs = new Clubs(Worlds.CLUBS, played.career());
        Club home = clubs.club(Sides.home(fixture));
        Club away = clubs.club(Sides.away(fixture));
        int capacity = clubs.capacity(Sides.home(fixture));
        double expected = AttendanceModel.expectedDemand(
                MatchDayTakings.matchDay(played.career(), clubs, fixture, played.match().weather(), 0, false));

        MomentGround ground = occasions.of(played.career(), played.match()).orElseThrow().ground();

        assertEquals(home.colour(), ground.crowd().home());
        assertEquals(away.colour(), ground.crowd().away());
        assertTrue(ground.crowd().homeShare() >= 0.6 && ground.crowd().homeShare() <= 0.9);
        double fill = Math.min(1, expected / capacity);
        assertTrue(fill > 0, "somebody comes");
        for (MomentStand stand : ground.stands()) {
            // A stand being extended is closed, so nobody sits in it
            double inIt = stand.state() == StandState.OPEN ? fill : 0;
            assertEquals(inIt, stand.fill(), 0.006, stand.name());
        }
    }

    /** @return whether the club is extending the stand, which closes it while the work goes on */
    private static boolean extending(Career career, int clubId, String stand) {
        Stadium stadium = career.money().stadiums().get(clubId);
        return stadium != null && stadium.works().stream().map(BuildingWork::project)
                .anyMatch(work -> work.kind() == BuildingProject.Kind.EXTEND_STAND && work.stand().equals(stand));
    }

    @Test
    void theUsersSideWearsItsClubsColoursHomeOrAway() {
        Played played = playFirst(weekOne);
        Fixture fixture = played.fixture();
        Clubs clubs = new Clubs(Worlds.CLUBS, played.career());
        int mine = played.career().userClub().getAsInt();
        Club own = clubs.club(mine);
        Club other = clubs.club(Sides.opponent(fixture, mine));

        Occasion occasion = occasions.of(played.career(), played.match()).orElseThrow();

        assertEquals(own.colour(), occasion.player().colour());
        assertEquals(own.trim(), occasion.player().trim());
        assertEquals(other.colour(), occasion.opposition().colour());
        assertEquals(other.trim(), occasion.opposition().trim());

        // The same fixture seen from the other dressing room
        Match swapped = new Match(MATCH_ID, ImmutableList.of(), played.match().opposingTeam(),
                played.match().playerTeam(), played.match().type(), null, played.match().weather());
        Occasion theirs = occasions.of(played.career(), swapped).orElseThrow();
        assertEquals(occasion.player(), theirs.opposition());
        assertEquals(occasion.opposition(), theirs.player());
    }

    @Test
    void eachSideWearsItsShirtSponsorAndTheHomeClubsSponsorsAreOnTheBoards() {
        Fixture fixture = Worlds.ENGINE.own(weekOne).getFirst();
        int home = Sides.home(fixture);
        int away = Sides.away(fixture);
        int season = weekOne.season();
        Map<Integer, List<Sponsorship>> deals = new HashMap<>(weekOne.money().sponsorships());
        deals.put(home, List.of(deal(SlotType.SHIRT, "Quillgate Brewery", season),
                deal(CricketSponsors.T20_SHIRT, "Wrenmere Motors", season),
                deal(CricketSponsors.BOUNDARY_BOARDS, "Heronfold Insurance", season)));
        deals.put(away, List.of(deal(SlotType.SHIRT, "Amberholt Cider", season)));
        Career sponsored = weekOne.withMoney(weekOne.money().withSponsorships(deals));
        boolean t20 = CricketFormats.T20.equals(fixture.format());
        Played played = play(sponsored, fixture);

        Occasion occasion = occasions.of(played.career(), played.match()).orElseThrow();

        boolean userAtHome = played.career().userClub().getAsInt() == home;
        Brand homeShirt = (userAtHome ? occasion.player() : occasion.opposition()).sponsor();
        Brand awayShirt = (userAtHome ? occasion.opposition() : occasion.player()).sponsor();
        assertEquals(t20 ? "Wrenmere Motors" : "Quillgate Brewery", homeShirt.name());
        assertEquals("Amberholt Cider", awayShirt.name());
        SponsorProfile.Badge badge = SponsorProfile.of("Amberholt Cider").badge();
        assertEquals(new Brand("Amberholt Cider", badge.colour(), badge.trim()), awayShirt);
        assertEquals(List.of("Heronfold Insurance", "Quillgate Brewery", "Wrenmere Motors"),
                occasion.ground().boards().stream().map(Brand::name).toList(), "the boards' own sponsor first");
        // The boards and the shirts reach the page with the setting
        MomentSetting setting = occasion.setting(played.match());
        assertEquals(occasion.ground().boards(), setting.ground().boards());
        assertEquals(occasion.player().sponsor(),
                (played.match().getLatestInnings() == null ? setting.batting() : setting.fielding()).sponsor());
    }

    private static Sponsorship deal(SlotType type, String sponsor, int season) {
        return Sponsorship.of(new SponsorOffer(new SponsorSlot(type, null), sponsor, 1, 1_000, 0, 0, 0, false),
                season, CountyPyramid.TWO);
    }

    @Test
    void aSideWhoseNameIsNeitherClubsIsTheCareersOwnClub() {
        Played played = playFirst(weekOne);
        Occasion known = occasions.of(played.career(), played.match()).orElseThrow();
        Team renamed = new Team(played.match().playerTeam().players(), "Somebody else",
                played.match().playerTeam().id(), played.match().playerTeam().wicketkeeper());
        Match match = new Match(MATCH_ID, ImmutableList.of(), renamed, played.match().opposingTeam(),
                played.match().type(), null, played.match().weather());

        Occasion occasion = occasions.of(played.career(), match).orElseThrow();

        assertEquals(known.player(), occasion.player());
        assertEquals(known.opposition(), occasion.opposition());
    }

    @Test
    void everyClubsColoursCanBeDrawn() {
        Clubs clubs = new Clubs(Worlds.CLUBS, weekOne);
        java.util.stream.Stream.concat(Worlds.CLUBS.clubs().stream(), weekOne.world().amateurClubs().stream())
                .forEach(club -> {
                    assertTrue(club.colour().matches("#[0-9a-fA-F]{6}"), club.name() + " " + club.colour());
                    assertTrue(club.trim().matches("#[0-9a-fA-F]{6}"), club.name() + " " + club.trim());
                    assertEquals(club, clubs.club(club.id()));
                });
    }

    @Test
    void aStandBeingExtendedIsClosedAndANewOneIsGoingUp() {
        Played played = playFirst(weekOne);
        int home = Sides.home(played.fixture());
        Clubs clubs = new Clubs(Worlds.CLUBS, played.career());
        Ground ground = clubs.ground(home);
        String extended = ground.stands().getFirst().name();
        Stadium building = Stadium.of(ground).start(BuildingProject.extendStand(extended, 500))
                .start(BuildingProject.newStand("New Stand", 1_200)).start(BuildingProject.hospitality(2));
        Map<Integer, Stadium> stadiums = new HashMap<>(played.career().money().stadiums());
        stadiums.put(home, building);
        Career career = played.career().withMoney(played.career().money().withStadiums(stadiums));

        MomentGround dressed = occasions.of(career, played.match()).orElseThrow().ground();

        assertEquals(ground.stands().size() + 1, dressed.stands().size());
        MomentStand closed = dressed.stands().getFirst();
        assertEquals(extended, closed.name());
        assertEquals(StandState.CLOSED, closed.state());
        assertEquals(0, closed.fill());
        MomentStand going = dressed.stands().getLast();
        assertEquals("New Stand", going.name());
        assertEquals(StandState.BUILDING, going.state());
        assertEquals(0, going.fill());
        // With no room left round the rope it's made deeper, which rounds its rows up
        assertTrue(seats(dressed, going) > 1_180 && seats(dressed, going) < 1_320, "it's the size it will be");
        dressed.stands().subList(1, dressed.stands().size() - 1)
                .forEach(stand -> assertEquals(StandState.OPEN, stand.state()));
        assertEquals(ground.floodlights() ? Floodlights.OFF : Floodlights.NONE, dressed.floodlights(),
                "other work changes nothing that's seen");
    }

    @Test
    void aT20AtAGroundWithFloodlightsIsPlayedUnderThem() {
        Played played = playFirst(weekOne);
        Fixture first = played.fixture();
        // The same clubs meet in a league T20, at a ground that has had floodlights put up
        Fixture t20 = new Fixture(first.id(), first.season(), first.week(), CricketFormats.T20, first.division(),
                0, Sides.home(first), Sides.away(first), false);
        List<Fixture> fixtures = new ArrayList<>(played.career().competition().fixtures());
        fixtures.replaceAll(fixture -> fixture.id() == first.id() ? t20 : fixture);
        Clubs clubs = new Clubs(Worlds.CLUBS, played.career());
        Ground ground = clubs.ground(Sides.home(first));
        Ground lit = new Ground(ground.clubId(), ground.name(), ground.stands(), true, ground.facilities(),
                ground.hospitalityBoxes(), ground.playing());
        Map<Integer, Stadium> stadiums = new HashMap<>(played.career().money().stadiums());
        stadiums.put(Sides.home(first), Stadium.of(lit));
        Career career = played.career().withCompetition(played.career().competition().withFixtures(fixtures))
                .withMoney(played.career().money().withStadiums(stadiums));

        Occasion occasion = occasions.of(career, played.match()).orElseThrow();

        assertTrue(occasion.dayNight());
        assertEquals(Floodlights.ON, occasion.ground().floodlights());

        stadiums.put(Sides.home(first), Stadium.of(new Ground(ground.clubId(), ground.name(), ground.stands(),
                false, ground.facilities(), ground.hospitalityBoxes(), ground.playing())));
        Occasion unlit = occasions.of(career.withMoney(career.money().withStadiums(stadiums)), played.match())
                .orElseThrow();
        assertEquals(false, unlit.dayNight(), "without lights it's played by day");
        assertEquals(Floodlights.NONE, unlit.ground().floodlights());
    }

    @Test
    void aCupFinalIsAtHeadquartersWithBothClubsSupporters() {
        Played played = playFirst(weekOne);
        Fixture first = played.fixture();
        Fixture cupFinal = new Fixture(first.id(), first.season(), first.week(), CricketFormats.ONE_DAY, null, 9,
                Sides.home(first), Sides.away(first), true);
        List<Fixture> fixtures = new ArrayList<>(played.career().competition().fixtures());
        fixtures.replaceAll(fixture -> fixture.id() == first.id() ? cupFinal : fixture);
        Career career = played.career().withCompetition(played.career().competition().withFixtures(fixtures));
        Ground headquarters = Worlds.CLUBS.headquarters();

        Occasion occasion = occasions.of(career, played.match()).orElseThrow();

        assertEquals(CricketGround.of(headquarters).boundaryMetres(), occasion.ground().boundaryM());
        assertEquals(headquarters.stands().stream().map(Stand::name).toList(),
                occasion.ground().stands().stream().map(MomentStand::name).toList());
        assertEquals(0.5, occasion.ground().crowd().homeShare());
        assertEquals(FixtureStakes.CUP_FINAL, occasion.stakes());
        MatchGround venue = Venues.venue(new Clubs(Worlds.CLUBS, career), cupFinal);
        assertEquals(headquarters.name(), venue.name());
        assertEquals(OptionalLong.empty(), venue.homeTeamId(), "headquarters is neither side's ground");
    }

    @Test
    void aMatchThatIsNotOneOfTheCareersFixturesIsPlain() {
        Played played = playFirst(weekOne);
        Match another = new Match(MATCH_ID + 1, ImmutableList.of(), played.match().playerTeam(),
                played.match().opposingTeam(), played.match().type());
        assertEquals(Optional.empty(), occasions.of(played.career(), another));
        assertEquals(Optional.empty(), occasions.of(weekOne, played.match()), "nor before the fixture is being played");
        Career simulated = Worlds.ENGINE.simulateOwn(weekOne, played.fixture().id());
        assertEquals(Optional.empty(), occasions.of(simulated, played.match()), "nor one played for the user");
    }

    @Test
    void aClientsMatchIsDressedFromTheirCareer() {
        Played played = playFirst(weekOne);
        assertEquals(Occasion.plain(played.match()), occasions.of(client, played.match()), "a client without a career");

        careers.start(client, played.career());

        Occasion occasion = occasions.of(client, played.match());
        assertEquals(occasions.of(played.career(), played.match()).orElseThrow(), occasion);
        assertEquals(played.career(), careers.get(client).orElseThrow(), "reading it changes nothing");
    }

    @Test
    void aCareerThatCannotBeReadLeavesTheMatchPlain() {
        store.unreadable = true;
        Match match = playFirst(weekOne).match();
        assertEquals(Occasion.plain(match), occasions.of(client, match));
    }

    @Test
    void theRecordsAMatchCanBreakAreTheGamesItsCompetitionsAndEachClubs() {
        Played played = playFirst(weekOne);
        Fixture fixture = played.fixture();
        Clubs clubs = new Clubs(Worlds.CLUBS, played.career());
        int home = Sides.home(fixture);
        String competition = fixture.division() == null ? Bests.CUP : fixture.division().name();
        Bests.Performance big = new Bests.Performance(400, 0, 0, List.of(1), home, Sides.away(fixture),
                fixture.season(), 1);
        Career career = played.career().withExtension(Bests.EXTENSION, new Bests(List.of(
                new Bests.Board(Bests.Key.competition(competition, Category.MEN, fixture.format(), Bests.Kind.SCORE),
                        List.of(big)),
                new Bests.Board(Bests.Key.club(home, Category.MEN, fixture.format(), Bests.Kind.SCORE),
                        List.of(big)))));

        Occasion occasion = occasions.of(career, played.match()).orElseThrow();

        List<RecordReach> reaches = occasion.reaches();
        assertEquals(List.of("the game's", competition.equals(Bests.CUP) ? "the "
                        + career.sport().structure().cupName(Category.MEN) + "'s" : fixture.division().inSentence() + "'s",
                clubs.club(home).name() + "'s", clubs.club(Sides.away(fixture)).name() + "'s"),
                reaches.stream().map(RecordReach::whose).toList());
        assertEquals(occasion.records(), reaches.getFirst().bars());
        assertEquals(List.of(400, 400, 0), reaches.stream().skip(1).map(r -> r.bars().score()).toList());
        boolean userAtHome = played.match().playerTeam().name().equals(clubs.club(home).name());
        assertEquals(userAtHome ? RecordReach.Side.PLAYER : RecordReach.Side.OPPOSITION, reaches.get(2).side());
        assertEquals(userAtHome ? RecordReach.Side.OPPOSITION : RecordReach.Side.PLAYER, reaches.get(3).side());
        assertTrue(reaches.getFirst().byWicket() && !reaches.get(1).byWicket());
    }
}
