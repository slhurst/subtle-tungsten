package org.merrihurst.subtletungsten.league.extension;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExtensionsTest {

    /** A car's rating, as a racing career's development would keep it. */
    private record Car(int rating) {
    }

    private static final Extension<Car> CAR = new Extension<>("car", Car.class, new Car(50));

    @Test
    void anExtensionWithNoStateReadsAsItsInitialOne() {
        assertEquals(new Car(50), Extensions.NONE.get(CAR));
    }

    @Test
    void aStateReadsBackOnceGiven() {
        assertEquals(new Car(62), Extensions.NONE.with(CAR, new Car(62)).get(CAR));
    }

    @Test
    void givingBackTheInitialStateHoldsNothing() {
        Extensions developed = Extensions.NONE.with(CAR, new Car(62));
        Extensions reset = developed.with(CAR, new Car(50));
        assertTrue(reset.states().isEmpty());
        assertEquals(Extensions.NONE, reset);
        assertEquals(Extensions.NONE, developed.with(CAR, null));
    }

    @Test
    void givingAStateLeavesTheOthersAlone() {
        Extension<String> livery = new Extension<>("livery", String.class, "plain");
        Extensions both = Extensions.NONE.with(CAR, new Car(62)).with(livery, "striped");
        assertEquals(new Car(62), both.with(livery, "plain").get(CAR));
        assertEquals("striped", both.with(CAR, new Car(70)).get(livery));
    }

    @Test
    void aStateOfTheWrongTypeIsRefused() {
        Extension<Integer> clash = new Extension<>("car", Integer.class, 0);
        Extensions developed = Extensions.NONE.with(CAR, new Car(62));
        assertThrows(ClassCastException.class, () -> developed.get(clash));
        assertThrows(ClassCastException.class, () -> new Extensions(Map.of("car", "fast")).get(CAR));
    }

    @Test
    void anInitialStateMustBeOfItsType() {
        assertThrows(IllegalArgumentException.class, () -> new Extension<>("car", Car.class, null));
    }
}
