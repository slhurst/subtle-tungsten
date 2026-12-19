package org.merrihurst.subtletungsten.match;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Floodlights;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentStand;
import org.merrihurst.subtletungsten.engine.moment.Occasion;
import org.merrihurst.subtletungsten.engine.moment.Stakes;
import org.merrihurst.subtletungsten.league.career.Worlds;
import org.merrihurst.subtletungsten.model.Match;
import org.merrihurst.subtletungsten.model.MatchType;
import org.merrihurst.subtletungsten.model.ground.Boundary;
import org.merrihurst.subtletungsten.model.ground.MatchGround;
import org.merrihurst.subtletungsten.model.league.Category;
import org.merrihurst.subtletungsten.model.pitch.PitchType;
import org.merrihurst.subtletungsten.model.players.Team;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.*;

class StandaloneGroundsTest {

    private final StandaloneGrounds grounds = new StandaloneGrounds(Worlds.CLUBS);

    @Test
    void theNeutralGroundComesFirstThenEveryClubsAndTheCupFinals() {
        List<StandaloneGrounds.Choice> choices = grounds.choices();
        assertEquals(new StandaloneGrounds.Choice(StandaloneGrounds.NEUTRAL, "Neutral ground (68 m boundary)"),
                choices.getFirst());
        assertEquals(Worlds.CLUBS.clubs().size() + 2, choices.size());
        assertTrue(choices.stream().anyMatch(c -> c.label().equals(
                "Fenside, " + Worlds.CLUBS.club(4).name() + " (66 m boundary, tends to a road)")), choices.toString());
        assertEquals("League Headquarters, home of the cup final (75 m boundary, tends to a balanced pitch)",
                choices.getLast().label());
        assertTrue(choices.stream().allMatch(c -> grounds.venue(c.key()).isPresent()), "each can be chosen");
    }

    @Test
    void aGroundIsChosenByItsKey() {
        assertEquals(Optional.of(Venue.NEUTRAL), grounds.venue(null));
        assertEquals(Optional.of(Venue.NEUTRAL), grounds.venue(""));
        Venue fenside = grounds.venue("4").orElseThrow();
        assertEquals("Fenside", fenside.ground().name());
        assertEquals(PitchType.ROAD, fenside.leaning());
        assertEquals(OptionalLong.empty(), fenside.ground().homeTeamId());
        assertEquals("League Headquarters", grounds.venue("0").orElseThrow().ground().name());
    }

    @Test
    void anUnknownKeyIsNoGround() {
        assertEquals(Optional.empty(), grounds.venue("Lord's"));
        assertEquals(Optional.empty(), grounds.venue("9999"));
    }

    @Test
    void aMatchAtAClubsGroundIsDressedWithItsStandsHalfFullOfNeutrals() {
        Occasion occasion = grounds.occasion(at(grounds.venue("4").orElseThrow().ground())).orElseThrow();
        assertEquals(66, occasion.boundaryM());
        List<MomentStand> stands = occasion.ground().stands();
        assertEquals(List.of("Pavilion Stand", "River End"), stands.stream().map(MomentStand::name).toList());
        assertTrue(stands.stream().allMatch(s -> s.fill() == StandaloneGrounds.FILL), stands.toString());
        assertEquals(StandaloneGrounds.NEUTRAL_CROWD, occasion.ground().crowd());
        assertEquals(0.5, occasion.ground().crowd().homeShare());
        assertEquals(Floodlights.NONE, occasion.ground().floodlights());
        assertNull(occasion.player(), "the sides wear the page's colours");
        assertFalse(occasion.dayNight());
        assertEquals(Stakes.NONE, occasion.stakes());
        assertEquals(Floodlights.OFF, grounds.occasion(at(grounds.venue("0").orElseThrow().ground())).orElseThrow()
                .ground().floodlights(), "the cup final's ground has lights, but it isn't a day-night match");
    }

    @Test
    void aWomensMatchIsDressedInsideTheGroundsOwnStands() {
        Venue fenside = grounds.venue("4").orElseThrow().forWomen();
        Match womens = at(fenside.ground()).withCategory(Category.WOMEN);

        Occasion occasion = grounds.occasion(womens).orElseThrow();
        assertEquals(58, occasion.boundaryM());
        assertEquals(List.of("Pavilion Stand", "River End"),
                occasion.ground().stands().stream().map(MomentStand::name).toList());
        assertEquals(Optional.empty(), grounds.occasion(at(fenside.ground())), "a men's match has the full rope");
    }

    @Test
    void noTwoGroundsShareANameAndARopeSoAMatchsStandsAreItsOwn() {
        List<Venue> venues = grounds.choices().stream().map(c -> grounds.venue(c.key()).orElseThrow()).toList();
        assertEquals(venues.size(), venues.stream()
                .map(v -> v.ground().name() + "@" + v.ground().boundary()).distinct().count());
    }

    @Test
    void aMatchAtNoClubsGroundIsntDressed() {
        assertEquals(Optional.empty(), grounds.occasion(at(MatchGround.NEUTRAL)));
        assertEquals(Optional.empty(), grounds.occasion(at(new MatchGround("Fenside", Boundary.round(70),
                OptionalLong.empty()))), "a ground that has changed isn't the one the static data has");
    }

    @Test
    void aMatchAtSomebodysHomeIsntOneOfTheseGrounds() {
        Match match = at(MatchGround.NEUTRAL);
        MatchGround home = new MatchGround("Fenside", Boundary.round(66), OptionalLong.of(match.playerTeam().id()));
        assertEquals(Optional.empty(), grounds.occasion(match.withGround(home)));
    }

    private static Match at(MatchGround ground) {
        Team home = MatchFixture.team("Home", 1);
        Team away = MatchFixture.team("Away", 2);
        return new Match(1, com.google.common.collect.ImmutableList.of(), home, away, MatchType.TWENTY_OVER).withGround(ground);
    }
}
