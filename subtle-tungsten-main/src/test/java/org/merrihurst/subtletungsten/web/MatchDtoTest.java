package org.merrihurst.subtletungsten.web;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MatchDtoTest {

    @Test
    void progressCountsTheInningsStarted() {
        assertEquals("Toss to come", MatchDto.progress(0));
        assertEquals("1st innings", MatchDto.progress(1));
        assertEquals("2nd innings", MatchDto.progress(2));
        assertEquals("3rd innings", MatchDto.progress(3));
        assertEquals("4th innings", MatchDto.progress(4));
    }
}
