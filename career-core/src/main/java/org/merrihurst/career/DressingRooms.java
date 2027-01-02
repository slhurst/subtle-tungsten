package org.merrihurst.career;

import org.merrihurst.career.event.EventPlayer;
import org.merrihurst.career.market.Deal;
import org.merrihurst.career.market.DealType;
import org.merrihurst.career.market.MarketBook;
import org.merrihurst.career.market.MarketRules;
import org.merrihurst.career.market.PlayerValuation;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.model.Fixture;
import org.merrihurst.career.model.FixtureResult;
import org.merrihurst.career.model.PlayerPerformance;
import org.merrihurst.career.squad.DressingRoom;
import org.merrihurst.career.squad.PlayerCondition;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.career.world.ClubDirectory;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Carries what happens in a career into the {@link DressingRoom} of the user's side. It reads the career as that side
 * sees it ({@link WomensSeason#forUser}) and changes only the dressing room, drawing nothing.
 */
public final class DressingRooms {

    /** The deals by which a player agrees to a wage at a club: a youth contract isn't one, as the young don't compare. */
    private static final Set<DealType> SIGNINGS = EnumSet.of(DealType.TRANSFER, DealType.FREE_SIGNING,
            DealType.RENEWAL);

    private DressingRooms() {
    }

    /**
     * @param career   the career with the week's injuries and conditions in it
     * @param fixtures the fixtures just played, of which only the user's side's count
     * @param results  their results, by fixture id, with each player's figures
     * @param picks    what the user had picked, by fixture id
     * @param own      what the user decided about the fixtures, which says who could have been picked for each
     */
    static Career afterFixtures(Career career, ClubDirectory repository, EventPlayer events, List<Fixture> fixtures,
                                Map<Long, FixtureResult> results, Map<Long, Selection> picks,
                                List<OwnFixture> own) {
        OptionalInt club = career.userClub();
        if (club.isEmpty()) {
            return career;
        }
        int me = club.getAsInt();
        List<Fixture> mine = fixtures.stream().filter(f -> f.involves(me) && results.containsKey(f.id())).toList();
        if (mine.isEmpty()) {
            return career;
        }
        Career seen = WomensSeason.forUser(career);
        MarketBook book = MarketBook.open(Treasury.sync(seen), career.sport().squads(), career.week());
        List<DressingRoom.Member> squad = members(book, me);
        EventPlayer.Matchday matchday = events.matchday(seen, new Clubs(repository, seen), book, _ -> null);
        DressingRoom room = career.squads().dressingRoom();
        // While there's a club captain still at the club, a stand-in named for a fixture they miss takes nothing from
        // them: only ending the appointment does (see DressingRoom#appointed). It's worked out once, as the squad is:
        // the week's business is done before its fixtures, so nobody joins or leaves between them
        Integer clubCaptain = career.squads().desk().clubCaptain();
        boolean appointed = clubCaptain != null && squad.stream().anyMatch(m -> m.id() == clubCaptain.intValue());
        for (Fixture fixture : mine.stream().sorted(Comparator.comparingInt(career.sport().structure()::startDay)).toList()) {
            // Nobody was left out of an event that wasn't played, as when a side is conceded to
            if (results.get(fixture.id()).performances().isEmpty()) {
                continue;
            }
            Set<Integer> played = results.get(fixture.id()).performances().stream()
                    .filter(p -> p.clubId() == me).map(PlayerPerformance::playerId).collect(Collectors.toSet());
            int day = career.sport().structure().startDay(fixture);
            Set<Integer> available = matchday
                    .candidates(me, fixture, career.squads().conditions()).stream()
                    .filter(c -> c.available() && fit(c.condition(), day)).map(c -> c.player().id())
                    .collect(Collectors.toCollection(HashSet::new));
            Optional<OwnFixture> decided = own.stream()
                    .filter(o -> o.fixtureId() == fixture.id() && o.ready() != null).findFirst();
            if (decided.isPresent()) {
                // Who was free is drawn player by player over the squad, so a signing, a sale or a renewal since the
                // user picked would have it drawn afresh, and somebody who was at work seem to have been left out
                Set<Integer> then = decided.get().ready();
                if (decided.get().isSimulated()) {
                    // Its side was settled only as it was played, so they must have been free then too
                    available.retainAll(then);
                } else {
                    available = then.stream().filter(id -> fit(career.squads().conditions().get(id), day))
                            .collect(Collectors.toSet());
                }
            }
            Set<Integer> excused = new HashSet<>(squad.stream().map(DressingRoom.Member::id).toList());
            excused.removeAll(available);
            Selection pick = picks.get(fixture.id());
            Integer named = appointed || pick == null ? null : pick.captainId();
            room = room.afterFixture(squad, played, excused, named, career.sport().squads());
        }
        return career.withSquads(career.squads().withDressingRoom(room));
    }

    /**
     * The week's turn in the user's dressing room, telling them of anyone who has asked to leave.
     */
    static Career afterWeek(Career career, List<NewsItem> news) {
        OptionalInt club = career.userClub();
        if (club.isEmpty()) {
            return career;
        }
        Career seen = WomensSeason.forUser(career);
        List<DressingRoom.Member> squad = members(
                MarketBook.open(Treasury.sync(seen), career.sport().squads(), career.week()),
                club.getAsInt());
        DressingRoom before = career.squads().dressingRoom();
        DressingRoom after = before.afterWeek(squad, career.season());
        for (DressingRoom.Member member : squad) {
            if (after.wantsAway(member.id()) && !before.wantsAway(member.id())) {
                DressingRoom.Grievance grievance = after.mood(member.id()).grievance();
                news.add(new NewsItem(career.season(), career.week(), member.player().name()
                        + " is unsettled and has asked to leave" + (grievance == null ? ""
                        : " (" + grievance.label().toLowerCase(Locale.ROOT) + ")")));
            }
        }
        // One of forgetLeavers' three callers, with ClubService.act and Rollover.begin
        return forgetLeavers(career.withSquads(career.squads().withDressingRoom(after)), seen);
    }

    /**
     * Forgets a captain who has left the user's club, sold, released, retired or gone when their contract ran out: the
     * club captaincy ends with them, and so does being the one the user last named. Otherwise a player who came back
     * would be club captain again without anyone appointing them, and would mind losing a captaincy they'd already
     * given up by leaving. It changes nothing while the captain is still at the club, lent out included.
     * <p>
     * It runs wherever players leave the user's club: after the user's own business ({@code ClubService.act}), after
     * each week, whose business is done before its fixtures ({@link #afterWeek}), and at the start of a season, after
     * the winter and the pre-season window ({@code Rollover.begin}). A new way for players to leave needs it too.
     *
     * @param career the whole career
     * @param seen   the career as the user's side sees it ({@link WomensSeason#forUser}), whose contracts say who's at
     *               the club
     */
    public static Career forgetLeavers(Career career, Career seen) {
        OptionalInt club = career.userClub();
        Desk desk = career.squads().desk();
        DressingRoom room = career.squads().dressingRoom();
        if (club.isEmpty() || desk.clubCaptain() == null && room.captain() == null) {
            return career;
        }
        Set<Integer> members = seen.market().contracts().stream().filter(c -> c.clubId() == club.getAsInt())
                .map(Contract::playerId).collect(Collectors.toSet());
        boolean clubCaptainLeft = desk.clubCaptain() != null && !members.contains(desk.clubCaptain());
        boolean captainLeft = room.captain() != null && !members.contains(room.captain());
        if (!clubCaptainLeft && !captainLeft) {
            return career;
        }
        return career.withSquads(career.squads()
                .withDesk(clubCaptainLeft ? desk.withClubCaptain(null) : desk)
                .withDressingRoom(captainLeft ? new DressingRoom(room.moods(), null, room.signings()) : room));
    }

    /**
     * Remembers the terms the user's players have just agreed to, joining the club or renewing, so that they don't
     * resent a wage they've only now accepted (see {@link DressingRoom#signed}).
     *
     * @param career the career as the user's side sees it, before the deals
     * @param book   the market with the deals done
     * @param deals  the deals just done, of which only signings to the user's club count
     */
    static Career signed(Career career, MarketBook book, List<Deal> deals) {
        OptionalInt club = career.userClub();
        if (club.isEmpty()) {
            return career;
        }
        int me = club.getAsInt();
        List<Deal> signings = deals.stream().filter(d -> d.toClubId() == me && SIGNINGS.contains(d.type())).toList();
        if (signings.isEmpty()) {
            return career;
        }
        List<DressingRoom.Member> squad = members(book, me);
        // At the season's end new terms are for the next season, as MarketBook#extend has them start
        int season = career.week() >= MarketRules.SEASON_WEEKS ? career.season() + 1 : career.season();
        DressingRoom room = career.squads().dressingRoom();
        for (Deal deal : signings) {
            for (DressingRoom.Member member : squad) {
                if (member.id() == deal.playerId()) {
                    room = room.signed(member, squad, season);
                }
            }
        }
        return career.withSquads(career.squads().withDressingRoom(room));
    }

    private static boolean fit(PlayerCondition condition, int day) {
        return condition == null || condition.restedTo(day).fitOn(day);
    }

    /**
     * @return everyone under contract to the club, those lent out included, as they're still its players
     */
    private static List<DressingRoom.Member> members(MarketBook book, int clubId) {
        return book.state().contracts().stream().filter(c -> c.clubId() == clubId)
                .map(c -> new DressingRoom.Member(book.player(c.playerId()),
                        PlayerValuation.ability(book.player(c.playerId())), c.annualWage()))
                .toList();
    }
}
