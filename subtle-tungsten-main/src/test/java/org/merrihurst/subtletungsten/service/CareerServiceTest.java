package org.merrihurst.subtletungsten.service;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.store.CareerStore;
import org.merrihurst.subtletungsten.repository.CareerRepository;

import java.util.OptionalInt;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;

class CareerServiceTest {

    @Test
    void foundingIsRefusedWhenNoMoreCanBeFoundedAtOnce() {
        CareerService service = new CareerService(new CareerRepository(CareerStore.NONE), null, null, null, null, 0);
        assertThrows(CareerService.Busy.class, () -> service.start(UUID.randomUUID(), "Sam", OptionalInt.empty(), 1));
    }
}
