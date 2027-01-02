package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CareerMenuTest {

    @Test
    void theMenuMarksOnlyThePageShownAmongItsGroupsPages() {
        List<CareerPages.Link> links = CareerPages.links(CareerPages.Page.CUP);
        assertEquals(List.of("Fixtures", "Tables", "Cup", "Stats"), links.stream().map(CareerPages.Link::label).toList());
        assertEquals(List.of(new CareerPages.Link("/career/cup", "Cup", true)),
                links.stream().filter(CareerPages.Link::active).toList());
        List<CareerPages.Link> all = CareerPages.links(null);
        assertEquals(CareerPages.Page.values().length, all.size());
        assertEquals(new CareerPages.Link("/career", "Hub", false), all.getFirst(), "the hub comes first");
        assertEquals(all.size(), all.stream().map(CareerPages.Link::path).distinct().count(),
                "each page has an address of its own");
    }

    @Test
    void eachGroupLeadsToItsFirstPageAndTheShownPagesGroupIsMarked() {
        List<CareerPages.Link> groups = CareerPages.groups(CareerPages.Page.STADIUM);
        assertEquals(List.of("Club", "Competition", "Money", "History", "Jobs"),
                groups.stream().map(CareerPages.Link::label).toList());
        assertEquals(List.of(new CareerPages.Link("/career/finances", "Money", true)),
                groups.stream().filter(CareerPages.Link::active).toList());
        assertEquals("/career", groups.getFirst().path());
    }

    @Test
    void theStaffAreAmongTheClubsPagesAndNotTheMoneys() {
        assertEquals(List.of("Hub", "Squad", "Academy", "2nd XI", "Staff", "Market", "Board"),
                CareerPages.links(CareerPages.Page.STAFF).stream().map(CareerPages.Link::label).toList());
        assertEquals(List.of(new CareerPages.Link("/career", "Club", true)),
                CareerPages.groups(CareerPages.Page.STAFF).stream().filter(CareerPages.Link::active).toList());
    }

    @Test
    void aGroupOfOnePageHasNoSecondRow() {
        assertFalse(CareerPages.links(CareerPages.Page.JOBS).size() > 1);
        assertTrue(CareerPages.links(CareerPages.Page.SPONSORS).size() > 1);
    }
}
