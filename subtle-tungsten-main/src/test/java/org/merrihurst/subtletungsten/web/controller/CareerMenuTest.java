package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CareerMenuTest {

    @Test
    void theMenuMarksOnlyThePageShown() {
        List<CareerPages.Link> links = CareerPages.links(CareerPages.Page.CUP);
        assertEquals(CareerPages.Page.values().length, links.size());
        assertEquals(List.of(new CareerPages.Link("/career/cup", "Cup", true)),
                links.stream().filter(CareerPages.Link::active).toList());
        assertEquals(new CareerPages.Link("/career", "Hub", false), links.getFirst(), "the hub comes first");
        assertEquals(links.size(), links.stream().map(CareerPages.Link::path).distinct().count(),
                "each page has an address of its own");
    }

    @Test
    void theMoneyPagesMarkOnlyTheTabShown() {
        List<CareerMoney.TabView> tabs = CareerMoney.tabs(CareerMoney.Tab.SPONSORS);
        assertEquals(List.of(new CareerMoney.TabView("/career/sponsors", "Sponsors", true)),
                tabs.stream().filter(CareerMoney.TabView::active).toList());
        assertEquals(CareerMoney.Tab.values().length, tabs.size());
    }
}
