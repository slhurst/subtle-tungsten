package org.merrihurst.subtletungsten.persistence;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.finance.SlotType;
import org.merrihurst.career.finance.SponsorSlot;
import org.merrihurst.subtletungsten.league.cricket.CricketSponsors;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SlotTypeKeysTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .addModule(SlotTypeKeys.module(CricketSponsors.SLOTS)).build();

    @Test
    void aKindIsSavedByItsKeyAsTheEnumWas() {
        assertEquals("\"BOUNDARY_BOARDS\"", JSON.writeValueAsString(CricketSponsors.BOUNDARY_BOARDS));
        SponsorSlot stand = new SponsorSlot(SlotType.STAND_NAME, "Pavilion End");
        assertEquals("{\"type\":\"STAND_NAME\",\"stand\":\"Pavilion End\"}", JSON.writeValueAsString(stand));
        assertEquals(stand, JSON.readValue(JSON.writeValueAsString(stand), SponsorSlot.class));
    }

    @Test
    void aKindReadBackIsTheSportsOwnLabelAndAll() {
        SlotType shirt = JSON.readValue("\"T20_SHIRT\"", SlotType.class);
        assertSame(CricketSponsors.T20_SHIRT, shirt);
        assertEquals("T20 shirt", shirt.label());
    }

    @Test
    void aKindTheSportDoesntSellIsRefused() {
        assertThrows(RuntimeException.class, () -> JSON.readValue("\"LIVERY\"", SlotType.class));
        assertThrows(RuntimeException.class, () -> JSON.readValue("7", SlotType.class));
    }
}
