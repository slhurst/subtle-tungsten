package org.merrihurst.career.squad;

import org.junit.jupiter.api.Test;
import org.merrihurst.career.model.LeaguePlayer;
import org.merrihurst.subtletungsten.league.cricket.CricketSport;
import org.merrihurst.subtletungsten.league.cricket.Cricketer;
import org.merrihurst.subtletungsten.model.players.BattingAttributes;
import org.merrihurst.subtletungsten.model.players.BowlingAttributes;
import org.merrihurst.subtletungsten.model.players.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class DressingRoomTest {

    private static DressingRoom.Member member(int id, int age, int ability, long wage) {
        return new DressingRoom.Member(new LeaguePlayer(id, new Cricketer(new Player("Player " + id, new BattingAttributes(50), new BowlingAttributes(50), false)), age, "English", false, 80),
                ability, wage);
    }

    /** Sixteen players, the first the best, all paid alike. */
    private static List<DressingRoom.Member> squad() {
        return IntStream.rangeClosed(1, 16).mapToObj(id -> member(id, 27, 80 - id, 50_000)).toList();
    }

    private static final Set<Integer> FIRST_ELEVEN = IntStream.rangeClosed(2, 12).boxed().collect(Collectors.toSet());

    private static DressingRoom matches(DressingRoom room, int count) {
        for (int i = 0; i < count; i++) {
            room = room.afterFixture(squad(), FIRST_ELEVEN, Set.of(), null, CricketSport.SQUADS).afterWeek(squad(), 1);
        }
        return room;
    }

    @Test
    void aContentSquadPlaysAsItWould() {
        List<Integer> ids = IntStream.rangeClosed(1, 16).boxed().toList();
        ids.forEach(id -> assertEquals(0, DressingRoom.EMPTY.formLift(id, ids)));
        assertEquals("Settled", DressingRoom.EMPTY.describe(1));
    }

    @Test
    void theBestPlayerLeftOutAsksToLeaveInTime() {
        DressingRoom room = matches(DressingRoom.EMPTY, 3);
        assertFalse(room.wantsAway(1));
        room = matches(room, 9);
        assertTrue(room.wantsAway(1));
        assertEquals("Wants to leave", room.describe(1));
        assertEquals(DressingRoom.Grievance.LEFT_OUT, room.mood(1).grievance());
        assertTrue(room.formLift(1, List.of(1)) < 0);
        assertEquals(Set.of(1), room.wantingAway());
    }

    @Test
    void thoseWhoDontExpectToPlayDontMind() {
        DressingRoom room = matches(DressingRoom.EMPTY, 12);
        assertEquals(0, room.mood(16).value());
    }

    @Test
    void theInjuredAndThoseAtWorkDontMindMissingAMatch() {
        DressingRoom room = DressingRoom.EMPTY.afterFixture(squad(), FIRST_ELEVEN, Set.of(1), null, CricketSport.SQUADS);
        assertEquals(0, room.mood(1).value());
    }

    @Test
    void aHappySquadGetsALift() {
        DressingRoom room = matches(DressingRoom.EMPTY, 16);
        List<Integer> squad = IntStream.rangeClosed(2, 12).boxed().toList();
        assertEquals("Happy", room.describe(2));
        assertEquals(DressingRoom.HAPPY_LIFT, room.formLift(2, squad));
    }

    @Test
    void onlyAWageWellBelowTeamMatesOfTheSameAbilityIsResented() {
        List<DressingRoom.Member> squad = new ArrayList<>();
        squad.add(member(1, 27, 70, 30_000));
        squad.add(member(2, 27, 70, 40_000));
        for (int id = 3; id <= 6; id++) {
            squad.add(member(id, 27, 71, 50_000));
        }
        squad.add(member(7, 19, 70, 5_000));
        assertTrue(DressingRoom.underpaid(squad.get(0), squad));
        assertFalse(DressingRoom.underpaid(squad.get(1), squad));
        assertFalse(DressingRoom.underpaid(squad.get(6), squad));
        DressingRoom room = DressingRoom.EMPTY;
        for (int week = 0; week < 20; week++) {
            room = room.afterWeek(squad, 1);
        }
        assertTrue(room.wantsAway(1));
        assertEquals(DressingRoom.Grievance.UNDERPAID, room.mood(1).grievance());
    }

    /** Player 1 on 30,000 beside four peers on 50,000, so paid under 70% of their middle wage. */
    private static List<DressingRoom.Member> underpaidSquad(long peersWage) {
        List<DressingRoom.Member> squad = new ArrayList<>();
        squad.add(member(1, 27, 70, 30_000));
        for (int id = 3; id <= 6; id++) {
            squad.add(member(id, 27, 71, peersWage));
        }
        return squad;
    }

    private static DressingRoom weeks(DressingRoom room, List<DressingRoom.Member> squad, int season, int count) {
        for (int week = 0; week < count; week++) {
            room = room.afterWeek(squad, season);
        }
        return room;
    }

    @Test
    void aPlayerWhoHasJustSignedDoesntResentTheWageForThatSeason() {
        List<DressingRoom.Member> squad = underpaidSquad(50_000);
        DressingRoom signed = DressingRoom.EMPTY.signed(squad.getFirst(), squad, 1);
        DressingRoom season = weeks(signed, squad, 1, 20);
        assertEquals(0, season.mood(1).value());
        assertTrue(season.signings().containsKey(1), "the grace lasts the season");
        DressingRoom next = weeks(season.afterWinter(), squad, 2, 1);
        assertFalse(next.signings().containsKey(1), "and is forgotten once it's over");
        assertEquals(DressingRoom.Grievance.UNDERPAID, next.mood(1).grievance());
    }

    @Test
    void aSigningAtTheSeasonsEndCoversTheNextSeason() {
        List<DressingRoom.Member> squad = underpaidSquad(50_000);
        DressingRoom room = weeks(DressingRoom.EMPTY.signed(squad.getFirst(), squad, 2), squad, 1, 2).afterWinter();
        assertEquals(0, weeks(room, squad, 2, 20).mood(1).value());
    }

    @Test
    void peersPaidMuchMoreAfterASigningEndTheGrace() {
        List<DressingRoom.Member> squad = underpaidSquad(50_000);
        DressingRoom signed = DressingRoom.EMPTY.signed(squad.getFirst(), squad, 1);
        assertEquals(0, weeks(signed, underpaidSquad(60_000), 1, 5).mood(1).value(), "a little more is borne");
        DressingRoom room = weeks(signed, underpaidSquad(70_000), 1, 5);
        assertEquals(DressingRoom.Grievance.UNDERPAID, room.mood(1).grievance(), "much more isn't");
    }

    @Test
    void aPlayerSignedWithFewPeersStillMindsWhenTheyArrive() {
        // With nobody to compare with, they bear a middle wage a quarter above the one they'd have begun to resent
        List<DressingRoom.Member> alone = List.of(member(1, 27, 70, 35_000));
        DressingRoom signed = DressingRoom.EMPTY.signed(alone.getFirst(), alone, 1);
        assertEquals(62_500, signed.signings().get(1).tolerates(), 1e-6);
        assertEquals(0, weeks(signed, underpaidSquad(60_000).stream()
                .map(m -> m.id() == 1 ? alone.getFirst() : m).toList(), 1, 5).mood(1).value());
        assertTrue(weeks(signed, underpaidSquad(70_000), 1, 5).mood(1).value() < 0);
    }

    @Test
    void aLeaversSigningIsForgotten() {
        List<DressingRoom.Member> squad = underpaidSquad(50_000);
        DressingRoom signed = DressingRoom.EMPTY.signed(squad.getFirst(), squad, 1);
        assertEquals(Map.of(), signed.afterWeek(squad.subList(1, squad.size()), 1).signings());
        assertEquals(signed.signings(), signed.afterFixture(squad, Set.of(1), Set.of(), 1, CricketSport.SQUADS)
                .appointed(3, Set.of(1, 3)).signings(), "nothing else touches them");
    }

    @Test
    void onlyNamingSomeoneElseTakesTheCaptaincyAway() {
        DressingRoom room = DressingRoom.EMPTY.afterFixture(squad(), FIRST_ELEVEN, Set.of(), 2, CricketSport.SQUADS);
        double before = room.mood(2).value();
        DressingRoom left = room.afterFixture(squad(), FIRST_ELEVEN, Set.of(), null, CricketSport.SQUADS);
        assertTrue(left.mood(2).value() > before);
        assertEquals(2, left.captain());
        DressingRoom taken = left.afterFixture(squad(), FIRST_ELEVEN, Set.of(), 3, CricketSport.SQUADS);
        assertEquals(DressingRoom.Grievance.CAPTAINCY, taken.mood(2).grievance());
        assertEquals("Unhappy", taken.describe(2));
    }

    @Test
    void appointingAnotherClubCaptainTakesItAwayAtOnce() {
        Set<Integer> ids = squad().stream().map(DressingRoom.Member::id).collect(Collectors.toSet());
        DressingRoom first = DressingRoom.EMPTY.appointed(2, ids);
        assertEquals(DressingRoom.EMPTY.moods(), first.moods(), "nobody led before");
        assertEquals(2, first.captain());
        assertEquals(first, first.appointed(2, ids), "the same captain again");
        DressingRoom replaced = first.appointed(3, ids);
        assertEquals(DressingRoom.Grievance.CAPTAINCY, replaced.mood(2).grievance());
        assertEquals("Unhappy", replaced.describe(2));
        assertEquals(3, replaced.captain());
        DressingRoom ended = replaced.appointed(null, ids);
        assertEquals(DressingRoom.Grievance.CAPTAINCY, ended.mood(3).grievance(), "ending it takes it away too");
        assertNull(ended.captain());
    }

    @Test
    void aClubCaptainWhoHasLeftMindsNothing() {
        DressingRoom room = DressingRoom.EMPTY.appointed(2, Set.of(2, 3)).appointed(3, Set.of(3));
        assertEquals(0, room.mood(2).value());
    }

    @Test
    void appointingAClubCaptainTakesItFromTheOneLastNamedForAFixture() {
        DressingRoom named = DressingRoom.EMPTY.afterFixture(squad(), FIRST_ELEVEN, Set.of(), 4, CricketSport.SQUADS);
        DressingRoom appointed = named.appointed(5, Set.of(4, 5));
        assertEquals(DressingRoom.Grievance.CAPTAINCY, appointed.mood(4).grievance());
    }

    @Test
    void theWinterAndALeaversDepartureSettleThings() {
        DressingRoom room = new DressingRoom(Map.of(1, new DressingRoom.Mood(-0.8, true,
                DressingRoom.Grievance.LEFT_OUT)), null);
        DressingRoom wintered = room.afterWinter();
        assertEquals(-0.4, wintered.mood(1).value(), 1e-9);
        assertTrue(wintered.wantsAway(1));
        assertFalse(wintered.afterWinter().wantsAway(1));
        assertEquals(Map.of(), room.afterWeek(List.of(), 1).moods());
    }

    @Test
    void aPlayerAsksToLeaveAtOneMoodAndStaysOnlyAtABetterOne() {
        assertTrue(decided(DressingRoom.ASKS_TO_LEAVE, false));
        assertFalse(decided(DressingRoom.ASKS_TO_LEAVE + 0.01, false));
        assertTrue(decided(DressingRoom.STAYS_AGAIN - 0.01, true));
        assertFalse(decided(DressingRoom.STAYS_AGAIN, true));
    }

    private static boolean decided(double value, boolean wantsAway) {
        return new DressingRoom.Mood(value, wantsAway, null).decided().wantsAway();
    }
}
