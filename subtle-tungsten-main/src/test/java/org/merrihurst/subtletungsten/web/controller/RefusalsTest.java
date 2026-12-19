package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RefusalsTest {

    @Test
    void aConflictPassesTheRulesReasonOn() {
        ResponseStatusException refusal = Refusals.conflict(new IllegalStateException("The window is shut"));
        assertEquals(HttpStatus.CONFLICT, refusal.getStatusCode());
        assertEquals("The window is shut", refusal.getReason());
    }

    @Test
    void notFoundPassesTheRulesReasonOn() {
        ResponseStatusException refusal = Refusals.notFound(new IllegalArgumentException("No fixture 7"));
        assertEquals(HttpStatus.NOT_FOUND, refusal.getStatusCode());
        assertEquals("No fixture 7", refusal.getReason());
    }

    @Test
    void aRefusedMoneyChangeIsAConflict() {
        ResponseStatusException refusal = assertThrows(ResponseStatusException.class, () -> CareerMoney.change((Runnable) () -> {
            throw new IllegalArgumentException("The club can't afford it");
        }));
        assertEquals(HttpStatus.CONFLICT, refusal.getStatusCode());
        assertEquals("The club can't afford it", refusal.getReason());
    }

    @Test
    void aRefusedSquadCallIsAConflict() {
        ResponseStatusException refusal = assertThrows(ResponseStatusException.class, () -> SquadController.call(() -> {
            throw new IllegalStateException("Not in the window");
        }));
        assertEquals(HttpStatus.CONFLICT, refusal.getStatusCode());
        assertEquals("Not in the window", refusal.getReason());
    }
}
