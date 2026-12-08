package org.merrihurst.subtletungsten.engine.mind;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DecisionTest {

    @Test
    void aDecisionMadeHoldsTheChoice() {
        Decision<String> decision = Decision.made("Bat3");

        assertEquals("Bat3", assertInstanceOf(Decision.Made.class, decision).choice());
    }

    @Test
    void aDecisionMadeNeedsAChoice() {
        assertThrows(NullPointerException.class, () -> Decision.made(null));
    }

    @Test
    void askingTheUserIsTheSameWhateverIsBeingDecided() {
        assertEquals(Decision.<String>askUser(), Decision.<Boolean>askUser());
        assertInstanceOf(Decision.AskUser.class, Decision.askUser());
    }
}
