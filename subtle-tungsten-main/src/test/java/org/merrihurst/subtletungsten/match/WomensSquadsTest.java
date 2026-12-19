package org.merrihurst.subtletungsten.match;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.world.Nationality;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingArm;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Squad;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WomensSquadsTest {

    private static Squad squad(String name, long id) {
        List<Player> players = IntStream.range(0, 15).mapToObj(i -> new Player(name + " " + i,
                new BattingAttributes(50 + i), new BowlingAttributes(40, BowlingArm.RIGHT, BowlingStyle.FAST, 88),
                i == 0)).toList();
        return new Squad(players, name, id, players.stream().limit(11).map(Player::name).collect(Collectors.toSet()));
    }

    private static final List<Squad> MENS = List.of(squad("England 2016", 1), squad("South Africa 2016", 2));

    @Test
    void aWomensSquadHasTheMensRatingsAtWomensSpeeds() {
        Squad mens = MENS.getFirst();
        Squad womens = WomensSquads.of(MENS).get(1L);

        assertEquals("England 2016 Women", womens.name());
        assertEquals(1, womens.id());
        for (int i = 0; i < mens.players().size(); i++) {
            Player man = mens.players().get(i);
            Player woman = womens.players().get(i);
            assertEquals(man.battingAttributes(), woman.battingAttributes());
            assertEquals(man.wicketkeeper(), woman.wicketkeeper());
            assertEquals(88 - BowlingStyle.FAST.typicalSpeedInMph()
                    + BowlingStyle.FAST.typicalSpeedInMph(Category.WOMEN),
                    woman.bowlingAttributes().speedInMph());
        }
        assertEquals(11, womens.defaultTeam().players().size());
        assertTrue(womens.defaultTeam().players().contains(womens.players().getFirst()), "the keeper still plays");
    }

    @Test
    void everyoneHasANameOfTheirOwnAndTheSameOneEveryTime() {
        Map<Long, Squad> womens = WomensSquads.of(MENS);
        Set<String> names = new HashSet<>();
        womens.values().forEach(squad -> squad.players().forEach(p -> assertTrue(names.add(p.name()), p.name())));

        assertEquals(womens, WomensSquads.of(List.of(MENS.get(1), MENS.get(0))));
    }

    @Test
    void aSquadsWomenAreNamedForItsCountry() {
        assertEquals(Nationality.SOUTH_AFRICAN, WomensSquads.nationality("South Africa 2016"));
        assertEquals(Nationality.NEW_ZEALANDER, WomensSquads.nationality("New Zealand 2019"));
        assertEquals(Nationality.ENGLISH, WomensSquads.nationality("Atlantis 2016"));
        assertEquals(Nationality.INDIAN, WomensSquads.nationality("India"));
        assertEquals(Nationality.ENGLISH, WomensSquads.nationality("Englandshire 2016"));
    }
}
