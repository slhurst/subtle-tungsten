package org.merrihurst.subtletungsten.league.career;

import org.merrihurst.subtletungsten.league.market.MarketBook;
import org.merrihurst.subtletungsten.league.market.PlayerValuation;
import org.merrihurst.subtletungsten.league.squad.Candidate;
import org.merrihurst.subtletungsten.league.squad.DressingRoom;
import org.merrihurst.subtletungsten.league.squad.PlayerCondition;
import org.merrihurst.subtletungsten.league.squad.SeasonDays;
import org.merrihurst.subtletungsten.league.squad.Selection;
import org.merrihurst.subtletungsten.model.league.Fixture;
import org.merrihurst.subtletungsten.model.league.FixtureResult;
import org.merrihurst.subtletungsten.model.league.PlayerPerformance;
import org.merrihurst.subtletungsten.repository.ClubRepository;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Carries what happens in a career into the {@link DressingRoom} of the user's side. It reads the career as that side
 * sees it ({@link WomensSeason#forUser}) and changes only the dressing room, drawing nothing.
 */
final class DressingRooms {

    private DressingRooms() {
    }

    /**
     * @param career   the career with the week's injuries and conditions in it
     * @param fixtures the fixtures just played, of which only the user's side's count
     * @param results  their results, by fixture id, with each player's figures
     * @param picks    what the user had picked, by fixture id
     */
    static Career afterFixtures(Career career, ClubRepository repository, List<Fixture> fixtures,
                                Map<Long, FixtureResult> results, Map<Long, Selection> picks) {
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
        MarketBook book = MarketBook.open(Treasury.sync(seen), career.week());
        List<DressingRoom.Member> squad = members(book, me);
        Matchmaking matchmaking = new Matchmaking(seen, new Clubs(repository, seen), book, _ -> null);
        DressingRoom room = career.squads().dressingRoom();
        // While there's a club captain still at the club, a stand-in named for a fixture they miss takes nothing from
        // them: only ending the appointment does (see DressingRoom#appointed)
        Integer clubCaptain = career.squads().desk().clubCaptain();
        boolean appointed = clubCaptain != null && squad.stream().anyMatch(m -> m.id() == clubCaptain);
        for (Fixture fixture : mine.stream().sorted(Comparator.comparingInt(SeasonDays::start)).toList()) {
            int opponent = fixture.homeClubId() == me ? fixture.awayClubId() : fixture.homeClubId();
            Set<Integer> played = results.get(fixture.id()).performances().stream()
                    .filter(p -> p.clubId() == me).map(PlayerPerformance::playerId).collect(Collectors.toSet());
            int day = SeasonDays.start(fixture);
            Set<Integer> available = matchmaking
                    .candidates(me, opponent, fixture, career.squads().conditions()).stream()
                    .filter(c -> c.available() && fit(c, day)).map(c -> c.player().id()).collect(Collectors.toSet());
            Set<Integer> excused = new HashSet<>(squad.stream().map(DressingRoom.Member::id).toList());
            excused.removeAll(available);
            Selection pick = picks.get(fixture.id());
            room = room.afterFixture(squad, played, excused,
                    appointed || pick == null ? null : pick.captainId());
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
        List<DressingRoom.Member> squad = members(MarketBook.open(Treasury.sync(seen), career.week()),
                club.getAsInt());
        DressingRoom before = career.squads().dressingRoom();
        DressingRoom after = before.afterWeek(squad);
        for (DressingRoom.Member member : squad) {
            if (after.wantsAway(member.id()) && !before.wantsAway(member.id())) {
                DressingRoom.Grievance grievance = after.mood(member.id()).grievance();
                news.add(new NewsItem(career.season(), career.week(), member.player().player().name()
                        + " is unsettled and has asked to leave" + (grievance == null ? ""
                        : " (" + grievance.label().toLowerCase(Locale.ROOT) + ")")));
            }
        }
        return career.withSquads(career.squads().withDressingRoom(after));
    }

    private static boolean fit(Candidate candidate, int day) {
        PlayerCondition condition = candidate.condition().restedTo(day);
        return condition.fitOn(day);
    }

    /**
     * @return everyone under contract to the club, those lent out included, as they're still its players
     */
    private static List<DressingRoom.Member> members(MarketBook book, int clubId) {
        return book.state().contracts().stream().filter(c -> c.clubId() == clubId)
                .map(c -> new DressingRoom.Member(book.player(c.playerId()),
                        PlayerValuation.ability(book.player(c.playerId()).player()), c.annualWage()))
                .toList();
    }
}
