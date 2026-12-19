package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.Athlete;
import org.merrihurst.career.model.Category;
import org.merrihurst.career.model.NamedAthlete;
import org.merrihurst.career.model.Region;
import org.merrihurst.career.world.Nationality;
import org.merrihurst.career.world.PlayerBrief;
import org.merrihurst.career.world.PlayerGenerator;
import org.merrihurst.career.world.YoungPlayers;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.SplittableRandom;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CricketAthletesTest {

    private static final PlayerBrief QUICK = new PlayerBrief(PlayerRole.PACE_BOWLER, Nationality.ENGLISH, Region.NORTH,
            25, 70);

    @Test
    void aRosterStartsWithItsTwoKeepersAndHoldsEveryRole() {
        CricketAthletes athletes = CricketAthletes.INSTANCE;
        assertEquals(2, athletes.specialists());
        assertEquals(List.of(PlayerRole.WICKETKEEPER, PlayerRole.WICKETKEEPER), athletes.roster().subList(0, 2));
        Map<Object, Long> counts = athletes.roster().stream()
                .collect(Collectors.groupingBy(role -> role, Collectors.counting()));
        assertEquals(Map.of(PlayerRole.WICKETKEEPER, 2L, PlayerRole.BATTER, 7L, PlayerRole.ALL_ROUNDER, 2L,
                PlayerRole.PACE_BOWLER, 5L, PlayerRole.SPINNER, 2L), counts);
        assertEquals(PlayerRole.WICKETKEEPER, athletes.specialist());
    }

    @Test
    void aSquadFillsAndAYouthSystemProducesRolesInTheirProportions() {
        SplittableRandom random = new SplittableRandom(3);
        Map<Object, Long> filled = Stream.generate(() -> CricketAthletes.INSTANCE.filling(random)).limit(2000)
                .collect(Collectors.groupingBy(role -> role, Collectors.counting()));
        // Eight in twenty batters, six quicks, three spinners and three all-rounders, and never a keeper
        assertEquals(null, filled.get(PlayerRole.WICKETKEEPER));
        assertEquals(800, filled.get(PlayerRole.BATTER), 80);
        Map<Object, Long> young = Stream.generate(() -> CricketAthletes.INSTANCE.youngster(random)).limit(2000)
                .collect(Collectors.groupingBy(role -> role, Collectors.counting()));
        assertEquals(200, young.get(PlayerRole.WICKETKEEPER), 50);
    }

    @Test
    void aWomanIsDrawnWithTheNumbersAManWouldBe() {
        SplittableRandom men = new SplittableRandom(3);
        SplittableRandom women = new SplittableRandom(3);
        Player man = ((Cricketer) CricketAthletes.INSTANCE.athlete(9, "A", QUICK, 70, Category.MEN, men)).player();
        Player woman = ((Cricketer) CricketAthletes.INSTANCE.athlete(9, "A", QUICK, 70, Category.WOMEN, women))
                .player();
        assertEquals(men.nextLong(), women.nextLong());
        assertEquals(man.bowlingAttributes().overallRating(), woman.bowlingAttributes().overallRating());
        assertEquals(man.battingAttributes(), woman.battingAttributes());
    }

    @Test
    void aKeepersMainAbilityIsTheMeanOfBattingAndKeeping() {
        Player keeper = new Player("K", new BattingAttributes(60), new BowlingAttributes(5), true, 0,
                new FieldingAttributes(50, 80, 50));
        assertEquals(70, CricketAthletes.mainAbility(keeper));
        Player bowler = new Player("B", new BattingAttributes(30), new BowlingAttributes(72), false, 0,
                new FieldingAttributes(50, 0, 50));
        assertEquals(72, CricketAthletes.mainAbility(bowler));
    }

    @Test
    void anotherSportsAthleteIsRefusedPlainly() {
        Athlete driver = new NamedAthlete("D");
        assertThrows(IllegalArgumentException.class, () -> CricketAthletes.INSTANCE.mainAbility(driver));
    }

    @Test
    void aStopgapForAClubWithoutAKeeperKeepsWicket() {
        YoungPlayers young = new YoungPlayers(new PlayerGenerator(CricketAthletes.INSTANCE));
        for (int i = 0; i < 20; i++) {
            assertTrue(Cricketer.player(young.stopgap(new YoungPlayers.Origin(Region.SOUTH, true), true, 50,
                    new HashSet<>(), i, new Random(i))).wicketkeeper());
        }
    }
}
