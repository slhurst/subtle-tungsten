package org.merrihurst.subtletungsten.league.cricket;

import org.merrihurst.career.Clubs;
import org.merrihurst.career.Worlds;
import org.merrihurst.career.SeasonEnds;
import org.merrihurst.career.Career;
import org.merrihurst.career.Desk;
import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.CueKind;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Look;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Floodlights;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.Light;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.MomentStand;
import org.merrihurst.subtletungsten.api.dto.toclient.MomentScript.StandState;
import org.merrihurst.subtletungsten.engine.moment.SeasonScene;
import org.merrihurst.career.board.Appointment;
import org.merrihurst.career.board.ManagementState;
import org.merrihurst.career.board.UserSeason;
import org.merrihurst.career.SeasonEnds.Did;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.model.ground.CricketGround;
import org.merrihurst.career.model.Club;
import org.merrihurst.career.model.Contract;
import org.merrihurst.career.squad.Selection;
import org.merrihurst.career.model.Division;
import org.merrihurst.career.model.Ground;
import org.merrihurst.career.model.Stand;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeasonMomentsTest {

    /** Kent's manager in the pre-season after their first season, which {@link Worlds#QUICK} played. */
    private final Career rolled = Worlds.afterFirstSeason();
    private final int club = rolled.userClub().orElseThrow();
    private final int season = rolled.season() - 1;
    private final UserSeason played = rolled.management().seasons().getLast();
    private final Division division = played.division();

    /** The career with the user's last season changed to one in which the club did those things. */
    private Career having(Did... did) {
        return SeasonEnds.having(rolled, did);
    }

    private static List<SeasonScene.Kind> kinds(Career career) {
        return SeasonMoments.current(career).stream().map(SeasonMoment::kind).toList();
    }

    @Test
    void theSeasonJustPlayedIsOnTheManagersCv() {
        assertEquals(0, rolled.week());
        assertEquals(season, played.season());
        assertEquals(club, played.clubId());
    }

    @Test
    void aTitleIsCelebrated() {
        Career champions = having(Did.CHAMPIONS);

        assertEquals(List.of(new SeasonMoment(SeasonScene.Kind.LEAGUE, season, club, division, null)),
                SeasonMoments.current(champions));
        assertEquals("Champions of " + division.inSentence() + ", " + season,
                SeasonMoments.current(champions).getFirst().title());
    }

    @Test
    void aTitleThatBringsPromotionIsOneMomentThatSaysBoth() {
        assertEquals(List.of(new SeasonMoment(SeasonScene.Kind.LEAGUE, season, club, division, CountyPyramid.ONE)),
                SeasonMoments.current(having(Did.CHAMPIONS, Did.PROMOTED)));
    }

    @Test
    void promotionWithoutTheTitleIsCelebratedWithoutATrophy() {
        Career up = having(Did.PROMOTED);

        SeasonMoment moment = SeasonMoments.current(up).getFirst();
        assertEquals(List.of(new SeasonMoment(SeasonScene.Kind.PROMOTION, season, club, CountyPyramid.ONE, null)),
                SeasonMoments.current(up));
        assertEquals("Promoted to the County Championship" + ", " + season, moment.title());
        assertEquals(Optional.of(moment), SeasonMoments.current(up, SeasonScene.Kind.PROMOTION));
        assertEquals(Optional.empty(), SeasonMoments.current(up, SeasonScene.Kind.LEAGUE));
    }

    @Test
    void theCupIsCelebratedAfterTheLeague() {
        Career cup = having(Did.CUP);

        assertEquals(List.of(new SeasonMoment(SeasonScene.Kind.CUP, season, club, null, null)),
                SeasonMoments.current(cup));
        assertEquals("Challenge Cup winners, " + season, SeasonMoments.current(cup).getFirst().title());
        assertEquals(List.of(SeasonScene.Kind.LEAGUE, SeasonScene.Kind.CUP), kinds(having(Did.CHAMPIONS, Did.CUP)));
        assertEquals(List.of(SeasonScene.Kind.PROMOTION, SeasonScene.Kind.CUP), kinds(having(Did.PROMOTED, Did.CUP)));
    }

    @Test
    void midTableAndRelegationGetNothing() {
        assertEquals(List.of(), kinds(having()));
        assertEquals(List.of(), kinds(having(Did.RELEGATED)));
    }

    @Test
    void theNewsIsOnlyCurrentInThePreSeasonThatFollows() {
        Career champions = having(Did.CHAMPIONS, Did.CUP);

        assertEquals(2, kinds(champions).size());
        assertEquals(List.of(), kinds(champions.at(champions.season(), 1)));
        assertEquals(List.of(), kinds(champions.at(champions.season() + 1, 0)));
    }

    @Test
    void onlyTheClubTheManagerEndedTheSeasonAtAndStillHasCelebrates() {
        Career champions = having(Did.CHAMPIONS, Did.CUP);
        ManagementState management = champions.management();
        Appointment appointment = management.userAppointment().orElseThrow();
        int other = champions.competition().divisions().keySet().stream().filter(id -> id != club)
                .min(Integer::compare).orElseThrow();
        // The user and the other club's manager change places, or the user is out of work
        List<Appointment> swapped = management.appointments().stream()
                .map(a -> a.clubId() == club ? new Appointment(other, a.managerId(), a.confidence())
                        : a.clubId() == other ? new Appointment(club, a.managerId(), a.confidence()) : a).toList();
        List<Appointment> sacked = management.appointments().stream().filter(a -> !a.equals(appointment)).toList();

        assertEquals(List.of(), kinds(champions.withManagement(appointed(management, swapped))));
        assertEquals(List.of(), kinds(champions.withManagement(appointed(management, sacked))));
    }

    private static ManagementState appointed(ManagementState management, List<Appointment> appointments) {
        return new ManagementState(management.season(), management.userManagerId(), management.managers(),
                appointments, management.targets(), management.vacancies(), management.offers(), management.jobs(),
                management.seasons());
    }

    @Test
    void aCareerJustFoundedDoesntCelebrateWhatThePreHistoryGaveItsClub() {
        Career founded = Worlds.founded();

        assertEquals(0, founded.week());
        assertEquals(founded.season() - 1, founded.competition().honours().getLast().season());
        assertTrue(founded.management().seasons().isEmpty());
        assertEquals(List.of(), kinds(founded));
    }

    @Test
    void aTitleIsCelebratedAtTheClubsOwnGroundFullOfItsOwnSupporters() {
        Career champions = having(Did.CHAMPIONS);
        Clubs names = new Clubs(Worlds.CLUBS, champions);
        Ground home = names.ground(club);
        Club kent = names.club(club);

        MomentScript script = SeasonMoments.script(champions, names, SeasonMoments.current(champions).getFirst());

        assertEquals(CricketGround.of(home).boundaryMetres(), script.ground().boundaryM());
        assertEquals(home.stands().stream().map(Stand::name).toList(),
                script.ground().stands().stream().map(MomentStand::name).toList());
        assertTrue(script.ground().stands().stream()
                .allMatch(stand -> stand.state() != StandState.OPEN || stand.fill() == 1));
        assertEquals(kent.colour(), script.ground().crowd().home());
        assertEquals(1, script.ground().crowd().homeShare());
        assertEquals(kent.colour(), script.cast().batting().shirt());
        assertEquals(kent.trim(), script.cast().batting().cap());
        assertEquals(home.floodlights(), script.ground().floodlights() != Floodlights.NONE);
        assertEquals(script.ground().floodlights() == Floodlights.ON, script.ground().light() == Light.EVENING);
        assertTrue(script.cues().stream().anyMatch(cue -> cue.kind() == CueKind.TROPHY && "LEAGUE".equals(cue.detail())));
    }

    @Test
    void theCupIsCelebratedWhereItsFinalWasPlayedByThoseWhoStayed() {
        Career winners = having(Did.CUP);
        Clubs names = new Clubs(Worlds.CLUBS, winners);
        Ground headquarters = names.ground(0);

        MomentScript script = SeasonMoments.script(winners, names, SeasonMoments.current(winners).getFirst());

        assertEquals(CricketGround.of(headquarters).boundaryMetres(), script.ground().boundaryM());
        assertEquals(headquarters.stands().size(), script.ground().stands().size());
        assertTrue(script.ground().stands().stream().allMatch(stand -> stand.fill() == 0.6));
        assertTrue(script.cues().stream().anyMatch(cue -> cue.kind() == CueKind.TROPHY && "CUP".equals(cue.detail())));
    }

    @Test
    void theSideIsTheOneTheUserLastPickedWithItsCaptainInFront() {
        Career winners = having(Did.CUP);
        List<Integer> xi = winners.market().contracts().stream().filter(contract -> contract.clubId() == club)
                .map(Contract::playerId).limit(11).toList();

        List<Look> asPicked = looks(winners, new Selection(xi, xi, xi.getFirst(), null));
        List<Look> captained = looks(winners, new Selection(xi, xi, xi.getFirst(), xi.get(3)));

        assertEquals(11, asPicked.size());
        assertEquals(asPicked.get(3), captained.getFirst());
        assertEquals(asPicked.subList(0, 3), captained.subList(1, 4));
        assertEquals(asPicked.subList(4, 11), captained.subList(4, 11));
    }

    private static List<Look> looks(Career career, Selection picked) {
        Desk desk = career.squads().desk();
        Career having = career.withSquads(career.squads().withDesk(new Desk(desk.picks(), desk.approaches(),
                desk.filters(), desk.haggles(), null, Map.of("T20", picked), desk.startFrom())));
        MomentScript script = SeasonMoments.script(having, new Clubs(Worlds.CLUBS, having),
                SeasonMoments.current(having).getFirst());
        return List.copyOf(script.cast().looks().values());
    }

    @Test
    void promotionsPictureHasNoTrophy() {
        Career up = having(Did.PROMOTED);

        MomentScript script = SeasonMoments.script(up, new Clubs(Worlds.CLUBS, up),
                SeasonMoments.current(up).getFirst());

        assertTrue(script.cues().stream().noneMatch(cue -> cue.kind() == CueKind.TROPHY));
        assertTrue(script.cues().stream().anyMatch(cue -> cue.kind() == CueKind.CELEBRATE));
    }

    @Test
    void aMomentLooksTheSameEveryTimeAndUnlikeAnotherSeasonsOrKinds() {
        SeasonMoment title = new SeasonMoment(SeasonScene.Kind.LEAGUE, 1987, 18, CountyPyramid.TWO, null);

        assertEquals(title.seed(), new SeasonMoment(SeasonScene.Kind.LEAGUE, 1987, 18, CountyPyramid.TWO, null).seed());
        assertNotEquals(title.seed(), new SeasonMoment(SeasonScene.Kind.LEAGUE, 1988, 18, CountyPyramid.TWO, null).seed());
        assertNotEquals(title.seed(), new SeasonMoment(SeasonScene.Kind.LEAGUE, 1987, 19, CountyPyramid.TWO, null).seed());
        assertNotEquals(title.seed(), new SeasonMoment(SeasonScene.Kind.CUP, 1987, 18, null, null).seed());
        assertThrows(NullPointerException.class, () -> new SeasonMoment(SeasonScene.Kind.PROMOTION, 1987, 18, null,
                null));
        assertThrows(NullPointerException.class, () -> new SeasonMoment(null, 1987, 18, CountyPyramid.TWO, null));
    }
}
