package org.merrihurst.subtletungsten.league.career;

import org.junit.jupiter.api.Test;

import java.util.OptionalInt;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;

class CareerServiceTest {

    @Test
    void foundingIsRefusedWhenNoMoreCanBeFoundedAtOnce() {
        CareerService service = new CareerService(null, null, null, null, null, null, 0);
        assertThrows(CareerService.Busy.class, () -> service.start(UUID.randomUUID(), "Sam", OptionalInt.empty(), 1, true));
    }
}
