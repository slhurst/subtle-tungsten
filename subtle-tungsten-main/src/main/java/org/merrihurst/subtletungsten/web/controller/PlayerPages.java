package org.merrihurst.subtletungsten.web.controller;

import org.merrihurst.career.Career;
import org.merrihurst.career.market.MarketRules;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.career.sport.StatBook;
import org.merrihurst.career.squad.Accolade;
import org.merrihurst.subtletungsten.league.cricket.Ageing;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.league.cricket.Role;
import org.merrihurst.subtletungsten.league.cricket.records.Matchups;
import org.merrihurst.subtletungsten.league.cricket.records.Records;
import org.merrihurst.subtletungsten.model.Dismissals;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What the squad and market pages say about a player alike.
 */
final class PlayerPages {

    private PlayerPages() {
    }

    /**
     * A week to choose, as the last of a loan.
     */
    record WeekChoice(int week, String label, boolean last) {
    }

    /**
     * Which players have a page, and where.
     *
     * @param mine    those under contract to the user's club or on loan to it, whose pages are the squad's
     * @param others  everyone else the market knows
     * @param hasClub whether the user has a club, without which neither kind of page can be opened
     */
    record Links(Set<Integer> mine, Set<Integer> others, boolean hasClub, String from) {

        boolean own(int id) {
            return mine.contains(id);
        }

        /**
         * @return the player's page, or {@code null} if they have none
         */
        String href(int id) {
            if (!hasClub || !own(id) && !others.contains(id)) {
                return null;
            }
            return (own(id) ? "/career/squad/player?id=" : "/career/market/player?id=") + id + "&from=" + from;
        }
    }

    static Links links(Career career, String from) {
        Set<Integer> mine = new HashSet<>();
        OptionalInt club = career.userClub();
        if (club.isPresent()) {
            int me = club.getAsInt();
            career.market().contracts().stream().filter(c -> c.clubId() == me).forEach(c -> mine.add(c.playerId()));
            career.market().loans().stream().filter(l -> l.borrowingClubId() == me)
                    .forEach(l -> mine.add(l.playerId()));
        }
        Set<Integer> others = career.market().players().stream().map(LeaguePlayer::id)
                .filter(id -> !mine.contains(id)).collect(Collectors.toSet());
        return new Links(mine, others, club.isPresent(), from);
    }

    /** How many years up to their peak a player counts as in their prime. */
    private static final int PRIME_YEARS = 4;

    /**
     * Who a player is and how good, as the squad and market pages describe them.
     *
     * @param speciality the place only some players fill that they do, in the sport's words, or {@code null}
     * @param summary    their ratings in the sport's words, as the page lists them after their ability
     * @param preference where in the order they like to bat, in words, or {@code null} if they don't mind
     * @param details    all their ratings, in groups, as the sport has them (see {@link StatBook#details})
     */
    record Profile(String name, String playingRole, int age, String nationality, boolean overseas, int ability,
                   String speciality, List<String> summary, int potential, String stage, String preference,
                   List<StatBook.Detail> details) implements PageModel.Part {
    }

    static Profile profile(StatBook book, LeaguePlayer league, int ability) {
        Player player = Cricketer.player(league);
        return new Profile(player.name(), Role.of(player).label(), league.age(), league.nationality(),
                league.overseas(), ability, book.speciality(league),
                book.summary(league), league.potential(), stage(league),
                player.preference().none() ? null : player.preference().inWords(), book.details(league));
    }

    /** How many of a player's head-to-heads of each kind a page lists. */
    private static final int RIVALS_SHOWN = 5;

    /**
     * One opponent in a player's head-to-head record.
     */
    record Rival(String name, int times) {
    }

    /**
     * Who has got a player out most, and whom they've got out most, in the matches of the user's sides.
     */
    record Rivals(List<Rival> outTo, List<Rival> victims) implements PageModel.Part {
    }

    static Rivals rivals(Career career, int id) {
        Map<Integer, String> names = Records.names(career);
        return new Rivals(rivals(career.extension(Matchups.EXTENSION).bowlersOf(id), names),
                rivals(career.extension(Matchups.EXTENSION).victimsOf(id), names));
    }

    private static List<Rival> rivals(Map<Integer, Dismissals> dismissals, Map<Integer, String> names) {
        return dismissals.entrySet().stream()
                .map(e -> new Rival(names.getOrDefault(e.getKey(), "A former player"), e.getValue().times()))
                .sorted(Comparator.comparingInt(Rival::times).reversed().thenComparing(Rival::name))
                .limit(RIVALS_SHOWN)
                .toList();
    }

    /**
     * The awards a player has won, latest season first.
     */
    record Awards(List<String> awards, boolean anyAwards) implements PageModel.Part {
    }

    static Awards awards(Career career, int id) {
        List<String> awards = career.squads().accolades().getOrDefault(id, List.of()).stream()
                .sorted(Comparator.comparingInt(Accolade::season).reversed().thenComparing(Accolade::kind)
                        .thenComparing(a -> a.division() == null ? Integer.MAX_VALUE : a.division().rank()))
                .map(a -> a.season() + ": " + a.kind().label() + (a.count() > 1 ? " " + a.count() + " times" : "")
                        + " (" + (a.division() == null ? "Cup" : a.division().label()) + ")")
                .toList();
        return new Awards(awards, !awards.isEmpty());
    }

    /**
     * Where a player stands in their career, so that the user can see decline and retirement coming.
     */
    static String stage(LeaguePlayer player) {
        Ageing ageing = Ageing.of(Cricketer.player(player));
        if (player.age() >= ageing.retiringFrom()) {
            return "In the twilight of their career: they may retire in any winter";
        }
        if (player.age() > ageing.peak()) {
            return "Past their peak, and likely to decline";
        }
        return player.age() >= ageing.peak() - PRIME_YEARS ? "In their prime" : "Still developing";
    }

    /**
     * @return how well the player keeps wicket, if he's a wicketkeeper
     */
    static Integer keeping(Player player) {
        return player.wicketkeeper() ? player.fielding().keeping() : null;
    }

    /**
     * @return the weeks a loan started now could run to, the end of the season last
     */
    static List<WeekChoice> weeks(Career career) {
        List<WeekChoice> weeks = new ArrayList<>();
        for (int week = Math.max(1, career.week()); week <= MarketRules.SEASON_WEEKS; week++) {
            boolean last = week == MarketRules.SEASON_WEEKS;
            weeks.add(new WeekChoice(week, last ? "the end of the season" : "week " + week, last));
        }
        return weeks;
    }
}
