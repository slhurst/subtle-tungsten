package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.career.Career;
import org.merrihurst.career.Clubs;
import org.merrihurst.career.NewsItem;
import org.merrihurst.career.SquadDesk;
import org.merrihurst.career.Tables;
import org.merrihurst.career.commerce.UserFinance;
import org.merrihurst.career.competition.LeagueTable;
import org.merrihurst.career.competition.Standing;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.versus.Sides;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the hub shows beside what needs doing: the club at a glance, the next fixture in more words, how far the last
 * Continue went, and the news by week. Each is worked out from the career as it stands, as the rest of the hub is.
 */
final class HubDashboard {

    /**
     * How many clubs either side of the user's the hub's table shows.
     */
    static final int TABLE_REACH = 2;

    private HubDashboard() {
    }

    /**
     * A row of the hub's short table.
     */
    record TableRow(int position, String club, String href, int played, int points, boolean mine, String zone) {
    }

    /**
     * The club at a glance, in the hub's side column.
     *
     * @param tableRows the division's table around the user's club
     * @param form      its last few league results, oldest first
     * @param anyForm   whether it has any yet
     * @param wageBill  what the squad is paid a year
     * @param overBudget whether that's more than the board allows
     * @param squadNote who can't play, in a line, or {@code null} if everyone can
     */
    record Glance(List<TableRow> tableRows, List<CareerTablesController.FormView> form, boolean anyForm,
                  String wageBill, boolean overBudget, String squadNote) implements PageModel.Part {
    }

    static Glance glance(Career career, Clubs names, int club, SquadDesk.SquadView squad) {
        Division division = career.competition().divisions().get(club);
        LeagueTable table = Tables.of(career, division);
        List<Standing> standings = table.standings();
        int at = standings.stream().filter(s -> s.clubId() == club).findFirst().map(Standing::position).orElse(1);
        // The same number of rows wherever the club is, so the column doesn't change height through the season
        int from = Math.clamp(at - TABLE_REACH, 1, Math.max(1, standings.size() - 2 * TABLE_REACH));
        int to = Math.min(standings.size(), from + 2 * TABLE_REACH);
        List<TableRow> rows = standings.stream().filter(s -> s.position() >= from && s.position() <= to)
                .map(s -> new TableRow(s.position(), names.club(s.clubId()).name(), ClubPages.href(names, s.clubId()),
                        s.played(), s.points(), s.clubId() == club,
                        CareerTablesController.zone(s.position(), standings.size(), division)))
                .toList();
        List<CareerTablesController.FormView> form = CareerTablesController.form(career, division)
                .getOrDefault(club, List.of());
        return new Glance(rows, form, !form.isEmpty(), CareerPages.pounds(squad.wageBill()),
                squad.wageBill() > squad.wageBudget(), squadNote(squad.rows()));
    }

    /**
     * @return who in the squad can't play, in a line, or {@code null} if everyone can
     */
    static String squadNote(List<SquadDesk.Row> rows) {
        long injured = rows.stream().filter(r -> !r.fit()).count();
        long atWork = rows.stream().filter(r -> r.fit() && !r.available()).count();
        long tired = rows.stream().filter(r -> r.fit() && !"Fresh".equals(r.tiredness())).count();
        List<String> parts = new ArrayList<>();
        if (injured > 0) {
            parts.add(injured + " injured");
        }
        if (atWork > 0) {
            parts.add(atWork + " at work");
        }
        if (tired > 0) {
            parts.add(tired + " tired");
        }
        return parts.isEmpty() ? null : String.join(", ", parts);
    }

    /**
     * What the hub says about the user's next fixture beyond its name.
     *
     * @param venue           at home or away, and where
     * @param opponent        the other club
     * @param opponentHref    its page, or {@code null} for an amateur club
     * @param opponentStanding where it stands in the user's division, if it's in it, or {@code null}
     */
    record FixtureDetail(String venue, String opponent, String opponentHref, String opponentStanding) {
    }

    static FixtureDetail detail(Career career, Clubs names, Fixture fixture, int club) {
        boolean home = Sides.home(fixture) == club;
        int opponent = home ? Sides.away(fixture) : Sides.home(fixture);
        String ground = names.ground(names.groundOwner(fixture)).name();
        // A home fixture can be played at another ground, such as a neutral one for a cup tie
        String venue = (names.groundOwner(fixture) == club ? "At home" : home ? "Your home fixture" : "Away") + ", at "
                + ground;
        Division division = career.competition().divisions().get(club);
        String standing = null;
        if (!fixture.isCup() && division != null && career.competition().divisions().get(opponent) == division) {
            Standing them = Tables.of(career, division).standingOf(opponent);
            standing = them.played() == 0 ? null : "They're " + org.merrihurst.career.BoardReport
                    .ordinal(them.position()) + " with " + them.points() + " points from " + them.played();
        }
        return new FixtureDetail(venue, names.club(opponent).name(), ClubPages.href(names, opponent), standing);
    }

