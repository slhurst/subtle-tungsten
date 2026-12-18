package org.merrihurst.subtletungsten.model.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.OptionalInt;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.model.league.Classification.Status;

class ClassificationTest {

    @Test
    void aRaceIsPlacedInTheOrderItFinished() {
        Classification race = Classification.finished(7, 3, 9, 1);
        assertEquals(OptionalInt.of(7), race.winner());
        assertEquals(3, race.placeOf(9));
        assertEquals(List.of(7, 3, 9, 1), race.entrants());
        assertTrue(race.lost(1));
        assertFalse(race.tied());
    }

    @Test
    void entrantsSharingAPlaceTakeTheSamePlaceAndPushTheRestDown() {
        Classification race = new Classification(Status.FINISHED, List.of(List.of(4), List.of(2, 6), List.of(8)));
        assertEquals(2, race.placeOf(2));
        assertEquals(2, race.placeOf(6));
        assertEquals(4, race.placeOf(8));
    }

    @Test
    void aTieIsFinishedWithNoWinner() {
        Classification tie = Classification.level(Status.FINISHED, 1, 2);
        assertTrue(tie.tied());
        assertFalse(tie.decided());
        assertFalse(tie.lost(1));
        assertFalse(tie.won(2));
    }

    @Test
    void anUnfinishedEventHasNoWinnerAndNoLoser() {
        Classification draw = Classification.level(Status.UNFINISHED, 1, 2);
        assertEquals(OptionalInt.empty(), draw.winner());
        assertFalse(draw.tied());
        assertFalse(draw.lost(1));
        assertTrue(draw.includes(2));
        assertFalse(draw.includes(3));
    }

    @Test
    void aRaceStoppedEarlyKeepsItsOrderButHasNoWinner() {
        Classification stopped = new Classification(Status.UNFINISHED, List.of(List.of(1), List.of(2)));
        assertEquals(2, stopped.placeOf(2));
        assertFalse(stopped.decided());
        assertFalse(stopped.lost(2));
    }

    @Test
    void anEventThatNeverStartedCantHaveAnOrder() {
        assertThrows(IllegalArgumentException.class,
                () -> new Classification(Status.NOT_STARTED, List.of(List.of(1), List.of(2))));
    }

    @Test
    void anEntrantIsPlacedOnce() {
        assertThrows(IllegalArgumentException.class, () -> Classification.finished(1, 2, 1));
        assertThrows(IllegalArgumentException.class, () -> new Classification(Status.FINISHED, List.of(List.of())));
        assertThrows(IllegalArgumentException.class, () -> Classification.finished(1, 2).placeOf(3));
    }

    @Test
    void anEventHasEntrants() {
        assertThrows(IllegalArgumentException.class, Classification::finished);
    }

    @Test
    void anEntrantNotInTheEventNeitherWonNorLost() {
        Classification race = Classification.finished(1, 2);
        assertFalse(race.won(3));
        assertFalse(race.lost(3));
    }

    @Test
    void entrantsSharingAPlaceAreTheSameWhicheverWayTheyreListed() {
        assertEquals(new Classification(Status.FINISHED, List.of(List.of(4), List.of(2, 1))),
                new Classification(Status.FINISHED, List.of(List.of(4), List.of(1, 2))));
    }
}
