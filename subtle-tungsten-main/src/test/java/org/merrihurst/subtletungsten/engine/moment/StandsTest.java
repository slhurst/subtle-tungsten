package org.merrihurst.subtletungsten.engine.moment;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentStand;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.StandState;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StandsTest {

    private static final int BOUNDARY_M = 68;

    private static Stands.Sized open(String name, int capacity) {
        return new Stands.Sized(name, capacity, StandState.OPEN, 0.5);
    }

    /** How many a placed stand seats, from its length and its rows. */
    private static double seats(MomentStand stand) {
        double length = Math.toRadians(stand.toDeg() - stand.fromDeg()) * (BOUNDARY_M + Stands.BEHIND_ROPE_M);
        return length * Stands.SEATS_PER_M * stand.rows();
    }

    @Test
    void aGroundWithNoStandsHasNone() {
        assertEquals(List.of(), Stands.around(BOUNDARY_M, List.of()));
    }

    @Test
    void aSmallStandIsAFewRowsBehindEndA() {
        MomentStand bank = Stands.around(BOUNDARY_M, List.of(open("The Bank", 300))).getFirst();
        assertEquals("The Bank", bank.name());
        assertEquals(6, bank.rows());
        assertEquals(0, (bank.fromDeg() + bank.toDeg()) / 2, 0.1, "it's centred behind end A");
        assertEquals(300, seats(bank), 10);
        assertEquals(0.5, bank.fill());
    }

    @Test
    void aStandIsNeverShallowerThanAFewRows() {
        assertEquals(Stands.MIN_ROWS, Stands.around(BOUNDARY_M, List.of(open("Benches", 20))).getFirst().rows());
    }

    @Test
    void aBiggerStandIsLongerAndDeeper() {
        List<MomentStand> stands = Stands.around(BOUNDARY_M, List.of(open("Members", 1_900), open("Church End", 400)));
        MomentStand members = stands.get(0);
        MomentStand church = stands.get(1);
        assertTrue(members.rows() > church.rows());
        assertTrue(members.toDeg() - members.fromDeg() > church.toDeg() - church.fromDeg());
        assertEquals(1_900, seats(members), 40);
        assertEquals(400, seats(church), 20);
    }

    @Test
    void standsGoRoundInOrderWithoutOverlapping() {
        List<MomentStand> stands = Stands.around(BOUNDARY_M, List.of(open("One", 2_250), open("Two", 1_850),
                open("Three", 1_500), open("Four", 900)));
        for (int i = 1; i < stands.size(); i++) {
            assertTrue(stands.get(i).fromDeg() > stands.get(i - 1).toDeg(), "there's a gap before stand " + i);
        }
        assertTrue(stands.getLast().toDeg() < stands.getFirst().fromDeg() + 360, "and before the first again");
        // The gaps are equal
        double gap = stands.get(1).fromDeg() - stands.get(0).toDeg();
        assertEquals(gap, stands.get(3).fromDeg() - stands.get(2).toDeg(), 0.2);
        assertEquals(gap, stands.getFirst().fromDeg() + 360 - stands.getLast().toDeg(), 0.2);
    }

    @Test
    void aGroundTooBigForItsRopeHasDeeperStands() {
        List<MomentStand> stands = Stands.around(60, List.of(open("One", 20_000), open("Two", 20_000),
                open("Three", 20_000)));
        double round = stands.stream().mapToDouble(stand -> stand.toDeg() - stand.fromDeg()).sum();
        assertEquals(360 * Stands.MOST_OF_THE_RING, round, 1);
        for (MomentStand stand : stands) {
            assertTrue(stand.rows() > Stands.USUAL_MAX_ROWS);
            double length = Math.toRadians(stand.toDeg() - stand.fromDeg()) * (60 + Stands.BEHIND_ROPE_M);
            assertTrue(length * Stands.SEATS_PER_M * stand.rows() >= 20_000 * 0.99, "it still holds its capacity");
        }
    }

    @Test
    void noStandIsDeeperThanAGroundGets() {
        List<MomentStand> stands = Stands.around(55, List.of(open("One", 500_000), open("Two", 500_000)));
        stands.forEach(stand -> assertEquals(Stands.MOST_ROWS, stand.rows()));
        assertTrue(stands.get(1).fromDeg() > stands.get(0).toDeg());
    }

    @Test
    void onlyAnOpenStandHasACrowd() {
        List<MomentStand> stands = Stands.around(BOUNDARY_M, List.of(
                new Stands.Sized("Open", 1_000, StandState.OPEN, 1.4),
                new Stands.Sized("Closed", 1_000, StandState.CLOSED, 0.8),
                new Stands.Sized("New", 1_000, StandState.BUILDING, 0.8)));
        assertEquals(1, stands.get(0).fill(), "a stand can't be more than full");
        assertEquals(0, stands.get(1).fill());
        assertEquals(StandState.CLOSED, stands.get(1).state());
        assertEquals(0, stands.get(2).fill());
        assertEquals(StandState.BUILDING, stands.get(2).state());
    }
}
