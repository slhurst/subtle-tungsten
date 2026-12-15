package org.merrihurst.subtletungsten.league.board;

import org.merrihurst.subtletungsten.league.market.MarketRules;
import org.merrihurst.subtletungsten.model.league.Division;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

/**
 * Managers' careers: starting one, boards sacking, jobs falling vacant and being filled (now and then by headhunting a
 * computer manager from a club below), and the user applying, being approached, taking and leaving them. Each
 * operation takes a {@link ManagementState} and gives a new one.
 *
 * <p>Every call is told which division each club is in, since that's what makes a job worth having.
 */
public final class JobMarket {
    /** How long a job stays open before the club appoints, which gives the user time to apply. */
    static final int VACANCY_WEEKS = 3;
    /**
     * How long an offer to the user stands. {@link #week} drops the lapsed ones, so one can still be accepted until the
     * week is next played.
     */
    static final int OFFER_WEEKS = 2;
    /**
     * How far a manager in work elsewhere must stand above both what a vacant job wants and the best manager out of
     * work before the club approaches them, so that it only goes after someone clearly better than it could have for
     * nothing.
     */
    static final int HEADHUNT_MARGIN = 5;
    /**
     * How content a manager's board must be for them to be worth approaching: above where a new manager starts, so
     * they've done well where they are.
     */
    static final int HEADHUNT_CONFIDENCE = Board.START_CONFIDENCE + 5;

    private JobMarket() {
    }

    /**
     * Starts a career at any club, with the reputation of someone who has managed at that level.
     */
    public static ManagementState startAt(int season, String userName, int clubId, Map<Integer, Division> divisions,
                                          RandomGenerator random) {
        Division division = Objects.requireNonNull(divisions.get(clubId), "No such club");
        return start(season, userName, clubId, Reputation.of(division), divisions, random);
    }

    /**
     * Starts a career as an unknown at a National League club.
     */
    public static ManagementState startUnknown(int season, String userName, Map<Integer, Division> divisions,
                                               RandomGenerator random) {
        List<Integer> national = new TreeMap<>(divisions).entrySet().stream()
                .filter(e -> !e.getValue().professional()).map(Map.Entry::getKey).toList();
        return start(season, userName, national.get(random.nextInt(national.size())), Reputation.UNKNOWN, divisions,
                random);
    }

    private static ManagementState start(int season, String userName, int userClub, int reputation,
                                         Map<Integer, Division> divisions, RandomGenerator random) {
        Draft draft = new Draft(season);
        draft.userId = 1;
        draft.managers.put(1, new Manager(1, userName, reputation));
        for (var club : new TreeMap<>(divisions).entrySet()) {
            Manager manager = club.getKey() == userClub ? draft.user()
                    : draft.hire(Reputation.of(club.getValue()) + random.nextInt(11) - 5, random);
            draft.appoint(club.getKey(), manager.id());
        }
        return draft.state();
    }

    /**
     * Gives each of the sides that has no manager and no vacancy one of the computer's, as {@link #startAt} gives every
     * club one: the women's sides, when a career gets them.
     *
     * @param sides the division each side plays in, by side id
     */
    public static ManagementState appoint(ManagementState state, Map<Integer, Division> sides,
                                          RandomGenerator random) {
        Draft draft = new Draft(state);
        boolean changed = false;
        for (var side : new TreeMap<>(sides).entrySet()) {
            if (draft.appointments.containsKey(side.getKey()) || draft.vacancies.containsKey(side.getKey())) {
                continue;
            }
            Manager manager = draft.hire(Reputation.of(side.getValue()) + random.nextInt(11) - 5, random);
            draft.appoint(side.getKey(), manager.id());
            changed = true;
        }
        return changed ? draft.state() : state;
    }

    public static ManagementState withTargets(ManagementState state, List<SeasonTargets> targets) {
        return new ManagementState(state.season(), state.userManagerId(), state.managers(), state.appointments(),
                targets, state.vacancies(), state.offers(), state.jobs(), state.seasons());
    }

