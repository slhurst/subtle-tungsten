package org.merrihurst.subtletungsten.league.world;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketAthletes;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.squad.YoungPlayerGenerator;
import org.merrihurst.subtletungsten.model.league.LeaguePlayer;
import org.merrihurst.subtletungsten.model.league.Region;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class YoungPlayersTest {

    private final YoungPlayers young = new YoungPlayers(new PlayerGenerator(CricketAthletes.INSTANCE));

    @Test
    void youngstersAreUniqueAndAbilityAndPotentialFollowTheProspect() {
        Set<String> taken = new HashSet<>();
        AtomicInteger ids = new AtomicInteger(500);
        YoungPlayerGenerator generator = young.forCareer(_ -> new YoungPlayers.Origin(Region.NORTH, false),
                taken, ids::getAndIncrement);
        Random random = new Random(3);
        double total = 0;
        for (int i = 0; i < 100; i++) {
            LeaguePlayer player = generator.youngPlayer(new YoungPlayerGenerator.Prospect(7, 18, 40, 70), random);
            assertEquals(500 + i, player.id());
            assertEquals(18, player.age());
            assertEquals(70, player.potential());
            total += CricketAthletes.mainAbility(Cricketer.player(player));
        }
        assertEquals(100, taken.size());
        assertEquals(40, total / 100, 5);
    }

    @Test
    void aProspectPastTheirPrimeIsNotMadeStronger() {
        YoungPlayerGenerator generator = young.forCareer(_ -> new YoungPlayers.Origin(Region.NORTH, false),
                new HashSet<>(), new AtomicInteger()::getAndIncrement);
        Random random = new Random(4);
        double total = 0;
        for (int i = 0; i < 100; i++) {
            total += CricketAthletes.mainAbility(
                    Cricketer.player(generator.youngPlayer(new YoungPlayerGenerator.Prospect(7, 28, 55, 55), random)));
        }
        assertEquals(55, total / 100, 5);
    }

    @Test
    void welshClubsBringThroughWelshPlayers() {
        YoungPlayerGenerator generator = young.forCareer(_ -> new YoungPlayers.Origin(Region.SOUTH, true),
                new HashSet<>(), new AtomicInteger()::getAndIncrement);
        assertEquals("Welsh", generator.youngPlayer(new YoungPlayerGenerator.Prospect(45, 17, 30, 60),
                new Random(1)).nationality());
    }

    @Test
    void potentialIsNeverBelowTheAbilityActuallyDrawn() {
        YoungPlayerGenerator generator = young.forCareer(_ -> new YoungPlayers.Origin(Region.SOUTH, false),
                new HashSet<>(), new AtomicInteger()::getAndIncrement);
        Random random = new Random(9);
        for (int i = 0; i < 200; i++) {
            LeaguePlayer player = generator.youngPlayer(new YoungPlayerGenerator.Prospect(1, 19, 60, 60), random);
            assertTrue(player.potential() >= CricketAthletes.mainAbility(Cricketer.player(player)));
        }
    }

    @Test
    void stopgapsAreAtTheAbilityAskedForWithNoMoreToCome() {
        Set<String> taken = new HashSet<>();
        Random random = new Random(5);
        double total = 0;
        for (int i = 0; i < 100; i++) {
            LeaguePlayer player = young.stopgap(new YoungPlayers.Origin(Region.NORTH, false), false, 62, taken, i,
                    random);
            assertEquals(i, player.id());
            assertTrue(player.age() >= 26 && player.age() <= 32, "aged " + player.age());
            assertFalse(player.overseas());
            assertEquals(CricketAthletes.mainAbility(Cricketer.player(player)), player.potential());
            total += CricketAthletes.mainAbility(Cricketer.player(player));
        }
        assertEquals(100, taken.size());
        assertEquals(62, total / 100, 3);
    }

    @Test
    void aStopgapForAClubWithoutAKeeperKeepsWicket() {
        for (int i = 0; i < 20; i++) {
            assertTrue(Cricketer.player(young.stopgap(new YoungPlayers.Origin(Region.SOUTH, true), true, 50,
                    new HashSet<>(), i, new Random(i))).wicketkeeper());
        }
    }
}
