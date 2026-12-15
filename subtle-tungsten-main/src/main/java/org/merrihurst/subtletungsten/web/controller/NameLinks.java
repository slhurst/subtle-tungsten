package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.subtletungsten.league.career.Career;
import org.merrihurst.subtletungsten.league.career.Clubs;
import org.merrihurst.subtletungsten.league.career.WomensSeason;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Links the clubs and players named in a piece of stored text, such as an item of news. The text is kept as it was
 * written, so the names are found again when it's shown, and it's given to the template in pieces that Mustache
 * escapes one by one.
 */
final class NameLinks {

    /**
     * A run of the text, and where it leads if it's the name of something with a page.
     */
    record Segment(String text, String href) {
    }

    /**
     * Each name that's recognised, with its page, or {@code null} for one that stays plain.
     */
    private final Map<String, String> hrefs;
    private final int longest;

    NameLinks(Map<String, String> hrefs) {
        this.hrefs = hrefs;
        this.longest = hrefs.keySet().stream().mapToInt(String::length).max().orElse(0);
    }

    /**
     * @param career the career as the user's side's game has it
     * @param from   the page the links are on, for the pages they lead to to lead back to
     */
    static NameLinks of(Career career, Clubs names, String from) {
        Map<String, String> found = new HashMap<>();
        PlayerPages.Links players = PlayerPages.links(career, from);
        // Two players may share a name. One of the user's own is the likelier to be meant, and otherwise there's no
        // telling which it is
        Map<String, List<Integer>> named = new HashMap<>();
        career.market().players().forEach(p -> named
                .computeIfAbsent(p.player().name(), _ -> new ArrayList<>()).add(p.id()));
        named.forEach((name, ids) -> {
            List<Integer> own = ids.stream().filter(players::own).toList();
            List<Integer> meant = own.isEmpty() ? ids : own;
            found.put(name, meant.size() == 1 ? players.href(meant.getFirst()) : null);
        });
        // The amateurs have no pages, but their names are recognised so that a club's name within one isn't linked
        career.world().amateurRosters().forEach(r -> r.players()
                .forEach(p -> found.putIfAbsent(p.player().name(), null)));
        career.world().amateurClubs().forEach(a -> found.put(a.name(), null));
        WomensSeason.everySide(career).keySet().forEach(id ->
                found.put(names.club(id).name(), ClubPages.href(names, id, from)));
        return new NameLinks(found);
    }

    /**
     * @return where a player or club of exactly this name leads, or {@code null} if nowhere
     */
    String href(String name) {
        return hrefs.get(name);
    }

    /**
     * @return the text in pieces, the longest name that starts at any word taking it
     */
    List<Segment> split(String text) {
        List<Segment> segments = new ArrayList<>();
        int plain = 0;
        int at = 0;
        while (at < text.length()) {
            int end = boundary(text, at) ? match(text, at) : -1;
            if (end < 0) {
                at++;
                continue;
            }
            String name = text.substring(at, end);
            String href = hrefs.get(name);
            if (href != null) {
                if (at > plain) {
                    segments.add(new Segment(text.substring(plain, at), null));
                }
                segments.add(new Segment(name, href));
                plain = end;
            }
            at = end;
        }
        if (plain < text.length()) {
            segments.add(new Segment(text.substring(plain), null));
        }
        return segments;
    }

    private int match(String text, int from) {
        for (int end = Math.min(text.length(), from + longest); end > from; end--) {
            if (boundary(text, end) && hrefs.containsKey(text.substring(from, end))) {
                return end;
            }
        }
        return -1;
    }

    private static boolean boundary(String text, int index) {
        return index == 0 || index == text.length() || !Character.isLetterOrDigit(text.charAt(index - 1))
                || !Character.isLetterOrDigit(text.charAt(index));
    }
}