    /**
     * The boards' weekly reviews, then the week's business: sackings, appointments and offers to the user.
     *
     * @param random      the boards' generator
     * @param headhunting the generator for whether a manager approached by another club goes, and for any offer to the
     *                    user of the job they leave, kept apart so that a week with no approach draws from
     *                    {@code random} as it would have before headhunting
     */
    public static JobUpdate week(ManagementState state, int week, Map<Integer, Division> divisions,
                                 List<ClubProgress> progress, RandomGenerator random, RandomGenerator headhunting) {
        Draft draft = new Draft(state);
        draft.offers.removeIf(o -> weeksSince(state.season(), week, o.season(), o.week()) >= OFFER_WEEKS);
        for (ClubProgress club : progress) {
            // Even a club with no manager, for whoever it appoints this week
            draft.played.put(club.clubId(), club.played());
            Appointment held = draft.appointments.get(club.clubId());
            Optional<SeasonTargets> targets = state.targetsFor(club.clubId());
            if (held == null || targets.isEmpty()) {
                continue;
            }
            Appointment counted = held.reviewed(held.confidence(), club.played());
            int confidence = Board.review(held.confidence(), targets.get(), club, counted.matches(),
                    Board.temper(held.clubId(), held.managerId()));
            draft.appointments.put(club.clubId(), counted.reviewed(confidence, club.played()));
            if (confidence < Board.sackingConfidence(held.clubId(), held.managerId()) && counted.settled()) {
                draft.sack(club.clubId(), week, divisions, random);
            }
        }
        Map<Integer, Long> balances = new LinkedHashMap<>();
        progress.forEach(p -> balances.put(p.clubId(), p.balance()));
        draft.fill(week, divisions, balances, random, headhunting);
        return draft.update();
    }

    /**
     * A board's view of a cup run, once its club is out or has won it.
     *
     * @param round the furthest round the club played in
     */
    public static ManagementState cupRun(ManagementState state, int clubId, int round, boolean won) {
        Draft draft = new Draft(state);
        Appointment held = draft.appointments.get(clubId);
        state.targetsFor(clubId).filter(_ -> held != null).ifPresent(targets -> draft.appointments.put(clubId,
                new Appointment(clubId, held.managerId(),
                        Board.cupReview(held.confidence(), targets, round, won), held.matches(), held.seen())));
        return draft.state();
    }

    /**
     * Settles a season: reputations, the boards' verdicts, and a few managers retiring. The state moves on to the next
     * season, whose targets the caller then sets.
     *
     * @param divisions the divisions the clubs will play in next season
     */
    public static JobUpdate endSeason(ManagementState state, List<SeasonOutcome> outcomes,
                                      Map<Integer, Division> divisions, RandomGenerator random) {
        Draft draft = new Draft(state);
        int offSeason = 0;
        draft.season++;
        draft.offers.clear();
        for (SeasonOutcome outcome : outcomes) {
            Appointment held = draft.appointments.get(outcome.clubId());
            Optional<SeasonTargets> targets = state.targetsFor(outcome.clubId());
            if (held == null || targets.isEmpty()) {
                continue;
            }
            Manager manager = draft.managers.get(held.managerId());
            draft.managers.put(manager.id(), new Manager(manager.id(), manager.name(),
                    Reputation.afterSeason(manager.reputation(), targets.get(), outcome)));
            int confidence = Board.seasonReview(held.confidence(), targets.get(), outcome);
            draft.appointments.put(outcome.clubId(), new Appointment(held.clubId(), held.managerId(), confidence,
                    held.matches(), held.seen()));
            if (confidence < Board.sackingConfidence(held.clubId(), held.managerId())) {
                draft.sack(outcome.clubId(), offSeason, divisions, random);
            } else if (manager.id() != draft.userId && random.nextInt(25) == 0) {
                draft.vacate(outcome.clubId(), offSeason, JobEvent.Type.RETIRED, divisions, random);
                draft.managers.remove(manager.id());
            }
        }
        // Those long out of work drift away, so the list doesn't grow for ever
        draft.managers.values().removeIf(m -> m.id() != draft.userId && !draft.employed(m.id())
                && random.nextInt(3) == 0);
        draft.appointments.replaceAll((_, a) -> a.newSeason());
        draft.played.clear();
        return draft.update();
    }

