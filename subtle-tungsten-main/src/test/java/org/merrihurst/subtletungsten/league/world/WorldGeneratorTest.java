package org.merrihurst.subtletungsten.league.world;

import org.jooq.CloseableDSLContext;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketAthletes;
import org.merrihurst.subtletungsten.league.cricket.CricketGrounds;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.subtletungsten.persistence.AthleteCodec;
import org.merrihurst.subtletungsten.model.league.Club;
import org.merrihurst.subtletungsten.model.league.ClubKind;
import org.merrihurst.subtletungsten.model.league.Contract;
import org.merrihurst.subtletungsten.model.league.Division;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.Region;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Squad;
import org.merrihurst.subtletungsten.persistence.CricketPayloads;
import org.merrihurst.subtletungsten.repository.ClubRepository;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class WorldGeneratorTest {

    private static final JsonMapper JSON = JsonMapper.builder().addModule(CricketPayloads.module()).addModule(AthleteCodec.cricket()).build();
    private static final PlayerGenerator PLAYERS = new PlayerGenerator(CricketAthletes.INSTANCE);

    private static ClubRepository clubs;
    private static GeneratedWorld world;

    @BeforeAll
    static void generate() {
        try (CloseableDSLContext create = DSL.using("jdbc:sqlite::resource:db/static-data.db?open_mode=1")) {
            clubs = new ClubRepository(create);
        }
        world = world(7);
    }

    private static GeneratedWorld world(long seed) {
        return new WorldGenerator(PLAYERS, CricketGrounds.INSTANCE).generate(clubs.clubs(), clubs.startingDivisions(), 2027, new Random(seed));
    }

    @Test
    void everyAmateurGroundPlaysCricketOfItsOwn() {
        // A ground with no cricket of its own would quietly play as the reference ground
        assertTrue(world.amateurGrounds().stream().allMatch(g -> g.playing() instanceof CricketGround));
        assertTrue(world.amateurGrounds().stream().map(CricketGround::of).map(CricketGround::boundaryMetres)
                .allMatch(m -> m >= 55 && m <= 65));
    }

    @Test
    void theSameSeedMakesTheSameWorld() {
        String json = JSON.writeValueAsString(world);
        assertEquals(json, JSON.writeValueAsString(world(7)));
        assertNotEquals(json, JSON.writeValueAsString(world(8)));
        // A career saves it, so it must read back as it was
        assertEquals(json, JSON.writeValueAsString(JSON.readValue(json, GeneratedWorld.class)));
    }

    @Test
    void everyClubHasARosterWhoseContractsMatchIt() {
        assertEquals(70 + WorldGenerator.AMATEUR_CLUBS, world.rosters().size());
        for (ClubRoster roster : world.rosters()) {
            assertTrue(roster.players().size() >= 18 && roster.players().size() <= 28);
            assertEquals(roster.players().stream().map(LeaguePlayer::id).toList(),
                    roster.contracts().stream().map(Contract::playerId).toList());
            assertTrue(roster.contracts().stream().allMatch(c -> c.clubId() == roster.clubId()
                    && c.expirySeason() >= 2027 && c.expirySeason() <= 2030));
        }
        assertEquals(world.players().size() - world.freeAgents().size(), world.contracts().size());
        assertEquals(world.players().size() + 1, world.nextPlayerId());
        assertEquals(world.players().size(), world.players().stream().map(LeaguePlayer::id).distinct().count());
    }

    @Test
    void aCareerStartsWithSomeFreeAgentsToSign() {
        assertTrue(world.freeAgents().size() >= 36, "two squads' worth: " + world.freeAgents().size());
        Set<Integer> contracted = world.contracts().stream().map(Contract::playerId).collect(Collectors.toSet());
        assertTrue(world.freeAgents().stream().noneMatch(p -> contracted.contains(p.id())));
        assertTrue(world.freeAgents().stream().anyMatch(p -> Cricketer.player(p).wicketkeeper()));
    }

    @Test
    void namesAreUniqueAndNotFamous() {
        assertEquals(world.players().size(), world.names().size());
        Set<String> famous = Names.famousNames();
        assertTrue(world.players().stream().noneMatch(p -> famous.contains(p.name())));
    }

    @Test
    void aLegalSideCanAlwaysBePicked() {
        for (ClubRoster roster : world.rosters()) {
            List<LeaguePlayer> home = roster.players().stream().filter(p -> !p.overseas()).toList();
            List<LeaguePlayer> keepers = home.stream().filter(p -> Cricketer.player(p).wicketkeeper()).toList();
            assertTrue(keepers.size() >= 2);
            assertTrue(home.stream().filter(p -> Cricketer.player(p).bowlingAttributes().overallRating()
                    > Cricketer.player(p).battingAttributes().overallRating()).count() >= 4);
            List<Player> squad = new ArrayList<>();
            squad.add(Cricketer.player(keepers.getFirst()));
            home.stream().map(Cricketer::player).filter(p -> !squad.contains(p)).limit(14).forEach(squad::add);
            Set<String> eleven = squad.stream().limit(11).map(Player::name).collect(Collectors.toSet());
            assertEquals(11, new Squad(squad, "A squad", 1, eleven).defaultTeam().players().size());
        }
    }

    @Test
    void strengthAndWagesFallWithTheTierButTheSpreadIsWide() {
        Map<Standard, List<LeaguePlayer>> byStandard = world.rosters().stream().collect(Collectors.groupingBy(
                r -> Standard.of(clubs.startingDivisions().get(r.clubId())),
                Collectors.flatMapping(r -> r.players().stream(), Collectors.toList())));
        Map<Integer, Long> wages = world.contracts().stream()
                .collect(Collectors.toMap(Contract::playerId, Contract::annualWage));

        double above = 100;
        for (Standard standard : Standard.values()) {
            double ability = byStandard.get(standard).stream().mapToInt(p -> CricketAthletes.mainAbility(Cricketer.player(p)))
                    .average().orElseThrow();
            assertTrue(ability < above - 4, standard + " " + ability);
            above = ability;

            double wage = byStandard.get(standard).stream().mapToLong(p -> wages.get(p.id())).average().orElseThrow();
            assertEquals(standard.averageWage(), wage, standard.averageWage() * 0.25, standard.name());
        }

        double topAverage = byStandard.get(Standard.DIVISION_ONE).stream()
                .mapToInt(p -> CricketAthletes.mainAbility(Cricketer.player(p))).average().orElseThrow();
        assertTrue(byStandard.get(Standard.DIVISION_FOUR).stream()
                .anyMatch(p -> CricketAthletes.mainAbility(Cricketer.player(p)) > topAverage));
    }

    @Test
    void onlyTheLeaguePaysFullTime() {
        Map<Integer, Contract> contracts = world.contracts().stream()
                .collect(Collectors.toMap(Contract::playerId, c -> c));
        for (ClubRoster roster : world.rosters()) {
            Division division = clubs.startingDivisions().get(roster.clubId());
            boolean amateur = roster.clubId() >= ClubIds.FIRST_AMATEUR;
            for (LeaguePlayer player : roster.players()) {
                Contract contract = contracts.get(player.id());
                assertEquals(!amateur && division.professional(), contract.fullTime());
                assertEquals(amateur, contract.annualWage() == 0);
            }
        }
    }

    @Test
    void thereAreSixtyAmateurClubsWithGroundsOfTheirOwn() {
        assertEquals(IntStream.range(0, 60).map(i -> ClubIds.FIRST_AMATEUR + i).boxed().toList(),
                world.amateurClubs().stream().map(Club::id).toList());
        assertEquals(world.amateurClubs().stream().map(Club::id).toList(),
                world.amateurGrounds().stream().map(g -> g.clubId()).toList());
        assertTrue(world.amateurClubs().stream().allMatch(c -> c.kind() == ClubKind.AMATEUR));
        Set<String> names = new HashSet<>(clubs.clubs().stream().map(Club::shortName).toList());
        assertTrue(world.amateurClubs().stream().allMatch(c -> names.add(c.shortName())));
        assertEquals(world.amateurClubs().getFirst().id(), world.roster(ClubIds.FIRST_AMATEUR).clubId());
    }

    @Test
    void abilitiesAreWithinWhatTheirPotentialAllows() {
        for (LeaguePlayer player : world.players()) {
            assertTrue(player.potential() >= CricketAthletes.mainAbility(Cricketer.player(player)));
            assertTrue(player.potential() <= 100);
            assertTrue(player.age() >= 17 && player.age() <= 38);
        }
    }

    @Test
    void aYouthIntakeIsYoungHomeGrownAndStillToDevelop() {
        Set<String> taken = world.names();
        int before = taken.size();
        Random random = new Random(3);
        List<LeaguePlayer> intake = IntStream.range(0, 200)
                .mapToObj(i -> PLAYERS.youth(world.nextPlayerId() + i, Region.NORTH, i % 2 == 0, 55, taken, random))
                .toList();
        assertEquals(before + 200, taken.size());
        assertTrue(intake.stream().allMatch(p -> p.age() >= 16 && p.age() <= 19 && !p.overseas()));
        assertEquals(Set.of("English", "Welsh"),
                intake.stream().map(LeaguePlayer::nationality).collect(Collectors.toSet()));
        double ability = intake.stream().mapToInt(p -> CricketAthletes.mainAbility(Cricketer.player(p))).average().orElseThrow();
        double potential = intake.stream().mapToInt(LeaguePlayer::potential).average().orElseThrow();
        assertTrue(ability < 50, "ability " + ability);
        assertTrue(potential > ability + 12, "potential " + potential);
    }

    @Test
    void aClubWithoutADivisionIsRefused() {
        WorldGenerator generator = new WorldGenerator(PLAYERS, CricketGrounds.INSTANCE);
        assertThrows(IllegalArgumentException.class,
                () -> generator.generate(clubs.clubs(), Map.of(), 2027, new Random(1)));
    }
}