    /**
     * A week's news.
     */
    record NewsWeek(String heading, List<NewsLine> items) {
    }

    /**
     * An item of news, marked if it's about the user's club.
     */
    record NewsLine(List<NameLinks.Segment> segments, boolean mine) {
    }

    static List<NewsWeek> news(List<NewsItem> news, String club, NameLinks links) {
        Map<String, List<NewsItem>> weeks = new LinkedHashMap<>();
        for (NewsItem item : news) {
            String heading = (item.week() == 0 ? "Pre-season " : "Week " + item.week() + ", ") + item.season();
            weeks.computeIfAbsent(heading, _ -> new ArrayList<>()).add(item);
        }
        return weeks.entrySet().stream().map(e -> new NewsWeek(e.getKey(), lines(e.getValue(), club, links))).toList();
    }

    /**
     * How many sponsors' deals a week can bring before the hub says how many there were rather than listing them.
     */
    static final int DEALS_LISTED = 2;

    /**
     * A week's news as the hub shows it. When the club's staff settle more than a couple of sponsors' deals in a week,
     * as they do every pre-season, the deals are one line that leads to the sponsors' page, where each is set out, so
     * they don't bury the rest of the week's news.
     */
    private static List<NewsLine> lines(List<NewsItem> week, String club, NameLinks links) {
        long deals = week.stream().filter(HubDashboard::sponsorDeal).count();
        List<NewsLine> lines = new ArrayList<>();
        boolean counted = false;
        for (NewsItem item : week) {
            if (deals > DEALS_LISTED && sponsorDeal(item)) {
                if (!counted) {
                    lines.add(new NewsLine(List.of(
                            new NameLinks.Segment(UserFinance.STAFF_AGREED + " " + deals + " deals with ", null),
                            new NameLinks.Segment("sponsors", "/career/sponsors")), false));
                    counted = true;
                }
            } else {
                lines.add(new NewsLine(links.split(item.text()), club != null && item.text().contains(club)));
            }
        }
        return List.copyOf(lines);
    }

    private static boolean sponsorDeal(NewsItem item) {
        return item.text().startsWith(UserFinance.STAFF_AGREED);
    }

    /**
     * @param fromSeason the season Continue was pressed in
     * @param fromWeek   the week it was pressed in
     * @return what Continue played, in a line, or {@code null} if it finished no week of this season. The career's
     * week is the one under way, so the weeks played are from the one Continue was pressed in (or the first, from
     * the pre-season) to the one before the career's
     */
    static String playedOn(Career career, int club, int fromSeason, int fromWeek) {
        int first = Math.max(1, fromWeek);
        int last = career.week() - 1;
        if (fromSeason != career.season() || last < first) {
            return null;
        }
        Map<Long, FixtureResult> results = new HashMap<>();
        career.competition().results().forEach(r -> results.put(r.fixtureId(), r));
        int won = 0;
        int lost = 0;
        int other = 0;
        for (Fixture fixture : career.competition().fixtures()) {
            FixtureResult result = results.get(fixture.id());
            if (result == null || !fixture.involves(club) || fixture.week() < first || fixture.week() > last) {
                continue;
            }
            if (result.classification().won(club)) {
                won++;
            } else if (result.classification().lost(club)) {
                lost++;
            } else {
                other++;
            }
        }
        String weeks = first == last ? "Played week " + first : "Played weeks " + first + " to " + last;
        List<String> said = new ArrayList<>();
        if (won > 0) {
            said.add(count(won, "win", "wins"));
        }
        if (lost > 0) {
            said.add(count(lost, "defeat", "defeats"));
        }
        if (other > 0) {
            said.add(count(other, "other result", "other results"));
        }
        return weeks + (said.isEmpty() ? "." : ": " + join(said) + ".");
    }

    private static String count(int n, String one, String many) {
        return (n == 1 ? "one " + one : n + " " + many);
    }

    private static String join(List<String> parts) {
        return parts.size() == 1 ? parts.getFirst()
                : String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.getLast();
    }
}