    /**
     * The user applies for a vacant job, once, and hears at once: an offer or a rejection.
     *
     * @throws IllegalStateException if there's no such vacancy or they've already applied
     */
    public static JobUpdate apply(ManagementState state, int clubId, int week, Map<Integer, Division> divisions,
                                  RandomGenerator random) {
        Draft draft = new Draft(state);
        Vacancy vacancy = draft.vacancies.get(clubId);
        if (vacancy == null || vacancy.userApplied()) {
            throw new IllegalStateException("There's no job there to apply for");
        }
        draft.vacancies.put(clubId, new Vacancy(clubId, vacancy.season(), vacancy.week(), true));
        // Certain with ten points to spare, hopeless with ten too few
        int margin = draft.user().reputation()
                - Reputation.wantedBy(Objects.requireNonNull(divisions.get(clubId), "No such club"));
        if (random.nextInt(20) < margin + 10) {
            draft.offer(clubId, week);
        } else {
            draft.events.add(new JobEvent(JobEvent.Type.REJECTED, clubId, draft.userId));
        }
        return draft.update();
    }

    /**
     * The user takes a job they've been offered, resigning any they hold.
     */
    public static JobUpdate accept(ManagementState state, int clubId, int week) {
        return accept(state, clubId, week, 0);
    }

    /**
     * @param played the league matches the club has played this season, which the new manager had no hand in
     */
    public static JobUpdate accept(ManagementState state, int clubId, int week, int played) {
        if (state.offers().stream().noneMatch(o -> o.clubId() == clubId)) {
            throw new IllegalStateException("There's no offer from that club");
        }
        Draft draft = new Draft(state);
        draft.week = week;
        draft.leave(week);
        draft.offers.removeIf(o -> o.clubId() == clubId);
        draft.vacancies.remove(clubId);
        draft.played.put(clubId, played);
        draft.appoint(clubId, draft.userId);
        draft.events.add(new JobEvent(JobEvent.Type.APPOINTED, clubId, draft.userId));
        return draft.update();
    }

    public static JobUpdate resign(ManagementState state, int week) {
        if (state.userAppointment().isEmpty()) {
            throw new IllegalStateException("You have no job to resign");
        }
        Draft draft = new Draft(state);
        draft.leave(week);
        return draft.update();
    }

    /**
     * What a club pays for taking another's manager: the rest of their contract, which is worth more the higher the
     * club they leave.
     *
     * @param from the division of the club losing its manager
     */
    public static long compensation(Division from) {
        return switch (from) {
            case ONE -> 100_000;
            case TWO -> 60_000;
            case THREE -> 40_000;
            case FOUR -> 25_000;
            case NATIONAL_NORTH, NATIONAL_SOUTH -> 10_000;
            case WOMEN_PREMIER, WOMEN_CHAMPIONSHIP, WOMEN_NORTH, WOMEN_SOUTH -> compensation(from.standing());
        };
    }

    private static int weeksSince(int season, int week, int thenSeason, int thenWeek) {
        return (season - thenSeason) * MarketRules.SEASON_WEEKS + week - thenWeek;
    }

    /** The state while it's being changed. */
    private static final class Draft {
        private int season;
        private int userId;
        private final Map<Integer, Manager> managers = new LinkedHashMap<>();
        private final Map<Integer, Appointment> appointments = new LinkedHashMap<>();
        private final Map<Integer, Vacancy> vacancies = new LinkedHashMap<>();
        private final List<JobOffer> offers = new ArrayList<>();
        private final List<JobEvent> events = new ArrayList<>();
        private List<SeasonTargets> targets = List.of();
        private final List<UserJob> jobs = new ArrayList<>();
        private final List<UserSeason> seasons = new ArrayList<>();
        private int week;
        /** The league matches each club has played this season, where the caller has said. */
        private final Map<Integer, Integer> played = new LinkedHashMap<>();

