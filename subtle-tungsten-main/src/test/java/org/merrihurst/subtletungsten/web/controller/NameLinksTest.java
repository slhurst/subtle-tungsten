package org.merrihurst.subtletungsten.web.controller;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NameLinksTest {

    private static NameLinks.Segment plain(String text) {
        return new NameLinks.Segment(text, null);
    }

    private final NameLinks links;

    NameLinksTest() {
        Map<String, String> hrefs = new HashMap<>();
        hrefs.put("Kent", "/kent");
        hrefs.put("Kent Women", "/kent-women");
        hrefs.put("York", "/york");
        hrefs.put("Kent Ramblers", null);
        links = new NameLinks(hrefs);
    }

    @Test
    void theLongestNameAtAWordIsLinked() {
        assertEquals(List.of(new NameLinks.Segment("Kent Women", "/kent-women"), plain(" beat "),
                        new NameLinks.Segment("Kent", "/kent"), plain("'s side")),
                links.split("Kent Women beat Kent's side"));
    }

    @Test
    void aNameWithinAWordOrAPlainNameIsLeftAlone() {
        assertEquals(List.of(plain("Yorkshire met Kent Ramblers <b>")), links.split("Yorkshire met Kent Ramblers <b>"));
        assertEquals(List.of(), links.split(""));
    }
}
