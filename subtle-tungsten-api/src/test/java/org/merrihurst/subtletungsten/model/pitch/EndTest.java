package org.merrihurst.subtletungsten.model.pitch;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EndTest {

    @Test
    void oversAlternateEnds() {
        assertEquals(End.A, End.of(0));
        assertEquals(End.B, End.of(1));
        assertEquals(End.A, End.of(2));
        assertEquals(End.B, End.of(49));
    }

    @Test
    void aBallPitchesAtTheOtherEnd() {
        assertEquals(End.B, End.A.opposite());
        assertEquals(End.A, End.B.opposite());
    }

    @Test
    void thereIsNoOverBeforeTheFirst() {
        assertThrows(IllegalArgumentException.class, () -> End.of(-1));
    }
}