        private Draft(int season) {
            this.season = season;
        }

        private Draft(ManagementState state) {
            season = state.season();
            userId = state.userManagerId();
            state.managers().forEach(m -> managers.put(m.id(), m));
            state.appointments().forEach(a -> appointments.put(a.clubId(), a));
            state.vacancies().forEach(v -> vacancies.put(v.clubId(), v));
            offers.addAll(state.offers());
            targets = state.targets();
            jobs.addAll(state.jobs());
            seasons.addAll(state.seasons());
        }

        private ManagementState state() {
            return new ManagementState(season, userId, List.copyOf(managers.values()),
                    List.copyOf(appointments.values()), targets, List.copyOf(vacancies.values()), offers, jobs, seasons);
        }

        private JobUpdate update() {
            return new JobUpdate(state(), events);
        }

        private Manager user() {
            return managers.get(userId);
        }

        private boolean employed(int managerId) {
            return appointments.values().stream().anyMatch(a -> a.managerId() == managerId);
        }

        private Manager hire(int reputation, RandomGenerator random) {
            int id = managers.keySet().stream().mapToInt(Integer::intValue).max().orElse(0) + 1;
            Manager manager = new Manager(id, ManagerNames.next(
                    managers.values().stream().map(Manager::name).collect(Collectors.toSet()), random),
                    Math.clamp(reputation, 0, 100));
            managers.put(id, manager);
            return manager;
        }

        private void appoint(int clubId, int managerId) {
            int seen = played.getOrDefault(clubId, 0);
            appointments.put(clubId, new Appointment(clubId, managerId, Board.START_CONFIDENCE, 0, seen));
            if (managerId == userId) {
                jobs.add(new UserJob(clubId, season, week, 0, 0, null));
            }
        }

        private void endJob(int clubId, int endWeek, JobEvent.Type how) {
            for (int i = jobs.size() - 1; i >= 0; i--) {
                UserJob job = jobs.get(i);
                if (job.open() && job.clubId() == clubId) {
                    jobs.set(i, job.endedBy(season, endWeek, how));
                    return;
                }
            }
        }

        private void sack(int clubId, int week, Map<Integer, Division> divisions, RandomGenerator random) {
            Manager manager = managers.get(appointments.get(clubId).managerId());
            managers.put(manager.id(), new Manager(manager.id(), manager.name(),
                    Reputation.afterSacking(manager.reputation())));
            vacate(clubId, week, JobEvent.Type.SACKED, divisions, random);
        }

        /** Empties a job, and sees whether the club wants to approach the user about it. */
        private void vacate(int clubId, int week, JobEvent.Type why, Map<Integer, Division> divisions,
                            RandomGenerator random) {
            int managerId = appointments.remove(clubId).managerId();
            vacancies.put(clubId, new Vacancy(clubId, season, week, false));
            events.add(new JobEvent(why, clubId, managerId));
            if (managerId == userId) {
                endJob(clubId, week, why);
                return;
            }
            approachUser(clubId, week, divisions, random);
        }

        /** Sees whether a club whose job has fallen vacant wants to offer it to the user. */
        private void approachUser(int clubId, int week, Map<Integer, Division> divisions, RandomGenerator random) {
            Division division = Objects.requireNonNull(divisions.get(clubId), "No such club");
            Optional<Appointment> current = appointments.values().stream().filter(a -> a.managerId() == userId)
                    .findFirst();
            // A club only tempts someone away from a job below it
            boolean step = current.map(a -> divisions.get(a.clubId()).tier() > division.tier()).orElse(true);
            if (step && user().reputation() >= Reputation.wantedBy(division) + 5
                    && random.nextInt(current.isPresent() ? 3 : 2) == 0) {
                offer(clubId, week);
            }
        }

        private void offer(int clubId, int week) {
            offers.add(new JobOffer(clubId, season, week));
            events.add(new JobEvent(JobEvent.Type.OFFERED, clubId, userId));
        }

