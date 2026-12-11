package org.merrihurst.subtletungsten.league.board;

import org.junit.jupiter.api.Test;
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
        for (Division division : Division.values()) {
            for (int n = 0; n < 4; n++) {
                clubs.put(id++, division);
            }
        }
        return clubs;
    }

    private static List<SeasonTargets> targets() {
        return CLUBS.keySet().stream().map(id -> new SeasonTargets(id, (id - 1) % 4 + 1, 5, 1_000_000)).toList();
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
        assertEquals(Reputation.of(Division.ONE), chosen.user().reputation());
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
            JobUpdate update = JobMarket.week(state, week, CLUBS, progress(5), new Random(week));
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
            state = JobMarket.week(state, week, CLUBS, progress(24), new Random(week)).state();
        }
        assertTrue(state.userAppointment().isEmpty());
        assertTrue(state.user().reputation() < Reputation.of(Division.NATIONAL_SOUTH));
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
            state = JobMarket.week(state, week, CLUBS, progress(1), new Random(week)).state();
        }
        JobUpdate rejected = JobMarket.apply(state, 1, 20, CLUBS, new Random(1));
        assertEquals(JobEvent.Type.REJECTED, rejected.events().getFirst().type());

        ManagementState left = JobMarket.resign(careerAt(1), 1).state();
        assertEquals(Reputation.of(Division.ONE) - 3, left.user().reputation());
        ManagementState offered = new ManagementState(left.season(), left.userManagerId(), left.managers(),
                left.appointments(), left.targets(), left.vacancies(), List.of(new JobOffer(1, 2000, 1)));
        assertEquals(1, JobMarket.week(offered, 2, CLUBS, List.of(), new Random(1)).state().offers().size());
        assertTrue(JobMarket.week(offered, 4, CLUBS, List.of(), new Random(1)).state().offers().isEmpty());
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
        assertEquals(1, hired.withSeason(new UserSeason(2000, 5, Division.ONE, 3, 12, 4, false, false, false, false))
                .seasons().size());
    }

    @Test
    void aReputedManagerIsApproached() {
        List<JobEvent> events = new ArrayList<>();
        for (int seed = 0; seed < 30; seed++) {
            ManagementState state = JobMarket.resign(careerAt(1), 1).state();
            Random random = new Random(seed);
            for (int week = 2; week <= 12; week++) {
                JobUpdate update = JobMarket.week(state, week, CLUBS, progress(5), random);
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
                state = JobMarket.week(state, week, CLUBS, List.of(), random).state();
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
}
