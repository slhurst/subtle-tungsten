package org.merrihurst.subtletungsten.league.board;

import org.junit.jupiter.api.Test;
import org.merrihurst.subtletungsten.league.cricket.CountyPyramid;
import org.merrihurst.subtletungsten.model.league.Division;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JobMarketTest {

    private static final Map<Integer, Division> CLUBS = clubs();

    private static Map<Integer, Division> clubs() {
        Map<Integer, Division> clubs = new LinkedHashMap<>();
        int id = 1;
        for (Division division : CountyPyramid.PYRAMID.divisions()) {
            for (int n = 0; n < 4; n++) {
                clubs.put(id++, division);
            }
        }
        return clubs;
    }

    private static List<SeasonTargets> targets() {
        // The clubs the tests make struggle are asked for a title, so that their boards lose patience in a season
        return CLUBS.keySet().stream().map(id -> new SeasonTargets(id,
                id == 1 || id == 5 || id == 24 ? 1 : (id - 1) % 4 + 1, 5, 1_000_000)).toList();
    }

    /** Every club in the position its id gives it, except the bottom one for the one named. */
    private static List<ClubProgress> progress(int struggling) {
        return CLUBS.keySet().stream().map(id -> id == struggling
                ? new ClubProgress(id, 4, 4, 10, -1000, 2_000_000, 0.5)
                : new ClubProgress(id, (id - 1) % 4 + 1, 4, 10, 1000, 500_000, 1)).toList();
    }

    private static ManagementState careerAt(int clubId) {
        return JobMarket.withTargets(JobMarket.startAt(2000, "Sam", clubId, CLUBS, new Random(1)), targets());
    }

    @Test
    void aCareerStartsAtAChosenClubOrAsAnUnknownInTheNationalLeague() {
        ManagementState chosen = careerAt(1);
        assertEquals(1, chosen.userAppointment().orElseThrow().clubId());
        assertEquals(Reputation.of(CountyPyramid.ONE), chosen.user().reputation());
        assertEquals(CLUBS.size(), chosen.appointments().size());
        Set<String> names = new HashSet<>();
        chosen.managers().forEach(m -> assertTrue(names.add(m.name()), m.name()));

        ManagementState unknown = JobMarket.startUnknown(2000, "Sam", CLUBS, new Random(1));
        assertEquals(Reputation.UNKNOWN, unknown.user().reputation());
        assertFalse(CLUBS.get(unknown.userAppointment().orElseThrow().clubId()).professional());
    }

    @Test
    void aStrugglingManagerIsSackedAndTheClubAppoints() {
        ManagementState state = careerAt(1);
        int sackedWeek = 0;
        List<JobEvent> events = new ArrayList<>();
        for (int week = 1; week <= 24; week++) {
            JobUpdate update = JobMarket.week(state, week, CLUBS, progress(5), new Random(week), new Random(0));
            state = update.state();
            for (JobEvent event : update.events()) {
                if (event.type() == JobEvent.Type.SACKED && sackedWeek == 0) {
                    sackedWeek = week;
                    assertEquals(5, event.clubId());
                }
                events.add(event);
            }
        }
        assertTrue(sackedWeek > 1);
        assertTrue(events.stream().anyMatch(e -> e.type() == JobEvent.Type.APPOINTED && e.clubId() == 5));
    }

    @Test
    void aSackedUserCanApplyForJobsAndAcceptAnOffer() {
        ManagementState state = careerAt(24);
        for (int week = 1; week <= 20 && state.userAppointment().isPresent(); week++) {
            state = JobMarket.week(state, week, CLUBS, progress(24), new Random(week), new Random(0)).state();
        }
        assertTrue(state.userAppointment().isEmpty());
        assertTrue(state.user().reputation() < Reputation.of(CountyPyramid.NATIONAL_SOUTH));
        int open = state.vacancies().getFirst().clubId();
        ManagementState applying = state;
        // National League clubs take anyone with the least reputation
        JobUpdate applied = JobMarket.apply(applying, open, 20, CLUBS, new Random(1));
        assertEquals(JobEvent.Type.OFFERED, applied.events().getFirst().type());
        assertThrows(IllegalStateException.class,
                () -> JobMarket.apply(applied.state(), open, 20, CLUBS, new Random(1)));
        assertThrows(IllegalStateException.class, () -> JobMarket.accept(applying, open, 20));
        ManagementState hired = JobMarket.accept(applied.state(), open, 20).state();
        assertEquals(open, hired.userAppointment().orElseThrow().clubId());
        assertTrue(hired.offers().isEmpty());
        assertThrows(IllegalStateException.class, () -> JobMarket.apply(hired, open, 20, CLUBS, new Random(1)));
    }

    @Test
    void anUnknownIsTurnedDownByABigClubAndAnOfferLapses() {
        ManagementState state = JobMarket.resign(careerAt(21), 1).state();
        ManagementState jobless = state;
        assertThrows(IllegalStateException.class, () -> JobMarket.resign(jobless, 1));
        for (int week = 2; week <= 20 && state.vacancies().stream().noneMatch(v -> v.clubId() == 1); week++) {
            state = JobMarket.week(state, week, CLUBS, progress(1), new Random(week), new Random(0)).state();
        }
        JobUpdate rejected = JobMarket.apply(state, 1, 20, CLUBS, new Random(1));
        assertEquals(JobEvent.Type.REJECTED, rejected.events().getFirst().type());

        ManagementState left = JobMarket.resign(careerAt(1), 1).state();
        assertEquals(Reputation.of(CountyPyramid.ONE) - 3, left.user().reputation());
        ManagementState offered = new ManagementState(left.season(), left.userManagerId(), left.managers(),
                left.appointments(), left.targets(), left.vacancies(), List.of(new JobOffer(1, 2000, 1)));
        assertEquals(1, JobMarket.week(offered, 2, CLUBS, List.of(), new Random(1), new Random(0)).state().offers()
                .size());
        assertTrue(JobMarket.week(offered, 4, CLUBS, List.of(), new Random(1), new Random(0)).state().offers()
                .isEmpty());
    }

    @Test
    void theUsersJobsAreKeptForTheirCv() {
        ManagementState state = careerAt(1);
        assertEquals(1, state.jobs().size());
        assertTrue(state.jobs().getFirst().open());
        state = JobMarket.resign(state, 4).state();
        UserJob ended = state.jobs().getFirst();
        assertEquals(JobEvent.Type.RESIGNED, ended.ending());
        assertEquals(4, ended.toWeek());
        ManagementState offered = new ManagementState(state.season(), state.userManagerId(), state.managers(),
                state.appointments(), state.targets(), state.vacancies(), List.of(new JobOffer(5, 2000, 4)),
                state.jobs(), state.seasons());
        ManagementState hired = JobMarket.accept(offered, 5, 5).state();
        assertEquals(2, hired.jobs().size());
        assertTrue(hired.jobs().getLast().open());
        assertEquals(5, hired.jobs().getLast().clubId());
        assertEquals(1, hired.withSeason(new UserSeason(2000, 5, CountyPyramid.ONE, 3, 12, 4, false, false, false, false))
                .seasons().size());
    }

    @Test
    void aReputedManagerIsApproached() {
        List<JobEvent> events = new ArrayList<>();
        for (int seed = 0; seed < 30; seed++) {
            ManagementState state = JobMarket.resign(careerAt(1), 1).state();
            Random random = new Random(seed);
            for (int week = 2; week <= 24; week++) {
                JobUpdate update = JobMarket.week(state, week, CLUBS, progress(5), random, new Random(0));
                state = update.state();
                events.addAll(update.events());
            }
        }
        assertTrue(events.stream().anyMatch(e -> e.type() == JobEvent.Type.OFFERED && e.clubId() == 5));
    }

    @Test
    void theSeasonsEndSettlesReputationsAndJobs() {
        ManagementState state = careerAt(1);
        Random random = new Random(1);
        Set<JobEvent.Type> seen = new HashSet<>();
        for (int season = 0; season < 20; season++) {
            List<SeasonOutcome> outcomes = CLUBS.keySet().stream().map(id -> {
                int position = id == 1 ? 1 : id == 5 ? 4 : (id - 1) % 4 + 1;
                return new SeasonOutcome(id, position, 4, position == 1, false, id == 5, false, 5);
            }).toList();
            JobUpdate end = JobMarket.endSeason(state, outcomes, CLUBS, random);
            state = JobMarket.withTargets(end.state(), targets());
            end.events().forEach(e -> seen.add(e.type()));
            for (int week = 0; week <= 4; week++) {
                state = JobMarket.week(state, week, CLUBS, List.of(), random, new Random(0)).state();
            }
            assertEquals(CLUBS.size(), state.appointments().size() + state.vacancies().size());
        }
        assertEquals(2020, state.season());
        assertEquals(100, state.user().reputation());
        assertTrue(seen.contains(JobEvent.Type.SACKED));
        assertTrue(seen.contains(JobEvent.Type.RETIRED));
        assertTrue(state.managers().size() < 100);
    }

    @Test
    void aCupRunMovesTheBoard() {
        ManagementState state = careerAt(1);
        assertEquals(Board.START_CONFIDENCE + 15,
                JobMarket.cupRun(state, 1, 9, true).appointment(1).orElseThrow().confidence());
        assertEquals(state, JobMarket.cupRun(state, 999, 9, true));
    }

    @Test
    void theStateSurvivesJson() {
        ManagementState state = JobMarket.resign(careerAt(1), 3).state();
        JsonMapper mapper = JsonMapper.builder().build();
        assertEquals(state, mapper.readValue(mapper.writeValueAsString(state), ManagementState.class));
    }

    private static List<ClubProgress> allLast(int played) {
        return CLUBS.keySet().stream().map(id -> new ClubProgress(id, 4, 4, played, -1000, 500_000, 0.2)).toList();
    }

    @Test
    void aManagerHiredMidSeasonGetsAGracePeriodOfTheirOwn() {
        ManagementState state = careerAt(1);
        // The club's 20 matches are well past the grace period, but this manager has only just come in
        List<Appointment> settled = state.appointments().stream()
                .map(a -> new Appointment(a.clubId(), a.managerId(), 21, Board.GRACE_MATCHES, 20)).toList();
        ManagementState low = new ManagementState(state.season(), state.userManagerId(), state.managers(), settled,
                state.targets(), state.vacancies(), state.offers());
        ManagementState sacked = JobMarket.week(low, 21, CLUBS, allLast(21), new Random(1), new Random(0)).state();
        assertFalse(sacked.vacancies().isEmpty());
        int club = sacked.vacancies().getFirst().clubId();
        // Whoever the club appoints took charge when it had played 24
        ManagementState filled = JobMarket.week(sacked, 24, CLUBS, allLast(24), new Random(2), new Random(0)).state();
        Appointment hired = filled.appointment(club).orElseThrow();
        assertEquals(24, hired.seen());
        assertEquals(0, hired.matches());
        for (int played = 25; played < 24 + Board.GRACE_MATCHES; played++) {
            Appointment held = JobMarket.week(withAppointment(filled, club, new Appointment(club, hired.managerId(), 5,
                    played - 25, played - 1)), 30, CLUBS, allLast(played), new Random(3),
                    new Random(0)).state()
                    .appointment(club).orElse(null);
            assertEquals(played - 24, held == null ? -1 : held.matches(), "played " + played);
        }
        // Once they've had their matches, results count
        ManagementState tried = withAppointment(filled, club, new Appointment(club, hired.managerId(), 5,
                Board.GRACE_MATCHES - 1, 31));
        assertTrue(JobMarket.week(tried, 32, CLUBS, allLast(32), new Random(4), new Random(0)).state()
                .appointment(club).isEmpty());
    }

    private static ManagementState withAppointment(ManagementState state, int club, Appointment appointment) {
        List<Appointment> all = state.appointments().stream().map(a -> a.clubId() == club ? appointment : a).toList();
        return new ManagementState(state.season(), state.userManagerId(), state.managers(), all, state.targets(),
                state.vacancies(), state.offers());
    }

    @Test
    void anAcceptedJobCountsMatchesFromTheWeekItWasTaken() {
        ManagementState state = JobMarket.resign(careerAt(1), 3).state();
        state = new ManagementState(state.season(), state.userManagerId(), state.managers(), state.appointments(),
                state.targets(), state.vacancies(), List.of(new JobOffer(2, 2000, 3)));
        Appointment taken = JobMarket.accept(state, 2, 4, 11).state().userAppointment().orElseThrow();
        assertEquals(11, taken.seen());
        assertEquals(0, taken.matches());
        assertFalse(taken.settled());
    }

    @Test
    void sackingsAreSpreadAcrossTheWeeksNotBunched() {
        ManagementState state = careerAt(1);
        state = new ManagementState(state.season(), state.userManagerId(), state.managers(),
                state.appointments().stream().map(a -> new Appointment(a.clubId(), a.managerId(), 40,
                        Board.GRACE_MATCHES, 0)).toList(), state.targets(), state.vacancies(), state.offers());
        Map<Integer, Integer> perWeek = new LinkedHashMap<>();
        for (int week = 1; week <= 24; week++) {
            // Nobody is replaced during the run, so only the first sacking of each club counts
            JobUpdate update = JobMarket.week(state, week, CLUBS, allLast(week), new Random(week), new Random(0));
            state = update.state();
            for (JobEvent event : update.events()) {
                if (event.type() == JobEvent.Type.SACKED) {
                    perWeek.merge(week, 1, Integer::sum);
                }
            }
        }
        int total = perWeek.values().stream().mapToInt(Integer::intValue).sum();
        assertTrue(total >= 8, "sacked " + perWeek);
        assertTrue(perWeek.size() >= 3, "sacked " + perWeek);
        assertTrue(perWeek.values().stream().mapToInt(Integer::intValue).max().orElse(0) * 2 <= total,
                "sacked " + perWeek);
    }

    /**
     * The County Championship's club 2 without a manager since week 0, and club 6's in Division One thought of as given.
     */
    private static ManagementState vacancyAndStar(int user, int reputation, int confidence, int matches) {
        ManagementState state = careerAt(user);
        int star = state.appointment(6).orElseThrow().managerId();
        List<Manager> managers = state.managers().stream()
                .map(m -> m.id() == star ? new Manager(m.id(), m.name(), reputation) : m).toList();
        List<Appointment> appointments = state.appointments().stream().filter(a -> a.clubId() != 2)
                .map(a -> a.clubId() == 6 ? new Appointment(6, star, confidence, matches, 10) : a).toList();
        return new ManagementState(state.season(), state.userManagerId(), managers, appointments, state.targets(),
                List.of(new Vacancy(2, 2000, 0, false)), List.of());
    }

    private static List<ClubProgress> wealthy(long balance) {
        return CLUBS.keySet().stream()
                .map(id -> new ClubProgress(id, (id - 1) % 4 + 1, 4, 10, balance, 500_000, 1)).toList();
    }

    private static List<JobUpdate> fillings(ManagementState state, long balance) {
        List<JobUpdate> updates = new ArrayList<>();
        for (int seed = 0; seed < 20; seed++) {
            updates.add(JobMarket.week(state, 3, CLUBS, wealthy(balance), new Random(1),
                    new java.util.SplittableRandom(seed)));
        }
        return updates;
    }

    private static boolean headhunted(JobUpdate update) {
        return update.events().stream().anyMatch(e -> e.type() == JobEvent.Type.HEADHUNTED);
    }

    @Test
    void aSuccessfulManagerBelowIsHeadhuntedAndTheirOldClubCompensated() {
        ManagementState state = vacancyAndStar(1, 90, 80, Board.GRACE_MATCHES);
        int star = state.appointment(6).orElseThrow().managerId();
        List<JobUpdate> updates = fillings(state, 1_000_000);
        // Approached every time, and goes about half the time
        long went = updates.stream().filter(JobMarketTest::headhunted).count();
        assertTrue(went >= 4 && went <= 16, "went " + went);
        JobUpdate taken = updates.stream().filter(JobMarketTest::headhunted).findFirst().orElseThrow();
        assertEquals(new JobEvent(JobEvent.Type.HEADHUNTED, 2, star, 6, JobMarket.compensation(CountyPyramid.TWO)),
                taken.events().stream().filter(e -> e.type() == JobEvent.Type.HEADHUNTED).findFirst().orElseThrow());
        assertEquals(star, taken.state().appointment(2).orElseThrow().managerId());
        assertEquals(0, taken.state().appointment(2).orElseThrow().matches());
        assertTrue(taken.state().appointment(6).isEmpty());
        assertTrue(taken.state().vacancies().stream().anyMatch(v -> v.clubId() == 6 && v.week() == 3));
        assertTrue(taken.events().stream().noneMatch(e -> e.type() == JobEvent.Type.APPOINTED));
        // Turned down, the club appoints as it always did
        JobUpdate declined = updates.stream().filter(u -> !headhunted(u)).findFirst().orElseThrow();
        assertEquals(star, declined.state().appointment(6).orElseThrow().managerId());
        assertTrue(declined.state().appointment(2).isPresent());
    }

    @Test
    void theJobAHeadhuntedManagerLeavesMayBeOfferedToTheUser() {
        // Out of work and well enough thought of for Division One
        ManagementState state = JobMarket.resign(vacancyAndStar(1, 90, 80, Board.GRACE_MATCHES), 0).state();
        assertTrue(fillings(state, 1_000_000).stream().filter(JobMarketTest::headhunted)
                .anyMatch(u -> u.state().offers().stream().anyMatch(o -> o.clubId() == 6)));
    }

    @Test
    void onlyASettledAndSuccessfulComputerManagerWellAboveTheJobIsApproached() {
        int settled = Board.GRACE_MATCHES;
        // A club that can't pay the compensation, a manager just in post, an uneasy board, an ordinary reputation
        assertTrue(fillings(vacancyAndStar(1, 90, 80, settled), 50_000).stream().noneMatch(JobMarketTest::headhunted));
        assertTrue(fillings(vacancyAndStar(1, 90, 80, 2), 1_000_000).stream().noneMatch(JobMarketTest::headhunted));
        assertTrue(fillings(vacancyAndStar(1, 90, 60, settled), 1_000_000).stream()
                .noneMatch(JobMarketTest::headhunted));
        assertTrue(fillings(vacancyAndStar(1, 62, 80, settled), 1_000_000).stream()
                .noneMatch(JobMarketTest::headhunted));
        // Nor a manager in the same division, nor the user, who gets offers instead
        ManagementState user = vacancyAndStar(6, 90, 80, settled);
        assertTrue(fillings(user, 1_000_000).stream().noneMatch(JobMarketTest::headhunted));
        ManagementState level = vacancyAndStar(1, 90, 80, settled);
        int third = level.appointment(3).orElseThrow().managerId();
        ManagementState sameDivision = new ManagementState(level.season(), level.userManagerId(),
                level.managers().stream().map(m -> m.id() == third ? new Manager(third, m.name(), 99) : m).toList(),
                level.appointments(), level.targets(), level.vacancies(), level.offers());
        assertTrue(fillings(sameDivision, 1_000_000).stream().flatMap(u -> u.events().stream())
                .noneMatch(e -> e.type() == JobEvent.Type.HEADHUNTED && e.managerId() == third));
    }

    @Test
    void savesFromBeforeMatchesWereCountedReadAsSettledManagers() {
        Appointment old = JsonMapper.builder()
                .disable(tools.jackson.databind.DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES).build().readValue("{\"clubId\":3,\"managerId\":9,\"confidence\":55}",
                Appointment.class);
        assertTrue(old.settled());
        assertEquals(55, old.confidence());
    }
}
