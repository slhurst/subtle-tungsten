package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.cricket.Pitches;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CricketFormats;
import org.merrihurst.subtletungsten.league.cricket.FixtureSimulator;
import org.merrihurst.subtletungsten.league.groundspeople.Groundstaff;
import org.merrihurst.subtletungsten.league.versus.Sides;
import org.merrihurst.subtletungsten.model.league.CompetitionFormat;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.Groundsperson;
import org.merrihurst.subtletungsten.model.pitch.PitchRequest;
import org.merrihurst.subtletungsten.model.pitch.PitchType;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PitchesTest {

    private static Fixture home(Career career, int club) {
        return career.competition().fixtures().stream()
                .filter(f -> Sides.home(f) == club && !f.isCup()).findFirst().orElseThrow();
    }

    private static Clubs clubs(Career career) {
        return new Clubs(Worlds.CLUBS, career);
    }

    @Test
    void theUsersClubAsksWhatTheUserHasAsked() {
        Career career = Worlds.founded();
        int club = career.userClub().orElseThrow();
        Fixture fixture = home(career, club);
        assertEquals(PitchRequest.AS_IT_COMES, Pitches.of(career, clubs(career), fixture).request());

        Career standing = Groundspeople.askStanding(career, club, fixture.format(), PitchType.DUSTBOWL);
        Pitches.Order order = Pitches.of(standing, clubs(standing), fixture);
        assertEquals(PitchRequest.of(PitchType.DUSTBOWL), order.request());
        assertEquals(career.extension(Groundstaff.EXTENSION).employedBy(club).orElseThrow(), order.groundsperson());

        Career single = Groundspeople.askFor(standing, club, fixture.id(), PitchType.ROAD);
        assertEquals(PitchRequest.of(PitchType.ROAD), Pitches.of(single, clubs(single), fixture).request());
    }

    @Test
    void theConditionsShownAreThePitchAskedFor() {
        Career career = Worlds.founded();
        int club = career.userClub().orElseThrow();
        Fixture fixture = home(career, club);
        Career asked = Groundspeople.askFor(career, club, fixture.id(), PitchType.GREEN_SEAMER);
        int seed = FixtureSimulator.seedFor(asked.seed(), fixture.id());
        Pitches.Order order = Pitches.of(asked, clubs(asked), fixture);
        assertEquals(FixtureSimulator.surfaceOf(order.leaning(), order.keeping(), order.request(),
                        order.groundsperson(), seed),
                Worlds.ENGINE.conditionsOf(asked, fixture).surface());
    }

    @Test
    void aComputerClubAsksByItsRule() {
        Career career = Worlds.founded();
        int user = career.userClub().orElseThrow();
        long asking = career.competition().fixtures().stream()
                .filter(f -> Sides.home(f) != user && !f.isCup())
                .filter(f -> Pitches.of(career, clubs(career), f).request().asked().isPresent()).count();
        assertTrue(asking > 0, "some computer clubs ask for a pitch");
    }

    @Test
    void aGroundWithNoGroundspersonTakesItsPitchAsItComes() {
        Career career = Worlds.founded();
        int club = career.userClub().orElseThrow();
        Fixture fixture = home(career, club);
        Career asked = Groundspeople.askStanding(career, club, fixture.format(), PitchType.DUSTBOWL);
        Groundstaff staff = asked.extension(Groundstaff.EXTENSION);
        Career unstaffed = asked.withExtension(Groundstaff.EXTENSION,
                new Groundstaff(staff.people(), java.util.List.of(), staff.requests()));
        Pitches.Order order = Pitches.of(unstaffed, clubs(unstaffed), fixture);
        assertEquals(PitchRequest.AS_IT_COMES, order.request());
        assertNull(order.groundsperson());
    }

    @Test
    void onlyAHomeFixtureStillToBePreparedCanBeAskedFor() {
        Career career = Worlds.founded();
        int club = career.userClub().orElseThrow();
        Fixture away = career.competition().fixtures().stream().filter(f -> Sides.away(f) == club).findFirst()
                .orElseThrow();
        assertThrows(IllegalArgumentException.class,
                () -> Groundspeople.askFor(career, club, away.id(), PitchType.ROAD));
        assertThrows(IllegalArgumentException.class, () -> Groundspeople.askFor(career, club, -1, PitchType.ROAD));
        Fixture fixture = home(career, club);
        Career later = career.at(career.season(), fixture.week() + 1);
        assertThrows(IllegalArgumentException.class,
                () -> Groundspeople.askFor(later, club, fixture.id(), PitchType.ROAD));
        // Nor once its match has been made, as the pitch is made with it
        Career made = career.at(career.season(), fixture.week()).withOwn(java.util.List.of(
                new OwnFixture(fixture.id(), 1, java.util.List.of(), 0, java.util.List.of(), 0, null)));
        assertThrows(IllegalArgumentException.class,
                () -> Groundspeople.askFor(made, club, fixture.id(), PitchType.ROAD));
        Career thisWeek = career.at(career.season(), fixture.week());
        assertEquals(PitchType.ROAD, Groundspeople.askFor(thisWeek, club, fixture.id(), PitchType.ROAD)
                .extension(Groundstaff.EXTENSION).requests().single().get(fixture.id()));
    }

    @Test
    void aSeasonsPitchesGoOnTheGroundspeoplesRecordsAndPlayedRequestsAreForgotten() {
        Career career = Worlds.founded();
        int club = career.userClub().orElseThrow();
        Fixture fixture = home(career, club);
        career = Groundspeople.askFor(career, club, fixture.id(), PitchType.ROAD);
        career = Groundspeople.askStanding(career, club, CricketFormats.FOUR_DAY, PitchType.DUSTBOWL);
        while (career.week() <= fixture.week()) {
            Advance advance = Worlds.QUICK.advance(career, _ -> Optional.empty(), 1);
            career = advance.career();
            if (advance.decision() instanceof Decision.OwnFixture own) {
                career = Worlds.QUICK.simulateOwn(career, own.fixture().id());
            }
        }
        Groundsperson.PitchRecord record = career.extension(Groundstaff.EXTENSION).employedBy(club).orElseThrow()
                .record();
        assertTrue(record.pitches() > 0 && record.requested() > 0 && record.granted() <= record.requested(),
                record.toString());
        assertTrue(career.extension(Groundstaff.EXTENSION).requests().single().isEmpty());
        assertEquals(PitchType.DUSTBOWL,
                career.extension(Groundstaff.EXTENSION).requests().standing(club, CricketFormats.FOUR_DAY));
    }
}
