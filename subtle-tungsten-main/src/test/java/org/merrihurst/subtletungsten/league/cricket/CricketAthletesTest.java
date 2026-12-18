package org.merrihurst.subtletungsten.league.cricket;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.world.Nationality;
import org.merrihurst.subtletungsten.league.world.PlayerBrief;
import org.merrihurst.subtletungsten.league.world.PlayerRole;
import org.merrihurst.subtletungsten.model.Category;
import org.merrihurst.subtletungsten.model.league.Athlete;
import org.merrihurst.subtletungsten.model.league.NamedAthlete;
import org.merrihurst.subtletungsten.model.league.Region;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CricketAthletesTest {

    private static final PlayerBrief QUICK = new PlayerBrief(PlayerRole.PACE_BOWLER, Nationality.ENGLISH, Region.NORTH,
            25, 70);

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
}