        private void leave(int week) {
            appointments.values().stream().filter(a -> a.managerId() == userId).findFirst().ifPresent(held -> {
                Manager user = user();
                managers.put(userId, new Manager(userId, user.name(), Reputation.afterResigning(user.reputation())));
                appointments.remove(held.clubId());
                vacancies.put(held.clubId(), new Vacancy(held.clubId(), season, week, true));
                endJob(held.clubId(), week, JobEvent.Type.RESIGNED);
                events.add(new JobEvent(JobEvent.Type.RESIGNED, held.clubId(), userId));
            });
        }

        /** Fills jobs that have been open long enough, unless the user is still considering them. */
        private void fill(int week, Map<Integer, Division> divisions, Map<Integer, Long> balances,
                          RandomGenerator random, RandomGenerator headhunting) {
            List<Vacancy> due = vacancies.values().stream()
                    .filter(v -> weeksSince(season, week, v.season(), v.week()) >= VACANCY_WEEKS)
                    .filter(v -> offers.stream().noneMatch(o -> o.clubId() == v.clubId()))
                    .toList();
            for (Vacancy vacancy : due) {
                Division division = divisions.get(vacancy.clubId());
                int wanted = Reputation.wantedBy(division);
                Optional<Manager> free = managers.values().stream()
                        .filter(m -> m.id() != userId && !employed(m.id()) && m.reputation() >= wanted - 5)
                        .max(Comparator.comparingInt(Manager::reputation));
                Optional<Manager> headhunted = headhunt(vacancy.clubId(), division, free, week, divisions,
                        balances.getOrDefault(vacancy.clubId(), 0L), headhunting);
                Manager manager = headhunted.or(() -> free)
                        .orElseGet(() -> hire(Math.max(wanted, 15) + random.nextInt(8), random));
                vacancies.remove(vacancy.clubId());
                appoint(vacancy.clubId(), manager.id());
                if (headhunted.isEmpty()) {
                    events.add(new JobEvent(JobEvent.Type.APPOINTED, vacancy.clubId(), manager.id()));
                }
            }
        }

        /**
         * A club approaches the best computer manager at a club in a lower division, if they've done well there, stand
         * well above what the job wants and anyone out of work, and the club can pay their old club's compensation.
         * Each vacancy makes one approach, which is taken half the time; the manager's old job then falls vacant.
         *
         * @param balance the club's bank balance at the start of the week, which must cover the compensation. It's a
         *                board's judgement, not a hard limit: the week's wages and deals can still take the club
         *                below it before the caller posts the compensation, as they can after a transfer.
         * @return the manager, if they come
         */
        private Optional<Manager> headhunt(int clubId, Division division, Optional<Manager> free, int week,
                                           Map<Integer, Division> divisions, long balance, RandomGenerator random) {
            int bar = Math.max(Reputation.wantedBy(division), free.map(Manager::reputation).orElse(0))
                    + HEADHUNT_MARGIN;
            Optional<Appointment> target = appointments.values().stream()
                    .filter(a -> a.managerId() != userId && a.settled() && a.confidence() >= HEADHUNT_CONFIDENCE)
                    .filter(a -> Objects.requireNonNull(divisions.get(a.clubId()), "No such club").tier()
                            > division.tier())
                    .filter(a -> managers.get(a.managerId()).reputation() >= bar)
                    .max(Comparator.comparingInt(a -> managers.get(a.managerId()).reputation()));
            if (target.isEmpty()) {
                return Optional.empty();
            }
            Appointment held = target.get();
            long fee = compensation(divisions.get(held.clubId()));
            // Turned down half the time: a manager who is doing well may be happy where they are
            if (balance < fee || random.nextInt(2) != 0) {
                return Optional.empty();
            }
            appointments.remove(held.clubId());
            vacancies.put(held.clubId(), new Vacancy(held.clubId(), season, week, false));
            events.add(new JobEvent(JobEvent.Type.HEADHUNTED, clubId, held.managerId(), held.clubId(), fee));
            approachUser(held.clubId(), week, divisions, random);
            return Optional.of(managers.get(held.managerId()));
        }
    }
}
