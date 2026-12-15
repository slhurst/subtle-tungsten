package org.merrihurst.subtletungsten.engine;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.InningsPhase;
import org.merrihurst.subtletungsten.model.field.Depth;
import org.merrihurst.subtletungsten.model.field.Field;
import org.merrihurst.subtletungsten.model.field.FieldPreset;
import org.merrihurst.subtletungsten.model.field.Position;
import org.merrihurst.subtletungsten.model.players.BowlingStyle;
import org.merrihurst.subtletungsten.model.players.FieldingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;
import org.merrihurst.subtletungsten.model.players.Team;
import org.merrihurst.subtletungsten.model.players.Players;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class FieldPlacementTest {

    private static final Field FIELD = FieldPreset.ATTACKING.field(InningsPhase.NONE, BowlingStyle.FAST);

    private static List<Player> players(int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> Players.player("Player " + i))
                .toList();
    }

    @Test
    void equalCatchersAreTakenInTheOrderOfTheSide() {
        List<Player> players = players(11);
        FieldPlacement placement = FieldPlacement.of(FIELD, new Team(players, "fielders", 1), players.getFirst());
        assertEquals(players.get(1), placement.players().get(Position.FIRST_SLIP));
        assertEquals(players.get(2), placement.players().get(Position.SECOND_SLIP));
    }

    private static Player rated(String name, int catching, int speed) {
        return Players.player(name)
                .withFielding(new FieldingAttributes(catching, 0, speed));
    }

    /**
     * @return a bowler, a keeper and nine fielders, with these in place of the last of them
     */
    private static Team withKeeper(Player... last) {
        List<Player> players = new ArrayList<>(players(11));
        for (int i = 0; i < last.length; i++) {
            players.set(11 - last.length + i, last[i]);
        }
        Player keeper = Players.named("Keeper").keeper().build();
        players.set(1, keeper);
        return new Team(players, "fielders", 1, keeper);
    }

    @Test
    void theBestCloseCatchersAreCloseInWhateverTheirCatchingElsewhere() {
        // A slip specialist who catches no better than anyone in the outfield, and a sure catcher who's no slip
        Player slip = Players.player("Slip").withFielding(new FieldingAttributes(70, 0, 70, 95, 70));
        Player outfielder = Players.player("Outfielder").withFielding(new FieldingAttributes(90, 0, 70, 50, 70));
        Team team = withKeeper(slip, outfielder);

        FieldPlacement placement = FieldPlacement.of(FIELD, team, team.players().getFirst());

        assertEquals(Optional.of(Position.FIRST_SLIP), placement.positionOf(slip));
        assertNotEquals(Optional.of(Depth.CLOSE), placement.positionOf(outfielder).map(Position::depth));
    }

    @Test
    void closeCatchingLikeTheirCatchingPlacesASideAsBefore() {
        Player sure = rated("Sure", 90, 40);
        Player quick = rated("Quick", 60, 95);
        Player both = Players.player("Both").withFielding(new FieldingAttributes(80, 0, 80));
        Team team = withKeeper(sure, quick, both);
        FieldPlacement placement = FieldPlacement.of(FIELD, team, team.players().getFirst());
        assertEquals(Optional.of(Position.FIRST_SLIP), placement.positionOf(sure));
        assertEquals(Optional.of(Position.SECOND_SLIP), placement.positionOf(both));
    }

    @Test
    void theQuickestOfThoseNotCloseInGoToTheDeep() {
        // A sure but slow catcher, and a quick one no surer than the rest, who'd otherwise be in the ring
        Player slowCatcher = rated("Slow catcher", 90, 40);
        Player quick = rated("Quick", FieldingAttributes.AVERAGE_RATING, 95);
        Team team = withKeeper(quick, slowCatcher, players(11).getLast());

        FieldPlacement placement = FieldPlacement.of(FIELD, team, team.players().getFirst());

        assertEquals(Optional.of(Depth.CLOSE), placement.positionOf(slowCatcher).map(Position::depth));
        assertEquals(Optional.of(Position.LONG_LEG), placement.positionOf(quick));
        assertEquals(Field.SIZE, placement.players().size());
    }

    @Test
    void betweenEquallyQuickFieldersTheWeakerCatcherGoesToTheDeep() {
        Player weak = rated("Weak", 40, FieldingAttributes.AVERAGE_RATING);
        Team team = withKeeper(weak, rated("Sure", 90, FieldingAttributes.AVERAGE_RATING));

        FieldPlacement placement = FieldPlacement.of(FIELD, team, team.players().getFirst());

        assertEquals(Optional.of(Position.LONG_LEG), placement.positionOf(weak));
    }

    @Test
    void aSideIsPlacedAsSortingAndLimitingItWouldPlaceIt() {
        Random random = new Random(11);
        List<Position> everywhere = new ArrayList<>(List.of(Position.values()));
        for (int trial = 0; trial < 2_000; trial++) {
            // Few ratings among many fielders, so that most trials turn on how equals are ordered
            List<Player> players = new ArrayList<>();
            for (int i = 0; i < 11; i++) {
                players.add(rated("Player " + i, random.nextInt(4), random.nextInt(4)));
            }
            Team side = new Team(players, "fielders", 1);
            if (random.nextBoolean()) {
                // Sometimes the bowler chosen below, who then both bowls and keeps as far as placing goes
                Player keeper = Players.named("Keeper").keeper().build()
                        .withFielding(new FieldingAttributes(random.nextInt(4), 0, random.nextInt(4)));
                players.set(random.nextInt(11), keeper);
                side = new Team(players, "fielders", 1, keeper);
            }
            Player bowler = players.get(random.nextInt(11));
            Collections.shuffle(everywhere, random);
            Field field = new Field(everywhere.subList(0, Field.SIZE));

            assertEquals(sortedAndLimited(field, side, bowler), FieldPlacement.of(field, side, bowler).players(),
                    "trial " + trial);
        }
    }

    /**
     * The placement as it was first written, which says what it means more plainly than the one that is quick enough
     * to be asked every over.
     */
    private static Map<Position, Player> sortedAndLimited(Field field, Team bowlingTeam, Player bowler) {
        Player keeper = bowlingTeam.wicketkeeper();
        List<Player> byCatching = bowlingTeam.players().stream()
                .filter(p -> !p.equals(bowler) && !p.equals(keeper))
                .sorted(Comparator.comparingInt((Player p) -> p.fielding().fielding()).reversed())
                .limit(field.positions().size())
                .toList();
        Map<Depth, List<Position>> positions = new EnumMap<>(Depth.class);
        for (Depth depth : Depth.values()) {
            positions.put(depth, field.positions().stream().filter(p -> p.depth() == depth).toList());
        }
        int close = positions.get(Depth.CLOSE).size();
        List<Player> rest = byCatching.subList(close, byCatching.size());
        Comparator<Integer> quickestFirst = Comparator.comparingInt((Integer i) -> rest.get(i).fielding().speed())
                .reversed();
        Comparator<Integer> laterFirst = Comparator.reverseOrder();
        Set<Integer> deepIndexes = IntStream.range(0, rest.size()).boxed()
                .sorted(quickestFirst.thenComparing(laterFirst))
                .limit(positions.get(Depth.DEEP).size())
                .collect(Collectors.toSet());
        List<Player> deep = new ArrayList<>();
        List<Player> ring = new ArrayList<>();
        for (int i = 0; i < rest.size(); i++) {
            (deepIndexes.contains(i) ? deep : ring).add(rest.get(i));
        }
        Map<Position, Player> players = new EnumMap<>(Position.class);
        place(players, positions.get(Depth.CLOSE), byCatching);
        place(players, positions.get(Depth.RING), ring);
        place(players, positions.get(Depth.DEEP), deep);
        return players;
    }

    private static void place(Map<Position, Player> players, List<Position> positions, List<Player> fielders) {
        for (int i = 0; i < positions.size(); i++) {
            players.put(positions.get(i), fielders.get(i));
        }
    }
}
